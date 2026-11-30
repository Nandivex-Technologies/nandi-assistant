package com.nandi.assistant.update

import org.json.JSONObject

/** Version numbers as the build and the releases write them: tag v1.2.3 is version code 10203. */
object AppVersion {
    private val shape = Regex("""^v?(\d{1,3})\.(\d{1,2})\.(\d{1,2})$""")

    fun codeOf(name: String): Int? {
        val match = shape.matchEntire(name.trim()) ?: return null
        val (major, minor, patch) = match.destructured
        return major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
    }
}

/** A newer build and where to get it. */
data class ReleaseInfo(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    val apkBytes: Long,
    val sha256: String,
    /** Installed builds older than this must update before the assistant can be used. */
    val minVersionCode: Int?
)

/** One line of the version history: what a released version brought. */
data class ReleaseNote(val versionName: String, val versionCode: Int, val date: String, val notes: String)

/** Reads latest.json, the small file the release workflow publishes next to the APK. */
object ReleaseFeed {
    private val sha = Regex("[0-9a-f]{64}")

    /** The "history" list of latest.json, newest first. Empty when the file has none or it cannot be read. */
    fun parseHistory(json: String): List<ReleaseNote> = try {
        val list = JSONObject(json).optJSONArray("history")
        if (list == null) emptyList() else (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("version").removePrefix("v")
            val code = AppVersion.codeOf(name) ?: return@mapNotNull null
            ReleaseNote(name, code, item.optString("date").trim(), item.optString("notes").trim().take(400))
        }.sortedByDescending { it.versionCode }
    } catch (e: Exception) {
        emptyList()
    }

    fun parse(json: String): ReleaseInfo? = try {
        val feed = JSONObject(json)
        val name = feed.getString("version").removePrefix("v")
        val code = AppVersion.codeOf(name) ?: return null
        val checksum = feed.getString("sha256").lowercase().takeIf { sha.matches(it) } ?: return null
        ReleaseInfo(
            versionName = name,
            versionCode = code,
            notes = feed.optString("notes").trim().take(400),
            apkUrl = feed.getString("apkUrl"),
            apkBytes = feed.optLong("apkBytes", 0L),
            sha256 = checksum,
            minVersionCode = feed.optString("minVersion").takeIf { it.isNotBlank() }?.let(AppVersion::codeOf)
        )
    } catch (e: Exception) {
        null
    }
}

/** How an update download is cut into byte ranges that are fetched side by side. */
object DownloadPlan {
    /** Smaller files are not worth splitting. */
    const val MIN_SPLIT_BYTES = 4L * 1024 * 1024

    /** [parts] ranges that cover 0 until [size] exactly, in order. One range when there is nothing to split. */
    fun ranges(size: Long, parts: Int): List<LongRange> {
        if (size <= 0 || parts <= 1) return listOf(0L..(size - 1).coerceAtLeast(0L))
        return (0 until parts).map { i -> (size * i / parts) until (size * (i + 1) / parts) }
    }
}
