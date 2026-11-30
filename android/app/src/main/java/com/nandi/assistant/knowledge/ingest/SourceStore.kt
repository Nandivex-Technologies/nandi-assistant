package com.nandi.assistant.knowledge.ingest

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copies a picked file into app-private storage while hashing it. The copy outlives the picker's temporary access, so
 * the document can be re-indexed later, and the SHA-256 spots a file that was uploaded twice.
 */
@Singleton
class SourceStore @Inject constructor(@ApplicationContext private val context: Context) {

    companion object {
        /** The PDF is sent to Gemini inline, which has to stay well under its request limit. */
        const val MAX_BYTES = 10L * 1024 * 1024
        private const val INCOMING_DIR = "incoming"

        /** What can be added. Word files are read on the phone, text and Markdown as they are, and PDFs go to Gemini whole. */
        val ACCEPTED = setOf(DocumentType.PDF, DocumentType.DOCX, DocumentType.TEXT, DocumentType.MARKDOWN)
    }

    private val incomingDir: File get() = File(context.filesDir, INCOMING_DIR).apply { mkdirs() }

    /** Copies a file chosen in the system picker. */
    suspend fun copyIn(uri: Uri): StoredSource = withContext(Dispatchers.IO) {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "document"
        var declaredSize: Long? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                        ?.let { cursor.getString(it) }?.let { name = it }
                    cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let { declaredSize = cursor.getLong(it) }
                }
            }
        if ((declaredSize ?: 0L) > MAX_BYTES) throw tooLarge()
        val type = DocumentType.detect(context.contentResolver.getType(uri), name)?.takeIf { it in ACCEPTED }
            ?: throw unsupported(name)
        val input = context.contentResolver.openInputStream(uri) ?: throw IngestException("The file could not be opened.")
        input.use { store(it, name, type) }
    }

    /** Copies a file that is already on the device's file system. */
    suspend fun copyIn(file: File): StoredSource = withContext(Dispatchers.IO) {
        if (file.length() > MAX_BYTES) throw tooLarge()
        val type = DocumentType.detect(null, file.name)?.takeIf { it in ACCEPTED }
            ?: throw unsupported(file.name)
        file.inputStream().use { store(it, file.name, type) }
    }

    fun discard(source: StoredSource) {
        source.file.delete()
    }

    private fun store(input: InputStream, name: String, type: DocumentType): StoredSource {
        val target = File(incomingDir, UUID.randomUUID().toString() + "." + extensionFor(type))
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            DigestInputStream(input, digest).use { hashed ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = hashed.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) throw tooLarge()
                        out.write(buffer, 0, read)
                    }
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        if (total == 0L) {
            target.delete()
            throw IngestException("This file is empty.")
        }
        return StoredSource(target, name, type, total, digest.digest().joinToString("") { "%02x".format(it) })
    }

    private fun extensionFor(type: DocumentType) = when (type) {
        DocumentType.PDF -> "pdf"
        DocumentType.DOCX -> "docx"
        DocumentType.TEXT -> "txt"
        DocumentType.MARKDOWN -> "md"
    }

    private fun tooLarge() = IngestException("This file is larger than ${MAX_BYTES / (1024 * 1024)} MB. Split it into smaller files.")

    private fun unsupported(name: String) =
        IngestException("\"$name\" cannot be added. Use a PDF, Word (.docx), text (.txt) or Markdown (.md) file.")
}
