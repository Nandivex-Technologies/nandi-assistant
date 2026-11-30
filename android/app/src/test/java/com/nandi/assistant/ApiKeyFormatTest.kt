package com.nandi.assistant

import com.nandi.assistant.settings.ApiKeyFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiKeyFormatTest {
    private val key = "AIzaSyExample-Example_Example0123456789".take(39).padEnd(39, '0')

    @Test fun quotesAndLabelsAroundAKeyAreRemoved() {
        assertEquals(key, ApiKeyFormat.clean("\"$key\""))
        assertEquals(key, ApiKeyFormat.clean("GEMINI_API_KEY=$key"))
        assertEquals(key, ApiKeyFormat.clean("$key\r\n"))
    }

    @Test fun aPlainKeyIsKept() = assertEquals(key, ApiKeyFormat.clean(key))

    @Test fun spacesAndNewlinesAreRemoved() = assertEquals(key, ApiKeyFormat.clean("  $key \n"))

    @Test fun invisibleCharactersFromAChatAppAreRemoved() {
        assertEquals(key, ApiKeyFormat.clean("\u200B$key\uFEFF"))
        assertEquals(key, ApiKeyFormat.clean(key.take(10) + "\u200B" + key.drop(10)))
    }

    @Test fun aKeyWithADotIsKeptWhole() {
        val dotted = "AQ.Ab8Example-Example_Example0123456789"
        assertEquals(dotted, ApiKeyFormat.clean(dotted))
        assertEquals(dotted, ApiKeyFormat.clean(" \"$dotted\"\n"))
    }

    @Test fun somethingThatCannotBeAKeyIsRejected() {
        assertNull(ApiKeyFormat.clean(""))
        assertNull(ApiKeyFormat.clean("short"))
        assertNull(ApiKeyFormat.clean("AIza-too-short"))
    }
}
