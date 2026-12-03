package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.EmbeddedChunk
import com.nandi.assistant.knowledge.ingest.IngestedDocument
import com.nandi.assistant.knowledge.ingest.StoredSource
import com.nandi.assistant.knowledge.ingest.TextChunk
import com.nandi.assistant.knowledge.search.HybridKnowledgeSearcher
import com.nandi.assistant.knowledge.search.KeywordIndex
import com.nandi.assistant.knowledge.search.Retrieval
import com.nandi.assistant.knowledge.search.RetrievalTuning
import com.nandi.assistant.knowledge.search.SearchMode
import com.nandi.assistant.knowledge.store.MyObjectBox
import com.nandi.assistant.knowledge.store.ObjectBoxKnowledgeStore
import com.nandi.assistant.knowledge.store.StoredChunk
import io.objectbox.BoxStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SearchTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var box: BoxStore
    private lateinit var store: ObjectBoxKnowledgeStore
    private var counter = 0

    /** Question vector is chosen per test. Each topic lives on its own axis so distances are exact. */
    private class FakeEmbedder(var onQuery: suspend () -> FloatArray) : Embedder {
        override val modelId = "test-model"
        override val dimensions = 768
        override suspend fun embedDocuments(texts: List<String>) = texts.map { FloatArray(768) }
        override suspend fun embedQuery(text: String) = onQuery()
    }

    private fun axis(i: Int) = FloatArray(768).also { it[i] = 1f }

    @Before fun open() {
        box = MyObjectBox.builder().directory(temporary.newFolder("db")).build()
        store = ObjectBoxKnowledgeStore(box, temporary.newFolder("datasets"))
    }

    @After fun close() {
        box.close()
    }

    /** Adds a ready document. Each chunk is (text, axis of its vector). */
    private fun addDocument(title: String, vararg chunks: Pair<String, Int>, model: String = "test-model"): Long {
        val file = temporary.newFile("f${counter++}").also { it.writeText("x") }
        val id = store.addPending(StoredSource(file, "$title.pdf", DocumentType.PDF, 1, "sha-$title"))
        val source = store.sourceOf(id)!!
        store.complete(
            id,
            IngestedDocument(
                source, title, 1, 0,
                chunks.mapIndexed { i, (text, a) -> EmbeddedChunk(TextChunk(i, "Part $i", i + 1, text, text), axis(a)) },
                model
            )
        )
        return id
    }

    private fun searcher(embedder: FakeEmbedder) = HybridKnowledgeSearcher(store, KeywordIndex(store), embedder)

    private fun searcher(embedder: FakeEmbedder, tuning: RetrievalTuning) =
        HybridKnowledgeSearcher(store, KeywordIndex(store), embedder) { tuning }

    @Test fun theChosenPassageCountLimitsHowManyComeBack() = runBlocking {
        addDocument("Notes", *Array(5) { "Holiday list entry number $it." to it })
        val few = searcher(FakeEmbedder { axis(0) }, RetrievalTuning(limit = 1, nearbySections = false)).find("holiday entry number")
        val many = searcher(FakeEmbedder { axis(0) }, RetrievalTuning(limit = 5, nearbySections = false)).find("holiday entry number")
        assertEquals(1, few!!.passages.size)
        assertEquals(5, many!!.passages.size)
    }

    @Test fun nearbyTextIsOnlyAddedWhenSwitchedOn() = runBlocking {
        addDocument("Guide", "Alpha unique topic." to 0, "Beta follows alpha." to 1, "Gamma comes last." to 2)
        val without = searcher(FakeEmbedder { axis(1) }, RetrievalTuning(limit = 1, nearbySections = false)).find("beta")
        val with = searcher(FakeEmbedder { axis(1) }, RetrievalTuning(limit = 1, nearbySections = true)).find("beta")
        assertEquals(1, without!!.passages.size)
        assertTrue(with!!.passages.size > 1)
    }

    @Test fun strictnessDecidesHowFarAVectorMayBe() = runBlocking {
        addDocument("Policy", "Employees get twenty four days off." to 0)
        // Axis 5 is orthogonal to the stored vector, so the cosine distance is 1.
        assertNull(searcher(FakeEmbedder { axis(5) }, RetrievalTuning(maxDistance = 0.9)).find("weather on mars"))
        assertNotNull(searcher(FakeEmbedder { axis(5) }, RetrievalTuning(maxDistance = 1.5)).find("weather on mars"))
    }

    @Test fun oneStrayWordDoesNotMakeAnUnrelatedQuestionMatch() = runBlocking {
        addDocument("Finance", "Capital expenditure needs approval from finance." to 0)
        // Axis 5 is orthogonal to the stored vector, so no vector match either.
        val question = "what is the capital of France"
        assertNull(searcher(FakeEmbedder { axis(5) }).find(question))
        assertNotNull(searcher(FakeEmbedder { axis(5) }, RetrievalTuning(minCoverage = 0.0)).find(question))
    }

    @Test fun anExactCodeStillMatchesByKeyword() = runBlocking {
        addDocument("Office", "The locker code is X7Q2 for everyone." to 0, "Visitors sign in at the desk." to 1)
        val outcome = searcher(FakeEmbedder { axis(5) }).find("X7Q2")
        assertTrue(outcome!!.passages.first().contains("X7Q2"))
    }

    @Test fun keywordsAreJudgedMoreGentlyWhenOffline() = runBlocking {
        addDocument("Finance", "Capital expenditure needs approval from finance." to 0)
        val question = "what is the capital of France"
        assertNull(searcher(FakeEmbedder { axis(5) }).find(question))
        assertNotNull(searcher(FakeEmbedder { throw IOException("offline") }).find(question))
    }

    @Test fun vectorMatchIsFoundEvenWithoutSharedWords() = runBlocking {
        addDocument("Policy", "Employees get twenty four days off each year." to 0, "The office closes on Saturdays." to 1)
        val outcome = searcher(FakeEmbedder { axis(0) }).find("how much vacation")
        assertNotNull(outcome)
        assertEquals(SearchMode.HYBRID, outcome!!.mode)
        assertTrue(outcome.passages.first().contains("twenty four days"))
        assertTrue(outcome.passages.first().startsWith("[Source: Policy > Part 0, page 1]"))
    }

    @Test fun keywordsAloneAnswerWhenTheQuestionCannotBeEmbedded() = runBlocking {
        addDocument("Travel", "The food allowance is 1200 rupees." to 0, "Hotels need approval first." to 1)
        val outcome = searcher(FakeEmbedder { throw IOException("offline") }).find("food allowance")
        assertNotNull(outcome)
        assertEquals(SearchMode.KEYWORD_ONLY, outcome!!.mode)
        assertTrue(outcome.passages.any { it.contains("1200 rupees") })
    }

    @Test fun aSlowEmbeddingFallsBackToKeywordsInsteadOfStallingTheTurn() = runBlocking {
        addDocument("Travel", "The food allowance is 1200 rupees." to 0)
        val slow = FakeEmbedder { delay(60_000); axis(0) }
        val started = System.currentTimeMillis()
        val outcome = searcher(slow).find("food allowance")
        assertTrue(System.currentTimeMillis() - started < 10_000)
        assertEquals(SearchMode.KEYWORD_ONLY, outcome!!.mode)
    }

    @Test fun aFirmKeywordMatchDoesNotWaitOutASlowEmbedding() = runBlocking {
        addDocument("Travel", "The food allowance is 1200 rupees." to 0)
        val started = System.currentTimeMillis()
        val outcome = searcher(FakeEmbedder { delay(60_000); axis(0) }).find("food allowance")
        assertTrue(System.currentTimeMillis() - started < 5_000)
        assertEquals(SearchMode.KEYWORD_ONLY, outcome!!.mode)
    }

    @Test fun withoutAKeywordMatchASlowEmbeddingKeepsItsFullTime() = runBlocking {
        addDocument("Policy", "Employees get twenty four days off each year." to 0)
        val outcome = searcher(FakeEmbedder { delay(3_500); axis(0) }).find("how much vacation")
        assertEquals(SearchMode.HYBRID, outcome!!.mode)
    }

    @Test fun farAwayVectorsAreNotMatches() = runBlocking {
        addDocument("Policy", "Employees get twenty four days off." to 0)
        // Axis 5 is orthogonal to the stored vector, so the cosine distance is 1.
        assertNull(searcher(FakeEmbedder { axis(5) }).find("weather on mars"))
    }

    @Test fun anEmptyLibraryMatchesNothing() = runBlocking {
        assertNull(searcher(FakeEmbedder { axis(0) }).find("anything"))
    }

    @Test fun disabledAndDeletedDocumentsAreNeverReturned() = runBlocking {
        val kept = addDocument("Kept", "Alpha rule applies to everyone." to 0)
        val off = addDocument("Off", "Alpha rule has exceptions." to 0)
        val gone = addDocument("Gone", "Alpha rule was removed." to 0)
        store.setEnabled(off, false)
        store.delete(gone)
        val outcome = searcher(FakeEmbedder { axis(0) }).find("alpha rule")!!
        assertEquals(1, outcome.passages.size)
        assertTrue(outcome.passages.single().contains("Kept"))
        store.delete(kept)
        assertNull(searcher(FakeEmbedder { axis(0) }).find("alpha rule"))
    }

    @Test fun vectorsFromAnotherModelAreIgnoredButKeywordsStillWork() = runBlocking {
        addDocument("Old", "The refund window is thirty days." to 0, model = "older-model")
        val outcome = searcher(FakeEmbedder { axis(0) }).find("refund window")!!
        assertTrue(outcome.passages.single().contains("thirty days"))
    }

    @Test fun neighbouringChunksAreAddedAsContext() = runBlocking {
        addDocument(
            "Guide",
            "Step one is to open the form." to 1, "Step two mentions the quasar code word." to 0, "Step three is to sign it." to 2
        )
        val passages = searcher(FakeEmbedder { axis(0) }).find("quasar")!!.passages
        assertEquals(3, passages.size)
        assertTrue(passages[0].contains("Step one"))
        assertTrue(passages[2].contains("Step three"))
    }

    @Test fun searchReplyForTheModelHasAStatusLine() = runBlocking {
        addDocument("Policy", "Employees get twenty four days off." to 0)
        val searcher = searcher(FakeEmbedder { axis(0) })
        assertTrue(searcher.search("days off").startsWith("status=results\n"))
        assertTrue(searcher(FakeEmbedder { axis(7) }).search("zebra crossing").startsWith("status=no_match"))
    }

    // ---- pure steps ----

    private fun chunk(id: Long, doc: Long, index: Int, text: String = "t$id") = StoredChunk(id, doc, index, null, null, text)

    @Test fun fusionRewardsChunksFoundByBothRankings() {
        val fused = Retrieval.fuse(listOf(1L, 2L, 3L), listOf(3L, 4L), limit = 3)
        assertEquals(3L, fused.first())
        assertEquals(3, fused.size)
    }

    @Test fun listQuestionsGetAWiderLimit() {
        assertTrue(Retrieval.limitFor("list all holidays") > Retrieval.limitFor("when is diwali"))
        assertTrue(Retrieval.isListQuery("सभी छुट्टियां बताओ"))
    }

    @Test fun neighbourBudgetStopsAddingContext() {
        val ranked = listOf(chunk(2, 1, 1))
        val neighbours = listOf(chunk(1, 1, 0, "a".repeat(100)), chunk(3, 1, 2, "b".repeat(100)))
        assertEquals(2, Retrieval.assemble(ranked, neighbours, budget = 150).size)
        assertEquals(3, Retrieval.assemble(ranked, neighbours, budget = 500).size)
        assertEquals(1, Retrieval.assemble(ranked, neighbours, budget = 0).size)
    }

    @Test fun neighbourPositionsNeverGoBelowZero() {
        val positions = Retrieval.neighbourPositions(listOf(chunk(1, 9, 0)))
        assertEquals(listOf(9L to 1), positions)
    }
}
