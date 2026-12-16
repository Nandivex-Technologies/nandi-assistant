package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.IngestedDocument
import com.nandi.assistant.knowledge.ingest.StoredSource
import com.nandi.assistant.knowledge.summary.DocumentSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the app keeps about documents, on the device only. All calls block briefly on local disk, so callers use
 * a background dispatcher.
 */
interface KnowledgeStore {
    /** Every document, oldest first, re-emitted whenever any of them changes. */
    val datasets: Flow<List<Dataset>>

    /** Goes up each time the set of searchable chunks changes, so caches built from the chunks know to rebuild. */
    val revision: StateFlow<Long>

    fun dataset(id: Long): Dataset?

    fun findBySha(sha256: String): Dataset?

    /** Takes over [source]'s file, moving it to permanent storage, and queues the document. Returns its id. */
    fun addPending(source: StoredSource): Long

    /** The saved original of a document, for indexing or re-indexing it. Null when the document or file is gone. */
    fun sourceOf(id: Long): StoredSource?

    /** The oldest document that still needs work, or null when the queue is empty. */
    fun nextPending(): Dataset?

    /**
     * Notes that a run on this document is starting and returns how many unfinished runs there are, this one included.
     * A run that ends cleanly (ready, failed, waiting, cancelled) clears the count, so only runs that killed the process
     * add up.
     */
    fun beginAttempt(id: Long): Int

    /** Clears the count for a run that was stopped on purpose. */
    fun clearAttempts(id: Long)

    fun markStage(id: Long, status: DatasetStatus, progress: Float, detail: String? = null)

    fun markFailed(id: Long, message: String)

    fun markWaiting(id: Long, message: String)

    /**
     * Replaces the document's chunks with [document]'s in one transaction and marks it ready. Returns false, saving
     * nothing, when the document was deleted while it was being prepared.
     */
    fun complete(id: Long, document: IngestedDocument): Boolean

    /** A ready document's chunks in reading order, with their vectors. Empty when the document is gone. */
    fun chunksForEdit(id: Long): List<EditableChunk>

    /**
     * Replaces the title and every chunk of a ready document in one transaction, after an edit. Returns false, saving
     * nothing, when the document was deleted meanwhile.
     */
    fun replaceChunks(id: Long, title: String, chunks: List<EmbeddedChunk>, embeddingModel: String): Boolean

    /** Puts a failed or finished document back in the queue. Its old chunks stay searchable until the new ones replace them. */
    fun requeue(id: Long)

    fun setEnabled(id: Long, enabled: Boolean)

    /** Removes the document, all its chunks and its saved file together. */
    fun delete(id: Long)

    /** Chunks of ready, enabled documents, for the keyword index. */
    fun searchableChunks(): List<StoredChunk>

    /** Titles of the given documents. */
    fun titlesOf(ids: Collection<Long>): Map<Long, String>

    /** The [limit] chunks of searchable documents closest to [vector], nearest first. */
    fun nearestChunks(vector: FloatArray, limit: Int): List<ScoredChunk>

    /** Searchable chunks by id, in no particular order. Ids that are gone or not searchable are left out. */
    fun chunksById(ids: Collection<Long>): List<StoredChunk>

    /** The chunks at the given (document id, chunk index) positions, for adding neighbours as context. */
    fun chunksAt(positions: Collection<Pair<Long, Int>>): List<StoredChunk>

    /** The start of a document's text and its section titles, in reading order, for describing it. Null when it is gone. */
    fun sampleOf(id: Long, maxChars: Int): DocumentSample?

    fun setSummary(id: Long, summary: String)

    /** Ready documents that have no summary yet, for example ones added before summaries existed. */
    fun missingSummaries(): List<Dataset>

    /** Ready documents whose vectors were not made with [modelId], oldest first. */
    fun outdatedDatasets(modelId: String): List<Long>

    /** Documents the assistant may currently answer from: ready and switched on. */
    fun searchableDatasets(): List<Dataset>
}
