package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.embedding.GeminiEmbedder
import io.objectbox.annotation.Entity
import io.objectbox.annotation.HnswIndex
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index
import io.objectbox.annotation.VectorDistanceType

/** One uploaded document. Its chunks live in [ChunkEntity] and are removed together with it. */
@Entity
data class DatasetEntity(
    @Id var id: Long = 0,
    @Index var sha256: String = "",
    var title: String = "",
    var fileName: String = "",
    var type: String = "",
    var sizeBytes: Long = 0,
    var pageCount: Int = 0,
    var ocrPages: Int = 0,
    var chunkCount: Int = 0,
    var status: String = DatasetStatus.QUEUED.name,
    var statusDetail: String? = null,
    var progress: Float = 0f,
    var error: String? = null,
    var summary: String? = null,
    var enabled: Boolean = true,
    var embeddingModel: String = "",
    var createdAt: Long = 0,
    /** Runs that started on this document and have not ended cleanly. Still above zero after a crash. */
    var attempts: Int = 0
)

/** One searchable piece of a document, with its vector in an HNSW index. */
@Entity
data class ChunkEntity(
    @Id var id: Long = 0,
    @Index var datasetId: Long = 0,
    var chunkIndex: Int = 0,
    var heading: String? = null,
    var page: Int? = null,
    var text: String = "",
    var embeddingModel: String = "",
    @HnswIndex(dimensions = GeminiEmbedder.DIMENSIONS.toLong(), distanceType = VectorDistanceType.COSINE)
    var embedding: FloatArray? = null
)

/** One picture the assistant can show. The file lives in the images folder, only its description is embedded. */
@Entity
data class ImageEntity(
    @Id var id: Long = 0,
    @Index var sha256: String = "",
    var title: String = "",
    var description: String = "",
    var sizeBytes: Long = 0,
    var enabled: Boolean = true,
    var embeddingModel: String = "",
    var createdAt: Long = 0,
    @HnswIndex(dimensions = GeminiEmbedder.DIMENSIONS.toLong(), distanceType = VectorDistanceType.COSINE)
    var embedding: FloatArray? = null
)

/** The single row of prompt settings. [personaOverride] replaces the generated persona line when the admin wrote one. */
@Entity
data class PromptStateEntity(
    @Id(assignable = true) var id: Long = 1,
    var personaOverride: String? = null,
    var currentHash: String = "",
    var version: Int = 0,
    var updatedAt: Long = 0
)

/** One saved system prompt, newest kept last 10, so an admin can see what changed and go back. */
@Entity
data class PromptVersionEntity(
    @Id var id: Long = 0,
    var version: Int = 0,
    var text: String = "",
    var reason: String = "",
    var createdAt: Long = 0
)
