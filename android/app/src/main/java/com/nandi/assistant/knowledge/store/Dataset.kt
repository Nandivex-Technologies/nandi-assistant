package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.ingest.DocumentType

enum class DatasetStatus {
    QUEUED, EXTRACTING, EMBEDDING,

    /** Embedding could not reach the service (no internet, quota, server trouble). The queue retries on its own. */
    WAITING_FOR_NETWORK,
    READY, FAILED;

    /** True while the document still needs work from the ingest queue. */
    val isPending: Boolean get() = this != READY && this != FAILED

    companion object {
        val PENDING: List<DatasetStatus> = entries.filter { it.isPending }

        fun parse(name: String): DatasetStatus = entries.firstOrNull { it.name == name } ?: FAILED
    }
}

/** What the rest of the app sees of a document. The ObjectBox entity does not leave this package. */
data class Dataset(
    val id: Long,
    val title: String,
    val fileName: String,
    val type: DocumentType,
    val sizeBytes: Long,
    val pageCount: Int,
    val ocrPages: Int,
    val chunkCount: Int,
    val status: DatasetStatus,
    val statusDetail: String?,
    val progress: Float,
    val error: String?,
    val summary: String?,
    val enabled: Boolean,
    val sha256: String,
    val createdAt: Long
)

/** A chunk as the keyword index and search code read it, without the vector. */
data class StoredChunk(
    val id: Long,
    val datasetId: Long,
    val index: Int,
    val heading: String?,
    val page: Int?,
    val text: String
)

/** A chunk with its vector, as the edit screen reads it. A chunk whose text is unchanged keeps its vector. */
class EditableChunk(
    val index: Int,
    val heading: String?,
    val page: Int?,
    val text: String,
    val embeddingModel: String,
    val vector: FloatArray?
)

/** A chunk found by vector search. [distance] is cosine distance: 0 is identical, larger is further away. */
data class ScoredChunk(val chunk: StoredChunk, val distance: Double, val embeddingModel: String)
