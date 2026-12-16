package com.nandi.assistant.knowledge.store

import android.net.Uri
import com.nandi.assistant.knowledge.ingest.SourceStore
import com.nandi.assistant.knowledge.ingest.StoredSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Starts the background queue that turns stored documents into searchable chunks. */
interface IngestScheduler {
    /** Makes sure the queue runs. Safe to call any number of times. */
    fun schedule()
}

sealed interface AddResult {
    data class Added(val id: Long, val title: String) : AddResult

    /** The same file (by content) is already in the library. Nothing was added. */
    data class Duplicate(val existingTitle: String) : AddResult
}

/** The one place the screens go to add, remove, switch off or retry documents. */
@Singleton
class KnowledgeLibrary @Inject constructor(
    private val store: KnowledgeStore,
    private val sources: SourceStore,
    private val scheduler: IngestScheduler,
    private val reindexer: Reindexer
) {
    var io: CoroutineDispatcher = Dispatchers.IO

    val datasets: Flow<List<Dataset>> get() = store.datasets

    /** Copies a picked file and queues it. Throws [com.nandi.assistant.knowledge.ingest.IngestException] with a readable message. */
    suspend fun add(uri: Uri): AddResult = addStored(sources.copyIn(uri))

    internal suspend fun addStored(source: StoredSource): AddResult = withContext(io) {
        val existing = store.findBySha(source.sha256)
        if (existing != null) {
            sources.discard(source)
            return@withContext AddResult.Duplicate(existing.title)
        }
        val id = store.addPending(source)
        scheduler.schedule()
        AddResult.Added(id, source.displayName)
    }

    /** Runs the document through extraction and embedding again, for a failed one or a re-index. */
    suspend fun retry(id: Long) = withContext(io) {
        store.requeue(id)
        scheduler.schedule()
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = withContext(io) { store.setEnabled(id, enabled) }

    suspend fun delete(id: Long) = withContext(io) { store.delete(id) }

    /** Called at start-up: anything left half done by a closed app goes back to work. */
    suspend fun resume() = withContext(io) {
        if (store.nextPending() != null || store.missingSummaries().isNotEmpty() || reindexer.hasWork()) scheduler.schedule()
    }
}
