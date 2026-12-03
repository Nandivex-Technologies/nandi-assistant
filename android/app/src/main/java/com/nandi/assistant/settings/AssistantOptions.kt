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

    /** [name] is the id the service expects and is never shown. People see [label] and [style]. */
    data class Voice(val name: String, val label: String, val gender: String, val style: String)

    /** The built-in male voices (https://ai.google.dev/gemini-api/docs/live-api/capabilities). Only male voices are offered. */
    val voices: List<Voice> = listOf(
        Voice("Puck", "Rohan", "Male", "Upbeat"),
        Voice("Charon", "Arjun", "Male", "Informative"),
        Voice("Fenrir", "Kabir", "Male", "Energetic"),
        Voice("Orus", "Vikram", "Male", "Firm"),
        Voice("Enceladus", "Neel", "Male", "Soft"),
        Voice("Iapetus", "Aditya", "Male", "Clear"),
        Voice("Umbriel", "Sahil", "Male", "Easy-going"),
        Voice("Algieba", "Ishaan", "Male", "Smooth"),
        Voice("Algenib", "Rudra", "Male", "Deep"),
        Voice("Rasalgethi", "Siddharth", "Male", "Informative"),
        Voice("Alnilam", "Pratap", "Male", "Firm"),
        Voice("Schedar", "Anand", "Male", "Even"),
        Voice("Achird", "Manav", "Male", "Friendly"),
        Voice("Zubenelgenubi", "Yash", "Male", "Casual"),
        Voice("Sadachbia", "Varun", "Male", "Lively"),
        Voice("Sadaltager", "Gaurav", "Male", "Knowledgeable")
    )

    val defaultVoice: String = "Charon"

    fun isApprovedVoice(voiceName: String): Boolean = voices.any { it.name == voiceName }

    fun voiceGender(voiceName: String): String? = voices.firstOrNull { it.name == voiceName }?.gender
}
