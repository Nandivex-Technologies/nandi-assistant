package com.nandi.assistant.knowledge.store

import android.util.Log
import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.TextChunk
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Moves saved vectors to the embedder's current input format, from the text already on the phone (no file is read or
 * rewritten again). Each document is swapped in one transaction once all of it is embedded; until then its old vectors
 * stay searchable.
 */
class Reindexer @Inject constructor(
    private val store: KnowledgeStore,
    private val images: ImageStore,
    private val embedder: Embedder
) {
    fun hasWork(): Boolean =
        store.outdatedDatasets(embedder.modelId).isNotEmpty() || images.outdated(embedder.modelId).isNotEmpty()

    /**
     * Re-embeds one document or picture. False when nothing is left or the service failed, in which case the next
     * app start tries again. It does not ask for a queue retry, so it can never hold back a newly added document.
     */
    suspend fun step(): Boolean = try {
        val dataset = store.outdatedDatasets(embedder.modelId).firstOrNull()
        if (dataset != null) reindexDataset(dataset) else reindexImage()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Error class only: never document text or the key.
        Log.w(TAG, "re-index paused: ${e.javaClass.simpleName}")
        false
    }

    private suspend fun reindexDataset(id: Long): Boolean {
        val title = store.dataset(id)?.title ?: return true
        val old = store.chunksForEdit(id)
        if (old.isEmpty()) return false
        val chunks = old.map {
            TextChunk(it.index, it.heading, it.page, it.text, Chunker.embeddingText(title, it.heading, it.text))
        }
        val vectors = chunks.chunked(DocumentIngestor.EMBED_SLICE).flatMap { slice ->
            embedder.embedDocuments(slice.map { it.embeddingText })
        }
        check(vectors.size == chunks.size)
        // Embedding takes a while. If the document was edited or removed meanwhile, leave it for the next pass.
        val unchanged = store.dataset(id)?.title == title &&
            store.chunksForEdit(id).map { it.heading to it.text } == old.map { it.heading to it.text }
        if (unchanged) {
            store.replaceChunks(id, title, chunks.mapIndexed { i, c -> EmbeddedChunk(c, vectors[i]) }, embedder.modelId)
        }
        return true
    }

    private suspend fun reindexImage(): Boolean {
        val image = images.outdated(embedder.modelId).firstOrNull() ?: return false
        val vector = embedder.embedDocuments(
            listOf(Chunker.embeddingText(image.title, null, image.description))
        ).single()
        val unchanged = images.outdated(embedder.modelId)
            .any { it.id == image.id && it.title == image.title && it.description == image.description }
        if (unchanged) images.update(image.id, image.title, image.description, embedder.modelId, vector)
        return true
    }

    private companion object {
        const val TAG = "NandiReindex"
    }
}
