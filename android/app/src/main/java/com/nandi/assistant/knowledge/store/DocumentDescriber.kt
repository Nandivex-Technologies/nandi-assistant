package com.nandi.assistant.knowledge.store

import com.nandi.assistant.knowledge.summary.DatasetSummarizer
import com.nandi.assistant.knowledge.summary.SummaryText
import kotlinx.coroutines.CancellationException

/**
 * Gives a ready document its two-line description, which goes into the system prompt so the assistant knows what it
 * has. Only the start of the document is sent to the model. The document is already searchable, so this never fails it.
 */
object DocumentDescriber {
    private const val SAMPLE_CHARS = 3_000

    suspend fun describe(store: KnowledgeStore, summarizer: DatasetSummarizer, id: Long) {
        val sample = store.sampleOf(id, SAMPLE_CHARS) ?: return
        val summary = try {
            summarizer.summarize(sample)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        store.setSummary(id, summary ?: SummaryText.fallback(sample))
    }
}
