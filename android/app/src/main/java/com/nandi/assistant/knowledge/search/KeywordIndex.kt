package com.nandi.assistant.knowledge.search

import com.nandi.assistant.knowledge.store.KnowledgeStore
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the BM25 index on first use and again whenever the store's searchable chunks have changed. */
@Singleton
class KeywordIndex @Inject constructor(private val store: KnowledgeStore) {
    private var built: Pair<Long, Bm25Index>? = null

    @Synchronized
    fun current(): Bm25Index {
        val revision = store.revision.value
        built?.takeIf { it.first == revision }?.let { return it.second }
        val index = Bm25Index(store.searchableChunks().map { IndexedText(it.id, it.heading, it.text) })
        built = revision to index
        return index
    }
}
