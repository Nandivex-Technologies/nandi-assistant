package com.nandi.assistant.knowledge.store

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Runs the ingest queue in the background. It needs the internet because embedding is done by Google's service, and it
 * shows a notification while it works so Android keeps it alive for large files.
 */
class IngestWorker(
    context: Context,
    params: WorkerParameters,
    private val processor: IngestProcessor
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { setForeground(foregroundInfo("Preparing documents")) }
        val outcome = processor.drain { dataset ->
            runCatching { setForeground(foregroundInfo(dataset.title)) }
        }
        return when (outcome) {
            IngestProcessor.Outcome.DRAINED -> Result.success()
            IngestProcessor.Outcome.RETRY_LATER -> Result.retry()
        }
    }

    /** Needed on Android 11 and older, where expedited work starts as a foreground service. */
    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo("Preparing documents")

    private fun foregroundInfo(title: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Document preparation", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Preparing documents")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "document_ingest"
        const val NOTIFICATION_ID = 2002
    }
}

/**
 * One queue for all documents. Requests are appended to the same unique chain, so documents are prepared one at a time,
 * which also keeps the embedding quota from being burst. An extra run that finds the queue empty ends at once.
 */
@Singleton
class WorkIngestScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) : IngestScheduler {

    override fun schedule() {
        val request = OneTimeWorkRequestBuilder<IngestWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(QUEUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private companion object {
        const val QUEUE_NAME = "document-ingest"
    }
}

/** Builds [IngestWorker] with its dependencies. WorkManager is configured with this factory in the application class. */
class NandiWorkerFactory @Inject constructor(
    private val processor: Provider<IngestProcessor>
) : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
        if (workerClassName == IngestWorker::class.java.name) IngestWorker(appContext, workerParameters, processor.get()) else null
}
