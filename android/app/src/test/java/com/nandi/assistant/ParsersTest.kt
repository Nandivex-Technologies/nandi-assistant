package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.DocxParser
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.MarkdownParser
import com.nandi.assistant.knowledge.ingest.PlainTextParser
import com.nandi.assistant.knowledge.ingest.TextDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ParsersTest {

    // ---- decoding and plain text ----

    @Test
    fun decoderStripsBomAndNormalisesLineEndings() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a\r\nb\rc".toByteArray()
        assertEquals("a\nb\nc", TextDecoder.decode(bytes))
    }

    @Test
    fun decoderKeepsHindiUtf8() {
        assertEquals("नमस्ते", TextDecoder.decode("नमस्ते".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun decoderFallsBackToWindows1252ForInvalidUtf8() {
        // 0xE9 alone is "é" in Windows-1252 but an invalid UTF-8 sequence.
        assertEquals("café", TextDecoder.decode(byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())))
    }

    @Test
    fun plainTextIsOneSectionAndBlankTextIsNone() {
        assertEquals(1, PlainTextParser.parse("T", "  hello  ").sections.size)
        assertTrue(PlainTextParser.parse("T", " \n ").sections.isEmpty())
    }

    // ---- markdown ----

    @Test
    fun markdownHeadingsBecomeSectionsWithAPath() {
        val doc = MarkdownParser.parse(
            "Handbook",
            """
            Intro line.

            # Leave
            Basics.

            ## Casual
            Twelve days.

            ## Sick
            Ten days.

            # Travel
            Book early.
            """.trimIndent()
        )
        assertEquals(
            listOf<String?>(null, "Leave", "Leave > Casual", "Leave > Sick", "Travel"),
            doc.sections.map { it.heading }
        )
        assertEquals("Twelve days.", doc.sections[2].text)
    }

    @Test
    fun hashLinesInsideCodeFencesAreNotHeadings() {
        val doc = MarkdownParser.parse("T", "# Real\nText\n```\n# not a heading\n```\nMore")
        assertEquals(listOf<String?>("Real"), doc.sections.map { it.heading })
        assertTrue(doc.sections.single().text.contains("# not a heading"))
    }

    @Test
    fun markdownHeadingWithTrailingHashesIsCleaned() {
        val doc = MarkdownParser.parse("T", "## Title ##\nbody")
        assertEquals("Title", doc.sections.single().heading)
    }

    // ---- docx ----

    private fun docx(bodyXml: String, entryName: String = "word/document.xml", prologue: String = ""): ByteArray {
        val xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>$prologue
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$bodyXml</w:body></w:document>"""
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(xml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    private fun p(text: String, style: String? = null) =
        "<w:p>" + (style?.let { """<w:pPr><w:pStyle w:val="$it"/></w:pPr>""" } ?: "") + "<w:r><w:t>$text</w:t></w:r></w:p>"

    private fun parse(bytes: ByteArray) = DocxParser.parse("Doc", ByteArrayInputStream(bytes))

    @Test
    fun docxHeadingsAndParagraphsBecomeSections() {
        val doc = parse(docx(p("Policy", "Heading1") + p("Applies to all staff.") + p("Leave", "Heading2") + p("24 days.")))
        assertEquals(listOf<String?>("Policy", "Policy > Leave"), doc.sections.map { it.heading })
        assertEquals("Applies to all staff.", doc.sections[0].text)
        assertEquals("24 days.", doc.sections[1].text)
    }

    @Test
    fun docxTitleStyleIsALevelOneHeading() {
        val doc = parse(docx(p("Handbook", "Title") + p("Text")))
        assertEquals("Handbook", doc.sections.single().heading)
    }

    @Test
    fun docxTabsAndBreaksAreKept() {
        val doc = parse(docx("""<w:p><w:r><w:t>a</w:t><w:tab/><w:t>b</w:t><w:br/><w:t>c</w:t></w:r></w:p>"""))
        assertEquals("a\tb\nc", doc.sections.single().text)
    }

    @Test
    fun docxTableBecomesMarkdownRowsWithHeaderDelimiter() {
        fun cell(t: String) = "<w:tc>${p(t)}</w:tc>"
        fun row(vararg c: String) = "<w:tr>${c.joinToString("") { cell(it) }}</w:tr>"
        val doc = parse(docx("<w:tbl>${row("Name", "Days")}${row("Casual", "12")}${row("Sick", "10")}</w:tbl>"))
        assertEquals("| Name | Days |\n| --- | --- |\n| Casual | 12 |\n| Sick | 10 |", doc.sections.single().text)
    }

    @Test
    fun docxPipeInsideACellDoesNotBreakTheTable() {
        val doc = parse(docx("<w:tbl><w:tr><w:tc>${p("a|b")}</w:tc><w:tc>${p("c")}</w:tc></w:tr></w:tbl>"))
        assertTrue(doc.sections.single().text.startsWith("| a/b | c |"))
    }

    @Test
    fun docxNestedTableTextLandsInTheOuterCell() {
        val inner = "<w:tbl><w:tr><w:tc>${p("inner")}</w:tc></w:tr></w:tbl>"
        val doc = parse(docx("<w:tbl><w:tr><w:tc>${p("outer")}$inner</w:tc></w:tr></w:tbl>"))
        assertTrue(doc.sections.single().text.contains("outer inner"))
    }

    @Test
    fun docxWithoutDocumentXmlIsRejectedWithAUserMessage() {
        val error = assertThrows(IngestException::class.java) { parse(docx("<w:p/>", entryName = "other.xml")) }
        assertTrue(error.userMessage.contains(".docx"))
        assertThrows(IngestException::class.java) { parse("not a zip".toByteArray()) }
    }

    @Test
    fun docxWithADoctypeIsRejectedRatherThanExpanded() {
        val bytes = docx(p("x"), prologue = """<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>""")
        assertThrows(IngestException::class.java) { parse(bytes) }
    }

    // ---- file types ----

    @Test
    fun documentTypeIsDetectedFromMimeThenExtension() {
        assertEquals(DocumentType.PDF, DocumentType.detect("application/pdf", "x"))
        assertEquals(DocumentType.PDF, DocumentType.detect(null, "Report.PDF"))
        assertEquals(DocumentType.DOCX, DocumentType.detect(null, "a.docx"))
        assertEquals(DocumentType.MARKDOWN, DocumentType.detect("text/markdown", "a"))
        assertEquals(DocumentType.TEXT, DocumentType.detect("text/plain; charset=utf-8", "a"))
        assertNull(DocumentType.detect("image/png", "scan"))
        assertNull(DocumentType.detect("application/octet-stream", "scan.JPG"))
        assertNull(DocumentType.detect("application/zip", "a.zip"))
        assertNull(DocumentType.detect("image/gif", "a.gif"))
    }
}
