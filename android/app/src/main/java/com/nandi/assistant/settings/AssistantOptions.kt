package com.nandi.assistant.settings

/** Static catalogs of Live API options the settings screen lets the user pick from. */
object AssistantOptions {

    data class LiveModel(val id: String, val label: String)

    /** Live API models the admin can choose between. Model ids are checked against the user's key at "Test key". */
    val liveModels: List<LiveModel> = listOf(
        LiveModel("gemini-4-live", "Gemini 4 Live")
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

    /** How long the model may think before it answers. [wireValue] is what the Live setup message carries. */
    enum class ThinkingLevel(val label: String) {
        MINIMAL("Fast (quickest replies)"),
        LOW("Low (a little thinking)"),
        MEDIUM("Medium (more careful)"),
        HIGH("High (most careful, slowest)");

        val wireValue: String get() = name
        val thinksInBackground: Boolean get() = this != MINIMAL

        companion object {
            fun fromStoredValue(value: String?): ThinkingLevel = entries.firstOrNull { it.name == value } ?: MINIMAL
        }
    }

    data class Voice(val name: String, val gender: String, val style: String)

    /** The male prebuilt Gemini Live voices (https://ai.google.dev/gemini-api/docs/live-api/capabilities). Only male voices are offered. */
    val voices: List<Voice> = listOf(
        Voice("Puck", "Male", "Upbeat"),
        Voice("Charon", "Male", "Informative"),
        Voice("Fenrir", "Male", "Excitable"),
        Voice("Orus", "Male", "Firm"),
        Voice("Enceladus", "Male", "Breathy"),
        Voice("Iapetus", "Male", "Clear"),
        Voice("Umbriel", "Male", "Easy-going"),
        Voice("Algieba", "Male", "Smooth"),
        Voice("Algenib", "Male", "Gravelly"),
        Voice("Rasalgethi", "Male", "Informative"),
        Voice("Alnilam", "Male", "Firm"),
        Voice("Schedar", "Male", "Even"),
        Voice("Achird", "Male", "Friendly"),
        Voice("Zubenelgenubi", "Male", "Casual"),
        Voice("Sadachbia", "Male", "Lively"),
        Voice("Sadaltager", "Male", "Knowledgeable")
    )

    val defaultVoice: String = "Charon"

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
