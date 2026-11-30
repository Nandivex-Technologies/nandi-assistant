package com.nandi.assistant.knowledge.search

import org.json.JSONObject

/** A question with a phrase that a correct set of passages must contain. */
data class EvalQuestion(val question: String, val expect: String, val semantic: Boolean)

/**
 * A small question set for measuring how often the right passage is among the top results (recall at k). The same
 * file drives the unit tests, which can only use keyword ranking, and the debug receiver on a phone, which uses the
 * real embeddings. It is how the distance threshold and the result count get tuned.
 */
object EvalSet {
    fun parse(json: String): List<EvalQuestion> {
        val array = JSONObject(json).getJSONArray("questions")
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            EvalQuestion(item.getString("q"), item.getString("expect"), item.optString("kind") == "semantic")
        }
    }

    /** True when any of the [passages] contains the expected phrase. Ignores case and repeated spaces. */
    fun hit(passages: List<String>, expect: String): Boolean {
        val wanted = normalise(expect)
        return passages.any { normalise(it).contains(wanted) }
    }

    /** Share of [questions] whose answer was found, given a function that returns the top passages for a question. */
    suspend fun recall(questions: List<EvalQuestion>, passagesFor: suspend (String) -> List<String>): Double {
        if (questions.isEmpty()) return 0.0
        val hits = questions.count { hit(passagesFor(it.question), it.expect) }
        return hits.toDouble() / questions.size
    }

    private fun normalise(text: String) = text.lowercase().replace(Regex("\\s+"), " ")
}
