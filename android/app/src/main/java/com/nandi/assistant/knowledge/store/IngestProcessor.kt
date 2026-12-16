package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.IngestProgress
import com.nandi.assistant.knowledge.ingest.IngestStage
import com.nandi.assistant.knowledge.summary.DatasetSummarizer
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Works through the queue in the store, one document at a time, until nothing is pending. Every state change is written
 * to the store, so a process that dies half way simply finds the document still pending and starts it again.
 */
class IngestProcessor @Inject constructor(
    private val store: KnowledgeStore,
    private val ingestor: DocumentIngestor,
    private val summarizer: DatasetSummarizer,
    private val reindexer: Reindexer
) {
    enum class Outcome {
        /** The queue is empty. */
        DRAINED,

        /** A document hit a temporary problem. It is waiting, and the queue should be run again later. */
        RETRY_LATER
    }

    /** [onDocument] is called as each document starts, for the foreground notification. */
    suspend fun drain(onDocument: suspend (Dataset) -> Unit = {}): Outcome {
        var described = false
        while (true) {
            val next = store.nextPending()
            if (next == null) {
                if (!described) describeMissing()
                described = true
                // One at a time, so a document added meanwhile goes first.
                if (reindexer.step()) continue
                return Outcome.DRAINED
            }
            described = false
            onDocument(next)
            if (!process(next)) return Outcome.RETRY_LATER
        }
    }

    /** Gives a summary to ready documents that have none, so the assistant knows about them too. */
    private suspend fun describeMissing() {
        for (dataset in store.missingSummaries()) DocumentDescriber.describe(store, summarizer, dataset.id)
    }

    /** Returns false when the document must wait for a better moment and the queue should pause. */
    private suspend fun process(dataset: Dataset): Boolean {
        // A file that keeps killing the app (for example by running it out of memory) would otherwise be picked up again
        // at every start. Runs that never ended add up, and after a few the document is given up on.
        if (store.beginAttempt(dataset.id) > MAX_ATTEMPTS) {
            store.markFailed(dataset.id, "The app stopped while reading this file, more than once. Try a smaller file.")
            return true
        }
        val source = store.sourceOf(dataset.id)
        if (source == null) {
            store.markFailed(dataset.id, "The saved copy of this file is missing. Add the document again.")
            return true
        }
        try {
            store.markStage(dataset.id, DatasetStatus.EXTRACTING, 0f)
            val prepared = ingestor.prepare(source, progressWriter(dataset.id))
            store.markStage(dataset.id, DatasetStatus.EMBEDDING, 0f)
            val document = ingestor.embed(prepared, progressWriter(dataset.id))
            // Returns false when the document was deleted while it was being prepared, so there is nothing to keep.
            if (store.complete(dataset.id, document)) DocumentDescriber.describe(store, summarizer, dataset.id)
        } catch (e: CancellationException) {
            store.clearAttempts(dataset.id)
            throw e
        } catch (e: IngestException) {
            if (e.retryable) {
                store.markWaiting(dataset.id, e.userMessage)
                return false
            }
            store.markFailed(dataset.id, e.userMessage)
        } catch (e: Exception) {
            store.markFailed(dataset.id, "The document could not be prepared. Please try again.")
        }
        return true
    }

    /** Writes progress to the store, but only when it moved enough to matter. */
    private fun progressWriter(id: Long): (IngestProgress) -> Unit {
        var lastStage: IngestStage? = null
        var lastWritten = -1f
        return { progress ->
            val fraction = progress.fraction ?: 0f
            val stageChanged = progress.stage != lastStage
            if (stageChanged || fraction - lastWritten >= MIN_PROGRESS_STEP) {
                lastStage = progress.stage
                lastWritten = fraction
                val status = if (progress.stage == IngestStage.EMBEDDING) DatasetStatus.EMBEDDING else DatasetStatus.EXTRACTING
                store.markStage(id, status, fraction, progress.detail)
            }
        }
    }

    private companion object {
        const val MIN_PROGRESS_STEP = 0.02f
        const val MAX_ATTEMPTS = 3
    }
}
