package com.nandi.assistant.knowledge.store

import android.content.Context
import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.summary.DocumentSample
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.IngestedDocument
import com.nandi.assistant.knowledge.ingest.StoredSource
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.Box
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** ObjectBox is the only copy of the knowledge base. Each public write is one transaction. */
@Singleton
class ObjectBoxKnowledgeStore internal constructor(
    private val boxStore: BoxStore,
    private val dataDir: File
) : KnowledgeStore {

    @Inject
    constructor(@ApplicationContext context: Context) : this(openShared(context), File(context.filesDir, "datasets"))

    private val datasetBox: Box<DatasetEntity> = boxStore.boxFor(DatasetEntity::class.java)
    private val chunkBox: Box<ChunkEntity> = boxStore.boxFor(ChunkEntity::class.java)
    private val revisionState = MutableStateFlow(0L)

    override val revision: StateFlow<Long> = revisionState

    override val datasets: Flow<List<Dataset>> = callbackFlow {
        val subscription = boxStore.subscribe(DatasetEntity::class.java).observer { trySend(Unit) }
        awaitClose { subscription.cancel() }
    }.conflate().map { datasetBox.all.sortedBy { it.id }.map { it.toDataset() } }.flowOn(Dispatchers.IO)

    override fun dataset(id: Long): Dataset? = datasetBox.get(id)?.toDataset()

    override fun findBySha(sha256: String): Dataset? =
        datasetBox.query(DatasetEntity_.sha256.equal(sha256)).build().use { it.findFirst() }?.toDataset()

    override fun addPending(source: StoredSource): Long {
        val id = datasetBox.put(
            DatasetEntity(
                sha256 = source.sha256, title = source.displayName, fileName = source.displayName,
                type = source.type.name, sizeBytes = source.sizeBytes, createdAt = System.currentTimeMillis()
            )
        )
        try {
            val target = originalFile(id).also { it.parentFile?.mkdirs() }
            if (!source.file.renameTo(target)) {
                source.file.copyTo(target, overwrite = true)
                source.file.delete()
            }
        } catch (e: Exception) {
            datasetBox.remove(id)
            throw IngestException("The file could not be saved on this device.", e)
        }
        return id
    }

    override fun sourceOf(id: Long): StoredSource? {
        val entity = datasetBox.get(id) ?: return null
        val file = originalFile(id).takeIf { it.isFile } ?: return null
        val type = DocumentType.entries.firstOrNull { it.name == entity.type } ?: return null
        return StoredSource(file, entity.fileName, type, entity.sizeBytes, entity.sha256)
    }

    override fun nextPending(): Dataset? =
        datasetBox.query(DatasetEntity_.status.oneOf(DatasetStatus.PENDING.map { it.name }.toTypedArray()))
            .order(DatasetEntity_.id).build().use { it.findFirst() }?.toDataset()

    override fun beginAttempt(id: Long): Int {
        var attempts = 0
        update(id) { it.attempts += 1; attempts = it.attempts }
        return attempts
    }

    override fun clearAttempts(id: Long) = update(id) { it.attempts = 0 }

    override fun markStage(id: Long, status: DatasetStatus, progress: Float, detail: String?) = update(id) {
        it.status = status.name
        it.progress = progress
        it.statusDetail = detail
        it.error = null
    }

    override fun markFailed(id: Long, message: String) = update(id) {
        it.status = DatasetStatus.FAILED.name
        it.attempts = 0
        it.error = message
        it.statusDetail = null
    }

    override fun markWaiting(id: Long, message: String) = update(id) {
        it.status = DatasetStatus.WAITING_FOR_NETWORK.name
        it.attempts = 0
        it.statusDetail = message
        it.error = null
    }

    override fun complete(id: Long, document: IngestedDocument): Boolean {
        val saved = boxStore.callInTx {
            val entity = datasetBox.get(id) ?: return@callInTx false
            removeChunks(id)
            chunkBox.put(document.chunks.map { embedded ->
                ChunkEntity(
                    datasetId = id, chunkIndex = embedded.chunk.index, heading = embedded.chunk.heading,
                    page = embedded.chunk.page, text = embedded.chunk.text,
                    embeddingModel = document.embeddingModel, embedding = embedded.vector
                )
            })
            entity.title = document.title.ifBlank { entity.fileName }
            entity.pageCount = document.pageCount
            entity.ocrPages = document.ocrPages
            entity.chunkCount = document.chunks.size
            entity.embeddingModel = document.embeddingModel
            entity.status = DatasetStatus.READY.name
            entity.attempts = 0
            entity.progress = 1f
            entity.statusDetail = null
            entity.error = null
            datasetBox.put(entity)
            true
        }
        if (saved) revisionState.value++
        return saved
    }

    override fun chunksForEdit(id: Long): List<EditableChunk> =
        chunkBox.query(ChunkEntity_.datasetId.equal(id)).order(ChunkEntity_.chunkIndex).build().use { query ->
            query.find().map { EditableChunk(it.chunkIndex, it.heading, it.page, it.text, it.embeddingModel, it.embedding) }
        }

    override fun replaceChunks(id: Long, title: String, chunks: List<EmbeddedChunk>, embeddingModel: String): Boolean {
        val saved = boxStore.callInTx {
            val entity = datasetBox.get(id) ?: return@callInTx false
            removeChunks(id)
            chunkBox.put(chunks.map { embedded ->
                ChunkEntity(
                    datasetId = id, chunkIndex = embedded.chunk.index, heading = embedded.chunk.heading,
                    page = embedded.chunk.page, text = embedded.chunk.text,
                    embeddingModel = embeddingModel, embedding = embedded.vector
                )
            })
            entity.title = title
            entity.chunkCount = chunks.size
            entity.embeddingModel = embeddingModel
            datasetBox.put(entity)
            true
        }
        if (saved) revisionState.value++
        return saved
    }

    override fun requeue(id: Long) = update(id) {
        it.status = DatasetStatus.QUEUED.name
        it.attempts = 0
        it.progress = 0f
        it.statusDetail = null
        it.error = null
    }

    override fun setEnabled(id: Long, enabled: Boolean) {
        update(id) { it.enabled = enabled }
        revisionState.value++
    }

    override fun delete(id: Long) {
        boxStore.runInTx {
            removeChunks(id)
            datasetBox.remove(id)
        }
        File(dataDir, id.toString()).deleteRecursively()
        revisionState.value++
    }

    override fun searchableChunks(): List<StoredChunk> {
        val enabledIds = searchableDatasetIds()
        if (enabledIds.isEmpty()) return emptyList()
        return chunkBox.query(ChunkEntity_.datasetId.oneOf(enabledIds)).build().use { query ->
            query.find().map { it.toStored() }
        }
    }

    override fun titlesOf(ids: Collection<Long>): Map<Long, String> =
        ids.distinct().mapNotNull { id -> datasetBox.get(id)?.let { id to it.title } }.toMap()

    override fun nearestChunks(vector: FloatArray, limit: Int): List<ScoredChunk> {
        val enabledIds = searchableDatasetIds()
        if (enabledIds.isEmpty() || limit <= 0) return emptyList()
        val condition = ChunkEntity_.embedding.nearestNeighbors(vector, limit)
            .and(ChunkEntity_.datasetId.oneOf(enabledIds))
        return chunkBox.query(condition).build().use { query ->
            query.findWithScores().map { ScoredChunk(it.get().toStored(), it.score, it.get().embeddingModel) }
                .sortedBy { it.distance }
        }
    }

    override fun chunksById(ids: Collection<Long>): List<StoredChunk> {
        if (ids.isEmpty()) return emptyList()
        val enabled = searchableDatasetIds().toSet()
        return chunkBox.get(ids.toList()).filterNotNull().filter { it.datasetId in enabled }.map { it.toStored() }
    }

    override fun chunksAt(positions: Collection<Pair<Long, Int>>): List<StoredChunk> =
        positions.groupBy({ it.first }, { it.second }).flatMap { (datasetId, indexes) ->
            chunkBox.query(
                ChunkEntity_.datasetId.equal(datasetId).and(ChunkEntity_.chunkIndex.oneOf(indexes.toIntArray()))
            ).build().use { query -> query.find().map { it.toStored() } }
        }

    override fun sampleOf(id: Long, maxChars: Int): DocumentSample? {
        val entity = datasetBox.get(id) ?: return null
        val chunks = chunkBox.query(ChunkEntity_.datasetId.equal(id)).order(ChunkEntity_.chunkIndex).build()
            .use { it.find() }
        val text = StringBuilder()
        for (chunk in chunks) {
            if (text.length >= maxChars) break
            text.append(chunk.text).append("\n")
        }
        val headings = chunks.mapNotNull { it.heading }.distinct().take(30)
        return DocumentSample(entity.title, headings, text.take(maxChars).toString())
    }

    override fun setSummary(id: Long, summary: String) = update(id) { it.summary = summary }

    override fun missingSummaries(): List<Dataset> =
        datasetBox.all.filter { it.status == DatasetStatus.READY.name && it.summary.isNullOrBlank() }.sortedBy { it.id }.map { it.toDataset() }

    override fun outdatedDatasets(modelId: String): List<Long> =
        datasetBox.all.filter { it.status == DatasetStatus.READY.name && it.embeddingModel != modelId }
            .map { it.id }.sorted()

    override fun searchableDatasets(): List<Dataset> =
        datasetBox.all.filter { it.enabled && it.status == DatasetStatus.READY.name }.sortedBy { it.id }.map { it.toDataset() }

    private fun searchableDatasetIds(): LongArray =
        datasetBox.all.filter { it.enabled && it.status == DatasetStatus.READY.name }.map { it.id }.toLongArray()

    private fun ChunkEntity.toStored() = StoredChunk(id, datasetId, chunkIndex, heading, page, text)

    private fun originalFile(id: Long) = File(File(dataDir, id.toString()), "original")

    private fun removeChunks(datasetId: Long) {
        chunkBox.query(ChunkEntity_.datasetId.equal(datasetId)).build().use { it.remove() }
    }

    /** Reads, changes and writes one dataset in a transaction. Does nothing when it was deleted meanwhile. */
    private fun update(id: Long, change: (DatasetEntity) -> Unit) {
        boxStore.runInTx {
            val entity = datasetBox.get(id) ?: return@runInTx
            change(entity)
            datasetBox.put(entity)
        }
    }

    private fun DatasetEntity.toDataset() = Dataset(
        id = id, title = title, fileName = fileName,
        type = DocumentType.entries.firstOrNull { it.name == type } ?: DocumentType.TEXT,
        sizeBytes = sizeBytes, pageCount = pageCount, ocrPages = ocrPages, chunkCount = chunkCount,
        status = DatasetStatus.parse(status), statusDetail = statusDetail, progress = progress, error = error,
        summary = summary, enabled = enabled, sha256 = sha256, createdAt = createdAt
    )

    companion object {
        private var shared: BoxStore? = null

        /** One store per process. ObjectBox refuses a second open store on the same directory. */
        @Synchronized
        internal fun openShared(context: Context): BoxStore =
            shared?.takeUnless { it.isClosed } ?: MyObjectBox.builder()
                .androidContext(context.applicationContext)
                .name("nandi-knowledge")
                .build()
                .also { shared = it }
    }
}
