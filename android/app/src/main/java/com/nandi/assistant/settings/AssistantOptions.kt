package com.nandi.assistant.settings

/** Static catalogs of Live API options the settings screen lets the user pick from. */
object AssistantOptions {

    data class LiveModel(val id: String, val label: String)

    /** Live API models the admin can choose between. Model ids are checked against the user's key at "Test key". */
    val liveModels: List<LiveModel> = listOf(
        LiveModel("gemini-3.8-live", "Gemini 3.8 Live"),
        LiveModel("gemini-3.1-flash-live-preview", "Gemini 3.1 Flash Live (preview)")
    )

    val defaultLiveModel: String = liveModels.first().id

    /** Longest a single voice session may run. A kiosk may want longer than a phone in a pocket. */
    val sessionMinuteChoices: List<Int> = listOf(5, 15, 30, 60)
    const val defaultSessionMinutes: Int = 15
    fun isApprovedSessionMinutes(minutes: Int) = minutes in sessionMinuteChoices

    /** How many passages one lookup may return before neighbouring text is added. */
    val topChunkChoices: List<Int> = listOf(3, 4, 6, 8, 10, 12)
    const val defaultTopChunks: Int = 6
    fun isApprovedTopChunks(count: Int) = count in topChunkChoices

    fun isApprovedLiveModel(id: String): Boolean = liveModels.any { it.id == id }

    data class Voice(val name: String, val gender: String, val style: String)

    /** The female prebuilt Gemini Live voices (https://ai.google.dev/gemini-api/docs/live-api/capabilities). Nandi speaks with a female voice, so the male ones are not offered. */
    val voices: List<Voice> = listOf(
        Voice("Zephyr", "Female", "Bright"),
        Voice("Kore", "Female", "Firm"),
        Voice("Autonoe", "Female", "Bright"),
        Voice("Erinome", "Female", "Clear"),
        Voice("Laomedeia", "Female", "Upbeat"),
        Voice("Aoede", "Female", "Breezy"),
        Voice("Achernar", "Female", "Soft"),
        Voice("Gacrux", "Female", "Mature"),
        Voice("Leda", "Female", "Youthful"),
        Voice("Callirrhoe", "Female", "Easy-going"),
        Voice("Despina", "Female", "Smooth"),
        Voice("Pulcherrima", "Female", "Forward"),
        Voice("Vindemiatrix", "Female", "Gentle"),
        Voice("Sulafat", "Female", "Warm")
    )

    val defaultVoice: String = "Sulafat"

    fun isApprovedVoice(voiceName: String): Boolean = voices.any { it.name == voiceName }

    fun voiceGender(voiceName: String): String? = voices.firstOrNull { it.name == voiceName }?.gender

    data class Language(val label: String, val code: String)

    /** Spoken-language choices. Codes follow the Live API supported-language list. The app UI stays in English. */
    val languages: List<Language> = listOf(
        Language("English (India)", "en-IN"),
        Language("Hindi", "hi-IN"),
        Language("Bengali", "bn"),
        Language("Tamil", "ta"),
        Language("Telugu", "te"),
        Language("Marathi", "mr"),
        Language("Gujarati", "gu"),
        Language("Kannada", "kn"),
        Language("Malayalam", "ml"),
        Language("Punjabi", "pa"),
        Language("Urdu", "ur"),
        Language("Odia", "or"),
        Language("Assamese", "as")
    )

    val defaultLanguageCode: String = languages.first().code

    fun languageLabel(code: String): String =
        languages.firstOrNull { it.code == code }?.label ?: languages.first().label

    fun isApprovedLanguage(code: String): Boolean = languages.any { it.code == code }
}
