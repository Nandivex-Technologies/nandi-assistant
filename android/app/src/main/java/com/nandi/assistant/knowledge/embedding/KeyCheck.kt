package com.nandi.assistant.knowledge.embedding

/** Outcome of the "Test key" button, which makes one real embedding call with the saved key. */
sealed interface KeyCheck {
    data object Valid : KeyCheck
    data object InvalidKey : KeyCheck

    /** 403 that is not a plain bad key: usually the key is restricted to another app, or the API is not enabled. */
    data object Forbidden : KeyCheck
    data class ModelUnavailable(val model: String) : KeyCheck
    data object QuotaExceeded : KeyCheck
    data object NoNetwork : KeyCheck
    data class Failed(val statusCode: Int?) : KeyCheck

    fun message(): String = when (this) {
        Valid -> "The key works."
        InvalidKey -> "Google did not accept this key. Check that it was copied completely."
        Forbidden -> "The key is blocked. If it is restricted to an Android app, the package name and SHA-1 must " +
            "match this app, and the Generative Language API must be enabled for its project."
        is ModelUnavailable -> "This key cannot use the embedding model ($model)."
        QuotaExceeded -> "The quota for this key is used up. Check the plan in Google AI Studio."
        NoNetwork -> "No internet connection."
        is Failed -> "The check failed${statusCode?.let { " (HTTP $it)" } ?: ""}. Try again."
    }
}
