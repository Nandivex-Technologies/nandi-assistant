package com.nandi.assistant.ui.admin

import com.nandi.assistant.knowledge.ingest.Chunker
import com.nandi.assistant.knowledge.ingest.DatasetChunker
import com.nandi.assistant.knowledge.store.DocumentEditor

/** Puts a document's search chunks back together as something a person can read. */
object DocumentPreview {
    data class Section(val heading: String?, val text: String)

    /** A shorter match between two chunks is taken for chance, not for text that was repeated on purpose. */
    private const val MIN_OVERLAP_CHARS = 20

    /**
     * One section per topic: the `# Title | content` marks become headings, neighbouring pieces of one topic are
     * joined again, and the sentences a chunk repeats from the one before it are shown only once.
     */
    fun sections(blocks: List<DocumentEditor.Block>): List<Section> {
        val sections = mutableListOf<Section>()
        var previous = ""
        for (block in blocks) {
            if (block.text.isBlank()) continue
            val (heading, full) = DatasetChunker.fromBlock(block.text)
            val text = full.substring(overlap(previous, full)).trim()
            previous = full
            if (text.isEmpty()) continue
            val last = sections.lastOrNull()
            if (heading != null && last?.heading == heading) {
                sections[sections.lastIndex] = Section(heading, last.text + "\n\n" + text)
            } else {
                sections += Section(heading, text)
            }
        }
        return sections
    }

    /** How many characters at the start of [next] repeat the end of [previous]. */
    private fun overlap(previous: String, next: String): Int {
        for (length in minOf(Chunker.OVERLAP_CHARS, previous.length, next.length - 1) downTo MIN_OVERLAP_CHARS) {
            if (next[length].isWhitespace() && previous.endsWith(next.substring(0, length))) return length
        }
        return 0
    }
}
