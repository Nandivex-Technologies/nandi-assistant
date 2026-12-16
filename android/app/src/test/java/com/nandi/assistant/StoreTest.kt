package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.embedding.EmbeddingHttpException
import com.nandi.assistant.knowledge.embedding.EmbeddingNotConfiguredException
import com.nandi.assistant.knowledge.embedding.EmbeddingRetriesExhaustedException
import com.nandi.assistant.knowledge.ingest.DocumentExtractor
import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.ExtractedDocument
import com.nandi.assistant.knowledge.ingest.IngestErrors
import com.nandi.assistant.knowledge.ingest.IngestedDocument
import com.nandi.assistant.knowledge.ingest.Section
import com.nandi.assistant.knowledge.ingest.SourceStore
import com.nandi.assistant.knowledge.ingest.StoredSource
import com.nandi.assistant.knowledge.ingest.TextChunk
import com.nandi.assistant.knowledge.search.Bm25Index
import com.nandi.assistant.knowledge.search.IndexedText
import com.nandi.assistant.knowledge.store.AddResult
import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.knowledge.store.IngestProcessor
import com.nandi.assistant.knowledge.store.IngestScheduler
import com.nandi.assistant.knowledge.store.KnowledgeLibrary
import com.nandi.assistant.knowledge.store.MyObjectBox
import com.nandi.assistant.knowledge.store.ObjectBoxImageStore
import com.nandi.assistant.knowledge.store.Reindexer
import com.nandi.assistant.knowledge.store.ObjectBoxKnowledgeStore
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class StoreTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var box: BoxStore
    private lateinit var dataDir: File
    private lateinit var dbDir: File
    private lateinit var store: ObjectBoxKnowledgeStore
    private var counter = 0

    @Before fun open() {
        dbDir = temporary.newFolder("db")
        box = MyObjectBox.builder().directory(dbDir).build()
        dataDir = temporary.newFolder("datasets")
        store = ObjectBoxKnowledgeStore(box, dataDir)
    }

    @After fun close() {
        box.close()
    }

    private fun source(name: String = "policy.pdf", sha: String = "sha-${counter++}"): StoredSource {
        val file = temporary.newFile("incoming-$sha")
        file.writeText("original bytes of $name")
        return StoredSource(file, name, DocumentType.TEXT, file.length(), sha)
    }

    private fun vector(axis: Int) = FloatArray(768).also { it[axis] = 1f }

    private fun document(source: StoredSource, vararg texts: String) = IngestedDocument(
        source, "Policy", pageCount = 3, ocrPages = 1,
        chunks = texts.mapIndexed { i, text ->
            EmbeddedChunk(TextChunk(i, "Heading $i", i + 1, text, text), vector(i))
        },
        embeddingModel = "test-model"
    )

    // ---- store ----

    @Test fun addingMovesTheFileIntoPermanentStorageAndQueuesIt() {
        val src = source()
        val id = store.addPending(src)
        assertFalse(src.file.exists())
        val saved = store.sourceOf(id)
        assertNotNull(saved)
        assertEquals("original bytes of policy.pdf", saved!!.file.readText())
        assertEquals(DatasetStatus.QUEUED, store.dataset(id)!!.status)
        assertEquals(id, store.nextPending()!!.id)
    }

    @Test fun completeSavesChunksAndMarksReady() {
        val id = store.addPending(source())
        val saved = store.complete(id, document(store.sourceOf(id)!!, "first chunk", "second chunk"))
        assertTrue(saved)
        val dataset = store.dataset(id)!!
        assertEquals(DatasetStatus.READY, dataset.status)
        assertEquals(2, dataset.chunkCount)
        assertEquals(3, dataset.pageCount)
        assertEquals("Policy", dataset.title)
        assertNull(store.nextPending())
        assertEquals(listOf("first chunk", "second chunk"), store.searchableChunks().sortedBy { it.index }.map { it.text })
    }

    @Test fun completeAgainReplacesTheOldChunksInsteadOfAddingToThem() {
        val id = store.addPending(source())
        store.complete(id, document(store.sourceOf(id)!!, "old one", "old two", "old three"))
        store.complete(id, document(store.sourceOf(id)!!, "new one"))
        assertEquals(listOf("new one"), store.searchableChunks().map { it.text })
        assertEquals(1, store.dataset(id)!!.chunkCount)
    }

    @Test fun completingADeletedDocumentSavesNothing() {
        val id = store.addPending(source())
        val prepared = document(store.sourceOf(id)!!, "late chunk")
        store.delete(id)
        assertFalse(store.complete(id, prepared))
        assertTrue(store.searchableChunks().isEmpty())
        assertNull(store.dataset(id))
    }

    @Test fun deleteRemovesTheDocumentItsChunksAndItsFile() {
        val keep = store.addPending(source("keep.pdf"))
        val drop = store.addPending(source("drop.pdf"))
        store.complete(keep, document(store.sourceOf(keep)!!, "kept text"))
        store.complete(drop, document(store.sourceOf(drop)!!, "dropped text", "more dropped text"))
        val dropFile = store.sourceOf(drop)!!.file

        store.delete(drop)

        assertNull(store.dataset(drop))
        assertFalse(dropFile.exists())
        assertFalse(dropFile.parentFile!!.exists())
        assertEquals(listOf("kept text"), store.searchableChunks().map { it.text })
        assertEquals(1, box.boxFor(com.nandi.assistant.knowledge.store.ChunkEntity::class.java).count())
    }

    @Test fun disabledDocumentsAreNotSearchable() {
        val id = store.addPending(source())
        store.complete(id, document(store.sourceOf(id)!!, "some text"))
        store.setEnabled(id, false)
        assertTrue(store.searchableChunks().isEmpty())
        store.setEnabled(id, true)
        assertEquals(1, store.searchableChunks().size)
    }

    @Test fun documentsStillBeingPreparedAreNotSearchable() {
        val id = store.addPending(source())
        store.markStage(id, DatasetStatus.EMBEDDING, 0.5f, "half done")
        assertTrue(store.searchableChunks().isEmpty())
        assertEquals(id, store.nextPending()!!.id)
    }

    @Test fun revisionChangesWhenSearchableChunksChange() {
        val id = store.addPending(source())
        val start = store.revision.value
        store.complete(id, document(store.sourceOf(id)!!, "text"))
        val afterComplete = store.revision.value
        store.setEnabled(id, false)
        val afterToggle = store.revision.value
        store.delete(id)
        assertTrue(afterComplete > start)
        assertTrue(afterToggle > afterComplete)
        assertTrue(store.revision.value > afterToggle)
    }

    @Test fun duplicateContentIsFoundBySha() {
        val id = store.addPending(source(sha = "same-content"))
        assertEquals(id, store.findBySha("same-content")!!.id)
        assertNull(store.findBySha("other"))
    }

    @Test fun failureAndRequeueMoveTheStatus() {
        val id = store.addPending(source())
        store.markFailed(id, "Bad file")
        assertEquals(DatasetStatus.FAILED, store.dataset(id)!!.status)
        assertEquals("Bad file", store.dataset(id)!!.error)
        assertNull(store.nextPending())
        store.requeue(id)
        assertEquals(DatasetStatus.QUEUED, store.dataset(id)!!.status)
        assertNull(store.dataset(id)!!.error)
        assertEquals(id, store.nextPending()!!.id)
    }

    @Test fun dataSurvivesReopeningTheDatabase() {
        val id = store.addPending(source())
        store.complete(id, document(store.sourceOf(id)!!, "persisted text"))
        box.close()
        box = MyObjectBox.builder().directory(dbDir).build()
        store = ObjectBoxKnowledgeStore(box, dataDir)
        assertEquals(DatasetStatus.READY, store.dataset(id)!!.status)
        assertEquals(listOf("persisted text"), store.searchableChunks().map { it.text })
    }

    @Test fun nearestNeighbourSearchUsesTheStoredVectors() {
        val id = store.addPending(source())
        store.complete(id, document(store.sourceOf(id)!!, "axis zero", "axis one", "axis two"))
        val chunks = box.boxFor(com.nandi.assistant.knowledge.store.ChunkEntity::class.java)
        val query = chunks.query(
            com.nandi.assistant.knowledge.store.ChunkEntity_.embedding.nearestNeighbors(vector(1), 1)
        ).build()
        val best = query.use { it.find() }.single()
        assertEquals("axis one", best.text)
    }

    // ---- processor ----

    private class FakeExtractor(var failWith: Exception? = null) : DocumentExtractor {
        override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit): ExtractedDocument {
            failWith?.let { throw it }
            return ExtractedDocument(
                "Extracted ${source.displayName}",
                listOf(Section("Intro", "Employees get twenty four days of paid leave every year. ".repeat(3), 1)),
                pageCount = 1
            )
        }
    }

    private class FakeEmbedder(var failWith: Exception? = null) : Embedder {
        override val modelId = "fake-model"
        override val dimensions = 768
        var calls = 0
        override suspend fun embedDocuments(texts: List<String>): List<FloatArray> {
            calls++
            failWith?.let { throw it }
            return texts.map { FloatArray(768).also { v -> v[0] = 1f } }
        }
        override suspend fun embedQuery(text: String) = FloatArray(768)
    }

    private val summarizer = object : com.nandi.assistant.knowledge.summary.DatasetSummarizer {
        override suspend fun summarize(sample: com.nandi.assistant.knowledge.summary.DocumentSample) =
            "Summary of ${sample.title}."
    }

    private fun processor(extractor: DocumentExtractor, embedder: Embedder) =
        IngestProcessor(
            store, DocumentIngestor(extractor, embedder, NoDatasetFormatter), summarizer,
            Reindexer(store, images(), embedder)
        )

    private fun images() = ObjectBoxImageStore(box, temporary.newFolder())

    @Test fun oldVectorsAreRemadeFromSavedTextAndStaySearchableUntilThen() = runBlocking {
        val id = store.addPending(source("a.pdf"))
        val old = object : Embedder by FakeEmbedder() { override val modelId = "old-model" }
        processor(FakeExtractor(), old).drain()
        val textBefore = store.chunksForEdit(id).map { it.text }

        val failing = FakeEmbedder(failWith = IOException("offline"))
        assertEquals(IngestProcessor.Outcome.DRAINED, processor(FakeExtractor(), failing).drain())
        assertEquals("old-model", store.chunksForEdit(id).first().embeddingModel)

        processor(FakeExtractor(), FakeEmbedder()).drain()
        assertEquals("fake-model", store.chunksForEdit(id).first().embeddingModel)
        assertEquals(textBefore, store.chunksForEdit(id).map { it.text })
        assertTrue(store.outdatedDatasets("fake-model").isEmpty())
    }

    @Test fun aDocumentThatKeepsKillingTheAppIsFailedInsteadOfRetriedForever() = runBlocking {
        val id = store.addPending(source("big.pdf"))
        repeat(3) { store.beginAttempt(id) } // three earlier runs that never ended

        val outcome = processor(FakeExtractor(), FakeEmbedder()).drain()

        assertEquals(IngestProcessor.Outcome.DRAINED, outcome)
        assertEquals(DatasetStatus.FAILED, store.dataset(id)!!.status)
    }

    @Test fun runsThatEndedCleanlyDoNotCountAsCrashes() = runBlocking {
        val id = store.addPending(source("a.pdf"))
        store.beginAttempt(id)
        store.beginAttempt(id)
        store.markWaiting(id, "offline")
        assertEquals(1, store.beginAttempt(id))
        store.clearAttempts(id)
        assertEquals(1, store.beginAttempt(id))
        store.requeue(id)
        assertEquals(1, store.beginAttempt(id))
    }

    @Test fun processorTurnsQueuedDocumentsIntoReadyOnes() = runBlocking {
        val a = store.addPending(source("a.pdf"))
        val b = store.addPending(source("b.pdf"))
        val seen = mutableListOf<Long>()

        val outcome = processor(FakeExtractor(), FakeEmbedder()).drain { seen += it.id }

        assertEquals(IngestProcessor.Outcome.DRAINED, outcome)
        assertEquals(listOf(a, b), seen)
        assertEquals(DatasetStatus.READY, store.dataset(a)!!.status)
        assertEquals(DatasetStatus.READY, store.dataset(b)!!.status)
        assertTrue(store.dataset(a)!!.chunkCount > 0)
        assertTrue(store.dataset(a)!!.summary!!.startsWith("Summary of"))
        assertEquals("fake-model", store.dataset(a)!!.let { box.boxFor(com.nandi.assistant.knowledge.store.DatasetEntity::class.java).get(it.id).embeddingModel })
    }

    @Test fun readyDocumentsWithoutASummaryGetOneWhenTheQueueRuns() = runBlocking {
        val id = store.addPending(source("old.pdf"))
        store.complete(id, document(store.sourceOf(id)!!, "Old text"))
        assertNull(store.dataset(id)!!.summary)
        assertEquals(listOf(id), store.missingSummaries().map { it.id })

        processor(FakeExtractor(), FakeEmbedder()).drain()

        assertTrue(store.dataset(id)!!.summary!!.startsWith("Summary of"))
        assertTrue(store.missingSummaries().isEmpty())
    }

    @Test fun networkTroubleParksTheDocumentAndPausesTheQueue() = runBlocking {
        val first = store.addPending(source("first.pdf"))
        val second = store.addPending(source("second.pdf"))
        val embedder = FakeEmbedder(EmbeddingRetriesExhaustedException(IOException("offline")))

        val outcome = processor(FakeExtractor(), embedder).drain()

        assertEquals(IngestProcessor.Outcome.RETRY_LATER, outcome)
        assertEquals(DatasetStatus.WAITING_FOR_NETWORK, store.dataset(first)!!.status)
        assertEquals(DatasetStatus.QUEUED, store.dataset(second)!!.status)
        assertTrue(store.searchableChunks().isEmpty())

        // Back online: the same queue now finishes both.
        embedder.failWith = null
        assertEquals(IngestProcessor.Outcome.DRAINED, processor(FakeExtractor(), embedder).drain())
        assertEquals(DatasetStatus.READY, store.dataset(first)!!.status)
        assertEquals(DatasetStatus.READY, store.dataset(second)!!.status)
    }

    @Test fun aRejectedKeyFailsTheDocumentInsteadOfWaiting() = runBlocking {
        val first = store.addPending(source("first.pdf"))
        val second = store.addPending(source("second.pdf"))
        val embedder = FakeEmbedder(EmbeddingHttpException(403, "forbidden"))

        val outcome = processor(FakeExtractor(), embedder).drain()

        assertEquals(IngestProcessor.Outcome.DRAINED, outcome)
        assertEquals(DatasetStatus.FAILED, store.dataset(first)!!.status)
        assertTrue(store.dataset(first)!!.error!!.contains("API key"))
        assertEquals(DatasetStatus.FAILED, store.dataset(second)!!.status)
    }

    @Test fun aMissingKeyFailsWithAnExplanation() = runBlocking {
        val id = store.addPending(source())
        processor(FakeExtractor(), FakeEmbedder(EmbeddingNotConfiguredException())).drain()
        assertEquals(DatasetStatus.FAILED, store.dataset(id)!!.status)
        assertTrue(store.dataset(id)!!.error!!.contains("API key"))
    }

    @Test fun anUnreadableFileFailsWithoutStoppingTheQueue() = runBlocking {
        val bad = store.addPending(source("bad.pdf"))
        val extractor = FakeExtractor(IllegalStateException("corrupt"))
        processor(extractor, FakeEmbedder()).drain()
        assertEquals(DatasetStatus.FAILED, store.dataset(bad)!!.status)

        val good = store.addPending(source("good.pdf"))
        extractor.failWith = null
        assertEquals(IngestProcessor.Outcome.DRAINED, processor(extractor, FakeEmbedder()).drain())
        assertEquals(DatasetStatus.READY, store.dataset(good)!!.status)
        assertEquals(DatasetStatus.FAILED, store.dataset(bad)!!.status)
    }

    @Test fun aDocumentLeftHalfDoneByACrashIsStartedAgain() = runBlocking {
        val id = store.addPending(source())
        store.markStage(id, DatasetStatus.EMBEDDING, 0.4f, "13 of 32 sections")
        assertEquals(IngestProcessor.Outcome.DRAINED, processor(FakeExtractor(), FakeEmbedder()).drain())
        assertEquals(DatasetStatus.READY, store.dataset(id)!!.status)
    }

    @Test fun aMissingSavedFileFailsTheDocument() = runBlocking {
        val id = store.addPending(source())
        store.sourceOf(id)!!.file.delete()
        processor(FakeExtractor(), FakeEmbedder()).drain()
        assertEquals(DatasetStatus.FAILED, store.dataset(id)!!.status)
        assertTrue(store.dataset(id)!!.error!!.contains("missing"))
    }

    @Test fun aDocumentDeletedWhileBeingPreparedLeavesNothingBehind() = runBlocking {
        val id = store.addPending(source())
        val extractor = object : DocumentExtractor {
            override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit): ExtractedDocument {
                store.delete(id)
                return FakeExtractor().extract(source, onProgress)
            }
        }
        processor(extractor, FakeEmbedder()).drain()
        assertNull(store.dataset(id))
        assertTrue(store.searchableChunks().isEmpty())
        assertEquals(0, box.boxFor(com.nandi.assistant.knowledge.store.ChunkEntity::class.java).count())
    }

    // ---- error classification ----

    @Test fun onlyTemporaryProblemsAreRetryable() {
        assertTrue(IngestErrors.isRetryable(IOException("offline")))
        assertTrue(IngestErrors.isRetryable(EmbeddingHttpException(429, "slow down")))
        assertTrue(IngestErrors.isRetryable(EmbeddingHttpException(503, "busy")))
        assertTrue(IngestErrors.isRetryable(EmbeddingRetriesExhaustedException(EmbeddingHttpException(429, "x"))))
        assertFalse(IngestErrors.isRetryable(EmbeddingHttpException(403, "no")))
        assertFalse(IngestErrors.isRetryable(EmbeddingHttpException(404, "no model")))
        assertFalse(IngestErrors.isRetryable(EmbeddingNotConfiguredException()))
        assertFalse(IngestErrors.isRetryable(IllegalStateException("bug")))
    }

    // ---- library ----

    private class CountingScheduler : IngestScheduler {
        var calls = 0
        override fun schedule() { calls++ }
    }

    private fun library(scheduler: IngestScheduler): KnowledgeLibrary {
        // SourceStore needs a Context only for picker uris. Adding a StoredSource directly never touches it.
        val sources = SourceStore(android.content.ContextWrapper(null))
        return KnowledgeLibrary(store, sources, scheduler, Reindexer(store, images(), object : Embedder by FakeEmbedder() { override val modelId = "test-model" })).also { it.io = Dispatchers.Unconfined }
    }

    @Test fun uploadingTheSameFileTwiceAddsItOnce() = runBlocking {
        val scheduler = CountingScheduler()
        val library = library(scheduler)
        val first = library.addStored(source("a.pdf", sha = "identical"))
        val copy = source("a-copy.pdf", sha = "identical")
        val second = library.addStored(copy)

        assertTrue(first is AddResult.Added)
        assertEquals("a.pdf", (second as AddResult.Duplicate).existingTitle)
        assertFalse(copy.file.exists())
        assertEquals(1, scheduler.calls)
        assertEquals(1, box.boxFor(com.nandi.assistant.knowledge.store.DatasetEntity::class.java).count())
    }

    @Test fun addingStartsTheQueueAndResumeOnlyWhenWorkIsPending() = runBlocking {
        val scheduler = CountingScheduler()
        val library = library(scheduler)
        library.resume()
        assertEquals(0, scheduler.calls)

        val added = library.addStored(source()) as AddResult.Added
        assertEquals(1, scheduler.calls)
        library.resume()
        assertEquals(2, scheduler.calls)

        store.complete(added.id, document(store.sourceOf(added.id)!!, "text"))
        // A ready document that still has no summary needs the queue once, to get one.
        library.resume()
        assertEquals(3, scheduler.calls)

        store.setSummary(added.id, "About the text.")
        library.resume()
        assertEquals(3, scheduler.calls)
    }

    // ---- BM25 ----

    @Test fun keywordSearchFindsTheChunkWithTheExactTerm() {
        val index = Bm25Index(
            listOf(
                IndexedText(1, "Leave", "Employees receive twenty four days of paid leave."),
                IndexedText(2, "Travel", "Food allowance is 1200 for metro cities."),
                IndexedText(3, "Hours", "Core hours are ten to five.")
            )
        )
        assertEquals(listOf(2L), index.search("allowance 1200", 5))
        assertEquals(1L, index.search("paid leave days", 5).first())
    }

    @Test fun keywordSearchReturnsNothingForUnknownTermsAndEmptyIndex() {
        val index = Bm25Index(listOf(IndexedText(1, null, "Something about holidays")))
        assertTrue(index.search("quantum", 5).isEmpty())
        assertTrue(Bm25Index(emptyList()).search("anything", 5).isEmpty())
    }

    @Test fun keywordSearchHandlesHindiText() {
        val index = Bm25Index(
            listOf(
                IndexedText(1, null, "सभी कर्मचारियों को चौबीस दिन की सवेतन छुट्टी मिलती है"),
                IndexedText(2, null, "यात्रा के खर्च की रसीदें जमा करनी होंगी")
            )
        )
        assertEquals(listOf(2L), index.search("रसीदें", 3))
    }
}
