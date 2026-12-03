package com.nandi.assistant.knowledge.search

import android.os.SystemClock
import android.util.Log
import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.store.KnowledgeStore
import com.nandi.assistant.knowledge.store.ScoredChunk
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.voice.session.KnowledgeSearcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** How the last search was ranked. [KEYWORD_ONLY] means the question could not be embedded. */
enum class SearchMode { HYBRID, KEYWORD_ONLY }

class SearchOutcome(val passages: List<String>, val mode: SearchMode)

/**
 * Answers the assistant's lookups. The question is embedded for a vector search that is fused with BM25 keyword ranking.
 * When the embedding does not come back in time (offline, quota, bad key) the keyword ranking answers alone, so a
 * spoken turn is never lost to a network hiccup. A slow embedding is given up early only when the keywords already
 * have a firm match; otherwise it keeps its full time, since it may be the only way to find the answer.
 */
@Singleton
class HybridKnowledgeSearcher internal constructor(
    private val store: KnowledgeStore,
    private val keywords: KeywordIndex,
    private val embedder: Embedder,
    private val tuning: suspend () -> RetrievalTuning = { RetrievalTuning() }
) : KnowledgeSearcher {

    @Inject
    constructor(
        store: KnowledgeStore,
        keywords: KeywordIndex,
        embedder: Embedder,
        settings: SettingsStore
    ) : this(store, keywords, embedder, {
        val current = settings.settings.first()
        RetrievalTuning(
            current.topChunks, current.matchStrictness.maxDistance, current.matchStrictness.minCoverage, current.nearbySections
        )
    })

    override suspend fun search(query: String): String = withContext(Dispatchers.Default) {
        val outcome = find(query)
        if (outcome == null) KnowledgeToolResponse.noMatch() else KnowledgeToolResponse.results(outcome.passages)
    }

    /** The ranked passages for [query], or null when nothing matches. */
    suspend fun find(query: String): SearchOutcome? {
        val index = keywords.current()
        if (index.size == 0) return null
        val options = tuning()
        val limit = Retrieval.limitFor(query, options.limit)

        val startedAt = SystemClock.elapsedRealtime()
        val (vectorHits, firmIds) = coroutineScope {
            // The request goes out first, and the keywords are ranked while it is on the network.
            val vector = async(start = CoroutineStart.UNDISPATCHED) { vectorSearch(query, limit, options.maxDistance) }
            val firm = index.search(query, limit, options.minCoverage)
            val inTime = withTimeoutOrNull(EARLY_FALLBACK_MS) { vector.join() } != null
            if (!inTime && firm.isNotEmpty()) {
                vector.cancel()
                null to firm
            } else {
                vector.await() to firm
            }
        }
        Log.i(TAG, "question embedded in ${SystemClock.elapsedRealtime() - startedAt} ms, vector search ${if (vectorHits == null) "skipped" else "done"}")
        val mode = if (vectorHits == null) SearchMode.KEYWORD_ONLY else SearchMode.HYBRID
        // Without a vector search the keywords are all there is, so they are judged more gently.
        val keywordIds = if (mode == SearchMode.KEYWORD_ONLY) index.search(query, limit, options.minCoverage / 2) else firmIds
        val fusedIds = Retrieval.fuse(vectorHits.orEmpty().map { it.chunk.id }, keywordIds, limit = limit)
        if (fusedIds.isEmpty()) return null

        val byId = (vectorHits.orEmpty().map { it.chunk } + store.chunksById(keywordIds)).associateBy { it.id }
        val ranked = fusedIds.mapNotNull { byId[it] }
        if (ranked.isEmpty()) return null

        val neighbours = if (options.nearbySections) store.chunksAt(Retrieval.neighbourPositions(ranked)) else emptyList()
        val ordered = Retrieval.assemble(ranked, neighbours)
        val titles = store.titlesOf(ordered.map { it.datasetId })
        val passages = ordered.map { Retrieval.format(it, titles[it.datasetId] ?: "Document") }
        return SearchOutcome(passages, mode)
    }

    /** Null when the question could not be embedded, so the caller falls back to keywords. */
    private suspend fun vectorSearch(query: String, limit: Int, maxDistance: Double): List<ScoredChunk>? {
        val vector = try {
            withTimeoutOrNull(EMBED_BUDGET_MS) { embedder.embedQuery(query) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Error class only: never the question or the key.
            Log.w(TAG, "query embedding failed: ${e.javaClass.simpleName}")
            null
        } ?: return null
        return store.nearestChunks(vector, limit)
            .filter { it.distance <= maxDistance && it.embeddingModel == embedder.modelId }
    }

    private companion object {
        const val TAG = "NandiSearch"
        const val EMBED_BUDGET_MS = 6_000L
        /** An ordinary lookup takes about half a second. Past this, a firm keyword match answers without waiting. */
        const val EARLY_FALLBACK_MS = 2_500L
    }
}
