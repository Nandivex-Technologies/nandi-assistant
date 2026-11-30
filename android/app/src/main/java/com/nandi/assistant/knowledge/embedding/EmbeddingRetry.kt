package com.nandi.assistant.knowledge.embedding

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Retry rules for document embedding. Queries are never retried: a live voice turn cannot wait 5 seconds, and the
 * model can simply search again.
 */
object EmbeddingRetry {
    const val MAX_RETRIES = 4
    const val DEFAULT_DELAY_MS = 5_000L
    const val MAX_RETRY_AFTER_MS = 60_000L

    /** Transient transport and service failures are worth retrying. Auth, validation and parse errors are not. */
    fun isRetryable(e: Throwable): Boolean = when (e) {
        is EmbeddingHttpException -> e.statusCode == 408 || e.statusCode == 429 || e.statusCode in 500..599
        is EmbeddingFormatException -> false
        is IOException -> true
        else -> false
    }

    /** Honours a server-provided Retry-After (capped), otherwise the fixed default. */
    fun delayMs(e: Throwable): Long =
        ((e as? EmbeddingHttpException)?.retryAfterMs ?: DEFAULT_DELAY_MS).coerceIn(0L, MAX_RETRY_AFTER_MS)

    /** Runs [block], retrying transient failures. [pause] is injectable so tests do not wait. */
    suspend fun <T> withRetries(pause: suspend (Long) -> Unit = { delay(it) }, block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isRetryable(e)) throw e
                if (attempt >= MAX_RETRIES) throw EmbeddingRetriesExhaustedException(e)
                attempt++
                pause(delayMs(e))
            }
        }
    }
}
