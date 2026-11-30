package com.nandi.assistant.knowledge.ingest

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/**
 * Reads the text of a .docx file: paragraphs, headings (Word's Heading 1-6 and Title styles) and tables. Only
 * word/document.xml is read, so headers, footers, comments and tracked-change metadata are ignored.
 *
 * A .docx is a zip, so the decompressed size is capped to stop a small file from expanding into gigabytes.
 */
object DocxParser {
    const val MAX_XML_BYTES = 64L * 1024 * 1024
    private const val DOCUMENT_ENTRY = "word/document.xml"
    private val headingStyle = Regex("""(?i)^heading\s*([1-9])$""")

    fun parse(title: String, input: InputStream): ExtractedDocument {
        val xml = ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.firstOrNull { it.name == DOCUMENT_ENTRY }
                ?: throw IngestException("This does not look like a Word .docx file. It may be an old .doc or password protected.")
            readCapped(zip)
        }
        val handler = DocxHandler()
        try {
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                // Never load a DTD or external entity from an uploaded file. Not every parser knows every feature.
                trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                trySetFeature("http://xml.org/sax/features/external-general-entities", false)
                trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            factory.newSAXParser().parse(InputSource(xml.inputStream()), handler)
        } catch (e: IngestException) {
            throw e
        } catch (e: Exception) {
            throw IngestException("This Word file could not be read. It may be damaged.", e)
        }
        return ExtractedDocument(title, handler.sections())
    }

    private fun SAXParserFactory.trySetFeature(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // This parser does not support the feature.
        }
    }

    private fun readCapped(stream: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_XML_BYTES) throw IngestException("This Word file is too large to read.")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private class DocxHandler : DefaultHandler() {
        private val sections = SectionBuilder()

        private val paragraphText = StringBuilder()
        private var paragraphStyle: String? = null
        private var inText = false

        private var tableDepth = 0
        private val tableRows = mutableListOf<List<String>>()
        private var rowCells = mutableListOf<String>()
        private val cellText = StringBuilder()

        fun sections(): List<Section> = sections.build()

        override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes) {
            when (localName) {
                "p" -> { paragraphText.setLength(0); paragraphStyle = null }
                "pStyle" -> if (paragraphStyle == null) paragraphStyle = attributeValue(attributes, "val")
                "t" -> inText = true
                "tab" -> paragraphText.append('\t')
                "br", "cr" -> paragraphText.append('\n')
                "tbl" -> {
                    tableDepth++
                    if (tableDepth == 1) tableRows.clear()
                }
                "tr" -> if (tableDepth == 1) rowCells = mutableListOf()
                "tc" -> if (tableDepth == 1) cellText.setLength(0)
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inText) paragraphText.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String, qName: String?) {
            when (localName) {
                "t" -> inText = false
                "p" -> endParagraph()
                "tc" -> if (tableDepth == 1) rowCells += cellText.toString().trim().replace('|', '/')
                "tr" -> if (tableDepth == 1 && rowCells.isNotEmpty()) tableRows += rowCells.toList()
                "tbl" -> {
                    if (tableDepth == 1) emitTable()
                    tableDepth--
                }
            }
        }

        private fun endParagraph() {
            val text = paragraphText.toString().trim()
            paragraphText.setLength(0)
            if (tableDepth > 0) {
                // Paragraphs inside a cell, nested tables included, are joined into that cell.
                if (text.isNotEmpty()) {
                    if (cellText.isNotEmpty()) cellText.append(' ')
                    cellText.append(text)
                }
                return
            }
            if (text.isEmpty()) return
            val level = headingLevel(paragraphStyle)
            if (level != null) sections.heading(level, text.replace('\n', ' ')) else sections.paragraph(text)
        }

        /** A table becomes Markdown-style rows, so the chunker keeps rows whole and repeats the header row. */
        private fun emitTable() {
            val rows = tableRows.filter { row -> row.any { it.isNotEmpty() } }
            if (rows.isEmpty()) return
            val width = rows.maxOf { it.size }
            fun line(row: List<String>) = "| " + (row + List(width - row.size) { "" }).joinToString(" | ") + " |"
            val text = buildList {
                add(line(rows.first()))
                add("| " + List(width) { "---" }.joinToString(" | ") + " |")
                rows.drop(1).forEach { add(line(it)) }
            }.joinToString("\n")
            sections.paragraph(text)
        }

        private fun headingLevel(style: String?): Int? {
            style ?: return null
            if (style.equals("Title", ignoreCase = true)) return 1
            return headingStyle.matchEntire(style)?.groupValues?.get(1)?.toInt()
        }

        private fun attributeValue(attributes: Attributes, local: String): String? {
            for (i in 0 until attributes.length) if (attributes.getLocalName(i) == local) return attributes.getValue(i)
            return null
        }
    }
}
