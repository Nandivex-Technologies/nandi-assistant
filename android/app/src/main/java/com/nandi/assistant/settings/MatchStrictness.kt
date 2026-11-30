package com.nandi.assistant.settings

/**
 * How close a passage has to be to the question before it counts as a match. [maxDistance] is the largest vector
 * distance allowed (smaller is closer). [minCoverage] is the share of the question's meaningful words a passage must
 * contain to count as a keyword match.
 */
enum class MatchStrictness(val label: String, val maxDistance: Double, val minCoverage: Double) {
    STRICT("Strict", 0.35, 0.6),
    BALANCED("Balanced", 0.5, 0.4),
    RELAXED("Relaxed", 0.65, 0.2);

    companion object {
        fun fromStoredValue(value: String?): MatchStrictness =
            entries.firstOrNull { it.name == value } ?: BALANCED
    }
}
