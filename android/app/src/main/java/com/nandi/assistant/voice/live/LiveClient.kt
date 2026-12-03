package com.nandi.assistant.voice.live

import com.nandi.assistant.settings.AssistantSettings
import org.json.JSONObject

/** One earlier conversation message seeded into a fresh Live session: role is "user" or "model". */
data class HistoryTurn(val role: String, val text: String)

/** One function-call request from the model, as received in a `toolCall` message. */
data class FunctionCall(val id: String, val name: String, val args: JSONObject)

/** One answer to a [FunctionCall]: its id and name, and the tool's result text. */
data class ToolResult(val id: String, val name: String, val resultText: String)

/** Callbacks from a Live connection. Every call arrives on the main thread, in order. */
interface LiveListener {
    fun onSetupComplete() {}

    /** Raw PCM16 little-endian mono audio at 24kHz, ready to hand to AudioTrack. */
    fun onAudioChunk(pcm: ByteArray, receivedAtMs: Long) {}
    fun onInputTranscript(text: String) {}
    fun onOutputTranscript(text: String) {}
    fun onTurnComplete() {}

    /** A spoken part ended while the model keeps thinking; the same turn continues. */
    fun onStillThinking() {}
    fun onInterrupted() {}

    /** The model wants to call functions before continuing; it stays silent until every id gets a response. */
    fun onToolCall(calls: List<FunctionCall>) {}

    /** The server abandoned these calls (usually the user talked over the model). Their results must not be sent late. */
    fun onToolCallCancellation(ids: List<String>) {}
    fun onError(message: String) {}
    fun onClosed() {}

    /** The latest handle that lets a dropped connection continue the same conversation. */
    fun onResumptionHandle(handle: String) {}
}

/** What the session controller needs from a Live voice connection. */
interface LiveClient {
    /** [resumeHandle] continues an earlier connection server-side, so [history] is not re-sent. */
    fun connect(
        systemInstruction: String,
        settings: AssistantSettings,
        history: List<HistoryTurn>,
        listener: LiveListener,
        resumeHandle: String? = null
    )

    /** Streams a chunk of mic audio: PCM16 little-endian, mono, 16kHz. */
    fun sendAudioChunk(pcm16: ByteArray)

    /** Answers the calls of one `toolCall` message together. Returns false if the socket did not accept it. */
    fun sendToolResponses(results: List<ToolResult>): Boolean

    /** Says something to the model as text during a live session; it answers by voice. */
    fun sendText(text: String): Boolean

    fun close()
}
