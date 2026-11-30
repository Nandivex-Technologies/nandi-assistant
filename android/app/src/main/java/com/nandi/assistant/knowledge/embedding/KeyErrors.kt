package com.nandi.assistant.knowledge.embedding

/** Reads Google's error text to tell a rejected API key from other request errors. */
object KeyErrors {
    /** True when the body of a 400 answer says the key itself was not accepted. */
    fun isBadKey(body: String?): Boolean =
        body?.contains("API key not valid", ignoreCase = true) == true ||
            body?.contains("API_KEY_INVALID", ignoreCase = true) == true

    /** True when an HTTP answer means the saved key was rejected, so retrying with the same key cannot work. */
    fun isRejected(statusCode: Int, body: String?): Boolean =
        statusCode == 401 || statusCode == 403 || (statusCode == 400 && isBadKey(body))
}
