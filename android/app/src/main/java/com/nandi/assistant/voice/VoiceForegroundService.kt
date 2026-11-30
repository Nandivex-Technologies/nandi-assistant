package com.nandi.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.nandi.assistant.MainActivity
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.voice.session.VoiceSessionController
import com.nandi.assistant.voice.session.VoiceState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the process and the microphone alive while a voice session runs, and shows the ongoing notification with
 * Stop and Mute actions. Android blocks background mic use for apps without a foreground service of type microphone.
 */
@AndroidEntryPoint
class VoiceForegroundService : Service() {

    @Inject lateinit var controller: VoiceSessionController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The timer in the notification counts from when this service started, which is when the session started. */
    private val sessionStartMs = System.currentTimeMillis()

    private var destroyed = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startInForeground(buildNotification(controller.uiState.value.voiceState, muted = false))
        scope.launch {
            controller.uiState
                .map { it.voiceState to it.isMicMuted }
                .distinctUntilChanged()
                .collect { (state, muted) -> updateNotification(state, muted) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> controller.stop()
            ACTION_TOGGLE_MUTE -> controller.onMuteToggled()
        }
        return START_NOT_STICKY // a killed process must not silently reopen the microphone
    }

    /**
     * A CallStyle notification is refused once the service is no longer in the foreground, and a state change can still
     * arrive while the stop is being processed. That refusal must not take the app down with it.
     */
    private fun updateNotification(state: VoiceState, muted: Boolean) {
        if (destroyed) return
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state, muted))
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Notification update refused while stopping: ${e.message}")
        }
    }

    override fun onDestroy() {
        destroyed = true
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.voice_channel_name), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** A running session looks like a live call: "Live with Nandi", a running timer, Mute and End. */
    private fun buildNotification(state: VoiceState, muted: Boolean): Notification {
        val text = when {
            muted -> getString(R.string.voice_status_muted)
            state == VoiceState.CONNECTING || state == VoiceState.RESETTING -> getString(R.string.voice_status_connecting)
            state == VoiceState.SPEAKING -> getString(R.string.voice_status_speaking)
            state == VoiceState.PROCESSING -> getString(R.string.voice_status_thinking)
            else -> getString(R.string.voice_status_listening)
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = getString(R.string.voice_live_with, BrandConfig.ASSISTANT_NAME)
        val muteAction = Notification.Action.Builder(
            null, getString(if (muted) R.string.action_unmute else R.string.action_mute), actionIntent(ACTION_TOGGLE_MUTE)
        ).build()
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_CALL)
            .setShowWhen(true)
            .setWhen(sessionStartMs)
            .setUsesChronometer(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val person = android.app.Person.Builder().setName(title).setImportant(true).build()
            builder.setStyle(Notification.CallStyle.forOngoingCall(person, actionIntent(ACTION_STOP))).addAction(muteAction)
        } else {
            builder.setContentTitle(title)
                .addAction(muteAction)
                .addAction(Notification.Action.Builder(null, getString(R.string.action_end), actionIntent(ACTION_STOP)).build())
        }
        return builder.build()
    }

    private fun actionIntent(action: String): PendingIntent = PendingIntent.getService(
        this, action.hashCode(), Intent(this, VoiceForegroundService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    companion object {
        private const val TAG = "VoiceService"
        private const val CHANNEL_ID = "voice_session"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.nandi.assistant.action.STOP"
        private const val ACTION_TOGGLE_MUTE = "com.nandi.assistant.action.TOGGLE_MUTE"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, VoiceForegroundService::class.java))
            } catch (e: Exception) {
                // The OS can refuse a background start. The session still works while the app is in front.
                Log.w(TAG, "Could not start the foreground service: ${e.javaClass.simpleName}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceForegroundService::class.java))
        }
    }
}
