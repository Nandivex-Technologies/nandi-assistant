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

    @Test fun theCreditNamesNirmanLabs() {
        assertEquals("Developed by Nirman Labs", BrandConfig.DEVELOPED_BY)
    }

    @Test fun onlyFemaleVoicesAreOffered() {
        assertTrue(AssistantOptions.voices.isNotEmpty())
        assertTrue(AssistantOptions.voices.all { it.gender == "Female" })
    }

    @Test fun theDefaultVoiceIsFemaleAndApproved() {
        assertTrue(AssistantOptions.isApprovedVoice(AssistantOptions.defaultVoice))
        assertEquals("Female", AssistantOptions.voiceGender(AssistantOptions.defaultVoice))
    }

    @Test fun aMaleVoiceSavedEarlierIsNoLongerApprovedSoTheDefaultTakesOver() {
        for (name in listOf("Algieba", "Puck", "Charon", "Orus")) assertFalse(AssistantOptions.isApprovedVoice(name))
    }

    @Test fun thePromptUsesTheBrandNameAndFeminineForms() {
        val prompt = PromptComposer.compose(AssistantSettings(), emptyList(), null)
        assertTrue(prompt.contains("You are Nandi"))
        assertTrue(prompt.contains("feminine"))
    }
}
