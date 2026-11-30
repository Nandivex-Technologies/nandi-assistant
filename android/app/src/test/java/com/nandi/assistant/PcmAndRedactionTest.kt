package com.nandi.assistant

import com.nandi.assistant.util.UserFacingError
import com.nandi.assistant.voice.audio.applyPcmGain
import com.nandi.assistant.voice.audio.playbackHasPassed
import com.nandi.assistant.voice.audio.playbackHasReached
import com.nandi.assistant.voice.audio.rmsAmplitude
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmAndRedactionTest {

    private fun pcmOf(vararg samples: Short): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, s ->
            bytes[i * 2] = (s.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (s.toInt() shr 8).toByte()
        }
        return bytes
    }

    private fun sampleAt(bytes: ByteArray, index: Int): Int =
        ((bytes[index * 2 + 1].toInt() shl 8) or (bytes[index * 2].toInt() and 0xFF)).toShort().toInt()

    @Test
    fun gainSaturatesInsteadOfWrapping() {
        val pcm = pcmOf(20_000, -20_000, 100)
        applyPcmGain(pcm, 2f)
        assertEquals(Short.MAX_VALUE.toInt(), sampleAt(pcm, 0))
        assertEquals(Short.MIN_VALUE.toInt(), sampleAt(pcm, 1))
        assertEquals(200, sampleAt(pcm, 2))
    }

    @Test
    fun unityGainLeavesAudioUntouched() {
        val pcm = pcmOf(1, 2, 3)
        val copy = pcm.copyOf()
        applyPcmGain(pcm, 1f)
        assertTrue(pcm.contentEquals(copy))
    }

    @Test
    fun rmsIsZeroForSilenceAndNearOneForFullScale() {
        assertEquals(0f, rmsAmplitude(pcmOf(0, 0, 0, 0)), 0f)
        assertEquals(1f, rmsAmplitude(pcmOf(Short.MAX_VALUE, Short.MAX_VALUE)), 0.001f)
        assertEquals(0f, rmsAmplitude(ByteArray(1)), 0f)
    }

    @Test
    fun playbackHeadMathSurvivesCounterWraparound() {
        // The AudioTrack head is an unsigned 32-bit counter that wraps to negative Int values.
        assertTrue(playbackHasPassed(head = 5, frameBeforeWrite = 0xFFFFFFF0L))
        assertFalse(playbackHasPassed(head = 0, frameBeforeWrite = 0L))
        assertTrue(playbackHasReached(head = 100, targetFrame = 100L))
        assertFalse(playbackHasReached(head = 99, targetFrame = 100L))
    }

    @Test
    fun redactionHidesKeysInUrlsAndFreeText() {
        val url = "wss://host/ws/Svc?key=AIzaSyA1234567890abcdefghijklmnop&alt=json"
        val cleaned = UserFacingError.redactSecrets(url)
        assertFalse(cleaned.contains("AIza"))
        assertTrue(cleaned.contains("key=***"))
        assertTrue(cleaned.contains("alt=json"))
        assertFalse(UserFacingError.redactSecrets("token AIzaSyA1234567890abcdefghijklmnop leaked").contains("AIza"))
        assertEquals("", UserFacingError.redactSecrets(null))
    }
}
