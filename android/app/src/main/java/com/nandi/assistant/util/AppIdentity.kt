package com.nandi.assistant.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Request
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Identifies this app to Google APIs. A key restricted to "Android apps" in Google AI Studio is only accepted when
 * each request carries the package name and the SHA-1 of the signing certificate, the same way the Firebase SDK does it.
 * Without these headers a restricted key fails with 403, and an unrestricted key simply ignores them.
 */
@Singleton
class AppIdentity @Inject constructor(@ApplicationContext private val context: Context) {

    val packageName: String = context.packageName

    /** Upper-case hex SHA-1 of the signing certificate without separators, or null if it cannot be read. */
    val certSha1: String? by lazy { readCertSha1() }

    fun apply(builder: Request.Builder): Request.Builder {
        builder.header("X-Android-Package", packageName)
        certSha1?.let { builder.header("X-Android-Cert", it) }
        return builder
    }

    private fun readCertSha1(): String? = try {
        val packages = context.packageManager
        val signature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packages.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            packages.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        signature?.let { sha1Hex(it.toByteArray()) }
    } catch (_: Exception) {
        null
    }

    companion object {
        fun sha1Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02X".format(it) }
    }
}
