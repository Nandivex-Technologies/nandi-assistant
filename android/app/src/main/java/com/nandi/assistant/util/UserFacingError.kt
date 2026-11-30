package com.nandi.assistant.util

import android.util.Log

/**
 * Turns technical failures into short sentences for the UI, while logging the technical detail to Logcat.
 * Anything that goes to Logcat passes through [redactSecrets] first, because Live URLs carry the API key.
 */
object UserFacingError {

    private const val TAG = "NandiError"
    private val keyParam = Regex("""(key=)[^&\s"']+""", RegexOption.IGNORE_CASE)
    private val googleKey = Regex("""AIza[0-9A-Za-z_\-]{20,}""")

    fun redactSecrets(text: String?): String =
        text.orEmpty().replace(keyParam, "$1***").replace(googleKey, "***")

    fun forHttpFailure(context: String, code: Int, rawMessage: String?): String {
        Log.e(TAG, "$context: HTTP $code ${redactSecrets(rawMessage)}")
        return httpMessage(code)
    }

    fun forServerErrorMessage(context: String, rawMessage: String): String {
        Log.e(TAG, "$context: ${redactSecrets(rawMessage)}")
        return "The assistant ran into a problem. Please try again."
    }

    private fun httpMessage(code: Int): String = when (code) {
        400 -> "The request was rejected. Check the voice model in settings."
        401, 403 -> "The Gemini API key was not accepted. Check the key in settings."
        404 -> "The selected voice model is not available for this key. Check the key in Google AI Studio."
        429 -> "Too many requests right now. Please wait a moment and try again."
        in 500..599 -> "The service is temporarily unavailable. Please try again shortly."
        else -> "Something went wrong. Please try again."
    }
}
