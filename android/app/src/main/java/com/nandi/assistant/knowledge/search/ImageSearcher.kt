package com.nandi.assistant.knowledge.search

import android.util.Log
import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.store.ImageStore
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.voice.session.ImageFinder
import com.nandi.assistant.voice.session.ShownImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Picks the picture a spoken request asks for. The subject of the request is embedded for a vector search over the
 * picture descriptions, fused with keyword ranking, the same way document search works. When the request cannot be
 * embedded (offline, quota), keywords alone answer. Only the single best picture is returned.
 */
@Singleton
class ImageSearcher internal constructor(
    private val store: ImageStore,
    private val embedder: Embedder,
    private val tuning: suspend () -> RetrievalTuning = { RetrievalTuning() }
) : ImageFinder {

    @Inject
    constructor(store: ImageStore, embedder: Embedder, settings: SettingsStore) : this(store, embedder, {
        val current = settings.settings.first()
        RetrievalTuning(
            current.topChunks, current.matchStrictness.maxDistance, current.matchStrictness.minCoverage, current.nearbySections
        )
    })

    override suspend fun find(query: String): ShownImage? = withContext(Dispatchers.Default) {
        val images = store.searchable()
        if (images.isEmpty()) return@withContext null
        val options = tuning()
        val subject = subjectOf(query)

        val vectorIds = vectorSearch(subject, options.maxDistance)
        // Without a vector search the keywords are all there is, so they are judged more gently.
        val coverage = if (vectorIds == null) options.minCoverage / 2 else options.minCoverage
        val index = Bm25Index(images.map { IndexedText(it.id, it.title, it.description) })
        val keywordIds = index.search(subject, MAX_CANDIDATES, coverage)

        val best = Retrieval.fuse(vectorIds.orEmpty(), keywordIds, limit = 1).firstOrNull() ?: return@withContext null
        val image = images.firstOrNull { it.id == best } ?: return@withContext null
        ShownImage(image.id, image.title, store.fileOf(image.id).path)
    }

    /** Null when the request could not be embedded, so the caller falls back to keywords. */
    private suspend fun vectorSearch(subject: String, maxDistance: Double): List<Long>? {
        val vector = try {
            withTimeoutOrNull(EMBED_BUDGET_MS) { embedder.embedQuery(subject) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Error class only: never the request or the key.
            Log.w(TAG, "image query embedding failed: ${e.javaClass.simpleName}")
            null
        } ?: return null
        return store.nearest(vector, MAX_CANDIDATES)
            .filter { it.distance <= maxDistance && it.embeddingModel == embedder.modelId }
            .map { it.image.id }
    }

    companion object {
        private const val TAG = "NandiImages"
        private const val EMBED_BUDGET_MS = 6_000L
        private const val MAX_CANDIDATES = 3

        /** Words that ask for a picture but say nothing about which one, in English and Hinglish. */
        private val requestWords = setOf(
            "show", "me", "the", "of", "an", "my", "please", "can", "you", "display", "open", "see", "view", "give",
            "image", "images", "picture", "pictures", "photo", "photos", "pic", "pics", "dikhao", "dikha", "do", "ki",
            "ka", "ke", "tasveer", "photu", "dikhaiye", "dikhana"
        )

        /** The words of the request that name the picture. Falls back to the whole request when nothing is left. */
        internal fun subjectOf(query: String): String {
            val kept = bm25Tokens(query).filter { it !in requestWords }
            return if (kept.isEmpty()) query.trim() else kept.joinToString(" ")
        }
    }
}
