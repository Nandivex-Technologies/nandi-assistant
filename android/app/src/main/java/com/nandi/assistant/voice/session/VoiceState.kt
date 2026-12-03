package com.nandi.assistant.voice.session

enum class VoiceState { IDLE, CONNECTING, LISTENING, PROCESSING, SPEAKING, RESETTING, ERROR }

/** One finished exchange, shown on screen and replayed to the model as context after a reconnect. */
data class ConversationTurn(val user: String, val assistant: String)

data class VoiceUiState(
    val voiceState: VoiceState = VoiceState.IDLE,
    val errorMessage: String? = null,
    val isMicMuted: Boolean = false,
    /** The mic is already capturing while the session is still connecting, so the user may start speaking. */
    val canSpeakEarly: Boolean = false,
    /** Short label of the tool the model is running right now, or null. */
    val activeTool: String? = null,
    /** Transcript of the exchange in progress. */
    val liveUserText: String = "",
    val liveAssistantText: String = "",
    val turns: List<ConversationTurn> = emptyList(),
    /** The picture on screen right now. Cleared as soon as the user starts a new turn. */
    val shownImage: ShownImage? = null
) {
    val isSessionActive: Boolean
        get() = voiceState != VoiceState.IDLE && voiceState != VoiceState.ERROR
}
