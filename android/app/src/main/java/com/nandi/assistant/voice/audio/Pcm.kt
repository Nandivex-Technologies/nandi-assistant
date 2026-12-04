package com.nandi.assistant.voice.audio

import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.math.roundToInt

/** Applies software gain to PCM16 samples, saturating at the signed 16-bit limits. */
fun applyPcmGain(pcm16: ByteArray, gain: Float) {
    if (gain == 1f) return
    var i = 0
    while (i + 1 < pcm16.size) {
        val sample = ((pcm16[i + 1].toInt() shl 8) or (pcm16[i].toInt() and 0xFF)).toShort().toInt()
        val amplified = (sample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        pcm16[i] = (amplified and 0xFF).toByte()
        pcm16[i + 1] = (amplified shr 8).toByte()
        i += 2
    }
}

/** RMS amplitude of a PCM16 little-endian mono buffer, normalized to 0..1. */
fun rmsAmplitude(pcm16: ByteArray): Float {
    if (pcm16.size < 2) return 0f
    var sum = 0.0
    var i = 0
    while (i < pcm16.size - 1) {
        val sample = ((pcm16[i + 1].toInt() shl 8) or (pcm16[i].toInt() and 0xFF)).toShort()
        sum += sample * sample
        i += 2
    }
    val rms = sqrt(sum / (pcm16.size / 2))
    return (rms / Short.MAX_VALUE).toFloat().coerceIn(0f, 1f)
}

/** AudioTrack exposes a wrapping unsigned 32-bit playback frame counter. */
fun playbackHasPassed(head: Int, frameBeforeWrite: Long): Boolean {
    val advanced = (head.toLong() - frameBeforeWrite) and 0xffffffffL
    return advanced in 1 until 0x80000000L
}

/** Same wrapping comparison as [playbackHasPassed], but equality counts for a drain target. */
fun playbackHasReached(head: Int, targetFrame: Long): Boolean {
    val advanced = (head.toLong() - targetFrame) and 0xffffffffL
    return advanced < 0x80000000L
}

/** Quietest and loudest levels the wave distinguishes, in dB below full scale. Speech sits around -35 to -15 dB. */
private const val VISUAL_FLOOR_DB = -50f
private const val VISUAL_CEILING_DB = -12f

/**
 * Turns a raw RMS level into the 0..1 level the voice wave is drawn from. Raw RMS of speech is only about 0.02 to 0.15,
 * which barely moves a wave; ears and eyes follow loudness on a log scale, so this maps -50 dB..-12 dB linearly onto
 * 0..1. Anything under the floor (room noise) is 0. Turn-taking keeps using the raw level.
 */
fun visualLevel(rms: Float): Float {
    if (!rms.isFinite() || rms <= 0f) return 0f
    val db = 20f * log10(rms)
    return ((db - VISUAL_FLOOR_DB) / (VISUAL_CEILING_DB - VISUAL_FLOOR_DB)).coerceIn(0f, 1f)
}
