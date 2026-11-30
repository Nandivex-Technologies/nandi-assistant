package com.nandi.assistant.voice.session

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Owns the phone's audio focus, audio mode and speaker routing for the length of a voice session, and puts
 * everything back afterwards. All calls happen on the main thread.
 */
class CommunicationAudio(
    context: Context,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        /** Focus was lost for good (another app took over). The session should end. */
        fun onFocusLost()

        /** Focus was lost briefly (navigation prompt, notification sound). */
        fun onFocusLostTransient()

        /** A ringing or answered phone call took the audio. The session should pause until it ends. */
        fun onPhoneCall()

        fun onFocusGained()
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var focusRequest: AudioFocusRequest? = null
    private var previousMode: Int? = null
    private var previousSpeakerphoneOn: Boolean? = null
    private var usedCommunicationDevice = false
    private var raisedVoiceCallVolume: Int? = null
    private var held = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (!held) return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS ->
                if (isPhoneCallMode()) callbacks.onPhoneCall() else callbacks.onFocusLost()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
                // A ringing phone also arrives as a short loss, but it needs the speaker and mic this session holds.
                if (isPhoneCallMode()) callbacks.onPhoneCall() else callbacks.onFocusLostTransient()
            AudioManager.AUDIOFOCUS_GAIN -> callbacks.onFocusGained()
        }
    }

    fun isPhoneCallMode(): Boolean =
        audioManager.mode == AudioManager.MODE_RINGTONE || audioManager.mode == AudioManager.MODE_IN_CALL

    /**
     * Requests focus first and returns false, having changed nothing, if it is denied (for example during a call).
     * Only on a grant does it claim the communication mode, speaker and volume.
     */
    fun acquire(): Boolean {
        if (held) return true
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        if (audioManager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focusRequest = request
        held = true
        claimCommunicationRouting()
        return true
    }

    /** Takes the audio mode and focus back after a phone call ended. */
    fun reclaimAfterCall() {
        if (!held) return
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        focusRequest?.let { audioManager.requestAudioFocus(it) }
    }

    fun release() {
        if (!held) return
        held = false
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
        if (usedCommunicationDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            previousSpeakerphoneOn?.let { audioManager.isSpeakerphoneOn = it }
        }
        usedCommunicationDevice = false
        previousMode?.let { audioManager.mode = it }
        raisedVoiceCallVolume?.let { raised ->
            // Only undo the raise if nobody changed the volume since.
            runCatching {
                if (audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL) == raised) {
                    audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, 0, 0)
                }
            }
        }
        raisedVoiceCallVolume = null
        previousSpeakerphoneOn = null
        previousMode = null
    }

    private fun claimCommunicationRouting() {
        // The mic records with VOICE_COMMUNICATION for platform echo cancellation, which needs the device in
        // communication mode. That mode defaults to the earpiece, so the speaker is chosen explicitly.
        previousMode = audioManager.mode
        previousSpeakerphoneOn = audioManager.isSpeakerphoneOn
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        usedCommunicationDevice = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val speaker = audioManager.availableCommunicationDevices
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            usedCommunicationDevice = speaker != null && audioManager.setCommunicationDevice(speaker)
        }
        if (!usedCommunicationDevice) audioManager.isSpeakerphoneOn = true
        // Some OEMs play assistant audio on the voice-call volume curve, and that stream can sit at 0 because the
        // user never touches it. Raise it to an audible floor so the first reply is not silent.
        if (audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL) == 0) {
            val raised = (audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL) * 0.7f).toInt().coerceAtLeast(1)
            raisedVoiceCallVolume = raised
            audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, raised, 0)
        }
    }
}
