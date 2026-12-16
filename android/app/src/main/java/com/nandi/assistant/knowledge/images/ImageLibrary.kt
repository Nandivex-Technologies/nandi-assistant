package com.nandi.assistant.knowledge.images

import android.content.Context
import android.net.Uri
import android.util.Log
import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.store.ImageStore
import com.nandi.assistant.knowledge.store.LibraryImage
import com.nandi.assistant.knowledge.summary.SummaryText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ImageAddResult {
    data class Added(val id: Long, val title: String) : ImageAddResult

    /** The same picture (by content) is already in the library. Nothing was added. */
    data class Duplicate(val existingTitle: String) : ImageAddResult
}

/**
 * The one place the screens go to add, edit, switch off or remove pictures. The picture is shrunk and kept on the
 * device. Only its title and description are sent for embedding, so the assistant can find it by meaning. If that
 * fails the picture is still saved and keyword matching finds it; editing it later embeds it again.
 */
@Singleton
class ImageLibrary @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ImageStore,
    private val embedder: Embedder
) {
    var io: CoroutineDispatcher = Dispatchers.IO

    val images: Flow<List<LibraryImage>> get() = store.images

    fun fileOf(id: Long): File = store.fileOf(id)

    /** Throws [ImageException] with a readable message. */
    suspend fun add(uri: Uri, title: String, description: String): ImageAddResult = withContext(io) {
        val text = describe(title, description)
        val prepared = ImageCodec.prepare(context.contentResolver, uri)
        store.findBySha(prepared.sha256)?.let { return@withContext ImageAddResult.Duplicate(it.title) }
        val (model, vector) = embed(text.title, text.description)
        val id = try {
            store.add(text.title, text.description, prepared.sha256, prepared.jpeg, model, vector)
        } catch (e: Exception) {
            throw ImageException("The picture could not be saved on this device.", e)
        }
        ImageAddResult.Added(id, text.title)
    }

    suspend fun update(id: Long, title: String, description: String) = withContext(io) {
        val text = describe(title, description)
        val (model, vector) = embed(text.title, text.description)
        store.update(id, text.title, text.description, model, vector)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = withContext(io) { store.setEnabled(id, enabled) }

    suspend fun delete(id: Long) = withContext(io) { store.delete(id) }

    private class Text(val title: String, val description: String)

    private fun describe(title: String, description: String): Text {
        val cleanDescription = SummaryText.clean(description, MAX_DESCRIPTION_CHARS)
        if (cleanDescription.isEmpty()) throw ImageException("Write a short description, so the assistant knows when to show it.")
        val cleanTitle = SummaryText.clean(title, MAX_TITLE_CHARS).ifEmpty { cleanDescription.take(MAX_TITLE_CHARS) }
        return Text(cleanTitle, cleanDescription)
    }

    /** The embedding model and vector, or an empty model and null when the service could not be reached in time. */
    private suspend fun embed(title: String, description: String): Pair<String, FloatArray?> = try {
        val vector = withTimeoutOrNull(EMBED_BUDGET_MS) { embedder.embedDocuments(listOf(Chunker.embeddingText(title, null, description))).firstOrNull() }
        if (vector == null) "" to null else embedder.modelId to vector
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Error class only: never the description or the key.
        Log.w(TAG, "image embedding failed: ${e.javaClass.simpleName}")
        "" to null
    }

    companion object {
        private const val TAG = "NandiImages"
        const val MAX_TITLE_CHARS = 60
        const val MAX_DESCRIPTION_CHARS = 400
        private const val EMBED_BUDGET_MS = 20_000L
    }
}
