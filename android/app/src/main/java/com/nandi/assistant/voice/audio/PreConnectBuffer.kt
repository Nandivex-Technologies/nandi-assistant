package com.nandi.assistant.voice.audio

/**
 * Holds the mic audio captured while the session is still connecting, so the user can speak as soon as they tap.
 * [open] sends what was held, in order, and from then on chunks pass straight through. When more than [maxChunks]
 * are waiting, the oldest is dropped.
 */
class PreConnectBuffer(private val maxChunks: Int, private val send: (ByteArray) -> Unit) {
    private val held = ArrayDeque<ByteArray>()
    private var isOpen = false

    @Synchronized
    fun offer(chunk: ByteArray) {
        if (isOpen) {
            send(chunk)
            return
        }
        held.addLast(chunk)
        if (held.size > maxChunks) held.removeFirst()
    }

    /** Returns how many held chunks were sent. */
    @Synchronized
    fun open(): Int {
        val count = held.size
        while (held.isNotEmpty()) send(held.removeFirst())
        isOpen = true
        return count
    }
}
