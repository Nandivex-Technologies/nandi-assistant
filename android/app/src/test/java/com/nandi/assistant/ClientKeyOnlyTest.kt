package com.nandi.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the rule that every Gemini call uses the API key the client pasted into the app, never a key that belongs to
 * the developer's Firebase project. Firebase is only for crash reports, analytics and the licence check.
 */
class ClientKeyOnlyTest {

    private val mainSources: List<File> by lazy {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun filesContaining(text: String) = mainSources.filter { text in it.readText() }.map { it.name }

    @Test fun noGeminiAccessThroughFirebase() {
        // Firebase AI Logic would call Gemini with the project's key. It must never be used.
        for (banned in listOf("com.google.firebase.ai", "FirebaseAI", "generativeModel(", "liveModel(", "GenerativeBackend")) {
            assertEquals("$banned must not be used", emptyList<String>(), filesContaining(banned))
        }
    }

    @Test fun noKeyIsBakedIntoTheBuild() {
        for (banned in listOf("GEMINI_API_KEY", "BuildConfig.GEMINI", "google_api_key", "current_key")) {
            assertEquals("$banned must not be used", emptyList<String>(), filesContaining(banned))
        }
        // No literal Google API key in the code. The redaction pattern in UserFacingError is a regex, not a key.
        val literalKey = Regex("\"AIza[0-9A-Za-z_-]{30,}\"")
        assertEquals(emptyList<String>(), mainSources.filter { literalKey.containsMatchIn(it.readText()) }.map { it.name })
    }

    @Test fun everyFileThatCallsGoogleAiTakesTheKeyFromTheKeyStore() {
        val callers = filesContaining("generativelanguage.googleapis.com")
        assertTrue("expected the embedder, the formatter and the live client", callers.size >= 3)
        // The live client is handed the key by the session, which reads it from the store (checked below).
        for (name in callers.filter { it != "GeminiLiveClient.kt" }) {
            val text = mainSources.first { it.name == name }.readText()
            assertTrue("$name must read the key from ApiKeyStore", "apiKeyStore" in text || "ApiKeyStore" in text)
        }
    }

    @Test fun theLiveClientIsHandedTheClientKeyByTheSession() {
        val session = mainSources.first { it.name == "VoiceSessionController.kt" }.readText()
        assertTrue("apiKeyStore.getKey()" in session)
        // The only key source in the session is the store; nothing else is read for a key.
        assertEquals(emptyList<String>(), filesContaining("FirebaseOptions").filter { it == "VoiceSessionController.kt" })
    }
}
