package com.nandi.assistant.knowledge.ingest

import android.util.Base64
import android.util.Log
import com.nandi.assistant.knowledge.embedding.EmbeddingNotConfiguredException
import com.nandi.assistant.knowledge.embedding.KeyErrors
import com.nandi.assistant.knowledge.embedding.await
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.util.AppIdentity
import com.nandi.assistant.voice.live.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends the document to Gemini and gets it back as a `# Title | content` dataset. PDFs go as the file itself, so
 * Gemini reads layout, tables and scans directly. DOCX, TXT and MD go as their extracted text.
 */
@Singleton
class GeminiDatasetFormatter @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val identity: AppIdentity
) : DatasetFormatter {

    // A long PDF can take a few minutes to rewrite in full.
    private val client: OkHttpClient = HttpClients.shared.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .callTimeout(6, TimeUnit.MINUTES)
        .build()

    override suspend fun format(source: StoredSource, extracted: ExtractedDocument?): String? {
        val key = apiKeyStore.getKey() ?: throw EmbeddingNotConfiguredException()
        val part = documentPart(source, extracted) ?: return null
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", DatasetFormat.PROMPT)).put(part))
                )
            )
            .put("generationConfig", JSONObject().put("temperature", 0.1).put("maxOutputTokens", MAX_OUTPUT_TOKENS))
        return withContext(Dispatchers.IO) {
            val request = identity.apply(
                Request.Builder().url("$BASE_URL$MODEL:generateContent").header("x-goog-api-key", key)
            ).post(body.toString().toRequestBody(JSON)).build()
            try {
                client.newCall(request).await().use { response ->
                    val raw = response.body?.string().orEmpty()
                    when {
                        response.code == 429 || response.code in 500..599 ->
                            throw DatasetFormatRetryableException("Gemini is busy (HTTP ${response.code}).")
                        !response.isSuccessful && KeyErrors.isRejected(response.code, raw) ->
                            throw DatasetFormatKeyException("Google did not accept the API key (HTTP ${response.code}).")
                        !response.isSuccessful -> {
                            Log.w(TAG, "format request failed: HTTP ${response.code}")
                            null
                        }
                        else -> parseReply(raw)
                    }
                }
            } catch (e: IOException) {
                throw DatasetFormatRetryableException("No connection to Gemini.", e)
            }
        }
    }

    private fun documentPart(source: StoredSource, extracted: ExtractedDocument?): JSONObject? = when (source.type) {
        DocumentType.PDF -> {
            if (source.sizeBytes > DatasetFormat.MAX_INLINE_BYTES) null
            else JSONObject().put(
                "inline_data",
                JSONObject().put("mime_type", "application/pdf")
                    .put("data", Base64.encodeToString(source.file.readBytes(), Base64.NO_WRAP))
            )
        }
        DocumentType.DOCX, DocumentType.TEXT, DocumentType.MARKDOWN -> {
            val text = extracted?.sections?.joinToString("\n\n") { section ->
                listOfNotNull(section.heading?.takeIf { it.isNotBlank() }, section.text).joinToString("\n")
            }
            if (text.isNullOrBlank() || text.length > DatasetFormat.MAX_TEXT_CHARS) null
            else JSONObject().put("text", "Document:\n$text")
        }
    }

    /** Null when the answer was cut off or empty: a partial dataset would silently drop the end of the document. */
    private fun parseReply(raw: String): String? = try {
        val candidate = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
        if (candidate.optString("finishReason") == "MAX_TOKENS") {
            Log.w(TAG, "format answer was cut off at the output limit")
            null
        } else {
            val parts = candidate.getJSONObject("content").getJSONArray("parts")
            (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim().ifEmpty { null }
        }
    } catch (e: Exception) {
        Log.w(TAG, "format answer could not be read: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "DatasetFormatter"
        const val MODEL = "gemini-3.5-flash-lite"
        const val MAX_OUTPUT_TOKENS = 65_536
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
        val JSON = "application/json".toMediaType()
    }
}
