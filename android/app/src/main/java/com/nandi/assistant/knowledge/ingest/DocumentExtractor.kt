package com.nandi.assistant.knowledge.ingest

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a stored Word, text or Markdown file into sections of text. Reports progress as 0..1 with an optional note.
 * PDFs are not read on the phone: Gemini reads the file itself, so only their page count is taken here.
 */
interface DocumentExtractor {
    suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit = { _, _ -> }): ExtractedDocument

    /** Pages in the PDF. Throws [IngestException] for a PDF that cannot be opened, such as a password protected one. */
    suspend fun pdfPageCount(source: StoredSource): Int = 0
}

/** Names a document from its file name: no extension, and underscores or dashes read as spaces. */
object DocumentTitle {
    fun from(displayName: String): String {
        val base = displayName.substringBeforeLast('.', displayName).trim()
        val readable = if (' ' in base) base else base.replace('_', ' ').replace('-', ' ')
        return readable.replace(Regex("""\s+"""), " ").trim().take(120).ifEmpty { "Document" }
    }
}

@Singleton
class AndroidDocumentExtractor @Inject constructor() : DocumentExtractor {

    companion object {
        /** Gemini reads at most this many pages of one PDF. */
        const val MAX_PAGES = 1000
    }

    override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit): ExtractedDocument =
        withContext(Dispatchers.IO) {
            val title = DocumentTitle.from(source.displayName)
            val document = when (source.type) {
                DocumentType.TEXT -> PlainTextParser.parse(title, TextDecoder.decode(source.file.readBytes()))
                DocumentType.MARKDOWN -> MarkdownParser.parse(title, TextDecoder.decode(source.file.readBytes()))
                DocumentType.DOCX -> source.file.inputStream().use { DocxParser.parse(title, it) }
                DocumentType.PDF -> throw IllegalArgumentException("PDFs are read by Gemini, not on the phone.")
            }
            if (document.characterCount == 0) throw IngestException("This file has no text in it.")
            document
        }

    override suspend fun pdfPageCount(source: StoredSource): Int = withContext(Dispatchers.IO) {
        val pages = try {
            ParcelFileDescriptor.open(source.file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { it.pageCount }
            }
        } catch (e: SecurityException) {
            throw IngestException("This PDF is password protected. Remove the password and try again.", e)
        } catch (e: IOException) {
            throw IngestException("This PDF could not be read. It may be damaged.", e)
        }
        if (pages > MAX_PAGES) throw IngestException("This PDF has $pages pages. The limit is $MAX_PAGES.")
        pages
    }
}
