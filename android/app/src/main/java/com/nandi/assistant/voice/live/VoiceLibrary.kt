package com.nandi.assistant.voice.live

import android.util.Log
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.util.AppIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** One male voice from Google's online library. */
data class LibraryVoice(val id: String, val name: String, val detail: String)

/** Reads the voices Gemini offers beyond the built-in ones, with the key saved on this phone. */
@Singleton
class VoiceLibrary @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val identity: AppIdentity
) {
    private val client = HttpClients.shared.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()

    /** Male voices for [languageCode]. Empty when there is no key or Google cannot be reached. */
    suspend fun maleVoices(languageCode: String): List<LibraryVoice> = withContext(Dispatchers.IO) {
        val key = apiKeyStore.getKey() ?: return@withContext emptyList()
        try {
            val url = "$URL?type=prebuilt&gender=male&language_code=$languageCode&page_size=$PAGE_SIZE"
            val request = identity.apply(Request.Builder().url(url).header("x-goog-api-key", key)).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) parse(response.body?.string().orEmpty()) else emptyList()
            }
        } catch (e: Exception) {
            Log.w("VoiceLibrary", "voice list failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    companion object {
        private const val URL = "https://generativelanguage.googleapis.com/v1beta/voices"
        private const val PAGE_SIZE = 100

        /** Keeps only entries marked male, whatever the filter returned. Anything unreadable gives an empty list. */
        fun parse(body: String): List<LibraryVoice> {
            val voices = runCatching { JSONObject(body).optJSONArray("voices") }.getOrNull() ?: return emptyList()
            return (0 until voices.length()).mapNotNull { i ->
                val voice = voices.optJSONObject(i) ?: return@mapNotNull null
                val id = voice.optString("id")
                if (id.isBlank() || !voice.optString("gender").equals("male", ignoreCase = true)) return@mapNotNull null
                val name = voice.optString("display_name").ifBlank { voice.optString("displayName") }.ifBlank { id }
                val detail = listOf("accent", "pitch").map { voice.optString(it) }.filter { it.isNotBlank() }.joinToString(", ")
                LibraryVoice(id, name, detail)
            }
        }
    }
}
