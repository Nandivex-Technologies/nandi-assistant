package com.nandi.assistant.voice.live

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.util.AppIdentity
import com.nandi.assistant.util.UserFacingError
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

/**
 * Client for the Gemini Live bidirectional-streaming WebSocket API, using the API key the client saved in the app.
 *
 * The key travels in the WebSocket URL, which is how the Live endpoint authenticates. The URL is never logged,
 * and every log line goes through [UserFacingError.redactSecrets].
 */
class GeminiLiveClient(
    private val apiKey: String,
    private val model: String,
    private val identity: AppIdentity
) : LiveClient {

    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val HOST = "generativelanguage.googleapis.com"
        private const val ENDPOINT = "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        const val INPUT_SAMPLE_RATE_HZ = 16_000
        const val OUTPUT_SAMPLE_RATE_HZ = 24_000
        private const val SETUP_TIMEOUT_MS = 12_000L
        private const val QUOTA_MESSAGE =
            "The Gemini quota for this API key is used up. Check the plan in Google AI Studio."
        private const val BAD_KEY_MESSAGE =
            "The Gemini API key is not valid. Open Settings, paste the key again and press Test key."
    }

    // No pingInterval: the Live endpoint answers real data frames, not OkHttp's low-level keepalive pings, so
    // setting one kills every session with a missing-pong failure. Continuous mic audio keeps the socket warm.
    private val client = HttpClients.shared.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile private var closeReported = false
    @Volatile private var webSocket: WebSocket? = null
    private var listener: LiveListener? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var setupTimeoutRunnable: Runnable? = null
    private var pendingHistory: List<HistoryTurn> = emptyList()
    private var connectStartMillis = 0L
    private var sentAudioChunks = 0

    private fun isBadKeyClose(reason: String) = reason.contains("API key not valid", ignoreCase = true)

    private fun isQuotaClose(reason: String) =
        reason.contains("quota", ignoreCase = true) || reason.contains("billing", ignoreCase = true)

    override fun connect(
        systemInstruction: String,
        settings: AssistantSettings,
        history: List<HistoryTurn>,
        listener: LiveListener,
        resumeHandle: String?
    ) {
        this.listener = listener
        pendingHistory = if (resumeHandle != null) emptyList() else history
        connectStartMillis = SystemClock.elapsedRealtime()
        closeReported = false
        sentAudioChunks = 0
        // The identity headers let a key restricted to this Android app pass the WebSocket handshake.
        val request = identity.apply(Request.Builder().url("wss://$HOST/ws/$ENDPOINT?key=$apiKey")).build()
        Log.i(TAG, "connect() opening wss://$HOST/ws/$ENDPOINT?key=*** (model=$model, voice=${settings.voiceName})")

        val timeout = Runnable {
            Log.e(TAG, "Setup timed out after ${SETUP_TIMEOUT_MS}ms")
            listener.onError("The assistant isn't available right now. Please try again in a moment.")
            webSocket?.cancel()
        }
        setupTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, SETUP_TIMEOUT_MS)

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(LiveProtocol.buildSetupMessage(model, systemInstruction, settings, resumeHandle).toString())
            }

            // OkHttp calls these on its own threads. The controller keeps plain, unsynchronised state and assumes
            // the main thread, so everything is parsed here and only the resulting listener calls are posted over.
            override fun onMessage(webSocket: WebSocket, text: String) = dispatch(text)

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = dispatch(bytes.utf8())

            // A server-initiated close only completes (and fires onClosed) once we close our side too.
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.i(TAG, "onClosing: code=$code reason=${UserFacingError.redactSecrets(reason)}")
                webSocket.close(1000, null)
                // A spent quota or a rejected key will not fix itself by reconnecting, so say so instead of looping.
                val message = when {
                    isBadKeyClose(reason) -> BAD_KEY_MESSAGE
                    isQuotaClose(reason) -> QUOTA_MESSAGE
                    else -> null
                }
                if (message != null) {
                    closeReported = true
                    mainHandler.post {
                        clearSetupTimeout()
                        listener.onError(message)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mainHandler.post {
                    clearSetupTimeout()
                    val httpCode = response?.code
                    if (httpCode == 400 || httpCode == 401 || httpCode == 403 || httpCode == 404) {
                        // A bad key, model or request cannot succeed on retry, so surface it directly.
                        listener.onError(UserFacingError.forHttpFailure("WebSocket failure", httpCode, response?.message))
                    } else {
                        // Dropped Wi-Fi, DNS hiccup, reset: take the same path as a server close so the
                        // controller's bounded reconnect-with-backoff handles it.
                        Log.w(TAG, "onFailure treated as retryable (httpCode=$httpCode): ${t.javaClass.simpleName}")
                        listener.onClosed()
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.i(TAG, "onClosed: code=$code")
                if (closeReported) return
                mainHandler.post {
                    clearSetupTimeout()
                    listener.onClosed()
                }
            }
        })
    }

    private fun clearSetupTimeout() {
        setupTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        setupTimeoutRunnable = null
    }

    /** Seeds earlier turns once setup completes and before any realtime audio goes out. */
    private fun sendHistory() {
        val history = pendingHistory
        pendingHistory = emptyList()
        val message = LiveProtocol.buildHistoryMessage(history) ?: return
        val accepted = webSocket?.send(message.toString()) == true
        Log.i(TAG, "history seeded turns=${history.size} accepted=$accepted")
    }

    override fun sendAudioChunk(pcm16: ByteArray) {
        val accepted = webSocket?.send(LiveProtocol.buildAudioMessage(pcm16).toString()) == true
        if (++sentAudioChunks % 250 == 0 || !accepted) Log.i(TAG, "mic chunks sent=$sentAudioChunks accepted=$accepted")
    }

    override fun sendText(text: String): Boolean =
        webSocket?.send(LiveProtocol.buildTextMessage(text).toString()) == true

    override fun sendToolResponses(results: List<ToolResult>): Boolean =
        webSocket?.send(LiveProtocol.buildToolResponseMessage(results).toString()) == true

    override fun close() {
        clearSetupTimeout()
        webSocket?.close(1000, "client closing")
        webSocket = null
    }

    /** Parses on the OkHttp thread (JSON and Base64 audio are too heavy for main) and posts the listener calls in order. */
    private fun dispatch(raw: String) {
        val receivedAtMs = SystemClock.elapsedRealtime()
        val events = LiveProtocol.parseServerMessage(raw)
        if (events.isEmpty()) return
        mainHandler.post { events.forEach { deliver(it, receivedAtMs) } }
    }

    private fun deliver(event: LiveEvent, receivedAtMs: Long) {
        val target = listener ?: return
        when (event) {
            LiveEvent.SetupComplete -> {
                clearSetupTimeout()
                Log.i(TAG, "setupComplete after ${SystemClock.elapsedRealtime() - connectStartMillis}ms")
                sendHistory() // must go out before the controller starts streaming mic audio
                target.onSetupComplete()
            }
            is LiveEvent.Audio -> target.onAudioChunk(event.pcm, receivedAtMs)
            is LiveEvent.InputTranscript -> target.onInputTranscript(event.text)
            is LiveEvent.OutputTranscript -> target.onOutputTranscript(event.text)
            LiveEvent.Interrupted -> target.onInterrupted()
            is LiveEvent.ToolCall -> target.onToolCall(event.calls)
            is LiveEvent.ToolCallCancellation -> target.onToolCallCancellation(event.ids)
            LiveEvent.TurnComplete -> target.onTurnComplete()
            LiveEvent.StillThinking -> target.onStillThinking()
            is LiveEvent.ServerError ->
                target.onError(UserFacingError.forServerErrorMessage("Gemini Live server error", event.message))
            is LiveEvent.GoAway -> {
                // The server is about to disconnect (session limit). Closing now takes the reconnect path
                // immediately instead of streaming into a socket that will never answer.
                Log.i(TAG, "goAway (timeLeft=${event.timeLeft}) -- closing to reconnect")
                webSocket?.close(1000, "server goAway")
            }
            is LiveEvent.Resumption -> if (event.resumable && event.handle.isNotEmpty()) target.onResumptionHandle(event.handle)
        }
    }
}
