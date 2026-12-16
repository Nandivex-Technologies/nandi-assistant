package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.EmbeddingFormatException
import com.nandi.assistant.knowledge.embedding.EmbeddingHttpException
import com.nandi.assistant.knowledge.embedding.EmbeddingMath
import com.nandi.assistant.knowledge.embedding.EmbeddingProtocol
import com.nandi.assistant.knowledge.embedding.EmbeddingRetriesExhaustedException
import com.nandi.assistant.knowledge.embedding.EmbeddingRetry
import com.nandi.assistant.knowledge.embedding.KeyCheck
import com.nandi.assistant.util.AppIdentity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EmbeddingTest {

    private fun vectorJson(vararg values: Double) = values.joinToString(prefix = "[", postfix = "]")

    // ---- math ----

    @Test
    fun normalizeGivesUnitLengthAndKeepsDirection() {
        val v = EmbeddingMath.l2Normalize(floatArrayOf(3f, 4f))
        assertEquals(0.6f, v[0], 1e-6f)
        assertEquals(0.8f, v[1], 1e-6f)
    }

    @Test
    fun normalizeLeavesZeroVectorAloneAndDoesNotMutateInput() {
        val zero = floatArrayOf(0f, 0f)
        assertTrue(EmbeddingMath.l2Normalize(zero).contentEquals(zero))
        val input = floatArrayOf(3f, 4f)
        EmbeddingMath.l2Normalize(input)
        assertEquals(3f, input[0], 0f)
    }

    // ---- protocol ----

    @Test
    fun theTaskIsWrittenInTheTextAndNoTaskTypeIsSent() {
        val body = EmbeddingProtocol.singleBody("m", EmbeddingProtocol.queryText("fees?"), 4)
        assertFalse(body.has("taskType"))
        assertEquals(
            "task: search result | query: fees?",
            body.getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        )
    }

    @Test
    fun parseSingleReturnsNormalisedVector() {
        val raw = """{"embedding":{"values":${vectorJson(3.0, 4.0)}}}"""
        val v = EmbeddingProtocol.parseSingle(raw, 2)
        assertEquals(0.6f, v[0], 1e-6f)
    }

    @Test
    fun parseSingleRejectsWrongDimensionsAndMissingVector() {
        assertThrows(EmbeddingFormatException::class.java) {
            EmbeddingProtocol.parseSingle("""{"embedding":{"values":${vectorJson(1.0, 2.0, 3.0)}}}""", 2)
        }
        assertThrows(EmbeddingFormatException::class.java) { EmbeddingProtocol.parseSingle("""{"nope":1}""", 2) }
        assertThrows(EmbeddingFormatException::class.java) { EmbeddingProtocol.parseSingle("not json", 2) }
    }

    // ---- retry ----

    @Test
    fun onlyTransientFailuresAreRetryable() {
        assertTrue(EmbeddingRetry.isRetryable(EmbeddingHttpException(429, "x")))
        assertTrue(EmbeddingRetry.isRetryable(EmbeddingHttpException(503, "x")))
        assertTrue(EmbeddingRetry.isRetryable(EmbeddingHttpException(408, "x")))
        assertTrue(EmbeddingRetry.isRetryable(IOException("reset")))
        assertFalse(EmbeddingRetry.isRetryable(EmbeddingHttpException(400, "x")))
        assertFalse(EmbeddingRetry.isRetryable(EmbeddingHttpException(403, "x")))
        assertFalse(EmbeddingRetry.isRetryable(EmbeddingFormatException("bad")))
        assertFalse(EmbeddingRetry.isRetryable(IllegalStateException()))
    }

    @Test
    fun retryDelayHonoursRetryAfterButIsCapped() {
        assertEquals(EmbeddingRetry.DEFAULT_DELAY_MS, EmbeddingRetry.delayMs(IOException()))
        assertEquals(7_000L, EmbeddingRetry.delayMs(EmbeddingHttpException(429, "x", retryAfterMs = 7_000L)))
        assertEquals(EmbeddingRetry.MAX_RETRY_AFTER_MS, EmbeddingRetry.delayMs(EmbeddingHttpException(429, "x", retryAfterMs = 999_000L)))
    }

    @Test
    fun withRetriesSucceedsAfterTransientFailures() = runBlocking {
        var calls = 0
        val pauses = mutableListOf<Long>()
        val result = EmbeddingRetry.withRetries({ pauses += it }) {
            if (++calls < 3) throw EmbeddingHttpException(503, "down") else "ok"
        }
        assertEquals("ok", result)
        assertEquals(3, calls)
        assertEquals(2, pauses.size)
    }

    @Test
    fun withRetriesGivesUpAfterTheBoundAndWrapsTheCause() {
        var calls = 0
        val failure = assertThrows(EmbeddingRetriesExhaustedException::class.java) {
            runBlocking { EmbeddingRetry.withRetries({}) { calls++; throw EmbeddingHttpException(429, "slow down") } }
        }
        assertEquals(EmbeddingRetry.MAX_RETRIES + 1, calls)
        assertTrue(failure.cause is EmbeddingHttpException)
    }

    @Test
    fun withRetriesDoesNotRetryPermanentFailures() {
        var calls = 0
        val error = EmbeddingHttpException(403, "forbidden")
        val thrown = assertThrows(EmbeddingHttpException::class.java) {
            runBlocking { EmbeddingRetry.withRetries({}) { calls++; throw error } }
        }
        assertSame(error, thrown)
        assertEquals(1, calls)
    }

    // ---- identity and key check ----

    @Test
    fun sha1HexIsUpperCaseWithoutSeparators() {
        // SHA-1 of the empty input is da39a3ee5e6b4b0d3255bfef95601890afd80709.
        assertEquals("DA39A3EE5E6B4B0D3255BFEF95601890AFD80709", AppIdentity.sha1Hex(ByteArray(0)))
    }

    @Test
    fun everyKeyCheckOutcomeHasAUserMessage() {
        listOf(
            KeyCheck.Valid, KeyCheck.InvalidKey, KeyCheck.Forbidden, KeyCheck.ModelUnavailable("m"),
            KeyCheck.QuotaExceeded, KeyCheck.NoNetwork, KeyCheck.Failed(500), KeyCheck.Failed(null)
        ).forEach { assertTrue(it.message().isNotBlank()) }
        assertTrue(KeyCheck.Failed(500).message().contains("500"))
    }
}
