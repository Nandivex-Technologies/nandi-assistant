package com.nandi.assistant.knowledge.ingest

/**
 * Splits an extracted document into chunks small enough to embed and retrieve precisely.
 *
 * Rules:
 * - A chunk never crosses a section, so it always carries one heading and one page.
 * - Paragraphs are packed together up to [MAX_CHARS]; a longer paragraph is split at sentence boundaries, and only a
 *   single sentence longer than the limit is cut at a space.
 * - Pipe-delimited tables become their own chunks, and the header rows are repeated on every continuation.
 * - Each new prose chunk starts with the last sentence or two of the previous one (up to [OVERLAP_CHARS]) so an
 *   answer that straddles a boundary is still found.
 */
object Chunker {
    const val MAX_CHARS = 1000
    const val OVERLAP_CHARS = 150

    /** A final chunk shorter than this is folded into the previous one instead of standing alone. */
    const val MIN_TAIL_CHARS = 200

    private val paragraphBreak = Regex("""\n\s*\n""")
    private val sentenceBreak = Regex("""(?<=[.!?。！？।॥])\s+""")
    private val delimiterCell = Regex(""":?-{3,}:?""")

    fun chunk(document: ExtractedDocument): List<TextChunk> {
        val chunks = mutableListOf<TextChunk>()
        for (section in document.sections) {
            for (body in chunkSection(section.text)) {
                chunks += TextChunk(
                    index = chunks.size,
                    heading = section.heading?.takeIf { it.isNotBlank() },
                    page = section.page,
                    text = body,
                    embeddingText = embeddingText(document.title, section.heading, body)
                )
            }
        }
        return chunks
    }

    /**
     * The text sent to the embedding model, in the document form gemini-embedding-2 asks for. Title and heading give
     * the chunk its context. Changing this changes the vectors, so change the embedder's model id with it.
     */
    fun embeddingText(title: String, heading: String?, body: String): String {
        val label = listOfNotNull(title.takeIf { it.isNotBlank() }, heading?.takeIf { it.isNotBlank() }).joinToString(", ")
        return "title: ${label.ifEmpty { "none" }} | text: $body"
    }

    /** One finished chunk. [overlap] is repeated text from the previous chunk, kept apart so folding never duplicates it. */
    private class Piece(val overlap: String, val content: String, val table: Boolean = false) {
        val text: String get() = if (overlap.isEmpty()) content else "$overlap $content"
    }

    private class Pending(val overlap: String, val content: StringBuilder) {
        val textLength: Int get() = overlap.length + (if (overlap.isEmpty()) 0 else 1) + content.length
    }

    private fun chunkSection(text: String): List<String> {
        val paragraphs = text.split(paragraphBreak).map { it.trim() }.filter { it.isNotEmpty() }
        val output = mutableListOf<Piece>()
        var pending: Pending? = null
        var previousProse: String? = null

        fun closePending() {
            val current = pending ?: return
            val piece = Piece(current.overlap, current.content.toString())
            output += piece
            previousProse = piece.text
            pending = null
        }

        for (paragraph in paragraphs) {
            if (isTable(paragraph)) {
                closePending()
                splitTable(paragraph.lines()).forEach { output += Piece("", it, table = true) }
                previousProse = null
                continue
            }
            for (unit in proseUnits(paragraph)) {
                val current = pending
                if (current != null && current.textLength + 2 + unit.length <= MAX_CHARS) {
                    current.content.append("\n\n").append(unit)
                } else {
                    closePending()
                    pending = Pending(overlapFrom(previousProse), StringBuilder(unit))
                }
            }
        }
        closePending()
        return foldShortTail(output).map { it.text }
    }

    /** Fold a tiny last chunk into its neighbour, but only when the result still fits comfortably. */
    private fun foldShortTail(pieces: List<Piece>): List<Piece> {
        if (pieces.size < 2) return pieces
        val last = pieces.last()
        val before = pieces[pieces.size - 2]
        if (last.table || before.table || last.content.length >= MIN_TAIL_CHARS) return pieces
        if (before.text.length + 2 + last.content.length > MAX_CHARS + MIN_TAIL_CHARS) return pieces
        return pieces.dropLast(2) + Piece(before.overlap, before.content + "\n\n" + last.content)
    }

    private fun isTable(paragraph: String): Boolean = paragraph.lines().count { '|' in it } >= 2

    /** Every returned unit is at most [MAX_CHARS] long. */
    private fun proseUnits(paragraph: String): List<String> {
        if (paragraph.length <= MAX_CHARS) return listOf(paragraph)
        val units = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in paragraph.split(sentenceBreak).map { it.trim() }.filter { it.isNotEmpty() }) {
            if (sentence.length > MAX_CHARS) {
                if (current.isNotEmpty()) units += current.toString().also { current.clear() }
                units += hardSplit(sentence)
            } else if (current.isNotEmpty() && current.length + 1 + sentence.length > MAX_CHARS) {
                units += current.toString().also { current.clear() }
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) units += current.toString()
        return units
    }

    /** Cuts an over-long run at the last space before the limit, or at the limit if there is none (URLs, CJK). */
    private fun hardSplit(text: String): List<String> {
        val pieces = mutableListOf<String>()
        var rest = text
        while (rest.length > MAX_CHARS) {
            var cut = rest.lastIndexOf(' ', MAX_CHARS).takeIf { it > MAX_CHARS / 2 } ?: MAX_CHARS
            if (cut < rest.length && Character.isLowSurrogate(rest[cut])) cut-- // never split an emoji in half
            pieces += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) pieces += rest
        return pieces.filter { it.isNotEmpty() }
    }

    /** The last whole sentences of [previous] that fit in [OVERLAP_CHARS], or "" if no sentence is short enough. */
    private fun overlapFrom(previous: String?): String {
        if (previous.isNullOrEmpty()) return ""
        val sentences = previous.split(sentenceBreak).map { it.trim() }.filter { it.isNotEmpty() }
        if (sentences.size < 2) return "" // the whole chunk is one sentence: repeating it would duplicate, not overlap
        val taken = ArrayDeque<String>()
        var length = 0
        for (sentence in sentences.asReversed()) {
            val added = sentence.length + if (taken.isEmpty()) 0 else 1
            if (length + added > OVERLAP_CHARS) break
            taken.addFirst(sentence)
            length += added
        }
        return taken.joinToString(" ")
    }

    private fun isDelimiterRow(line: String): Boolean =
        line.contains('|') && line.trim().trim('|').split('|').all { it.trim().matches(delimiterCell) }

    /** Packs whole records. The size limit is soft for a single row that is longer than it. */
    private fun splitTable(lines: List<String>): List<String> {
        val firstRecord = lines.indexOfFirst { '|' in it }
        val prefix = lines.take(firstRecord).toMutableList()
        var recordStart = firstRecord
        // A Markdown table has a header row then a delimiter row. Repeat both on every continuation.
        if (firstRecord + 1 < lines.size && isDelimiterRow(lines[firstRecord + 1])) {
            prefix += lines.subList(firstRecord, firstRecord + 2)
            recordStart += 2
        }
        val pieces = mutableListOf<String>()
        val records = mutableListOf<String>()
        fun content() = (prefix + records).joinToString("\n")
        for (line in lines.drop(recordStart)) {
            if (records.isNotEmpty() && content().length + line.length + 1 > MAX_CHARS) {
                pieces += content()
                records.clear()
            }
            records += line
        }
        if (records.isNotEmpty() || pieces.isEmpty()) pieces += content()
        return pieces
    }
}
