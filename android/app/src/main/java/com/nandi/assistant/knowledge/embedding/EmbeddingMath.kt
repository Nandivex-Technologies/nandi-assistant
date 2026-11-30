package com.nandi.assistant.knowledge.embedding

import kotlin.math.sqrt

/** Vector helpers. Gemini returns un-normalised vectors once the output size is reduced below the native one. */
object EmbeddingMath {

    /** Returns a unit-length copy. A zero vector is returned unchanged, since there is no direction to keep. */
    fun l2Normalize(vector: FloatArray): FloatArray {
        var sum = 0.0
        for (v in vector) sum += v.toDouble() * v
        val norm = sqrt(sum)
        if (norm == 0.0 || !norm.isFinite()) return vector.copyOf()
        return FloatArray(vector.size) { (vector[it] / norm).toFloat() }
    }
}
