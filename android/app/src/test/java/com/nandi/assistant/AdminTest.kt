package com.nandi.assistant

import com.nandi.assistant.settings.AssistantOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminTest {

    @Test fun onlyApprovedSessionLengthsAreAccepted() {
        assertTrue(AssistantOptions.isApprovedSessionMinutes(15))
        assertTrue(AssistantOptions.isApprovedSessionMinutes(60))
        assertFalse(AssistantOptions.isApprovedSessionMinutes(0))
        assertFalse(AssistantOptions.isApprovedSessionMinutes(1_000))
        assertEquals(15, AssistantOptions.defaultSessionMinutes)
    }
}
