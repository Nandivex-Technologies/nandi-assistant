package com.nandi.assistant.knowledge.search

import java.util.Locale
import kotlin.math.ln

private val tokenSplitter = Regex("[^\\p{L}\\p{M}\\p{N}]+")

fun bm25Tokens(text: String): List<String> =
    text.lowercase(Locale.ROOT).split(tokenSplitter).filter { it.length > 1 || it.firstOrNull()?.isDigit() == true }

/** What the keyword index needs to know about one chunk. */
class IndexedText(val id: Long, val heading: String?, val text: String)

/**
 * In-memory BM25 keyword ranking over heading and text. It finds exact codes, names and numbers that vector search can
 * miss, and it still works when the question cannot be embedded because the phone is offline.
 */
class Bm25Index(chunks: List<IndexedText>) {
    private class Entry(val id: Long, val termCounts: Map<String, Int>, val length: Int)

    private val entries = chunks.map { chunk ->
        val tokens = bm25Tokens(listOfNotNull(chunk.heading, chunk.text).joinToString(" "))
        Entry(chunk.id, tokens.groupingBy { it }.eachCount(), tokens.size)
    }
    private val averageLength = entries.map { it.length }.average().takeIf { !it.isNaN() && it > 0 } ?: 1.0
    private val documentFrequency: Map<String, Int> = HashMap<String, Int>().also { frequency ->
        entries.forEach { entry -> entry.termCounts.keys.forEach { term -> frequency.merge(term, 1, Int::plus) } }
    }

    val size: Int get() = entries.size

    /**
     * Ids of the best-matching chunks, best first. Empty when no query term is distinctive enough to match.
     *
     * A chunk must also contain at least [minCoverage] of the question's meaningful words, so one stray word that
     * happens to appear in a document ("capital" in "capital expenditure") cannot make an unrelated question match.
     * Meaningful words are the distinctive ones found in the documents plus longer words found nowhere in them, which
     * count against a chunk. Short filler words and words found in most chunks are ignored.
     */
    fun search(query: String, limit: Int, minCoverage: Double = 0.0): List<Long> {
        val total = entries.size
        if (total == 0 || limit <= 0) return emptyList()
        // A term found in most chunks carries no ranking signal, unless the corpus is too small to judge.
        val queryTerms = bm25Tokens(query).distinct()
        val terms = queryTerms.filter { term ->
            val frequency = documentFrequency[term] ?: 0
            frequency > 0 && (total < MIN_CHUNKS_FOR_COMMON_TERM_FILTER || frequency * 2 <= total)
        }
        if (terms.isEmpty()) return emptyList()
        val unknownWords = queryTerms.count { term -> term !in documentFrequency && term.length >= MIN_UNKNOWN_WORD_CHARS }
        val meaningful = (terms.size + unknownWords).toDouble()
        return entries.mapNotNull { entry ->
            if (terms.count { it in entry.termCounts } / meaningful < minCoverage) return@mapNotNull null
            val score = terms.sumOf { term ->
                val count = entry.termCounts[term] ?: return@sumOf 0.0
                val frequency = documentFrequency.getValue(term)
                val idf = ln(1.0 + (total - frequency + 0.5) / (frequency + 0.5))
                idf * count * (K1 + 1) / (count + K1 * (1 - B + B * entry.length / averageLength))
            }
            if (score > 0.0) entry.id to score else null
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private companion object {
        const val K1 = 1.2
        const val B = 0.75
        const val MIN_CHUNKS_FOR_COMMON_TERM_FILTER = 8
        const val MIN_UNKNOWN_WORD_CHARS = 4
    }
}
