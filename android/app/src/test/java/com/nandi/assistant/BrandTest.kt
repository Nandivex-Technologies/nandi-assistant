package com.nandi.assistant

import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.prompt.PromptComposer
import com.nandi.assistant.settings.AssistantOptions
import com.nandi.assistant.settings.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandTest {

    @Test fun theAssistantIsCalledNandi() {
        assertEquals("Nandi", BrandConfig.ASSISTANT_NAME)
        assertEquals("Nandi", AssistantSettings().assistantName)
    }

    @Test fun theCreditNamesNandiVex() {
        assertEquals("Developed by NandiVex Technologies", BrandConfig.DEVELOPED_BY)
    }

    @Test fun onlyMaleVoicesAreOffered() {
        assertTrue(AssistantOptions.voices.isNotEmpty())
        assertTrue(AssistantOptions.voices.all { it.gender == "Male" })
    }

    @Test fun theDefaultVoiceIsMaleAndApproved() {
        assertTrue(AssistantOptions.isApprovedVoice(AssistantOptions.defaultVoice))
        assertEquals("Male", AssistantOptions.voiceGender(AssistantOptions.defaultVoice))
    }

    @Test fun aFemaleVoiceSavedEarlierIsNoLongerApprovedSoTheDefaultTakesOver() {
        for (name in listOf("Zephyr", "Kore", "Aoede", "Sulafat")) assertFalse(AssistantOptions.isApprovedVoice(name))
    }

    @Test fun thePromptUsesTheBrandNameAndMasculineForms() {
        val prompt = PromptComposer.compose(AssistantSettings(), emptyList(), null)
        assertTrue(prompt.contains("You are Nandi"))
        assertTrue(prompt.contains("masculine"))
    }

    @Test fun thePromptSaysWhoDevelopedTheAssistantEvenWithACustomPersona() {
        val prompt = PromptComposer.compose(AssistantSettings(), emptyList(), "You are the friendly HR desk of Acme.")
        assertTrue(prompt.contains("a voice assistant developed by NandiVex Technologies"))
        assertTrue(prompt.contains("say you were developed by NandiVex Technologies"))
    }
}
