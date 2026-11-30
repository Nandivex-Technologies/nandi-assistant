package com.nandi.assistant.voice.session

import com.nandi.assistant.settings.AssistantSettings

/** Looks something up in the uploaded documents. Returns the complete tool-response text for the model. */
interface KnowledgeSearcher {
    suspend fun search(query: String): String
}

/** A picture the assistant chose to show. [path] is the saved file on this device. */
data class ShownImage(val id: Long, val title: String, val path: String)

/** Finds the picture a spoken request asks for, or null when none of the added pictures fits. */
interface ImageFinder {
    suspend fun find(query: String): ShownImage?
}

/** Builds the system instruction a Live session starts with. */
interface SystemPromptProvider {
    suspend fun systemInstruction(settings: AssistantSettings): String
}

