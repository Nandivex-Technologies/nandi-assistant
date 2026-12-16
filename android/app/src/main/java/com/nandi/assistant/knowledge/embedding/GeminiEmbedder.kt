package com.nandi.assistant.knowledge.embedding

import android.os.SystemClock
import android.util.Log
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.util.AppIdentity
import com.nandi.assistant.util.UserFacingError
import com.nandi.assistant.voice.live.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Embeds text with the Gemini embedding API using the key the client saved in the app. Only the vectors come back and
 * are stored: chunk text and vectors live in the local ObjectBox database, so retrieval itself works offline from
 * disk apart from embedding the spoken question.
 *
 * One fixed model is used for documents and queries so every vector shares one space. Vectors are cut to
 * [DIMENSIONS] (a documented quality tier below the native 3072) and L2-normalised.
 */
@Singleton
class GeminiEmbedder @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val identity: AppIdentity
) : Embedder {

    companion object {
        private const val TAG = "GeminiEmbedder"
        const val MODEL = "gemini-embedding-2"
        const val DIMENSIONS = 768
        /** Model plus input format. Raise the suffix whenever the text sent for embedding changes. */
        const val RECIPE = "$MODEL/$DIMENSIONS/prefix-1"
        /** Gemini allows 100 embedding requests a minute, so document chunks are sent one at a time at most 90 a minute. */
        private const val MIN_GAP_MS = 670L
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }

    override val modelId: String = RECIPE
    override val legacyModelIds: Set<String> = setOf(MODEL)
    override val dimensions: Int = DIMENSIONS

    private val client: OkHttpClient = HttpClients.shared.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // A voice turn cannot wait on a slow embedding, so a query gets one short attempt.
    private val queryClient: OkHttpClient = client.newBuilder().callTimeout(5, TimeUnit.SECONDS).build()

    private val pacing = Mutex()
    private var lastRequestAt = 0L

    override suspend fun embedDocuments(texts: List<String>): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        val key = apiKeyStore.getKey() ?: throw EmbeddingNotConfiguredException()
        val vectors = ArrayList<FloatArray>(texts.size)
        for (text in texts) {
            vectors += EmbeddingRetry.withRetries { paced { embedSingle(client, key, text) } }
        }
        return vectors
    }

    override suspend fun embedQuery(text: String): FloatArray {
        val key = apiKeyStore.getKey() ?: throw EmbeddingNotConfiguredException()
        return embedSingle(queryClient, key, EmbeddingProtocol.queryText(text))
    }

    /**
     * Makes one real embedding call, so a bad key, a blocked key and a missing model each get their own message. Pass
     * [candidate] to test a key that is not saved yet; without it the saved key is tested.
     */
    suspend fun checkKey(candidate: String? = null): KeyCheck {
        val key = candidate ?: apiKeyStore.getKey() ?: return KeyCheck.InvalidKey
        return try {
            embedSingle(queryClient, key, EmbeddingProtocol.queryText("ping"))
            KeyCheck.Valid
        } catch (e: EmbeddingHttpException) {
            Log.w(TAG, "key check failed: HTTP ${e.statusCode}")
            when {
                e.statusCode == 401 || (e.statusCode == 400 && KeyErrors.isBadKey(e.message)) -> KeyCheck.InvalidKey
                e.statusCode == 403 -> KeyCheck.Forbidden
                e.statusCode == 404 -> KeyCheck.ModelUnavailable(MODEL)
                e.statusCode == 429 -> KeyCheck.QuotaExceeded
                else -> KeyCheck.Failed(e.statusCode)
            }
        } catch (e: EmbeddingFormatException) {
            KeyCheck.Failed(null)
        } catch (e: IOException) {
            KeyCheck.NoNetwork
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A key the request builder refuses, or anything else unexpected, must show a message, not close the app.
            Log.w(TAG, "key check failed: ${e.javaClass.simpleName}")
            KeyCheck.Failed(null)
        }
    }

    /** Keeps [MIN_GAP_MS] between the starts of document requests, so one chunk at a time stays under the quota. */
    private suspend fun <T> paced(block: suspend () -> T): T {
        pacing.withLock {
            val wait = lastRequestAt + MIN_GAP_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            lastRequestAt = SystemClock.elapsedRealtime()
        }
        return block()
    }

    private suspend fun embedSingle(http: OkHttpClient, key: String, text: String): FloatArray {
        val raw = post(http, "$BASE_URL$MODEL:embedContent", key, EmbeddingProtocol.singleBody(MODEL, text, DIMENSIONS))
        return EmbeddingProtocol.parseSingle(raw, DIMENSIONS)
    }

    private suspend fun post(http: OkHttpClient, url: String, key: String, body: JSONObject): String =
        withContext(Dispatchers.IO) {
            // The key goes in a header, not the URL, so it cannot leak through a logged URL.
            val request = identity.apply(Request.Builder().url(url).header("x-goog-api-key", key))
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            http.newCall(request).await().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val retryAfterMs = response.header("Retry-After")?.trim()?.toLongOrNull()?.times(1000)
                    throw EmbeddingHttpException(
                        response.code,
                        "Embedding request failed (${response.code}): ${UserFacingError.redactSecrets(raw.take(200))}",
                        retryAfterMs
                    )
                }
                raw
            }
        }
}

/** Suspends until the call finishes, and cancels the in-flight HTTP call if the coroutine is cancelled. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = continuation.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }
    })
}
