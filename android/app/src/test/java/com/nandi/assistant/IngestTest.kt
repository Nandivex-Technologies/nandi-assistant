package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.embedding.EmbeddingHttpException
import com.nandi.assistant.knowledge.embedding.EmbeddingNotConfiguredException
import com.nandi.assistant.knowledge.embedding.EmbeddingRetriesExhaustedException
import com.nandi.assistant.knowledge.embedding.KeyErrors
import com.nandi.assistant.knowledge.ingest.DatasetChunker
import com.nandi.assistant.knowledge.ingest.DatasetFormatKeyException
import com.nandi.assistant.knowledge.ingest.DatasetFormatRetryableException
import com.nandi.assistant.knowledge.ingest.DatasetFormatter
import com.nandi.assistant.knowledge.ingest.DocumentExtractor
import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.DocumentTitle
import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.ExtractedDocument
import com.nandi.assistant.knowledge.ingest.IngestErrors
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.IngestProgress
import com.nandi.assistant.knowledge.ingest.IngestStage
import com.nandi.assistant.knowledge.ingest.Section
import com.nandi.assistant.knowledge.ingest.StoredSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class IngestTest {

    // ---- title ----

    @Test
    fun titleDropsTheExtensionAndReadsSeparatorsAsSpaces() {
        assertEquals("HR Policy 2025", DocumentTitle.from("HR_Policy-2025.pdf"))
        assertEquals("Annual Report - Final", DocumentTitle.from("Annual Report - Final.docx"))
        assertEquals("Document", DocumentTitle.from(".pdf"))
    }

    // ---- ingestor ----

    private val source = StoredSource(File("x.txt"), "x.txt", DocumentType.TEXT, 10, "hash")

    private class FakeExtractor(private val document: ExtractedDocument) : DocumentExtractor {
        override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit): ExtractedDocument {
            onProgress(0.5f, "half")
            return document
        }
    }

    private class FakeEmbedder(private val failure: Throwable? = null) : Embedder {
        val calls = mutableListOf<Int>()
        override val modelId = "fake-model"
        override val dimensions = 2
        override suspend fun embedDocuments(texts: List<String>): List<FloatArray> {
            failure?.let { throw it }
            calls += texts.size
            return texts.map { floatArrayOf(it.length.toFloat(), 1f) }
        }
        override suspend fun embedQuery(text: String) = floatArrayOf(1f, 1f)
    }

    private fun manySections(n: Int) =
        ExtractedDocument("Doc", (1..n).map { Section("S$it", "Body of section $it.", page = it) }, pageCount = n)

    @Test
    fun ingestEmbedsEveryChunkInOrderInBoundedSlices() = runBlocking {
        val embedder = FakeEmbedder()
        val ingestor = DocumentIngestor(FakeExtractor(manySections(70)), embedder, NoDatasetFormatter)
        val stages = mutableListOf<IngestProgress>()

        val result = ingestor.ingest(source) { stages += it }

        assertEquals(70, result.chunks.size)
        assertEquals(listOf(8, 8, 8, 8, 8, 8, 8, 8, 6), embedder.calls)
        assertEquals((0 until 70).toList(), result.chunks.map { it.chunk.index })
        assertEquals("fake-model", result.embeddingModel)
        assertEquals("Doc", result.title)
        // Each vector matches its own chunk (the fake encodes the text length).
        result.chunks.forEach { assertEquals(it.chunk.embeddingText.length.toFloat(), it.vector[0], 0f) }
        assertTrue(stages.map { it.stage }.containsAll(listOf(IngestStage.EXTRACTING, IngestStage.CHUNKING, IngestStage.EMBEDDING)))
        val embeddingFractions = stages.filter { it.stage == IngestStage.EMBEDDING }.mapNotNull { it.fraction }
        assertEquals(embeddingFractions.sorted(), embeddingFractions)
        assertEquals(1f, embeddingFractions.last(), 0f)
    }

    @Test
    fun prepareNeedsNoEmbedder() = runBlocking {
        val embedder = FakeEmbedder(failure = IllegalStateException("must not be called"))
        val prepared = DocumentIngestor(FakeExtractor(manySections(3)), embedder, NoDatasetFormatter).prepare(source)
        assertEquals(3, prepared.chunks.size)
        assertEquals(3, prepared.pageCount)
    }

    @Test
    fun documentWithNoChunksIsRejected() {
        val empty = ExtractedDocument("Doc", listOf(Section(null, "   ")))
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(FakeExtractor(empty), FakeEmbedder(), NoDatasetFormatter).prepare(source) }
        }
        assertTrue(error.userMessage.contains("No searchable text"))
    }

    @Test
    fun embeddingFailureBecomesAUserMessageAndKeepsTheCause() {
        val cause = EmbeddingNotConfiguredException()
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(FakeExtractor(manySections(1)), FakeEmbedder(cause), NoDatasetFormatter).ingest(source) }
        }
        assertTrue(error.userMessage.contains("API key"))
        assertSame(cause, error.cause)
    }

    @Test
    fun cancellationIsNotWrappedAsAnIngestFailure() {
        assertThrows(CancellationException::class.java) {
            runBlocking { DocumentIngestor(FakeExtractor(manySections(1)), FakeEmbedder(CancellationException("stop")), NoDatasetFormatter).ingest(source) }
        }
    }

    // ---- Gemini dataset ----

    private class FixedFormatter(private val answer: String?, private val failure: Exception? = null) : DatasetFormatter {
        var calls = 0
        override suspend fun format(source: StoredSource, extracted: ExtractedDocument?): String? {
            calls++
            failure?.let { throw it }
            return answer
        }
    }

    private class CountingExtractor(private val document: ExtractedDocument) : DocumentExtractor {
        var calls = 0
        override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit): ExtractedDocument {
            calls++
            return document
        }
    }

    private val pdf = StoredSource(File("x.pdf"), "Leave_Policy.pdf", DocumentType.PDF, 10, "hash")

    @Test
    fun everyDatasetLineBecomesOneChunkWithItsTitleAsHeading() {
        val chunks = DatasetChunker.parse("Policy", "# Annual Leave Days | Staff get 24 days.\n# Sick Leave Rules | Sick leave needs a note.")!!
        assertEquals(listOf("Annual Leave Days", "Sick Leave Rules"), chunks.map { it.heading })
        assertEquals(listOf("Staff get 24 days.", "Sick leave needs a note."), chunks.map { it.text })
        assertEquals("title: Policy, Annual Leave Days | text: Staff get 24 days.", chunks[0].embeddingText)
        assertEquals(listOf(0, 1), chunks.map { it.index })
    }

    @Test
    fun inlinePipesInsideContentStayInTheChunk() {
        val chunks = DatasetChunker.parse("T", "# Fee Table | Class: 1 | Fee: 500; Class: 2 | Fee: 600")!!
        assertEquals("Class: 1 | Fee: 500; Class: 2 | Fee: 600", chunks.single().text)
    }

    @Test
    fun longDatasetLineIsSplitAtSentencesWithoutLosingText() {
        val body = (1..60).joinToString(" ") { "Sentence number $it is here." }
        val chunks = DatasetChunker.parse("T", "# Long Topic | $body")!!
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.text.length <= DatasetChunker.MAX_CHARS && it.heading == "Long Topic" })
        assertEquals(body, chunks.joinToString(" ") { it.text })
    }

    @Test
    fun anUnmarkedLineAfterAChunkIsKeptWithIt() {
        for (repeats in listOf(9, 99)) {
            val dataset = "# Fees | Fee is 100.\n".repeat(repeats) + "Except on Sunday."
            val chunks = DatasetChunker.parse("Policy", dataset)!!
            assertEquals(repeats, chunks.size)
            assertEquals("Fee is 100. Except on Sunday.", chunks.last().text)
        }
    }

    @Test
    fun anUnmarkedLineAheadOfTheChunksIsKept() {
        val dataset = "Valid till June.\n" + "# Fees | Fee is 100.\n".repeat(9)
        assertEquals("Valid till June. Fee is 100.", DatasetChunker.parse("Policy", dataset)!!.first().text)
    }

    @Test
    fun textFilesAreCutOnThePhoneWithoutARewrite() = runBlocking {
        val formatter = FixedFormatter("# Leave | Staff get 24 days.")
        val prepared = DocumentIngestor(CountingExtractor(manySections(3)), FakeEmbedder(), formatter).prepare(source)
        assertEquals(0, formatter.calls)
        assertEquals(3, prepared.chunks.size)
    }

    @Test
    fun answerThatIsNotADatasetIsRejected() {
        assertEquals(null, DatasetChunker.parse("T", "Here is a summary of the document. It talks about leave."))
        assertEquals(null, DatasetChunker.parse("T", ""))
    }

    @Test
    fun pdfIsChunkedFromTheGeminiDatasetWithoutLocalExtraction() = runBlocking {
        val extractor = CountingExtractor(manySections(5))
        val formatter = FixedFormatter("```\n# Annual Leave Days | Staff get 24 days.\n# Sick Leave Rules | Needs a note.\n```")
        val prepared = DocumentIngestor(extractor, FakeEmbedder(), formatter).prepare(pdf)
        assertEquals(0, extractor.calls)
        assertEquals(2, prepared.chunks.size)
        assertEquals("Leave Policy", prepared.title)
    }

    @Test
    fun unusableGeminiAnswerFallsBackToTheLocalChunkerForText() = runBlocking {
        val extractor = CountingExtractor(manySections(3))
        val prepared = DocumentIngestor(extractor, FakeEmbedder(), FixedFormatter("Sorry, I cannot do that."))
            .apply { rewriteTextFiles = true }.prepare(source)
        assertEquals(1, extractor.calls)
        assertEquals(3, prepared.chunks.size)
    }

    @Test
    fun unusableGeminiAnswerFailsAPdfWithoutReadingItOnThePhone() {
        val extractor = CountingExtractor(manySections(3))
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(extractor, FakeEmbedder(), FixedFormatter("Sorry, I cannot do that.")).prepare(pdf) }
        }
        assertEquals(0, extractor.calls)
        assertTrue(error.userMessage.contains("Gemini could not read this PDF"))
        assertTrue(!error.retryable)
    }

    @Test
    fun aRejectedKeyFailsThePdfWithAKeyMessageAndCanBeRetried() {
        val extractor = CountingExtractor(manySections(3))
        val formatter = FixedFormatter(null, DatasetFormatKeyException("HTTP 400"))
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(extractor, FakeEmbedder(), formatter).prepare(pdf) }
        }
        assertEquals(0, extractor.calls)
        assertTrue(error.userMessage.contains("did not accept the API key"))
        assertTrue(!error.retryable)
    }

    @Test
    fun aMissingKeyFailsADocumentWithAKeyMessageInsteadOfTheLocalFallback() {
        val extractor = CountingExtractor(manySections(3))
        val formatter = FixedFormatter(null, EmbeddingNotConfiguredException())
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(extractor, FakeEmbedder(), formatter).apply { rewriteTextFiles = true }.prepare(source) }
        }
        assertTrue(error.userMessage.contains("Add your Gemini API key"))
        assertTrue(!error.retryable)
    }

    @Test
    fun onlyKeyRejectionsCountAsABadKey() {
        assertTrue(KeyErrors.isRejected(401, ""))
        assertTrue(KeyErrors.isRejected(403, ""))
        assertTrue(KeyErrors.isRejected(400, "{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\"}}"))
        assertTrue(KeyErrors.isRejected(400, "API_KEY_INVALID"))
        assertTrue(!KeyErrors.isRejected(400, "Request contains an invalid argument."))
        assertTrue(!KeyErrors.isRejected(404, "API key not valid"))
        assertTrue(!KeyErrors.isRejected(429, ""))
    }

    @Test
    fun pdfPageCountComesFromTheFileWhenGeminiFormatsIt() = runBlocking {
        val extractor = object : DocumentExtractor {
            override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit) =
                error("must not be called")
            override suspend fun pdfPageCount(source: StoredSource) = 7
        }
        val prepared = DocumentIngestor(extractor, FakeEmbedder(), FixedFormatter("# Leave | Staff get 24 days.")).prepare(pdf)
        assertEquals(7, prepared.pageCount)
    }

    @Test
    fun aPdfThatCannotBeOpenedIsNeverSentToGemini() {
        val formatter = FixedFormatter("# Leave | Staff get 24 days.")
        val extractor = object : DocumentExtractor {
            override suspend fun extract(source: StoredSource, onProgress: (Float, String?) -> Unit) =
                error("must not be called")
            override suspend fun pdfPageCount(source: StoredSource): Int =
                throw IngestException("This PDF is password protected. Remove the password and try again.")
        }
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(extractor, FakeEmbedder(), formatter).prepare(pdf) }
        }
        assertTrue(error.userMessage.contains("password"))
        assertEquals(0, formatter.calls)
    }

    @Test
    fun noConnectionToGeminiWaitsInsteadOfFailing() {
        val formatter = FixedFormatter(null, DatasetFormatRetryableException("offline"))
        val error = assertThrows(IngestException::class.java) {
            runBlocking { DocumentIngestor(CountingExtractor(manySections(1)), FakeEmbedder(), formatter).prepare(pdf) }
        }
        assertTrue(error.retryable)
    }

    // ---- error messages ----

    @Test
    fun errorMessagesDistinguishKeyQuotaNetworkAndService() {
        assertTrue(IngestErrors.messageFor(EmbeddingHttpException(403, "x")).contains("key"))
        assertTrue(IngestErrors.messageFor(EmbeddingHttpException(404, "x")).contains("not available"))
        assertTrue(IngestErrors.messageFor(EmbeddingHttpException(503, "x")).contains("trouble"))
        assertTrue(IngestErrors.messageFor(IOException("reset")).contains("internet"))
        assertTrue(IngestErrors.messageFor(EmbeddingRetriesExhaustedException(EmbeddingHttpException(429, "x"))).contains("quota"))
        assertTrue(IngestErrors.messageFor(RuntimeException("boom")).isNotBlank())
    }
}
