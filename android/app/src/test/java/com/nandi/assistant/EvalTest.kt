package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.ingest.ExtractedDocument
import com.nandi.assistant.knowledge.ingest.Section
import com.nandi.assistant.knowledge.search.Bm25Index
import com.nandi.assistant.knowledge.search.EvalSet
import com.nandi.assistant.knowledge.search.IndexedText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keyword-only recall on the sample handbook. The semantic questions are measured on a phone with real embeddings. */
class EvalTest {

    private val handbook = ExtractedDocument(
        "Handbook",
        listOf(
            Section("Leave Policy", "All permanent employees receive 24 days of paid leave every calendar year. Unused leave up to 10 days can be carried over to the next year, and anything above that expires on 31 March.", 1),
            Section("Leave Policy", "Sick leave is separate from paid leave. Employees may take up to 12 days of paid sick leave per year, and a medical certificate is required for any absence longer than 3 consecutive days.", 1),
            Section("Travel Reimbursement", "Domestic travel must be approved by the reporting manager at least 5 working days in advance. The daily food allowance is Rs. 1,200 for metro cities and Rs. 800 elsewhere.", 2),
            Section("Travel Reimbursement", "Receipts must be uploaded within 15 days of returning from the trip. Claims without receipts above Rs. 500 are rejected automatically by the finance system.", 2),
            Section("Working Hours", "Core working hours are 10:00 to 17:00 on weekdays. Employees can choose their start time between 08:00 and 10:00 and finish accordingly, as long as the weekly total reaches 40 hours.", 3),
            Section("Working Hours", "Remote work is allowed up to 2 days per week with manager approval. The office is closed on the second Saturday of every month.", 3)
        ),
        pageCount = 3
    )

    private val questions by lazy {
        val json = javaClass.classLoader!!.getResource("eval/handbook.json")!!.readText()
        EvalSet.parse(json)
    }

    private val chunks = Chunker.chunk(handbook)
    private val index = Bm25Index(chunks.map { IndexedText(it.index.toLong(), it.heading, it.text) })

    private fun top(question: String, k: Int = 5) =
        index.search(question, k).map { id -> chunks.first { it.index.toLong() == id }.text }

    @Test fun theQuestionSetLoads() {
        assertTrue(questions.size >= 12)
        assertTrue(questions.any { it.semantic })
        assertTrue(questions.any { !it.semantic })
    }

    @Test fun everyExpectedPhraseExistsInTheHandbook() {
        val all = chunks.map { it.text }
        questions.forEach { assertTrue("missing: ${it.expect}", EvalSet.hit(all, it.expect)) }
    }

    @Test fun keywordSearchFindsTheAnswerForKeywordQuestions() = runBlocking {
        val keyword = questions.filter { !it.semantic }
        val recall = EvalSet.recall(keyword) { top(it) }
        assertTrue("keyword recall@5 was $recall", recall >= 0.85)
    }

    @Test fun hitIgnoresCaseAndSpacing() {
        assertTrue(EvalSet.hit(listOf("Employees   get 24 DAYS of paid leave"), "24 days of paid leave"))
        assertFalse(EvalSet.hit(listOf("nothing here"), "24 days"))
    }

    @Test fun recallOfAnEmptySetIsZero() = runBlocking {
        assertEquals(0.0, EvalSet.recall(emptyList()) { emptyList() }, 0.0)
    }
}
