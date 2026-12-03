package com.nandi.assistant.ui.admin

import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DatasetStatus
import java.util.Locale

/** The words the Documents tab uses for a document's state and size. */
object DatasetLabels {

    fun status(dataset: Dataset): String = when (dataset.status) {
        DatasetStatus.QUEUED -> "Waiting in line"
        DatasetStatus.EXTRACTING -> "Reading the file" + percent(dataset)
        DatasetStatus.EMBEDDING -> "Preparing for search" + percent(dataset)
        DatasetStatus.WAITING_FOR_NETWORK -> "Waiting for internet. It will continue by itself."
        DatasetStatus.READY ->
            if (dataset.enabled) "Ready, ${sections(dataset.chunkCount)}" else "Switched off, ${sections(dataset.chunkCount)}"
        DatasetStatus.FAILED -> dataset.error ?: "This document could not be prepared."
    }

    /** Heading of the block above the list while documents are being prepared. */
    fun working(status: DatasetStatus): String = when (status) {
        DatasetStatus.QUEUED -> "Queued"
        DatasetStatus.EMBEDDING -> "Getting the document ready"
        else -> "Reading your document"
    }

    /** Progress bar value, or null when there is nothing to show. */
    fun progress(dataset: Dataset): Float? = when (dataset.status) {
        DatasetStatus.EXTRACTING, DatasetStatus.EMBEDDING -> dataset.progress.coerceIn(0f, 1f)
        else -> null
    }

    fun details(dataset: Dataset): String = buildList {
        add(dataset.type.label)
        add(size(dataset.sizeBytes))
        if (dataset.pageCount > 0) add(if (dataset.pageCount == 1) "1 page" else "${dataset.pageCount} pages")
        if (dataset.ocrPages > 0) add("${dataset.ocrPages} read from images")
    }.joinToString(", ")

    fun sections(count: Int) = if (count == 1) "1 section" else "$count sections"

    fun size(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private fun percent(dataset: Dataset) =
        if (dataset.progress > 0f) " ${(dataset.progress * 100).toInt()}%" else ""
}
