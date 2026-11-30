package com.nandi.assistant.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nandi.assistant.knowledge.search.EvalSet
import com.nandi.assistant.knowledge.search.HybridKnowledgeSearcher
import com.nandi.assistant.knowledge.search.Retrieval
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug-only: runs the evaluation questions against the documents already in the library, using the real embeddings,
 * and logs recall under the tag NandiEval. Add the sample handbook in the admin screen first.
 *
 *   adb shell am broadcast -n com.nandi.assistant/.debug.DebugEvalReceiver -a com.nandi.assistant.debug.EVAL
 *
 * Only questions and pass or fail are logged, never passage text.
 */
@AndroidEntryPoint
class DebugEvalReceiver : BroadcastReceiver() {

    @Inject lateinit var searcher: HybridKnowledgeSearcher

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                run(context)
            } catch (e: Exception) {
                Log.e(TAG, "EVAL failed: ${e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun run(context: Context) {
        val questions = EvalSet.parse(context.assets.open("handbook.json").bufferedReader().readText())
        var hits = 0
        var keywordOnlyRuns = 0
        val byKind = mutableMapOf(false to (0 to 0), true to (0 to 0))
        for (question in questions) {
            val outcome = searcher.find(question.question)
            val found = outcome != null && EvalSet.hit(outcome.passages, question.expect)
            if (found) hits++
            if (outcome?.mode?.name == "KEYWORD_ONLY") keywordOnlyRuns++
            val (h, t) = byKind.getValue(question.semantic)
            byKind[question.semantic] = (h + if (found) 1 else 0) to (t + 1)
            Log.i(TAG, "${if (found) "HIT " else "MISS"} ${if (question.semantic) "semantic" else "keyword "} ${question.question}")
        }
        val (kh, kt) = byKind.getValue(false)
        val (sh, st) = byKind.getValue(true)
        Log.i(
            TAG,
            "RESULT recall=${"%.2f".format(hits.toDouble() / questions.size)} ($hits of ${questions.size}) " +
                "keyword=$kh/$kt semantic=$sh/$st keywordOnlyRuns=$keywordOnlyRuns maxDistance=${Retrieval.MAX_DISTANCE}"
        )
    }

    private companion object {
        const val TAG = "NandiEval"
    }
}
