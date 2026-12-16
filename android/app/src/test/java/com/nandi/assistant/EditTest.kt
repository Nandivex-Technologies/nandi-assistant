package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.embedding.EmbeddingHttpException
import com.nandi.assistant.knowledge.ingest.DatasetChunker
import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.IngestedDocument
import com.nandi.assistant.knowledge.ingest.StoredSource
import com.nandi.assistant.knowledge.ingest.TextChunk
import com.nandi.assistant.knowledge.store.DocumentEditor
import com.nandi.assistant.knowledge.store.MyObjectBox
import com.nandi.assistant.knowledge.store.ObjectBoxKnowledgeStore
import io.objectbox.BoxStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var box: BoxStore
    private lateinit var store: ObjectBoxKnowledgeStore
    private var id = 0L

    /** Gives each text a vector that records which call made it, so a reused vector can be told from a new one. */
    private class FakeEmbedder(var failure: Exception? = null) : Embedder {
        val embedded = mutableListOf<String>()
        override val modelId = "test-model"
        override val dimensions = 768
        override suspend fun embedDocuments(texts: List<String>): List<FloatArray> {
            failure?.let { throw it }
            embedded += texts
            return texts.map { FloatArray(768).also { v -> v[1] = 1f } }
        }
        override suspend fun embedQuery(text: String) = FloatArray(768)
    }

    private val embedder = FakeEmbedder()

    @Before fun open() {
        box = MyObjectBox.builder().directory(temporary.newFolder("db")).build()
        store = ObjectBoxKnowledgeStore(box, temporary.newFolder("datasets"))
        val file = temporary.newFile("original").also { it.writeText("bytes") }
        id = store.addPending(StoredSource(file, "Leave.pdf", DocumentType.PDF, 5, "sha"))
        val chunks = listOf(
            "Annual Leave" to "Staff get 24 days.",
            "Sick Leave" to "Needs a note."
        ).mapIndexed { i, (heading, text) ->
            EmbeddedChunk(
                TextChunk(i, heading, null, text, "Leave\n$heading\n$text"),
                FloatArray(768).also { it[0] = 1f }
            )
        }
        store.complete(id, IngestedDocument(StoredSource(file, "Leave.pdf", DocumentType.PDF, 5, "sha"), "Leave", 0, 0, chunks, "test-model"))
    }

    @After fun close() {
        box.close()
    }

    private val summarizer = object : com.nandi.assistant.knowledge.summary.DatasetSummarizer {
        var calls = 0
        override suspend fun summarize(sample: com.nandi.assistant.knowledge.summary.DocumentSample): String? {
            calls++
            return "Edited summary of ${sample.title}."
        }
    }

    private fun editor() = DocumentEditor(store, embedder, summarizer)

    @Test fun blocksShowEveryChunkAsATitleLine() = runBlocking {
        val view = editor().load(id)!!
        assertEquals("Leave", view.title)
        assertEquals(listOf("# Annual Leave | Staff get 24 days.", "# Sick Leave | Needs a note."), view.blocks.map { it.text })
    }

    @Test fun onlyTheEditedChunkIsEmbeddedAgain() = runBlocking {
        val view = editor().load(id)!!
        val blocks = view.blocks.toMutableList()
        blocks[1] = blocks[1].copy(text = "# Sick Leave | Needs a doctor's note after two days.")

        editor().save(id, "Leave", blocks)

        assertEquals(listOf("title: Leave, Sick Leave | text: Needs a doctor's note after two days."), embedder.embedded)
        val saved = store.chunksForEdit(id)
        assertEquals(listOf("Staff get 24 days.", "Needs a doctor's note after two days."), saved.map { it.text })
        assertEquals(1f, saved[0].vector!![0], 0f) // kept its old vector
        assertEquals(1f, saved[1].vector!![1], 0f) // got a new one
    }

    @Test fun savingAnEditWritesANewSummary() = runBlocking {
        editor().save(id, "Leave Policy", editor().load(id)!!.blocks)
        assertEquals("Edited summary of Leave Policy.", store.dataset(id)!!.summary)
    }

    @Test fun changingTheTitleEmbedsEveryChunkAgain() = runBlocking {
        editor().save(id, "Leave Policy", editor().load(id)!!.blocks)
        assertEquals(2, embedder.embedded.size)
        assertEquals("Leave Policy", store.dataset(id)!!.title)
    }

    @Test fun addingAndDeletingChunksUpdatesTheDocument() = runBlocking {
        val blocks = editor().load(id)!!.blocks.drop(1) + DocumentEditor.Block(null, "# Parental Leave | 12 weeks.")
        editor().save(id, "Leave", blocks)
        val saved = store.chunksForEdit(id)
        assertEquals(listOf("Sick Leave", "Parental Leave"), saved.map { it.heading })
        assertEquals(listOf(0, 1), saved.map { it.index })
        assertEquals(2, store.dataset(id)!!.chunkCount)
    }

    @Test fun failedEmbeddingSavesNothing() {
        val blocks = runBlocking { editor().load(id)!!.blocks } + DocumentEditor.Block(null, "# New Topic | Something new.")
        embedder.failure = EmbeddingHttpException(403, "no")
        val error = assertThrows(IngestException::class.java) { runBlocking { editor().save(id, "Leave", blocks) } }
        assertTrue(error.userMessage.contains("API key"))
        assertEquals(2, store.chunksForEdit(id).size)
    }

    @Test fun emptyDocumentOrTitleIsRejected() {
        assertThrows(IngestException::class.java) { runBlocking { editor().save(id, "  ", editor().load(id)!!.blocks) } }
        assertThrows(IngestException::class.java) { runBlocking { editor().save(id, "Leave", listOf(DocumentEditor.Block(null, "  "))) } }
    }

    @Test fun blockParsingRoundTrips() {
        assertEquals("Fees" to "Class 1 | 500", DatasetChunker.fromBlock("# Fees | Class 1 | 500"))
        assertEquals(null to "Plain text chunk.", DatasetChunker.fromBlock("Plain text chunk."))
        assertEquals("T" to "first\nsecond", DatasetChunker.fromBlock("# T | first\nsecond"))
        assertEquals("# T | body", DatasetChunker.toBlock("T", "body"))
        assertEquals("body", DatasetChunker.toBlock(null, "body"))
        assertNull(DatasetChunker.fromBlock("no heading here").first)
    }
}
