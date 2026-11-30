package com.nandi.assistant.knowledge.ingest

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Keeps the stack of open headings and renders it as a path such as "Policy > Leave > Casual leave". */
class HeadingPath {
    private val stack = mutableListOf<Pair<Int, String>>()

    fun open(level: Int, text: String) {
        while (stack.isNotEmpty() && stack.last().first >= level) stack.removeAt(stack.lastIndex)
        stack += level to text
    }

    fun current(): String? = stack.takeIf { it.isNotEmpty() }?.joinToString(" > ") { it.second }
}

/** Builds sections: text collects under the current heading path until the next heading starts a new section. */
internal class SectionBuilder {
    private val sections = mutableListOf<Section>()
    private val path = HeadingPath()
    private val body = StringBuilder()
    private var bodyHeading: String? = null

    fun heading(level: Int, text: String) {
        flush()
        path.open(level, text)
        bodyHeading = path.current()
    }

    fun paragraph(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (body.isNotEmpty()) body.append("\n\n")
        body.append(clean)
    }

    fun build(): List<Section> {
        flush()
        return sections.toList()
    }

    private fun flush() {
        val text = body.toString().trim()
        if (text.isNotEmpty()) sections += Section(bodyHeading, text)
        body.clear()
    }
}

/** Turns raw file bytes into text. UTF-8 (with or without a BOM) first, then Windows-1252 for old files. */
object TextDecoder {
    fun decode(bytes: ByteArray): String {
        val withoutBom = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else bytes
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(withoutBom)).toString()
        } catch (_: CharacterCodingException) {
            String(withoutBom, charset("windows-1252"))
        }
        return text.replace("\r\n", "\n").replace('\r', '\n').replace("\u0000", "")
    }
}

/** A .txt file is one section of text. */
object PlainTextParser {
    fun parse(title: String, text: String): ExtractedDocument {
        val clean = text.trim()
        return ExtractedDocument(title, if (clean.isEmpty()) emptyList() else listOf(Section(null, clean)))
    }
}

/** A Markdown file: each heading starts a section, and the heading path (A > B) travels with its text. */
object MarkdownParser {
    private val atxHeading = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")

    fun parse(title: String, text: String): ExtractedDocument {
        val builder = SectionBuilder()
        val paragraph = StringBuilder()
        var inFence = false

        fun flushParagraph() {
            builder.paragraph(paragraph.toString())
            paragraph.clear()
        }

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trimEnd()
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inFence = !inFence
                if (paragraph.isNotEmpty()) paragraph.append('\n')
                paragraph.append(line)
                continue
            }
            val heading = if (inFence) null else atxHeading.matchEntire(trimmed)
            when {
                heading != null -> {
                    flushParagraph()
                    builder.heading(heading.groupValues[1].length, heading.groupValues[2].trim())
                }
                line.isBlank() && !inFence -> flushParagraph()
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line)
                }
            }
        }
        flushParagraph()
        return ExtractedDocument(title, builder.build())
    }
}
