package com.nandi.assistant.knowledge.embedding

import java.io.IOException

/**
 * Turns text into vectors. Documents and queries are written differently (task prefixes), and both must come from the
 * same model so they share one vector space. Implementations never log the text.
 */
interface Embedder {
    /** Identifies model and input format. Stored with every chunk so a change triggers a re-index. */
    val modelId: String

    /** Older [modelId]s whose vectors can still be searched while they are being replaced. */
    val legacyModelIds: Set<String> get() = emptySet()

    fun canSearch(storedModelId: String): Boolean = storedModelId == modelId || storedModelId in legacyModelIds

    /** Length of every vector this embedder returns; must match the ObjectBox HNSW index dimensions. */
    val dimensions: Int

    /** Embeds document chunks in order. The result has exactly one vector per input text. */
    suspend fun embedDocuments(texts: List<String>): List<FloatArray>

    suspend fun embedQuery(text: String): FloatArray
}

/** There is no API key yet, so nothing can be embedded. Not a failure of the document or the network. */
class EmbeddingNotConfiguredException : IllegalStateException("No Gemini API key is saved.")

/** The embedding service answered with an HTTP error. [retryAfterMs] is the server-requested wait, if it sent one. */
class EmbeddingHttpException(
    val statusCode: Int,
    message: String,
    val retryAfterMs: Long? = null
) : IOException(message)

/** The service answered 200 but the body was not the vectors we asked for. Retrying will not help. */
class EmbeddingFormatException(message: String) : IOException(message)

/** A document batch still could not be embedded after the bounded retry window. */
class EmbeddingRetriesExhaustedException(cause: Throwable) : IOException(cause)
