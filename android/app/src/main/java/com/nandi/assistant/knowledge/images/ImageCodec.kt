package com.nandi.assistant.knowledge.images

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** A picture that could not be added. The message is meant to be shown to the admin. */
class ImageException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A picked picture shrunk to a screen-sized JPEG, with the hash of the original bytes for finding duplicates. */
class PreparedImage(val jpeg: ByteArray, val sha256: String)

/** Reads a picked picture, turns it upright and shrinks it so the library stays small. No image library is needed. */
object ImageCodec {
    const val MAX_INPUT_BYTES = 20 * 1024 * 1024
    const val MAX_SIDE = 1600
    private const val QUALITY = 85

    fun prepare(resolver: ContentResolver, uri: Uri): PreparedImage {
        val original = try {
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > MAX_INPUT_BYTES) throw ImageException("That picture is larger than 20 MB. Choose a smaller one.")
                }
                out.toByteArray()
            }
        } catch (e: ImageException) {
            throw e
        } catch (e: Exception) {
            throw ImageException("The picture could not be read.", e)
        } ?: throw ImageException("The picture could not be read.")

        val jpeg = shrink(original) ?: throw ImageException("That file is not a picture this app can open.")
        return PreparedImage(jpeg, sha256(original))
    }

    /** Null when [bytes] are not a decodable picture. */
    internal fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        val upright = transform(decoded, orientationOf(bytes))
        val out = ByteArrayOutputStream()
        upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        if (upright !== decoded) decoded.recycle()
        upright.recycle()
        return out.toByteArray()
    }

    private fun orientationOf(bytes: ByteArray): Int = try {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /** Rotates and scales in one pass: EXIF rotation first, then down to [MAX_SIDE] on the longest side. */
    private fun transform(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        val longest = maxOf(source.width, source.height)
        if (longest > MAX_SIDE) {
            val scale = MAX_SIDE.toFloat() / longest
            matrix.postScale(scale, scale)
        }
        if (matrix.isIdentity) return source
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
