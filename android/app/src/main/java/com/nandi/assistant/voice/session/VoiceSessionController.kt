package com.nandi.assistant.voice.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.util.AppIdentity
import com.nandi.assistant.voice.VoiceForegroundService
import com.nandi.assistant.voice.audio.visualLevel
import com.nandi.assistant.voice.audio.AudioPlayer
import com.nandi.assistant.voice.audio.MicStreamer
import com.nandi.assistant.voice.audio.PreConnectBuffer
import com.nandi.assistant.voice.live.DateTimeTool
import com.nandi.assistant.voice.live.FunctionCall
import com.nandi.assistant.voice.live.GeminiLiveClient
import com.nandi.assistant.voice.live.HistoryTurn
import com.nandi.assistant.voice.live.ImageTool
import com.nandi.assistant.voice.live.KnowledgeTool
import com.nandi.assistant.license.LicenseGate
import com.nandi.assistant.telemetry.Telemetry
import com.nandi.assistant.telemetry.TelemetryEvent
import com.nandi.assistant.voice.live.LiveClient
import com.nandi.assistant.voice.live.LiveListener
import com.nandi.assistant.voice.live.ToolResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs one voice conversation: connects to Gemini Live with the saved key, streams the mic, plays the reply, answers
 * the model's document-search tool calls, and recovers from drops.
 *
 * Everything here runs on the main thread. The Live client, the mic and the player all post their callbacks to
 * main before calling in, so the plain mutable fields below never race.
 */
@Singleton
class VoiceSessionController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiKeyStore: ApiKeyStore,
    private val settingsStore: SettingsStore,
    private val promptProvider: SystemPromptProvider,
    private val knowledge: KnowledgeSearcher,
    private val images: ImageFinder,
    private val identity: AppIdentity,
    private val telemetry: Telemetry,
    private val licenseGate: LicenseGate
) {
    companion object {
        private const val TAG = "VoiceSession"

        /** No sign of conversation for this long ends the session. */
        const val IDLE_TIMEOUT_MS = 2 * 60 * 1000L


        /** After the user stops talking, a reply must start within this long or the turn is failed. */
        const val TURN_RESPONSE_TIMEOUT_MS = 15_000L

        /** Audio that stops arriving mid-reply for this long returns the UI to listening. */
        const val SPEAKING_STALL_MS = 10_000L

        /** RMS level that counts as speech for the UI state only. The server VAD decides real turn boundaries. */
        const val SPEECH_AMPLITUDE_THRESHOLD = 0.02f
        const val SILENCE_TO_PROCESSING_MS = 500L

        /** Mic chunks are 40 ms, so this holds the 12 seconds a connection is allowed to take. */
        private const val MAX_PRECONNECT_CHUNKS = 300

        private const val MAX_AUTO_RECONNECTS = 3
        private val RECONNECT_BACKOFF_MS = listOf(500L, 2000L, 5000L)
        private const val MAX_HISTORY_TURNS = 10
        private const val NO_KEY_MESSAGE = "The assistant isn't set up yet. Add your Gemini API key in settings."
        private const val START_FAILED_MESSAGE = "Couldn't start the conversation. Tap the mic to try again."
        private const val SEARCHING_LABEL = "Searching..."
        private const val FETCHING_LABEL = "Fetching..."
        private const val IMAGE_LABEL = "Finding picture..."
    }

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Uncaught controller error", e) }
    )

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    /** Mic or speaker level, 0..1. Separate from [uiState] so the whole screen does not recompose 25 times a second. */
    private val _voiceLevel = MutableStateFlow(0f)
    val voiceLevel: StateFlow<Float> = _voiceLevel.asStateFlow()

    private var settings = AssistantSettings()
    private val history = ArrayDeque<ConversationTurn>()

    private var liveClient: LiveClient? = null

    private var micStreamer: MicStreamer? = null
    private var audioPlayer: AudioPlayer? = null

    private var userInitiatedStop = false
    private var sessionResumptionHandle: String? = null
    private var consecutiveAutoReconnects = 0

    private var sessionStartJob: Job? = null
    private var sessionLimitJob: Job? = null
    private var reconnectJob: Job? = null
    private var idleTimeoutJob: Job? = null
    private var turnTimeoutJob: Job? = null
    private var speakingWatchdogJob: Job? = null
    private var callWatchJob: Job? = null

    // Tool calls. toolScope uses Dispatchers.Main (not .immediate) on purpose: launch must not run the body inline,
    // or a tool that never suspends would finish before its job is recorded in pendingToolJobs.
    private var toolScope: CoroutineScope? = null
    private val pendingToolCallIds = mutableSetOf<String>()
    private val pendingToolJobs = mutableMapOf<String, Job>()
    private val toolBatches = mutableListOf<ToolBatch>()

    private val userTextBuffer = StringBuilder()
    private val assistantTextBuffer = StringBuilder()
    private var lastAudioChunkAtMs = 0L
    private var hasHeardSpeechThisTurn = false
    private var lastLoudAtMs = 0L

    // Timing marks for the latency log lines. They hold times only, never what was said.
    private var speechEndedAtMs = 0L
    private var sessionStartedAtMs = 0L
    private var toolCallAtMs = 0L
    private var toolAnsweredAtMs = 0L

    private var pausedByCall = false
    private var pausedByFocusLoss = false

    private class ToolBatch(val ids: List<String>) {
        val results = linkedMapOf<String, ToolResult>()
    }

    private val communicationAudio = CommunicationAudio(context, object : CommunicationAudio.Callbacks {
        override fun onFocusLost() {
            if (_uiState.value.isSessionActive) stopSession()
        }

        override fun onFocusLostTransient() {
            if (!_uiState.value.isSessionActive) return
            pausedByFocusLoss = true
            micStreamer?.setMuted(true)
        }

        override fun onPhoneCall() {
            if (_uiState.value.isSessionActive) pauseForCall()
        }

        override fun onFocusGained() {
            if (!pausedByFocusLoss) return
            pausedByFocusLoss = false
            if (_uiState.value.voiceState != VoiceState.SPEAKING || settings.bargeInEnabled) micStreamer?.setMuted(false)
        }
    })

    init {
        // Keep the foreground service (which keeps the mic alive in the background) in step with the session.
        scope.launch {
            _uiState.map { it.isSessionActive }.distinctUntilChanged().collect { active ->
                if (active) VoiceForegroundService.start(context) else VoiceForegroundService.stop(context)
            }
        }
        // Follow settings. Mic sensitivity applies live; everything else is read when a session connects.
        scope.launch {
            settingsStore.settings.collect { latest ->
                settings = latest
                micStreamer?.setSensitivity(latest.micSensitivity)
            }
        }
    }

    // ---- Public controls -------------------------------------------------------------------------------------

    /** Tap on the mic button: starts a session, or ends the current one. */
    fun onMicTapped() {
        if (_uiState.value.isSessionActive) stopSession() else startSession()
    }

    fun stop() {
        if (_uiState.value.voiceState != VoiceState.IDLE) stopSession()
    }

    fun onMuteToggled() {
        val muted = !_uiState.value.isMicMuted
        micStreamer?.setUserMuted(muted)
        _uiState.update { it.copy(isMicMuted = muted) }
    }

    fun onDismissError() {
        if (_uiState.value.voiceState == VoiceState.ERROR) {
            _uiState.update { it.copy(voiceState = VoiceState.IDLE, errorMessage = null) }
        }
    }

    /** The user closed the picture with its close button. */
    fun closeImage() {
        _uiState.update { it.copy(shownImage = null) }
    }

    // ---- Session start / stop --------------------------------------------------------------------------------

    private fun startSession(isAutoReconnect: Boolean = false) {
        userInitiatedStop = false
        sessionStartedAtMs = SystemClock.elapsedRealtime()
        if (!licenseGate.isAllowed) {
            _uiState.update {
                it.copy(voiceState = VoiceState.ERROR, errorMessage = "This phone is not activated. Enter an activation code from the owner.")
            }
            return
        }
        if (!apiKeyStore.hasKey.value) {
            showError(NO_KEY_MESSAGE)
            return
        }

        if (!isAutoReconnect) {
            // Counted only once the session can really start, not for a phone without a licence or a key.
            telemetry.log(TelemetryEvent.SESSION_STARTED)
            sessionResumptionHandle = null
            consecutiveAutoReconnects = 0
            startSessionLimitTimer()
        }

        _uiState.update {
            it.copy(
                voiceState = if (isAutoReconnect) VoiceState.RESETTING else VoiceState.CONNECTING,
                errorMessage = null
            )
        }
        sessionStartJob?.cancel()
        sessionStartJob = scope.launch {
            try {
                // Decrypting goes through the Keystore, which can be slow, so it stays off the main thread.
                val apiKey = withContext(Dispatchers.IO) { apiKeyStore.getKey() }
                if (apiKey == null) {
                    failStart(NO_KEY_MESSAGE)
                    return@launch
                }
                // Read from the store, not the mirrored copy: right after a settings change the mirror can be one tick stale.
                val latest = settingsStore.settings.first()
                settings = latest
                val instruction = promptProvider.systemInstruction(latest)
                // The user may have tapped stop again while this suspended.
                if (userInitiatedStop) return@launch
                connectLiveSession(
                    apiKey, instruction, latest, historyTurns(),
                    resumeHandle = if (isAutoReconnect) sessionResumptionHandle else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Error class only: the message may carry the key or document titles.
                Log.e(TAG, "session start failed: ${e.javaClass.simpleName}")
                failStart(START_FAILED_MESSAGE)
            }
        }
    }

    /** A session that never got going: release what it took and say why, so the screen is not left on "Connecting". */
    private fun failStart(message: String) {
        sessionLimitJob?.cancel()
        sessionLimitJob = null
        sessionResumptionHandle = null
        releaseResources()
        showError(message)
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(voiceState = VoiceState.ERROR, errorMessage = message) }
    }

    private fun stopSession() {
        sessionStartJob?.cancel()
        sessionStartJob = null
        sessionLimitJob?.cancel()
        sessionLimitJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        sessionResumptionHandle = null
        userInitiatedStop = true
        consecutiveAutoReconnects = 0
        releaseResources()
        _uiState.update { it.copy(voiceState = VoiceState.IDLE, liveUserText = "", liveAssistantText = "") }
    }

    /** Ends the session after the configured session length; the user taps the mic to begin again. */
    private fun startSessionLimitTimer() {
        sessionLimitJob?.cancel()
        sessionLimitJob = scope.launch {
            val minutes = settings.sessionMinutes
            delay(minutes * 60_000L)
            if (_uiState.value.isSessionActive) {
                _uiState.update { it.copy(errorMessage = "Session ended after $minutes minutes. Tap the mic to start again.") }
                stopSession()
            }
        }
    }

    private fun connectLiveSession(
        apiKey: String,
        systemInstruction: String,
        connectSettings: AssistantSettings,
        historyForSession: List<HistoryTurn>,
        resumeHandle: String? = null
    ) {
        val client: LiveClient = GeminiLiveClient(apiKey, connectSettings.liveModel, identity)
        liveClient = client

        // True while this client is still the live one. Guards every callback against acting on a stale session,
        // e.g. a late onClosed that would otherwise tear down the new session's resources.
        fun isCurrent() = liveClient === client

        val outgoing = PreConnectBuffer(MAX_PRECONNECT_CHUNKS) { client.sendAudioChunk(it) }

        client.connect(systemInstruction, connectSettings, historyForSession, object : LiveListener {

            override fun onSetupComplete() {
                if (!isCurrent()) return
                onSessionReady(client, outgoing)
            }

            override fun onAudioChunk(pcm: ByteArray, receivedAtMs: Long) {
                if (liveClient !== client) return
                lastAudioChunkAtMs = SystemClock.elapsedRealtime()
                cancelTurnTimeout()
                if (_uiState.value.voiceState != VoiceState.SPEAKING) audioPlayer?.markReplyStart(lastAudioChunkAtMs)
                if (!pausedByCall) audioPlayer?.enqueue(pcm)
                if (_uiState.value.voiceState != VoiceState.SPEAKING) {
                    logReplyStart(lastAudioChunkAtMs)
                    // The reply to a tool answer has arrived, so its status text is done.
                    if (pendingToolCallIds.isEmpty()) _uiState.update { it.copy(activeTool = null) }
                    // With barge-in on the mic stays live and echo cancellation keeps the assistant's own voice out.
                    // With it off, mute so the assistant does not answer itself.
                    if (!settings.bargeInEnabled) micStreamer?.setMuted(true)
                    _uiState.update { it.copy(voiceState = VoiceState.SPEAKING) }
                    startSpeakingWatchdog()
                }
            }

            override fun onInputTranscript(text: String) {
                if (liveClient !== client) return
                // Server transcription also counts as speech: a quiet short query may never cross the local threshold.
                if (_uiState.value.voiceState == VoiceState.LISTENING) {
                    hasHeardSpeechThisTurn = true
                    lastLoudAtMs = SystemClock.elapsedRealtime()
                }
                // The first words of a new turn close the picture. If this turn asks for a picture, the show_image call
                // comes after this and puts one back, so only a turn that is not about a picture leaves it closed.
                val startsNewTurn = userTextBuffer.isEmpty()
                userTextBuffer.append(text)
                _uiState.update {
                    it.copy(liveUserText = userTextBuffer.toString(), shownImage = if (startsNewTurn) null else it.shownImage)
                }
                resetIdleTimeout()
            }

            override fun onOutputTranscript(text: String) {
                if (liveClient !== client) return
                assistantTextBuffer.append(text)
                _uiState.update { it.copy(liveAssistantText = assistantTextBuffer.toString()) }
                resetIdleTimeout()
            }

            override fun onTurnComplete() {
                if (liveClient !== client) return
                cancelTurnTimeout()
                if (pendingToolCallIds.isNotEmpty()) {
                    // The model yielded for a search. Its eventual answer belongs to the same exchange, so do not
                    // save it yet; the filler it spoke still drains so a slow search does not leave the mic muted.
                    resetIdleTimeout()
                    audioPlayer?.notifyTurnComplete()
                    return
                }
                _uiState.update { it.copy(activeTool = null) }
                finalizeTurnIfAny()
                consecutiveAutoReconnects = 0 // a full turn worked, so the reconnect guard can relax
                resetIdleTimeout()
                // Do not unmute yet: the player still has queued audio, and unmuting now would let the mic hear the
                // tail of the reply. The player's onPlaybackIdle does the real unmute.
                audioPlayer?.notifyTurnComplete()
            }

            override fun onInterrupted() {
                if (liveClient !== client) return
                cancelTurnTimeout()
                resetIdleTimeout()
                if (pendingToolCallIds.isEmpty()) _uiState.update { it.copy(activeTool = null) }
                finalizeTurnIfAny()
                // The player fires onPlaybackIdle once the track is flushed, which unmutes and returns to LISTENING.
                audioPlayer?.clearQueueForInterruption()
            }

            override fun onToolCall(calls: List<FunctionCall>) {
                if (liveClient !== client) return
                cancelTurnTimeout()
                resetIdleTimeout()
                // A duplicate delivery of a call frame must not search twice or answer the same id twice.
                val fresh = calls.filter { pendingToolCallIds.add(it.id) }
                if (fresh.isEmpty()) return
                toolCallAtMs = SystemClock.elapsedRealtime()
                Log.i(TAG, "tool call after ${sinceMark(speechEndedAtMs, toolCallAtMs)} ms of model thinking")
                val batch = ToolBatch(fresh.map { it.id }).also { toolBatches.add(it) }
                val label = when {
                    fresh.all { it.name == ImageTool.NAME } -> IMAGE_LABEL
                    fresh.all { it.name == DateTimeTool.NAME } -> FETCHING_LABEL
                    else -> SEARCHING_LABEL
                }
                _uiState.update { it.copy(activeTool = label) }
                fresh.forEach { call ->
                    val job = toolScope?.launch {
                        val resultText = runTool(call)
                        // A cancellation, new session or interruption may land while a search is in flight. Never
                        // revive an abandoned turn by sending its result afterwards.
                        if (liveClient === client && pendingToolCallIds.contains(call.id)) {
                            batch.results[call.id] = ToolResult(call.id, call.name, resultText)
                            pendingToolJobs.remove(call.id)
                            flushToolBatch(client, batch)
                        }
                    }
                    if (job == null) {
                        pendingToolCallIds.remove(call.id)
                        flushToolBatch(client, batch)
                    } else {
                        pendingToolJobs[call.id] = job
                    }
                }
            }

            override fun onToolCallCancellation(ids: List<String>) {
                if (liveClient !== client) return
                ids.forEach { id ->
                    pendingToolCallIds.remove(id)
                    pendingToolJobs.remove(id)?.cancel()
                }
                // The calls left in a batch may all be done now that the cancelled ones no longer count.
                toolBatches.toList().forEach { flushToolBatch(client, it) }
                if (pendingToolCallIds.isEmpty()) {
                    _uiState.update { it.copy(activeTool = null) }
                }
            }

            override fun onResumptionHandle(handle: String) {
                if (liveClient === client) sessionResumptionHandle = handle
            }

            override fun onError(message: String) {
                if (!isCurrent()) return
                sessionResumptionHandle = null // a rejected setup may be the stale handle
                releaseResources()
                _uiState.update { it.copy(voiceState = VoiceState.ERROR, errorMessage = message) }
            }

            override fun onClosed() {
                if (!isCurrent()) return
                releaseResources()
                when {
                    _uiState.value.voiceState == VoiceState.ERROR -> Unit // onError already showed it
                    _uiState.value.voiceState == VoiceState.IDLE -> Unit
                    userInitiatedStop -> _uiState.update { it.copy(voiceState = VoiceState.IDLE) }
                    !isNetworkAvailable() -> _uiState.update {
                        it.copy(
                            voiceState = VoiceState.ERROR,
                            errorMessage = "No internet connection. Please check Wi-Fi and try again."
                        )
                    }
                    consecutiveAutoReconnects >= MAX_AUTO_RECONNECTS -> _uiState.update {
                        it.copy(voiceState = VoiceState.ERROR, errorMessage = "Session kept disconnecting. Please try again.")
                    }
                    else -> {
                        // The server closed on its own (session limit, goAway): reconnect with growing backoff.
                        consecutiveAutoReconnects++
                        _uiState.update { it.copy(voiceState = VoiceState.RESETTING) }
                        val delayMs = RECONNECT_BACKOFF_MS.getOrElse(consecutiveAutoReconnects - 1) { RECONNECT_BACKOFF_MS.last() }
                        reconnectJob?.cancel()
                        reconnectJob = scope.launch {
                            delay(delayMs)
                            if (!userInitiatedStop) startSession(isAutoReconnect = true)
                        }
                    }
                }
            }
        }, resumeHandle)

        // The mic opens while the connection is still being made. Its setup takes a while of its own, and words
        // spoken before it was running were lost.
        startCapture(client, outgoing)
    }

    /** The server accepted the session: send what was said meanwhile and start the conversation. */
    private fun onSessionReady(client: LiveClient, outgoing: PreConnectBuffer) {
        if (liveClient !== client || micStreamer == null) return
        val held = outgoing.open()
        Log.i(TAG, "ready ${SystemClock.elapsedRealtime() - sessionStartedAtMs} ms after start, sent $held chunks held while connecting")
        resetIdleTimeout()
        _uiState.update { it.copy(voiceState = VoiceState.LISTENING, canSpeakEarly = false) }
    }

    private fun startCapture(client: LiveClient, outgoing: PreConnectBuffer) {
        if (liveClient !== client) return
        toolScope?.cancel()
        toolScope = CoroutineScope(
            SupervisorJob() + Dispatchers.Main +
                CoroutineExceptionHandler { _, e -> Log.e(TAG, "Uncaught tool error", e) }
        )
        if (!communicationAudio.acquire()) {
            releaseResources()
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.ERROR,
                    errorMessage = "Couldn't use the microphone or speaker right now. Please try again."
                )
            }
            return
        }
        resetIdleTimeout()
        resetSpeechDetection()

        var player: AudioPlayer? = null
        val createdPlayer = AudioPlayer(
            onPlaybackLevel = playbackLevel@{ level ->
                if (liveClient !== client || audioPlayer !== player) return@playbackLevel
                // Only a spoken reply drives the wave from the speaker; otherwise the microphone does.
                if (_uiState.value.voiceState == VoiceState.SPEAKING) _voiceLevel.value = level
            },
            onPlaybackIdle = playbackIdle@{
                // Callbacks can arrive after a reconnect or after this player was stopped. They must not unmute the
                // current session's mic or change its UI.
                if (liveClient !== client || audioPlayer !== player) return@playbackIdle
                micStreamer?.setMuted(false)
                resetSpeechDetection()
                // PROCESSING is included so a turn that ends with no audio also returns to LISTENING.
                val state = _uiState.value.voiceState
                if (state == VoiceState.SPEAKING || state == VoiceState.PROCESSING) {
                    _uiState.update { it.copy(voiceState = VoiceState.LISTENING) }
                }
            },
            onReplyPlaybackStarted = { waitedMs -> Log.i(TAG, "reply playback began $waitedMs ms after first audio") },
            onPlaybackFailure = playbackFailure@{ message ->
                if (liveClient !== client || audioPlayer !== player) return@playbackFailure
                releaseResources()
                _uiState.update { it.copy(voiceState = VoiceState.ERROR, errorMessage = message) }
            }
        )
        player = createdPlayer
        if (!createdPlayer.start()) {
            releaseResources()
            _uiState.update {
                it.copy(voiceState = VoiceState.ERROR, errorMessage = "Couldn't play audio right now. Please try again.")
            }
            return
        }
        audioPlayer = createdPlayer

        val mic = MicStreamer(
            onChunk = { chunk -> outgoing.offer(chunk) },
            // A queued event from an earlier session's mic must not touch this session's state.
            onAmplitude = { amp -> if (liveClient === client && audioPlayer === createdPlayer) onMicAmplitude(amp) },
            onError = micError@{ message ->
                if (liveClient !== client || audioPlayer !== createdPlayer) return@micError
                releaseResources()
                _uiState.update { it.copy(voiceState = VoiceState.ERROR, errorMessage = message) }
            },
            sensitivity = settings.micSensitivity
        )
        // false means onError already ran (released resources and showed ERROR); do not overwrite it with LISTENING.
        if (!mic.start()) return
        micStreamer = mic
        mic.setUserMuted(_uiState.value.isMicMuted)
        Log.i(TAG, "mic capturing ${SystemClock.elapsedRealtime() - sessionStartedAtMs} ms after start")
        _uiState.update { it.copy(canSpeakEarly = true) }
    }

    private fun releaseResources() {
        speakingWatchdogJob?.cancel()
        speakingWatchdogJob = null
        toolScope?.cancel()
        toolScope = null
        cancelPendingToolCalls()
        cancelIdleTimeout()
        cancelTurnTimeout()
        micStreamer?.stop()
        micStreamer = null
        _uiState.update { it.copy(canSpeakEarly = false) }
        audioPlayer?.stop()
        audioPlayer = null
        liveClient?.close()
        liveClient = null
        communicationAudio.release()
        pausedByFocusLoss = false
        pausedByCall = false
        callWatchJob?.cancel()
        callWatchJob = null
        // Every session boundary goes through here. A partial transcript must not bleed into the next turn, and an
        // interrupted turn was never completed, so it is not saved either.
        userTextBuffer.clear()
        assistantTextBuffer.clear()
        _uiState.update { it.copy(shownImage = null) }
    }

    // ---- Tools -----------------------------------------------------------------------------------------------

    private suspend fun runTool(call: FunctionCall): String {
        if (call.name == ImageTool.NAME) return runImageTool(call)
        if (call.name == DateTimeTool.NAME) return DateTimeTool.answer()
        if (call.name != KnowledgeTool.NAME) {
            return "status=unknown_tool\nThere is no tool named ${call.name}. Do not call it again; " +
                "tell the user you cannot do that with the tools you have."
        }
        val query = call.args.optString("query").trim().take(KnowledgeTool.MAX_QUERY_CHARS)
        if (query.isEmpty()) {
            return "status=invalid_query\nThe search needs a question. Ask the user to repeat what they want to know."
        }
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            knowledge.search(query).also { Log.i(TAG, "search took ${SystemClock.elapsedRealtime() - startedAt} ms") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Id and error class only: never the query, the documents or the key.
            Log.w(TAG, "search failed id=${call.id} error=${e.javaClass.simpleName}")
            "status=search_failed\nThe search could not be completed. Tell the user there was a problem and ask them to try again."
        }
    }

    /** Finds the asked-for picture and puts it on screen. Cancelling the call cancels the lookup before anything is shown. */
    private suspend fun runImageTool(call: FunctionCall): String {
        val query = call.args.optString("query").trim().take(KnowledgeTool.MAX_QUERY_CHARS)
        if (query.isEmpty()) {
            return "status=invalid_query\nAsk the user which picture they want to see."
        }
        return try {
            val shown = images.find(query)
            if (shown == null) {
                "status=no_image\nThere is no picture for this. Tell the user plainly that you do not have a picture of it. " +
                    "Do not say you are showing anything."
            } else {
                _uiState.update { it.copy(shownImage = shown) }
                "status=shown\nThe picture is now on the screen. Say one short sentence that it is shown. " +
                    "Do not describe it, because you cannot see it."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "image lookup failed id=${call.id} error=${e.javaClass.simpleName}")
            "status=image_failed\nThe picture could not be shown. Tell the user there was a problem and ask them to try again."
        }
    }

    /**
     * Sends a batch once every call in it that is still wanted has a result. Gemini waits for every response of a
     * toolCall message, and answering one at a time makes it speak a new reply after each.
     */
    private fun flushToolBatch(client: LiveClient, batch: ToolBatch) {
        val wanted = batch.ids.filter { it in pendingToolCallIds }
        if (wanted.any { it !in batch.results }) return
        toolBatches.remove(batch)
        val results = wanted.mapNotNull { batch.results[it] }
        if (results.isEmpty()) return
        val accepted = liveClient === client && client.sendToolResponses(results)
        // Size only, never the text.
        Log.i(
            TAG,
            "tool answer sent ${sinceMark(toolCallAtMs, SystemClock.elapsedRealtime())} ms after the call, " +
                "${results.sumOf { it.resultText.length }} chars, accepted=$accepted"
        )
        results.forEach { pendingToolCallIds.remove(it.id) }
        // The reply watchdog starts only after the last response is actually sent.
        if (accepted) toolAnsweredAtMs = SystemClock.elapsedRealtime()
        if (accepted && pendingToolCallIds.isEmpty()) startTurnTimeout()
        // After an accepted answer the status text stays until the reply starts, or a quick tool would never be seen.
        if (!accepted && pendingToolCallIds.isEmpty()) _uiState.update { it.copy(activeTool = null) }
    }

    private fun cancelPendingToolCalls() {
        pendingToolJobs.values.forEach { it.cancel() }
        pendingToolJobs.clear()
        pendingToolCallIds.clear()
        toolBatches.clear()
        _uiState.update { it.copy(activeTool = null) }
    }

    // ---- Conversation history --------------------------------------------------------------------------------

    private fun finalizeTurnIfAny() {
        val userText = userTextBuffer.toString().trim()
        val assistantText = assistantTextBuffer.toString().trim()
        userTextBuffer.clear()
        assistantTextBuffer.clear()
        if (userText.isEmpty() && assistantText.isEmpty()) {
            _uiState.update { it.copy(liveUserText = "", liveAssistantText = "") }
            return
        }
        val turn = ConversationTurn(userText, assistantText)
        history.addLast(turn)
        while (history.size > MAX_HISTORY_TURNS) history.removeFirst()
        _uiState.update { it.copy(turns = history.toList(), liveUserText = "", liveAssistantText = "") }
    }

    private fun historyTurns(): List<HistoryTurn> = history.flatMap { turn ->
        listOfNotNull(
            turn.user.takeIf { it.isNotEmpty() }?.let { HistoryTurn("user", it) },
            turn.assistant.takeIf { it.isNotEmpty() }?.let { HistoryTurn("model", it) }
        )
    }

    private fun isNetworkAvailable(): Boolean = try {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) {
        true // unknown: assume online and let the connection itself fail if it is not
    }

    // ---- Timers and speech detection -------------------------------------------------------------------------

    private fun resetIdleTimeout() {
        idleTimeoutJob?.cancel()
        idleTimeoutJob = scope.launch {
            delay(IDLE_TIMEOUT_MS)
            if (_uiState.value.voiceState != VoiceState.IDLE) stopSession()
        }
    }

    private fun cancelIdleTimeout() {
        idleTimeoutJob?.cancel()
        idleTimeoutJob = null
    }

    private fun startTurnTimeout() {
        turnTimeoutJob?.cancel()
        turnTimeoutJob = scope.launch {
            delay(TURN_RESPONSE_TIMEOUT_MS)
            onTurnTimedOut()
        }
    }

    private fun cancelTurnTimeout() {
        turnTimeoutJob?.cancel()
        turnTimeoutJob = null
    }

    /** Surfaces a real error instead of leaving the UI on PROCESSING until the much longer idle timeout. */
    private fun onTurnTimedOut() {
        if (_uiState.value.voiceState != VoiceState.PROCESSING) return
        // No input transcript arrived: the local level check fired on noise the server VAD rightly ignored, so no
        // reply is coming. Quietly resume listening instead of killing the session.
        if (userTextBuffer.isBlank()) {
            resetSpeechDetection()
            _uiState.update { it.copy(voiceState = VoiceState.LISTENING, activeTool = null) }
            return
        }
        Log.w(TAG, "Turn timed out after ${TURN_RESPONSE_TIMEOUT_MS}ms with no server response")
        releaseResources()
        _uiState.update {
            it.copy(voiceState = VoiceState.ERROR, errorMessage = "The assistant didn't respond in time. Please try again.")
        }
    }

    /** If audio stops arriving and the track stops advancing without turn-complete, return to LISTENING instead of freezing. */
    private fun startSpeakingWatchdog() {
        speakingWatchdogJob?.cancel()
        speakingWatchdogJob = scope.launch {
            var lastHead = -1L
            var lastProgressAt = SystemClock.elapsedRealtime()
            while (true) {
                delay(2_000L)
                if (_uiState.value.voiceState != VoiceState.SPEAKING) return@launch
                val head = audioPlayer?.playbackHeadFrames() ?: return@launch
                val now = SystemClock.elapsedRealtime()
                if (head != lastHead || pendingToolCallIds.isNotEmpty()) {
                    lastHead = head
                    lastProgressAt = now
                }
                if (now - maxOf(lastProgressAt, lastAudioChunkAtMs) >= SPEAKING_STALL_MS) {
                    Log.w(TAG, "Speaking stalled for ${SPEAKING_STALL_MS}ms; returning to listening")
                    finalizeTurnIfAny()
                    micStreamer?.setMuted(false)
                    resetSpeechDetection()
                    audioPlayer?.clearQueueForInterruption()
                    _uiState.update { it.copy(voiceState = VoiceState.LISTENING) }
                    return@launch
                }
            }
        }
    }

    /**
     * Approximates "the user stopped talking and no reply yet" from mic level, since the Live protocol has no explicit
     * end-of-user-turn signal. This drives only the UI and the reply watchdog. Audio keeps streaming and the server VAD
     * decides the real turn boundary, because cutting the stream locally clips short utterances.
     */
    private fun onMicAmplitude(amp: Float) {
        if (_uiState.value.isMicMuted) return
        if (_uiState.value.voiceState != VoiceState.SPEAKING) _voiceLevel.value = visualLevel(amp)
        val now = SystemClock.elapsedRealtime()
        if (amp >= SPEECH_AMPLITUDE_THRESHOLD) {
            lastLoudAtMs = now
            hasHeardSpeechThisTurn = true
            if (_uiState.value.voiceState == VoiceState.PROCESSING) {
                cancelTurnTimeout()
                _uiState.update { it.copy(voiceState = VoiceState.LISTENING) }
            }
            return
        }
        if (_uiState.value.voiceState == VoiceState.LISTENING &&
            hasHeardSpeechThisTurn &&
            now - lastLoudAtMs >= SILENCE_TO_PROCESSING_MS
        ) {
            speechEndedAtMs = now
            startTurnTimeout()
            _uiState.update { it.copy(voiceState = VoiceState.PROCESSING) }
        }
    }

    private fun sinceMark(mark: Long, now: Long): Long = if (mark == 0L) -1L else now - mark

    /** One line per reply with where the waiting went: before the search call, in the search, or after the answer. */
    private fun logReplyStart(now: Long) {
        Log.i(
            TAG,
            "reply started ${sinceMark(speechEndedAtMs, now)} ms after speech ended, " +
                "${sinceMark(toolAnsweredAtMs, now)} ms after the search answer"
        )
        speechEndedAtMs = 0L
        toolCallAtMs = 0L
        toolAnsweredAtMs = 0L
    }

    private fun resetSpeechDetection() {
        lastLoudAtMs = SystemClock.elapsedRealtime()
        hasHeardSpeechThisTurn = false
    }

    // ---- Phone calls -----------------------------------------------------------------------------------------

    /** Silences the assistant for the length of a call (ringing or answered) without ending the session. */
    private fun pauseForCall() {
        if (pausedByCall) return
        pausedByCall = true
        micStreamer?.setCallPaused(true)
        audioPlayer?.clearQueueForInterruption()
        cancelIdleTimeout()
        callWatchJob?.cancel()
        callWatchJob = scope.launch {
            // The call is over once the audio mode has left ringing/in-call for two checks in a row, which avoids
            // resuming in the short gap between the ringtone and the call itself.
            var clear = 0
            while (clear < 2) {
                delay(1_000)
                clear = if (communicationAudio.isPhoneCallMode()) 0 else clear + 1
            }
            resumeAfterCall()
        }
    }

    private fun resumeAfterCall() {
        if (!pausedByCall) return
        pausedByCall = false
        callWatchJob = null
        if (!_uiState.value.isSessionActive) return
        communicationAudio.reclaimAfterCall()
        micStreamer?.setCallPaused(false)
        resetIdleTimeout()
        _uiState.update { it.copy(voiceState = VoiceState.LISTENING) }
    }
}
