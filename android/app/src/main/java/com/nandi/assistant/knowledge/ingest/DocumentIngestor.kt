package com.nandi.assistant.knowledge.ingest

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.embedding.EmbeddingFormatException
import com.nandi.assistant.knowledge.embedding.EmbeddingHttpException
import com.nandi.assistant.knowledge.embedding.EmbeddingNotConfiguredException
import com.nandi.assistant.knowledge.embedding.EmbeddingRetriesExhaustedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A document that has been read and cut into chunks, but not yet embedded. */
class PreparedDocument(
    val source: StoredSource,
    val title: String,
    val pageCount: Int,
    val chunks: List<TextChunk>
)

/**
 * The whole path from a stored file to embedded chunks: extract the text, cut it into chunks, embed them. It does not
 * save anything. The store (next phase) saves the result in one transaction, so a failure here leaves no half document.
 */
@Singleton
class DocumentIngestor @Inject constructor(
    private val extractor: DocumentExtractor,
    private val embedder: Embedder,
    private val formatter: DatasetFormatter
) {
    /**
     * Word, text and Markdown files are already clean text, so they are cut on the phone: no wait for a full rewrite
     * and no chance of the rewrite leaving something out. Set to true to have Gemini rewrite them as PDFs are.
     */
    var rewriteTextFiles = false

    companion object {
        /** Chunks sent to the embedding service per call, so progress moves and a retry redoes little work. */
        const val EMBED_SLICE = 8
    }

    /**
     * Turns the file into chunks. PDFs are sent to Gemini as they are, scans included, and come back as one
     * `# Title | content` line per topic; a PDF it cannot read fails with a message. Word, text and Markdown files are
     * cut on the phone by [Chunker] unless [rewriteTextFiles] is on, and fall back to it when the rewrite is unusable.
     */
    suspend fun prepare(source: StoredSource, onProgress: (IngestProgress) -> Unit = {}): PreparedDocument {
        onProgress(IngestProgress(IngestStage.EXTRACTING))
        val title = DocumentTitle.from(source.displayName)
        val isPdf = source.type == DocumentType.PDF
        // Opening the PDF first catches a password or a damaged file before it is sent anywhere.
        val pdfPages = if (isPdf) extractor.pdfPageCount(source) else 0
        val extracted: ExtractedDocument? = if (isPdf) null else extractLocally(source, onProgress)

        val rewrite = isPdf || rewriteTextFiles
        if (rewrite) onProgress(IngestProgress(IngestStage.FORMATTING, null, "Working out the sections"))
        val formatted = if (!rewrite) null else try {
            formatter.format(source, extracted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DatasetFormatRetryableException) {
            throw IngestException(
                "Could not reach Gemini to prepare this document. It will try again by itself.", e, retryable = true
            )
        } catch (e: EmbeddingNotConfiguredException) {
            throw IngestException("Add your Gemini API key in Settings, then press Retry.", e)
        } catch (e: DatasetFormatKeyException) {
            throw IngestException("Google did not accept the API key. Check it in Settings, then press Retry.", e)
        } catch (e: Exception) {
            null
        }
        currentCoroutineContext().ensureActive()
        val datasetTitle = extracted?.title ?: title
        formatted?.let { DatasetChunker.parse(datasetTitle, it) }?.takeIf { it.isNotEmpty() }?.let { chunks ->
            onProgress(IngestProgress(IngestStage.CHUNKING))
            return PreparedDocument(source, datasetTitle, extracted?.pageCount ?: pdfPages, chunks)
        }

        val local = extracted ?: throw IngestException(
            "Gemini could not read this PDF. Check that it has readable text and try adding it again."
        )
        onProgress(IngestProgress(IngestStage.CHUNKING))
        val chunks = Chunker.chunk(local)
        if (chunks.isEmpty()) throw IngestException("No searchable text was found in this file.")
        return PreparedDocument(source, local.title, local.pageCount, chunks)
    }

    private suspend fun extractLocally(source: StoredSource, onProgress: (IngestProgress) -> Unit): ExtractedDocument {
        val extracted = extractor.extract(source) { fraction, note ->
            onProgress(IngestProgress(IngestStage.EXTRACTING, fraction, note))
        }
        currentCoroutineContext().ensureActive()
        return extracted
    }

    /** Embeds every chunk. The result has one vector per chunk, in chunk order. */
    suspend fun embed(prepared: PreparedDocument, onProgress: (IngestProgress) -> Unit = {}): IngestedDocument {
        val embedded = ArrayList<EmbeddedChunk>(prepared.chunks.size)
        try {
            for (slice in prepared.chunks.chunked(EMBED_SLICE)) {
                currentCoroutineContext().ensureActive()
                onProgress(IngestProgress(IngestStage.EMBEDDING, embedded.size.toFloat() / prepared.chunks.size,
                    "${embedded.size} of ${prepared.chunks.size} sections"))
                val vectors = embedder.embedDocuments(slice.map { it.embeddingText })
                check(vectors.size == slice.size) { "Embedder returned ${vectors.size} vectors for ${slice.size} chunks." }
                slice.forEachIndexed { i, chunk -> embedded += EmbeddedChunk(chunk, vectors[i]) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IngestException(IngestErrors.messageFor(e), e, IngestErrors.isRetryable(e))
        }
        onProgress(IngestProgress(IngestStage.EMBEDDING, 1f))
        return IngestedDocument(
            prepared.source, prepared.title, prepared.pageCount, 0, embedded, embedder.modelId
        )
    }

    suspend fun ingest(source: StoredSource, onProgress: (IngestProgress) -> Unit = {}): IngestedDocument =
        embed(prepare(source, onProgress), onProgress)
}

/** Writes embedding failures as sentences for the person who uploaded the file. */
object IngestErrors {
    /** Network trouble and quota or server errors pass with time. A rejected key or an unknown model does not. */
    fun isRetryable(e: Throwable): Boolean {
        if (e is EmbeddingRetriesExhaustedException) return true
        return when (e) {
            is EmbeddingHttpException -> e.statusCode == 429 || e.statusCode in 500..599
            is IOException -> true
            else -> false
        }
    }

    fun messageFor(e: Throwable): String = when (val cause = (e as? EmbeddingRetriesExhaustedException)?.cause ?: e) {
        is EmbeddingNotConfiguredException -> "Add your Gemini API key in settings before adding documents."
        is EmbeddingHttpException -> when (cause.statusCode) {
            400, 401, 403 -> "Google did not accept the API key for embeddings. Check the key in settings."
            404 -> "The embedding model is not available for this key."
            429 -> if (e is EmbeddingRetriesExhaustedException) "The embedding quota for this key is used up or too busy. Try again later."
            else "Too many requests. Please try again in a minute."
            in 500..599 -> "Google's embedding service is having trouble. Try again shortly."
            else -> "The embedding service returned an error (${cause.statusCode})."
        }
        is EmbeddingFormatException -> "The embedding service sent an unexpected answer. Try again."
        is IOException -> "No internet connection. Adding a document needs the internet to prepare it for search."
        else -> "The document could not be prepared. Please try again."
    }
}
