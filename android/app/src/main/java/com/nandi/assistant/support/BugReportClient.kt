package com.nandi.assistant.support

import com.nandi.assistant.voice.live.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What the bug report form sends. Nothing else leaves the phone with it. */
data class BugReport(
    val title: String,
    val details: String,
    val email: String,
    val name: String? = null,
    val activationCode: String? = null,
    val appVersion: String = "",
    val device: String = "",
    val osVersion: String = ""
) {
    /** The first thing wrong with the form, in words for the person filling it in; null when it can be sent. */
    fun problem(): String? = when {
        title.trim().length < MIN_TITLE -> "Describe the problem in at least $MIN_TITLE characters."
        details.trim().length < MIN_DETAILS -> "Add at least $MIN_DETAILS characters of detail."
        !EMAIL.matches(email.trim()) -> "Enter a valid email address, so we can reply."
        else -> null
    }

    fun toJson(): String = JSONObject()
        .put("title", title.trim())
        .put("details", details.trim())
        .put("email", email.trim())
        .put("name", name.orEmpty().take(80))
        .put("activationCode", activationCode.orEmpty().take(40))
        .put("appVersion", appVersion.take(30))
        .put("device", device.take(80))
        .put("osVersion", osVersion.take(30))
        .toString()

    companion object {
        const val MIN_TITLE = 5
        const val MAX_TITLE = 120
        const val MIN_DETAILS = 10
        const val MAX_DETAILS = 4000
        private val EMAIL = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")
    }
}

/** Posts a bug report to the NandiVex platform, where the team reads it under Support. */
object BugReportClient {
    private val json = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient by lazy { HttpClients.shared.newBuilder().callTimeout(30, TimeUnit.SECONDS).build() }

    private const val FAILED = "Could not send the report. Please try again in a few minutes."

    /** Null when the report arrived; otherwise a sentence saying why it did not. */
    suspend fun send(report: BugReport, url: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).post(report.toJson().toRequestBody(json)).build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> null
                    // The server explains a refused form (400) or too many reports (429) in its own words.
                    response.code == 400 || response.code == 429 -> serverMessage(response.body?.string()) ?: FAILED
                    else -> FAILED
                }
            }
        } catch (e: IOException) {
            "No connection. Check your internet and try again."
        }
    }

    private fun serverMessage(body: String?): String? =
        runCatching { JSONObject(body.orEmpty()).getString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
}
