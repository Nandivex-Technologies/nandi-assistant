package com.nandi.assistant.knowledge.summary

import android.util.Log
import com.nandi.assistant.knowledge.embedding.await
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.util.AppIdentity
import com.nandi.assistant.voice.live.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks Gemini for a two-line description of a document, using the key the client pasted into the app. One quick attempt:
 * a missing summary has a local fallback, so a failure never fails the document.
 */
@Singleton
class GeminiSummarizer @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val identity: AppIdentity
) : DatasetSummarizer {

    private val client: OkHttpClient = HttpClients.shared.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    override suspend fun summarize(sample: DocumentSample): String? {
        val key = apiKeyStore.getKey() ?: return null
        return try {
            withContext(Dispatchers.IO) {
                val request = identity.apply(
                    Request.Builder().url("$BASE_URL${SummaryProtocol.MODEL}:generateContent").header("x-goog-api-key", key)
                ).post(SummaryProtocol.requestBody(sample).toString().toRequestBody(JSON)).build()
                client.newCall(request).await().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        Log.w(TAG, "summary request failed: HTTP ${response.code}")
                        null
                    } else {
                        SummaryProtocol.parse(raw)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "summary request failed: ${e.javaClass.simpleName}")
            null
        }
    }

    private companion object {
        const val TAG = "GeminiSummarizer"
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
        val JSON = "application/json".toMediaType()
    }
}
