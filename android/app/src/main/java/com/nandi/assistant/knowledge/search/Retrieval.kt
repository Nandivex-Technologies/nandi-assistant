package com.nandi.assistant.knowledge.search

import com.nandi.assistant.knowledge.store.StoredChunk

/** The retrieval choices a person can change in Settings. */
data class RetrievalTuning(
    val limit: Int = Retrieval.DEFAULT_LIMIT,
    val maxDistance: Double = Retrieval.MAX_DISTANCE,
    val minCoverage: Double = Retrieval.MIN_COVERAGE,
    val nearbySections: Boolean = true
)

/** Pure ranking and formatting steps of a search, kept apart from storage and network so they can be tested alone. */
object Retrieval {
    /** Chunks wanted from each ranking for an ordinary question. */
    const val DEFAULT_LIMIT = 6

    /** Upper bound for "list everything" questions. */
    const val MAX_LIST_LIMIT = 20

    /**
     * Largest cosine distance still treated as a match. Gemini embeddings of unrelated text sit well above this.
     * Starting value taken from the earlier app, to be tuned with the evaluation set.
     */
    const val MAX_DISTANCE = 0.5

    /** Share of the question's meaningful words a passage must contain to count as a keyword match. */
    const val MIN_COVERAGE = 0.4

    /** Extra characters of neighbouring chunks added around the top matches, so an answer is not cut mid-topic. */
    const val NEIGHBOUR_CHAR_BUDGET = 3_000

    private const val RRF_K = 60

    private val listQuery = Regex(
        "\\b(all|every|list|complete|entire|full|schedule|timetable|remaining|saare|sabhi)\\b|सभी|सारे|पूरा|पूरी",
        RegexOption.IGNORE_CASE
    )

    fun isListQuery(query: String): Boolean = listQuery.containsMatchIn(query)

    fun limitFor(query: String, base: Int = DEFAULT_LIMIT): Int =
        if (isListQuery(query)) minOf(base * 2, MAX_LIST_LIMIT) else base

    /** Reciprocal rank fusion. Merges ranked id lists without needing their scores to be comparable. */
    fun fuse(vararg rankings: List<Long>, limit: Int): List<Long> {
        val scores = LinkedHashMap<Long, Double>()
        rankings.forEach { ranking ->
            ranking.forEachIndexed { rank, id -> scores.merge(id, 1.0 / (RRF_K + rank + 1), Double::plus) }
        }
        return scores.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    /** Positions of the chunks right before and after each ranked chunk. */
    fun neighbourPositions(ranked: List<StoredChunk>): List<Pair<Long, Int>> =
        ranked.flatMap { listOf(it.datasetId to it.index - 1, it.datasetId to it.index + 1) }
            .filter { it.second >= 0 }.distinct()

    /**
     * The ranked chunks plus neighbours while [budget] lasts. Chunks are grouped by document in reading order and the
     * documents are ordered by their best-ranked chunk.
     */
    fun assemble(
        ranked: List<StoredChunk>,
        neighbours: List<StoredChunk>,
        budget: Int = NEIGHBOUR_CHAR_BUDGET
    ): List<StoredChunk> {
        val byPosition = neighbours.associateBy { it.datasetId to it.index }
        val selected = LinkedHashMap<Long, StoredChunk>()
        ranked.forEach { selected[it.id] = it }
        var remaining = budget
        ranked.forEach { chunk ->
            for (position in intArrayOf(chunk.index - 1, chunk.index + 1)) {
                val neighbour = byPosition[chunk.datasetId to position] ?: continue
                if (neighbour.id in selected || neighbour.text.length > remaining) continue
                selected[neighbour.id] = neighbour
                remaining -= neighbour.text.length
            }
        }
        return selected.values.groupBy { it.datasetId }.values.flatMap { group -> group.sortedBy { it.index } }
    }

    /** One chunk as the model reads it. The source line lets it name the document, and it keeps similar documents apart. */
    fun format(chunk: StoredChunk, title: String): String {
        val section = chunk.heading?.let { "$title > $it" } ?: title
        val page = chunk.page?.let { ", page $it" }.orEmpty()
        return "[Source: $section$page]\n${chunk.text}"
    }
}

/** The text handed back to the model for a search, one function per status. */
object KnowledgeToolResponse {
    fun results(passages: List<String>): String =
        "status=results\n" + passages.joinToString("\n\n") +
            "\n\nAnswer only from the passages above, using only the ones that fit the question. Keep names, numbers, " +
            "dates and conditions exact. Never say where the information comes from: do not name the document, page, " +
            "section or source. Just answer naturally. If they do not contain the answer, search once more with " +
            "different words if you have not already retried, then say what you could not find. Never use general knowledge."

    fun noMatch(): String =
        "status=no_match\nThis search returned no matching passages. If you have not already, search once " +
            "more with different words or synonyms. If that also finds nothing, tell the user you could not find " +
            "the answer in the documents. Do not answer from general knowledge and do not guess."
}
