package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.DocumentType
import com.nandi.assistant.knowledge.ingest.SourceStore
import com.nandi.assistant.knowledge.search.KnowledgeToolResponse
import com.nandi.assistant.prompt.PromptComposer
import com.nandi.assistant.settings.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerWordingTest {
    @Test fun theAssistantIsToldNotToNameItsSources() {
        val results = KnowledgeToolResponse.results(listOf("[Source: Leave > Rules] Twenty days."))
        assertTrue(results.contains("Never say where the information comes from"))
        assertFalse(results.contains("mention the document title"))

        val prompt = PromptComposer.compose(AssistantSettings(), emptyList(), null)
        assertTrue(prompt.contains("Never say where an answer comes from"))
        assertFalse(prompt.contains("Mention the document title"))
    }

    @Test fun wordTextAndMarkdownFilesCanBeAdded() {
        assertEquals(
            setOf(DocumentType.PDF, DocumentType.DOCX, DocumentType.TEXT, DocumentType.MARKDOWN),
            SourceStore.ACCEPTED
        )
        assertEquals(DocumentType.DOCX, DocumentType.detect(null, "Policy.docx"))
        assertEquals(DocumentType.MARKDOWN, DocumentType.detect("application/octet-stream", "notes.md"))
        assertEquals(DocumentType.TEXT, DocumentType.detect("text/plain", "notes.txt"))
    }
}
