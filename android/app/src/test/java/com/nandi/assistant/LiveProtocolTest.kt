package com.nandi.assistant

import com.nandi.assistant.settings.AssistantOptions
import com.nandi.assistant.voice.live.LibraryVoice
import com.nandi.assistant.voice.live.VoiceLibrary
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.voice.live.HistoryTurn
import com.nandi.assistant.voice.live.LiveEvent
import com.nandi.assistant.voice.live.LiveProtocol
import com.nandi.assistant.voice.live.ToolResult
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LiveProtocolTest {

    private val pcm = byteArrayOf(1, 2, 3, 4)
    private val pcmBase64 = Base64.getEncoder().encodeToString(pcm)

    @Test
    fun setupMessageCarriesModelVoiceToolAndPrompt() {
        val settings = AssistantSettings(voiceName = "Charon", languageCode = "hi-IN")
        val setup = LiveProtocol.buildSetupMessage("gemini-test", "Be brief.", settings, resumeHandle = null)
            .getJSONObject("setup")

        assertEquals("models/gemini-test", setup.getString("model"))
        assertEquals(
            "Charon",
            setup.getJSONObject("generationConfig").getJSONObject("speechConfig")
                .getJSONObject("voiceConfig").getJSONObject("prebuiltVoiceConfig").getString("voiceName")
        )
        assertEquals("hi-IN", setup.getJSONObject("generationConfig").getJSONObject("speechConfig").getString("languageCode"))
        assertEquals(
            "Be brief.",
            setup.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        )
        val tools = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        assertEquals(2, tools.length())
        assertEquals("search_knowledge_base", tools.getJSONObject(0).getString("name"))
        assertEquals("show_image", tools.getJSONObject(1).getString("name"))
        assertFalse(setup.getJSONObject("sessionResumption").has("handle"))
    }

    @Test
    fun fastThinkingKeepsToolsBlocking() {
        val setup = LiveProtocol.buildSetupMessage("m", "p", AssistantSettings(), resumeHandle = null).getJSONObject("setup")
        assertEquals("MINIMAL", setup.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertFalse(setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0).has("behavior"))
    }

    @Test
    fun deeperThinkingSendsTheLevelAndNonBlockingTools() {
        val settings = AssistantSettings(thinkingLevel = AssistantOptions.ThinkingLevel.HIGH)
        val setup = LiveProtocol.buildSetupMessage("m", "p", settings, resumeHandle = null).getJSONObject("setup")
        assertEquals("HIGH", setup.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"))
        val tools = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        for (i in 0 until tools.length()) assertEquals("NON_BLOCKING", tools.getJSONObject(i).getString("behavior"))
    }

    @Test
    fun aTurnThatIsStillInProgressDoesNotEndTheExchange() {
        val busy = LiveProtocol.parseServerMessage("""{"serverContent":{"turnComplete":true,"interactionStatus":"IN_PROGRESS"}}""")
        assertEquals(listOf(LiveEvent.StillThinking), busy)
        val done = LiveProtocol.parseServerMessage("""{"serverContent":{"turnComplete":true,"interactionStatus":"IDLE"}}""")
        assertEquals(listOf(LiveEvent.TurnComplete), done)
    }

    @Test
    fun onlyMaleLibraryVoicesAreKept() {
        val body = """{"voices":[{"id":"a","gender":"male","display_name":"Arun","accent":"Indian"},{"id":"b","gender":"female"}]}"""
        assertEquals(listOf(LibraryVoice("a", "Arun", "Indian")), VoiceLibrary.parse(body))
        assertEquals(emptyList<LibraryVoice>(), VoiceLibrary.parse("not json"))
    }

    @Test
    fun setupMessageIncludesResumeHandleWhenGiven() {
        val setup = LiveProtocol.buildSetupMessage("m", "p", AssistantSettings(), resumeHandle = "h-1").getJSONObject("setup")
        assertEquals("h-1", setup.getJSONObject("sessionResumption").getString("handle"))
    }

    @Test
    fun historyMessageIsNullWhenEmptyAndKeepsRolesOtherwise() {
        assertNull(LiveProtocol.buildHistoryMessage(emptyList()))
        val message = LiveProtocol.buildHistoryMessage(listOf(HistoryTurn("user", "hi"), HistoryTurn("model", "hello")))!!
            .getJSONObject("clientContent")
        assertFalse(message.getBoolean("turnComplete"))
        assertEquals("model", message.getJSONArray("turns").getJSONObject(1).getString("role"))
    }

    @Test
    fun audioMessageRoundTripsThroughBase64() {
        val audio = LiveProtocol.buildAudioMessage(pcm).getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
        assertArrayEquals(pcm, Base64.getDecoder().decode(audio.getString("data")))
    }

    @Test
    fun toolResponseMessageHoldsEveryResultInOneFrame() {
        val message = LiveProtocol.buildToolResponseMessage(listOf(ToolResult("a", "t", "one"), ToolResult("b", "t", "two")))
            .getJSONObject("toolResponse").getJSONArray("functionResponses")
        assertEquals(2, message.length())
        assertEquals("two", message.getJSONObject(1).getJSONObject("response").getString("result"))
    }

    @Test
    fun setupCompleteIsASingleEvent() {
        assertEquals(listOf(LiveEvent.SetupComplete), LiveProtocol.parseServerMessage("""{"setupComplete":{}}"""))
    }

    @Test
    fun garbageAndUnknownFramesProduceNoEvents() {
        assertTrue(LiveProtocol.parseServerMessage("not json").isEmpty())
        assertTrue(LiveProtocol.parseServerMessage("""{"somethingElse":1}""").isEmpty())
    }

    @Test
    fun serverContentYieldsAudioTranscriptsAndTurnCompleteInOrder() {
        val raw = JSONObject(
            """{"serverContent":{
                "modelTurn":{"parts":[{"inlineData":{"data":"$pcmBase64"}}]},
                "inputTranscription":{"text":"hello"},
                "outputTranscription":{"text":"hi there"},
                "turnComplete":true}}"""
        ).toString()

        val events = LiveProtocol.parseServerMessage(raw)

        assertEquals(4, events.size)
        assertArrayEquals(pcm, (events[0] as LiveEvent.Audio).pcm)
        assertEquals(LiveEvent.InputTranscript("hello"), events[1])
        assertEquals(LiveEvent.OutputTranscript("hi there"), events[2])
        assertEquals(LiveEvent.TurnComplete, events[3])
    }

    @Test
    fun turnCompleteComesAfterToolCallWhenBothArriveTogether() {
        val raw = """{"serverContent":{"turnComplete":true},
            "toolCall":{"functionCalls":[{"id":"c1","name":"search_knowledge_base","args":{"query":"fees"}}]}}"""

        val events = LiveProtocol.parseServerMessage(raw)

        assertTrue(events[0] is LiveEvent.ToolCall)
        assertEquals("fees", (events[0] as LiveEvent.ToolCall).calls.single().args.getString("query"))
        assertEquals(LiveEvent.TurnComplete, events[1])
    }

    @Test
    fun toolCallsMissingIdOrNameAreDropped() {
        val raw = """{"toolCall":{"functionCalls":[{"name":"x"},{"id":"c2"},{"id":"c3","name":"ok"}]}}"""
        val calls = (LiveProtocol.parseServerMessage(raw).single() as LiveEvent.ToolCall).calls
        assertEquals(listOf("c3"), calls.map { it.id })
    }

    @Test
    fun interruptionCancellationGoAwayAndResumptionAreParsed() {
        val events = LiveProtocol.parseServerMessage(
            """{"serverContent":{"interrupted":true},
                "toolCallCancellation":{"ids":["a","b"]},
                "goAway":{"timeLeft":"5s"},
                "sessionResumptionUpdate":{"newHandle":"h2","resumable":true}}"""
        )
        assertEquals(LiveEvent.Interrupted, events[0])
        assertEquals(LiveEvent.ToolCallCancellation(listOf("a", "b")), events[1])
        assertEquals(LiveEvent.GoAway("5s"), events[2])
        assertEquals(LiveEvent.Resumption("h2", true), events[3])
    }

    @Test
    fun serverErrorCarriesItsMessage() {
        val event = LiveProtocol.parseServerMessage("""{"error":{"message":"boom"}}""").single()
        assertEquals(LiveEvent.ServerError("boom"), event)
    }
}
