package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.ingest.DatasetChunker
import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.IngestErrors
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.TextChunk
import com.nandi.assistant.knowledge.summary.DatasetSummarizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Edits a finished document chunk by chunk. Each chunk is one editable block. On save only the
 * chunks whose text changed are embedded again (all of them when the title changed, since the title is part of what
 * gets embedded). Unchanged chunks keep their stored vectors.
 */
class DocumentEditor @Inject constructor(
    private val store: KnowledgeStore,
    private val embedder: Embedder,
    private val summarizer: DatasetSummarizer
) {
    /** One editable chunk. [originalIndex] is null for a block the person added. */
    data class Block(val originalIndex: Int?, val text: String)

    class EditView(val title: String, val blocks: List<Block>)

    suspend fun load(id: Long): EditView? = withContext(Dispatchers.IO) {
        val dataset = store.dataset(id) ?: return@withContext null
        val chunks = store.chunksForEdit(id)
        EditView(dataset.title, chunks.map { Block(it.index, DatasetChunker.toBlock(it.heading, it.text)) })
    }

    /** Throws [IngestException] with a readable message when embedding fails. Nothing is saved in that case. */
    suspend fun save(id: Long, title: String, blocks: List<Block>) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) throw IngestException("The document needs a title.")
        val (oldTitle, old) = withContext(Dispatchers.IO) { store.dataset(id)?.title.orEmpty() to store.chunksForEdit(id) }
        val oldByIndex = old.associateBy { it.index }
        // A vector can be reused only when everything that was embedded with it (title, heading, text) is the same.
        val reusable = old.filter { it.vector != null && it.embeddingModel == embedder.modelId }
            .associate { Chunker.embeddingText(oldTitle, it.heading, it.text) to it.vector!! }

        val chunks = ArrayList<TextChunk>()
        for (block in blocks) {
            if (block.text.isBlank()) continue
            val (heading, body) = DatasetChunker.fromBlock(block.text)
            if (body.isBlank()) continue
            val page = block.originalIndex?.let { oldByIndex[it]?.page }
            for (piece in DatasetChunker.splitLong(body)) {
                chunks += TextChunk(chunks.size, heading, page, piece, Chunker.embeddingText(cleanTitle, heading, piece))
            }
        }
        if (chunks.isEmpty()) throw IngestException("A document needs at least one chunk with text.")

        val vectors = arrayOfNulls<FloatArray>(chunks.size)
        val missing = ArrayList<Int>()
        chunks.forEachIndexed { i, chunk ->
            val kept = reusable[chunk.embeddingText]
            if (kept != null) vectors[i] = kept else missing += i
        }
        try {
            for (slice in missing.chunked(DocumentIngestor.EMBED_SLICE)) {
                currentCoroutineContext().ensureActive()
                val embedded = embedder.embedDocuments(slice.map { chunks[it].embeddingText })
                check(embedded.size == slice.size) { "Embedder returned ${embedded.size} vectors for ${slice.size} chunks." }
                slice.forEachIndexed { n, i -> vectors[i] = embedded[n] }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IngestException(IngestErrors.messageFor(e), e, IngestErrors.isRetryable(e))
        }
        val result = chunks.mapIndexed { i, chunk -> EmbeddedChunk(chunk, vectors[i]!!) }
        val saved = withContext(Dispatchers.IO) { store.replaceChunks(id, cleanTitle, result, embedder.modelId) }
        // The text changed, so the description may be out of date. Best effort, never fails the save.
        if (saved) DocumentDescriber.describe(store, summarizer, id)
    }
}
