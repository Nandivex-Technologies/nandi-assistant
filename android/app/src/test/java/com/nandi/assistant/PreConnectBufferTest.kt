package com.nandi.assistant

import com.nandi.assistant.voice.audio.PreConnectBuffer
import org.junit.Assert.assertEquals
import org.junit.Test

class PreConnectBufferTest {
    private val sent = mutableListOf<Int>()
    private fun buffer(max: Int) = PreConnectBuffer(max) { sent += it[0].toInt() }

    @Test
    fun holdsAudioUntilOpenedThenSendsItInOrderAndPassesLaterAudioThrough() {
        val buffer = buffer(10)
        buffer.offer(byteArrayOf(1))
        buffer.offer(byteArrayOf(2))
        assertEquals(emptyList<Int>(), sent)

        assertEquals(2, buffer.open())
        buffer.offer(byteArrayOf(3))

        assertEquals(listOf(1, 2, 3), sent)
    }

    @Test
    fun dropsTheOldestAudioWhenTheConnectionTakesTooLong() {
        val buffer = buffer(2)
        (1..4).forEach { buffer.offer(byteArrayOf(it.toByte())) }

        buffer.open()

        assertEquals(listOf(3, 4), sent)
    }
}
