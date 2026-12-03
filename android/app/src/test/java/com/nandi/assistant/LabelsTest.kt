package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.ui.admin.DatasetLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelsTest {

    private fun dataset(
        status: DatasetStatus,
        progress: Float = 0f,
        enabled: Boolean = true,
        error: String? = null,
        chunks: Int = 12
    ) = Dataset(
        id = 1, title = "Leave Policy", fileName = "leave.pdf", type = DocumentType.PDF, sizeBytes = 2_411_724,
        pageCount = 14, ocrPages = 0, chunkCount = chunks, status = status, statusDetail = null, progress = progress,
        error = error, summary = null, enabled = enabled, sha256 = "x", createdAt = 0
    )

    @Test fun everyStateHasPlainWords() {
        assertEquals("Waiting in line", DatasetLabels.status(dataset(DatasetStatus.QUEUED)))
        assertEquals("Reading the file", DatasetLabels.status(dataset(DatasetStatus.EXTRACTING)))
        assertEquals("Preparing for search 40%", DatasetLabels.status(dataset(DatasetStatus.EMBEDDING, progress = 0.4f)))
        assertTrue(DatasetLabels.status(dataset(DatasetStatus.WAITING_FOR_NETWORK)).startsWith("Waiting for internet"))
        assertEquals("Ready, 12 sections", DatasetLabels.status(dataset(DatasetStatus.READY)))
        assertEquals("Switched off, 12 sections", DatasetLabels.status(dataset(DatasetStatus.READY, enabled = false)))
        assertEquals("Bad key", DatasetLabels.status(dataset(DatasetStatus.FAILED, error = "Bad key")))
    }

    @Test fun aFailedDocumentWithoutAMessageStillSaysSomething() {
        assertTrue(DatasetLabels.status(dataset(DatasetStatus.FAILED)).isNotBlank())
    }

    @Test fun aQueuedDocumentIsNotCalledBeingRead() {
        assertEquals("Queued", DatasetLabels.working(DatasetStatus.QUEUED))
        assertEquals("Reading your document", DatasetLabels.working(DatasetStatus.EXTRACTING))
        assertEquals("Getting the document ready", DatasetLabels.working(DatasetStatus.EMBEDDING))
    }

    @Test fun progressShowsOnlyWhileWorking() {
        assertEquals(0.4f, DatasetLabels.progress(dataset(DatasetStatus.EMBEDDING, progress = 0.4f))!!, 0.001f)
        assertNull(DatasetLabels.progress(dataset(DatasetStatus.READY)))
        assertNull(DatasetLabels.progress(dataset(DatasetStatus.FAILED)))
        assertEquals(1f, DatasetLabels.progress(dataset(DatasetStatus.EMBEDDING, progress = 3f))!!, 0.001f)
    }

    @Test fun sizesAndDetailsAreReadable() {
        assertEquals("512 B", DatasetLabels.size(512))
        assertEquals("43 KB", DatasetLabels.size(44_508))
        assertEquals("2.3 MB", DatasetLabels.size(2_411_724))
        assertEquals("PDF, 2.3 MB, 14 pages", DatasetLabels.details(dataset(DatasetStatus.READY)))
        assertEquals("1 section", DatasetLabels.sections(1))
    }
}
