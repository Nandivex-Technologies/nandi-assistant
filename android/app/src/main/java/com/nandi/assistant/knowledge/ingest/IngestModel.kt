package com.nandi.assistant.knowledge.ingest

import java.io.File

enum class DocumentType(val label: String) {
    PDF("PDF"), DOCX("Word document"), TEXT("Text file"), MARKDOWN("Markdown file");

    companion object {
        /** Picks the type from the MIME type the system reports, falling back to the file extension. */
        fun detect(mimeType: String?, fileName: String): DocumentType? {
            val mime = mimeType?.lowercase()?.substringBefore(';')?.trim()
            val extension = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mime == "application/pdf" || extension == "pdf" -> PDF
                mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" || extension == "docx" -> DOCX
                mime == "text/markdown" || mime == "text/x-markdown" || extension == "md" || extension == "markdown" -> MARKDOWN
                mime == "text/plain" || extension == "txt" -> TEXT
                else -> null
            }
        }
    }
}

/** A copy of the user's file in app-private storage, so it survives the picker grant and can be re-indexed later. */
data class StoredSource(
    val file: File,
    val displayName: String,
    val type: DocumentType,
    val sizeBytes: Long,
    val sha256: String
)

/** One run of text from a document: its heading (if any), the text itself and the page it came from. */
data class Section(val heading: String?, val text: String, val page: Int? = null)

data class ExtractedDocument(
    val title: String,
    val sections: List<Section>,
    val pageCount: Int = 0
) {
    val characterCount: Int get() = sections.sumOf { it.text.length }
}

/** One searchable piece of a document. [embeddingText] is what gets sent to the embedding model. */
data class TextChunk(
    val index: Int,
    val heading: String?,
    val page: Int?,
    val text: String,
    val embeddingText: String
)

class EmbeddedChunk(val chunk: TextChunk, val vector: FloatArray)

/** Everything the store needs to save one document. */
class IngestedDocument(
    val source: StoredSource,
    val title: String,
    val pageCount: Int,
    /** Pages read by on-phone OCR. Always 0 now that Gemini reads PDFs; documents added earlier keep their count. */
    val ocrPages: Int,
    val chunks: List<EmbeddedChunk>,
    val embeddingModel: String
)

/** A failure whose message is already written for the person who uploaded the file. */
class IngestException(
    val userMessage: String,
    cause: Throwable? = null,
    /** True when trying again later can work on its own: no internet, quota used up, a busy server. */
    val retryable: Boolean = false
) : Exception(userMessage, cause)

enum class IngestStage { COPYING, EXTRACTING, FORMATTING, CHUNKING, EMBEDDING }

/** [fraction] is 0..1 within the stage, or null when the stage has no measurable progress. */
data class IngestProgress(val stage: IngestStage, val fraction: Float? = null, val detail: String? = null)
