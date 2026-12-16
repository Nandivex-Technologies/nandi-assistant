package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.ingest.ExtractedDocument
import com.nandi.assistant.knowledge.ingest.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkerTest {

    private fun doc(vararg sections: Section, title: String = "Policy") =
        ExtractedDocument(title, sections.toList())

    private fun sentence(n: Int) = "This is sentence number $n of the test paragraph."

    @Test
    fun emptyDocumentHasNoChunks() {
        assertTrue(Chunker.chunk(doc()).isEmpty())
        assertTrue(Chunker.chunk(doc(Section(null, "  \n\n  "))).isEmpty())
    }

    @Test
    fun shortSectionIsOneChunkWithHeadingPageAndEmbeddingContext() {
        val chunks = Chunker.chunk(doc(Section("Leave", "Employees get 24 days of paid leave.", page = 3)))
        assertEquals(1, chunks.size)
        val chunk = chunks.single()
        assertEquals(0, chunk.index)
        assertEquals("Leave", chunk.heading)
        assertEquals(3, chunk.page)
        assertEquals("Employees get 24 days of paid leave.", chunk.text)
        assertEquals("title: Policy, Leave | text: Employees get 24 days of paid leave.", chunk.embeddingText)
    }

    @Test
    fun blankHeadingBecomesNullAndIsLeftOutOfEmbeddingText() {
        val chunk = Chunker.chunk(doc(Section("  ", "Body text here."))).single()
        assertNull(chunk.heading)
        assertEquals("title: Policy | text: Body text here.", chunk.embeddingText)
    }

    @Test
    fun chunksNeverCrossSectionsAndIndexesRunAcrossTheDocument() {
        val chunks = Chunker.chunk(doc(Section("A", "Alpha text.", 1), Section("B", "Beta text.", 2)))
        assertEquals(listOf("A", "B"), chunks.map { it.heading })
        assertEquals(listOf(1, 2), chunks.map { it.page })
        assertEquals(listOf(0, 1), chunks.map { it.index })
    }

    @Test
    fun paragraphsArePackedTogetherUpToTheLimit() {
        val text = (1..3).joinToString("\n\n") { "Paragraph $it is short." }
        val chunks = Chunker.chunk(doc(Section(null, text)))
        assertEquals(1, chunks.size)
        assertTrue(chunks.single().text.contains("Paragraph 3"))
    }

    @Test
    fun longParagraphSplitsAtSentenceBoundariesWithinTheLimit() {
        val text = (1..60).joinToString(" ") { sentence(it) }
        val chunks = Chunker.chunk(doc(Section(null, text)))
        assertTrue(chunks.size > 1)
        chunks.forEach {
            assertTrue("chunk too long: ${it.text.length}", it.text.length <= Chunker.MAX_CHARS + Chunker.OVERLAP_CHARS + 1)
            assertTrue("chunk should end on a sentence: ${it.text.takeLast(20)}", it.text.trimEnd().endsWith("."))
        }
    }

    @Test
    fun everySentenceSurvivesChunking() {
        val text = (1..60).joinToString(" ") { sentence(it) }
        val joined = Chunker.chunk(doc(Section(null, text))).joinToString(" ") { it.text }
        (1..60).forEach { assertTrue("missing sentence $it", joined.contains(sentence(it))) }
    }

    @Test
    fun nextChunkStartsWithTheClosingSentencesOfThePreviousOneWithinTheOverlapBudget() {
        val text = (1..60).joinToString(" ") { sentence(it) }
        val chunks = Chunker.chunk(doc(Section(null, text)))
        val splitter = Regex("(?<=[.!?])\\s+")
        val firstChunkSentences = chunks[0].text.split(splitter)
        val secondChunkSentences = chunks[1].text.split(splitter)

        // The leading sentences of chunk 2 that already occur in chunk 1 are the overlap.
        val overlap = secondChunkSentences.takeWhile { it in firstChunkSentences }
        assertTrue("expected some overlap", overlap.isNotEmpty())
        assertEquals(overlap, firstChunkSentences.takeLast(overlap.size))
        assertTrue(overlap.joinToString(" ").length <= Chunker.OVERLAP_CHARS)
    }

    @Test
    fun overlapIsNotRepeatedIntoAFoldedTail() {
        val text = (1..22).joinToString(" ") { sentence(it) }
        val chunks = Chunker.chunk(doc(Section(null, text)))
        val joined = chunks.joinToString("\n") { it.text }
        // No sentence may appear more than twice (once as itself, once as overlap in the next chunk).
        (1..22).forEach { n ->
            val count = Regex(Regex.escape(sentence(n))).findAll(joined).count()
            assertTrue("sentence $n appears $count times", count in 1..2)
        }
    }

    @Test
    fun hindiSentencesSplitAtTheDanda() {
        val sentence = "यह एक परीक्षण वाक्य है जो नीति के बारे में जानकारी देता है।"
        val text = (1..40).joinToString(" ") { sentence }
        val chunks = Chunker.chunk(doc(Section(null, text)))
        assertTrue(chunks.size > 1)
        chunks.forEach { assertTrue(it.text.trimEnd().endsWith("।")) }
    }

    @Test
    fun aSingleHugeWordIsHardSplitWithoutBreakingSurrogatePairs() {
        val text = "😀".repeat(1500) // 3000 UTF-16 chars, no spaces
        val chunks = Chunker.chunk(doc(Section(null, text)))
        assertTrue(chunks.size >= 3)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.length <= Chunker.MAX_CHARS + Chunker.OVERLAP_CHARS + 1)
            assertFalse(Character.isLowSurrogate(chunk.text.first()))
            assertFalse(Character.isHighSurrogate(chunk.text.last()))
        }
    }

    @Test
    fun tableRowsAreKeptWhole_andHeaderRepeatsOnContinuations() {
        val header = "| Name | Role |\n| --- | --- |"
        val rows = (1..80).joinToString("\n") { "| Person $it | Engineer number $it in the platform team |" }
        val chunks = Chunker.chunk(doc(Section("Team", "$header\n$rows")))
        assertTrue(chunks.size > 1)
        chunks.forEach {
            assertTrue(it.text.startsWith(header))
            assertTrue(it.text.length <= Chunker.MAX_CHARS + 100)
        }
        val allRows = chunks.joinToString("\n") { it.text }
        (1..80).forEach { assertTrue(allRows.contains("| Person $it |")) }
    }

    @Test
    fun tableIsNotMergedWithNeighbouringProse() {
        val text = "Intro paragraph.\n\n| A | B |\n| --- | --- |\n| 1 | 2 |\n\nOutro paragraph."
        val chunks = Chunker.chunk(doc(Section(null, text)))
        assertEquals(3, chunks.size)
        assertTrue(chunks[1].text.startsWith("| A | B |"))
        assertFalse(chunks[0].text.contains("|"))
    }

    @Test
    fun shortTrailingParagraphIsFoldedIntoThePreviousChunk() {
        val body = "x".repeat(900)
        val chunks = Chunker.chunk(doc(Section(null, "$body\n\nTiny ending.")))
        assertEquals(1, chunks.size)
        assertTrue(chunks.single().text.endsWith("Tiny ending."))
    }
}
