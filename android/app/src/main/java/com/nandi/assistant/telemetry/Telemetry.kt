package com.nandi.assistant.telemetry

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Event names are fixed here so nothing a user said or a document contained can end up in analytics. */
enum class TelemetryEvent(val wire: String) {
    DATASET_ADDED("dataset_added"),
    DATASET_DELETED("dataset_deleted"),
    SESSION_STARTED("session_started")
}

/**
 * Crash reports and a few counters through Firebase. It does nothing unless the app was built with google-services.json
 * and the admin has left telemetry on. Events carry no parameters, and a crash report holds the stack trace only, so the
 * API key, questions and document text never leave the phone this way.
 */
@Singleton
class Telemetry @Inject constructor(@ApplicationContext private val context: Context) {

    /** True when this build has a Firebase project behind it. */
    val available: Boolean by lazy {
        try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    /** Applies the admin's choice. Safe to call any number of times. */
    fun setEnabled(enabled: Boolean) {
        if (!available) return
        try {
            FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = enabled
            FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(enabled)
        } catch (e: Exception) {
            Log.w(TAG, "could not apply the telemetry setting: ${e.javaClass.simpleName}")
        }
    }

    fun log(event: TelemetryEvent) {
        if (!available) return
        try {
            FirebaseAnalytics.getInstance(context).logEvent(event.wire, null)
        } catch (e: Exception) {
            Log.w(TAG, "could not log an event: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "Telemetry"
    }
}
