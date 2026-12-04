package com.nandi.assistant

import com.nandi.assistant.knowledge.store.DocumentEditor
import com.nandi.assistant.ui.admin.DocumentPreview
import com.nandi.assistant.voice.audio.PlaybackLevels
import com.nandi.assistant.voice.audio.visualLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewAndLevelTest {
    private fun blocks(vararg texts: String) = texts.mapIndexed { index, text -> DocumentEditor.Block(index, text) }

    @Test fun chunkMarksBecomeHeadingsAndPiecesOfOneTopicAreJoined() {
        val sections = DocumentPreview.sections(blocks("# Leave | Twenty days.", "# Leave | Carried over.", "# Travel | By train."))
        assertEquals(listOf("Leave", "Travel"), sections.map { it.heading })
        assertEquals("Twenty days.\n\nCarried over.", sections.first().text)
    }

    @Test fun textRepeatedFromTheChunkBeforeIsShownOnce() {
        val repeated = "Claims need a receipt."
        val sections = DocumentPreview.sections(blocks("Travel is approved early. $repeated", "$repeated Meals are paid daily."))
        assertEquals("Meals are paid daily.", sections.last().text)
    }

    @Test fun theWaveIgnoresRoomNoiseAndFillsUpForLoudSpeech() {
        assertEquals(0f, visualLevel(0.001f), 0f)
        assertEquals(1f, visualLevel(0.5f), 0f)
        assertTrue(visualLevel(0.05f) > 0.4f)
    }

    @Test fun theWaveFollowsWhereThePlaybackIs() {
        val levels = PlaybackLevels(sliceFrames = 2)
        // Two slices of two frames: a silent one, then a loud one.
        levels.add(0, byteArrayOf(0, 0, 0, 0, 0, 64, 0, 64))
        assertEquals(0f, levels.levelAt(1), 0f)
        assertEquals(1f, levels.levelAt(2), 0f)
        assertEquals(0f, levels.levelAt(4), 0f)
    }
}
