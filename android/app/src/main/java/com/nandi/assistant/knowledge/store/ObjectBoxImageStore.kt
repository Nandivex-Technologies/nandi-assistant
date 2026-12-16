package com.nandi.assistant.knowledge.store

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.Box
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Pictures share the knowledge base's ObjectBox store. Each public write is one transaction. */
@Singleton
class ObjectBoxImageStore internal constructor(
    private val boxStore: BoxStore,
    private val imageDir: File
) : ImageStore {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(ObjectBoxKnowledgeStore.openShared(context), File(context.filesDir, "images"))

    private val box: Box<ImageEntity> = boxStore.boxFor(ImageEntity::class.java)

    override val images: Flow<List<LibraryImage>> = callbackFlow {
        val subscription = boxStore.subscribe(ImageEntity::class.java).observer { trySend(Unit) }
        awaitClose { subscription.cancel() }
    }.conflate().map { box.all.sortedBy { it.id }.map { it.toImage() } }.flowOn(Dispatchers.IO)

    override fun findBySha(sha256: String): LibraryImage? =
        box.query(ImageEntity_.sha256.equal(sha256)).build().use { it.findFirst() }?.toImage()

    override fun add(
        title: String, description: String, sha256: String, jpeg: ByteArray,
        embeddingModel: String, vector: FloatArray?
    ): Long {
        val id = box.put(
            ImageEntity(
                sha256 = sha256, title = title, description = description, sizeBytes = jpeg.size.toLong(),
                embeddingModel = embeddingModel, createdAt = System.currentTimeMillis(), embedding = vector
            )
        )
        try {
            fileOf(id).also { it.parentFile?.mkdirs() }.writeBytes(jpeg)
        } catch (e: Exception) {
            box.remove(id)
            fileOf(id).delete()
            throw e
        }
        return id
    }

    override fun update(id: Long, title: String, description: String, embeddingModel: String, vector: FloatArray?) {
        boxStore.runInTx {
            val entity = box.get(id) ?: return@runInTx
            entity.title = title
            entity.description = description
            entity.embeddingModel = embeddingModel
            entity.embedding = vector
            box.put(entity)
        }
    }

    override fun setEnabled(id: Long, enabled: Boolean) {
        boxStore.runInTx {
            val entity = box.get(id) ?: return@runInTx
            entity.enabled = enabled
            box.put(entity)
        }
    }

    override fun delete(id: Long) {
        box.remove(id)
        fileOf(id).delete()
    }

    override fun searchable(): List<LibraryImage> =
        box.query(ImageEntity_.enabled.equal(true)).order(ImageEntity_.id).build().use { it.find() }
            .filter { fileOf(it.id).isFile }.map { it.toImage() }

    override fun nearest(vector: FloatArray, limit: Int): List<ScoredImage> {
        if (limit <= 0) return emptyList()
        val condition = ImageEntity_.embedding.nearestNeighbors(vector, limit).and(ImageEntity_.enabled.equal(true))
        return box.query(condition).build().use { query ->
            query.findWithScores().filter { fileOf(it.get().id).isFile }
                .map { ScoredImage(it.get().toImage(), it.score, it.get().embeddingModel) }
                .sortedBy { it.distance }
        }
    }

    override fun outdated(modelId: String): List<LibraryImage> =
        box.all.filter { it.embeddingModel != modelId }.sortedBy { it.id }.map { it.toImage() }

    override fun fileOf(id: Long) = File(imageDir, "$id.jpg")

    private fun ImageEntity.toImage() = LibraryImage(
        id = id, title = title, description = description, sizeBytes = sizeBytes, enabled = enabled,
        sha256 = sha256, createdAt = createdAt, embedded = embedding != null
    )
}
