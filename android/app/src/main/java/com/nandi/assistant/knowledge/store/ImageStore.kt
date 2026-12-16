package com.nandi.assistant.knowledge.store

import kotlinx.coroutines.flow.Flow
import java.io.File

/** What the rest of the app sees of a picture. The ObjectBox entity does not leave this package. */
data class LibraryImage(
    val id: Long,
    val title: String,
    val description: String,
    val sizeBytes: Long,
    val enabled: Boolean,
    val sha256: String,
    val createdAt: Long,
    /** False when the description could not be embedded yet, so only keyword matching can find it. */
    val embedded: Boolean
)

/** A picture found by vector search. [distance] is cosine distance: 0 is identical, larger is further away. */
data class ScoredImage(val image: LibraryImage, val distance: Double, val embeddingModel: String)

/** The pictures the admin added, on the device only. Calls block briefly on local disk, so use a background dispatcher. */
interface ImageStore {
    /** Every picture, oldest first, re-emitted whenever any of them changes. */
    val images: Flow<List<LibraryImage>>

    fun findBySha(sha256: String): LibraryImage?

    /** Saves the picture row and its [jpeg] bytes together. Returns its id, or throws and leaves nothing behind. */
    fun add(
        title: String, description: String, sha256: String, jpeg: ByteArray,
        embeddingModel: String, vector: FloatArray?
    ): Long

    /** Changes the text of a picture. A null [vector] keeps no vector, so the caller passes the old one only if the text is unchanged. */
    fun update(id: Long, title: String, description: String, embeddingModel: String, vector: FloatArray?)

    fun setEnabled(id: Long, enabled: Boolean)

    /** Removes the row and the file together. */
    fun delete(id: Long)

    /** Pictures the assistant may currently show: switched on and with their file still there. */
    fun searchable(): List<LibraryImage>

    /** The [limit] enabled pictures closest to [vector], nearest first. */
    fun nearest(vector: FloatArray, limit: Int): List<ScoredImage>

    /** Pictures whose description was not embedded with [modelId], oldest first. */
    fun outdated(modelId: String): List<LibraryImage>

    fun fileOf(id: Long): File
}
