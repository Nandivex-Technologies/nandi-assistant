package com.nandi.assistant.update

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.nandi.assistant.voice.live.HttpClients
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UpdateState {
    data object Idle : UpdateState

    data class Available(val release: ReleaseInfo, val required: Boolean) : UpdateState

    data class Downloading(val release: ReleaseInfo, val required: Boolean, val fraction: Float) : UpdateState

    data class Ready(val release: ReleaseInfo, val required: Boolean, val file: File) : UpdateState

    data class Failed(val release: ReleaseInfo, val required: Boolean, val message: String) : UpdateState
}

/** The release this state is about, or null when there is none. */
val UpdateState.pendingRelease: ReleaseInfo?
    get() = when (this) {
        UpdateState.Idle -> null
        is UpdateState.Available -> release
        is UpdateState.Downloading -> release
        is UpdateState.Ready -> release
        is UpdateState.Failed -> release
    }

/** True when the installed build is too old to be used until this update is installed. */
val UpdateState.isRequired: Boolean
    get() = when (this) {
        UpdateState.Idle -> false
        is UpdateState.Available -> required
        is UpdateState.Downloading -> required
        is UpdateState.Ready -> required
        is UpdateState.Failed -> required
    }

/**
 * Keeps this app up to date without a store. It reads latest.json from the update server (CloudFront in front of S3, with
 * edge servers close to the phones), offers the newer build,
 * downloads the APK, checks its size and SHA-256 and hands it to Android's installer. Android itself refuses an APK that
 * is not signed with the same key as the installed app, so a swapped file cannot replace it.
 */
@Singleton
class UpdateManager @Inject constructor(@ApplicationContext private val context: Context) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val feedCache get() = context.getSharedPreferences("update_feed", Context.MODE_PRIVATE)

    private val _history = MutableStateFlow(ReleaseFeed.parseHistory(feedCache.getString(FEED_KEY, null).orEmpty()))

    /** What each released version brought, newest first. The last copy read is kept for when the phone is offline. */
    val history: StateFlow<List<ReleaseNote>> = _history.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var lastCheckAt = 0L
    private var downloadJob: Job? = null

    private val checkClient = HttpClients.shared.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
    private val downloadClient = HttpClients.shared.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(0, TimeUnit.MILLISECONDS).build()

    private val isDebugBuild get() = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private val updatesDir get() = File(context.cacheDir, "updates")

    @Suppress("DEPRECATION")
    private fun installedCode(): Int = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    } catch (e: Exception) {
        Int.MAX_VALUE
    }

    /** Looks for a newer release. Quiet when offline. Asks the server at most every few hours unless [force] is set. */
    suspend fun check(force: Boolean = false) = mutex.withLock {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Ready) return@withLock
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckAt < RECHECK_MS) return@withLock
        val feed = withContext(Dispatchers.IO) { fetchFeed() } ?: return@withLock
        _history.value = ReleaseFeed.parseHistory(feed)
        feedCache.edit().putString(FEED_KEY, feed).apply()
        val release = ReleaseFeed.parse(feed) ?: return@withLock
        lastCheckAt = now
        // A debug build is signed differently, so a release could not replace it: it only shows what is new.
        if (isDebugBuild) return@withLock
        val installed = installedCode()
        if (release.versionCode <= installed) {
            updatesDir.deleteRecursively() // the downloaded file did its job
            _state.value = UpdateState.Idle
            return@withLock
        }
        val required = release.minVersionCode?.let { installed < it } ?: false
        _state.value = UpdateState.Available(release, required)
    }

    fun download() {
        val (release, required) = when (val s = _state.value) {
            is UpdateState.Available -> s.release to s.required
            is UpdateState.Failed -> s.release to s.required
            else -> return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            _state.value = UpdateState.Downloading(release, required, 0f)
            try {
                val file = fetchApk(release) { _state.value = UpdateState.Downloading(release, required, it) }
                _state.value = UpdateState.Ready(release, required, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "update download failed: ${e.javaClass.simpleName}")
                _state.value = UpdateState.Failed(release, required, messageFor(e))
            }
        }
    }

    /** Opens Android's installer. Returns false when the person first has to allow installs from this app. */
    fun install(): Boolean {
        val ready = _state.value as? UpdateState.Ready ?: return true
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", ready.file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }

    private fun fetchFeed(): String? = try {
        val request = Request.Builder().url(FEED_URL).build()
        checkClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    } catch (e: Exception) {
        Log.w(TAG, "update check failed: ${e.javaClass.simpleName}")
        null
    }

    private suspend fun fetchApk(release: ReleaseInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        // Only the project's own update server is trusted as a source.
        if (!release.apkUrl.startsWith(APK_PREFIX)) throw UpdateException("untrusted")
        updatesDir.mkdirs()
        val target = File(updatesDir, "nandi-${release.versionName}.apk")
        val size = release.apkBytes
        // Mobile networks often give a new connection a fast start and then slow it down, so one long download crawls
        // over its last part. Several shorter ranges fetched side by side each stay in the fast start.
        val ranges = DownloadPlan.ranges(size, if (size >= DownloadPlan.MIN_SPLIT_BYTES) PARTS else 1)
        val ranged = ranges.size > 1
        val parts = ranges.indices.map { File(updatesDir, "nandi-${release.versionName}.part$it") }
        val received = AtomicLong(parts.zip(ranges).sumOf { (file, range) -> file.length().coerceAtMost((range.last - range.first + 1)) })
        val lastPercent = AtomicInteger(-1)
        val report = {
            val percent = if (size > 0) (received.get() * 100 / size).toInt() else 0
            if (lastPercent.getAndSet(percent) != percent) onProgress((percent / 100f).coerceIn(0f, 1f))
        }
        report()
        coroutineScope {
            ranges.indices.map { i ->
                async {
                    // One quiet retry per range: a dropped connection on mobile data should not end the whole download.
                    try {
                        fetchRange(release.apkUrl, ranges[i], parts[i], ranged, received, report)
                    } catch (e: IOException) {
                        fetchRange(release.apkUrl, ranges[i], parts[i], ranged, received, report)
                    }
                }
            }.awaitAll()
        }
        // Join the ranges and check the whole file against the published size and checksum.
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val joined = File(updatesDir, "nandi-${release.versionName}.joined")
        joined.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            for (part in parts) part.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    total += read
                }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        parts.forEach { it.delete() }
        if ((size > 0 && total != size) || hash != release.sha256) {
            joined.delete()
            throw UpdateException("damaged")
        }
        target.delete()
        if (!joined.renameTo(target)) throw UpdateException("save")
        target
    }

    /** Downloads one byte range into [file], carrying on from what the file already holds. */
    private fun fetchRange(url: String, range: LongRange, file: File, ranged: Boolean, received: AtomicLong, report: () -> Unit) {
        val have = file.length()
        if (ranged && have >= range.last - range.first + 1) return
        val request = Request.Builder().url(url).apply {
            if (ranged) header("Range", "bytes=${range.first + have}-${range.last}")
            else if (have > 0) header("Range", "bytes=$have-")
        }.build()
        downloadClient.newCall(request).execute().use { response ->
            if (response.code == 416) {
                received.addAndGet(-have)
                file.delete()
                throw UpdateException("restart")
            }
            if (!response.isSuccessful) throw UpdateException("http")
            val append = response.code == 206
            if (!append) {
                // The server sent the whole file. That only fits a download in one piece.
                if (ranged) throw UpdateException("restart")
                received.addAndGet(-have)
            }
            val body = response.body ?: throw UpdateException("empty")
            FileOutputStream(file, append).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        received.addAndGet(read.toLong())
                        report()
                    }
                }
            }
        }
    }

    private fun messageFor(e: Exception): String = when {
        e is UpdateException && e.reason == "damaged" -> "The download was damaged. Try again."
        e is UpdateException && e.reason == "restart" -> "The download has to start again. Try again."
        e is IOException && e !is java.io.FileNotFoundException -> "The download stopped. Check the internet and try again."
        else -> "The update could not be downloaded. Try again."
    }

    private class UpdateException(val reason: String) : Exception(reason)

    private companion object {
        const val TAG = "Update"
        const val SERVER = "https://updates.nandivex.com"
        private const val FEED_KEY = "latest_json"
        const val FEED_URL = "$SERVER/latest.json"
        const val APK_PREFIX = "$SERVER/apk/"
        const val RECHECK_MS = 6L * 60 * 60 * 1000
        const val PARTS = 4
    }
}
