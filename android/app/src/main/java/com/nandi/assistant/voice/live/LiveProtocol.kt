package com.nandi.assistant.voice.live

import com.nandi.assistant.settings.AssistantSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** One decoded server message, in the order the listener must see it. */
sealed interface LiveEvent {
    data object SetupComplete : LiveEvent
    class Audio(val pcm: ByteArray) : LiveEvent
    data class InputTranscript(val text: String) : LiveEvent
    data class OutputTranscript(val text: String) : LiveEvent
    data object Interrupted : LiveEvent
    data class ToolCall(val calls: List<FunctionCall>) : LiveEvent
    data class ToolCallCancellation(val ids: List<String>) : LiveEvent
    data object TurnComplete : LiveEvent
    /** A spoken part ended, but the model is still thinking in the background and more is coming. */
    data object StillThinking : LiveEvent
    data class ServerError(val message: String) : LiveEvent
    data class GoAway(val timeLeft: String) : LiveEvent
    data class Resumption(val handle: String, val resumable: Boolean) : LiveEvent
}

/** Pure JSON for the Gemini Live WebSocket protocol, kept apart from the socket so it can be unit tested. */
object LiveProtocol {

    fun buildSetupMessage(
        model: String,
        systemInstruction: String,
        settings: AssistantSettings,
        resumeHandle: String?
    ): JSONObject {
        val speechConfig = JSONObject()
            .put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", settings.voiceName)))
            .put("languageCode", settings.languageCode)

        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)
            .put("temperature", 1.0)
            .put("thinkingConfig", JSONObject().put("thinkingLevel", settings.thinkingLevel.wireValue))

        val setup = JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", generationConfig)
            // Server VAD owns turn boundaries, including quiet one-word questions. 500 ms of silence keeps
            // natural pauses intact while keeping the end-of-speech delay low.
            .put(
                "realtimeInputConfig",
                JSONObject().put(
                    "automaticActivityDetection",
                    JSONObject()
                        .put("disabled", false)
                        .put("startOfSpeechSensitivity", "START_SENSITIVITY_LOW")
                        .put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        .put("prefixPaddingMs", 100)
                        .put("silenceDurationMs", 500)
                )
            )
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            // Transcribe both sides so the screen can show the conversation even though the exchange is audio.
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", KnowledgeTool.declarations(settings.thinkingLevel.thinksInBackground))))
            // Without compression the context window fills with audio and search results, and the server ends the session.
            .put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
            // Makes the server send resumption handles; a reconnect passes the latest one back.
            .put("sessionResumption", JSONObject().apply { if (resumeHandle != null) put("handle", resumeHandle) })

        return JSONObject().put("setup", setup)
    }

    fun buildHistoryMessage(history: List<HistoryTurn>): JSONObject? {
        if (history.isEmpty()) return null
        val turns = JSONArray()
        history.forEach { turn ->
            turns.put(
                JSONObject()
                    .put("role", turn.role)
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        // turnComplete=false adds context without asking the model to answer.
        return JSONObject().put("clientContent", JSONObject().put("turns", turns).put("turnComplete", false))
    }

    fun buildAudioMessage(pcm16: ByteArray): JSONObject {
        val audio = JSONObject()
            .put("mimeType", "audio/pcm;rate=${GeminiLiveClient.INPUT_SAMPLE_RATE_HZ}")
            .put("data", Base64.getEncoder().encodeToString(pcm16))
        return JSONObject().put("realtimeInput", JSONObject().put("audio", audio))
    }

    fun buildTextMessage(text: String): JSONObject =
        JSONObject().put("realtimeInput", JSONObject().put("text", text))

    fun buildToolResponseMessage(results: List<ToolResult>): JSONObject {
        val responses = JSONArray()
        results.forEach {
            responses.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("response", JSONObject().put("result", it.resultText))
            )
        }
        return JSONObject().put("toolResponse", JSONObject().put("functionResponses", responses))
    }

    /** Returns the events in listener order, or an empty list for anything unparsable or irrelevant. */
    fun parseServerMessage(raw: String): List<LiveEvent> {
        val json = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return emptyList()
        }
        if (json.has("setupComplete")) return listOf(LiveEvent.SetupComplete)

        val events = mutableListOf<LiveEvent>()
        var turnComplete = false
        var stillThinking = false

        json.optJSONObject("serverContent")?.let { content ->
            content.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val data = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data").orEmpty()
                    if (data.isNotEmpty()) events.add(LiveEvent.Audio(Base64.getDecoder().decode(data)))
                }
            }
            content.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }
                ?.let { events.add(LiveEvent.InputTranscript(it)) }
            content.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }
                ?.let { events.add(LiveEvent.OutputTranscript(it)) }
            if (content.optBoolean("interrupted")) events.add(LiveEvent.Interrupted)
            // Deferred until after the toolCall below: if both arrive in one frame, the controller must still
            // see that a tool continuation is pending when it handles the turn boundary.
            turnComplete = content.optBoolean("turnComplete")
            stillThinking = content.optString("interactionStatus") == "IN_PROGRESS"
        }

        json.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { array ->
            val calls = (0 until array.length()).mapNotNull { i ->
                val call = array.optJSONObject(i) ?: return@mapNotNull null
                val id = call.optString("id")
                val name = call.optString("name")
                if (id.isEmpty() || name.isEmpty()) null
                else FunctionCall(id, name, call.optJSONObject("args") ?: JSONObject())
            }
            if (calls.isNotEmpty()) events.add(LiveEvent.ToolCall(calls))
        }

        json.optJSONObject("toolCallCancellation")?.optJSONArray("ids")?.let { ids ->
            val cancelled = (0 until ids.length()).mapNotNull { ids.optString(it).takeIf { id -> id.isNotBlank() } }
            if (cancelled.isNotEmpty()) events.add(LiveEvent.ToolCallCancellation(cancelled))
        }

        if (turnComplete) events.add(if (stillThinking) LiveEvent.StillThinking else LiveEvent.TurnComplete)

        json.optJSONObject("error")?.let { events.add(LiveEvent.ServerError(it.optString("message", "Unknown error"))) }

        json.optJSONObject("goAway")?.let { events.add(LiveEvent.GoAway(it.optString("timeLeft"))) }

        json.optJSONObject("sessionResumptionUpdate")?.let {
            events.add(LiveEvent.Resumption(it.optString("newHandle"), it.optBoolean("resumable")))
        }
        return events
    }
}
