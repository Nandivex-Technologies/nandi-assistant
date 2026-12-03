package com.nandi.assistant.voice.live

import org.json.JSONArray
import org.json.JSONObject

/** The assistant's tools: look something up in the uploaded documents, and show a picture the admin added. */
object KnowledgeTool {
    const val NAME = "search_knowledge_base"
    const val MAX_QUERY_CHARS = 500

    fun declaration(): JSONObject = JSONObject()
        .put("name", NAME)
        .put(
            "description",
            "Searches the documents uploaded to this app. Call this for every question about the " +
                "organisation, its products, policies or any other topic the documents might cover."
        )
        .put(
            "parameters",
            JSONObject().put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject().put(
                        "query",
                        JSONObject().put("type", "STRING").put("description", "The user's question, in their own words.")
                    )
                )
                .put("required", JSONArray().put("query"))
        )

    /** With background thinking on, Gemini 4 Live accepts only non-blocking tools. */
    fun declarations(nonBlocking: Boolean = false): JSONArray {
        val tools = listOf(declaration(), ImageTool.declaration())
        if (nonBlocking) tools.forEach { it.put("behavior", "NON_BLOCKING") }
        return JSONArray(tools)
    }
}

/** Shows one of the pictures the admin added on the screen. */
object ImageTool {
    const val NAME = "show_image"

    fun declaration(): JSONObject = JSONObject()
        .put("name", NAME)
        .put(
            "description",
            "Shows a picture on the screen. Call this when the user asks to see, show or display a picture, photo or " +
                "image of something. It finds the best matching picture among the ones added to this app."
        )
        .put(
            "parameters",
            JSONObject().put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject().put(
                        "query",
                        JSONObject().put("type", "STRING")
                            .put("description", "What the picture should show, in a few words, for example \"school building\".")
                    )
                )
                .put("required", JSONArray().put("query"))
        )
}
