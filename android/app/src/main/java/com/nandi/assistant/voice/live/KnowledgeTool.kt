package com.nandi.assistant.voice.live

import org.json.JSONArray
import org.json.JSONObject
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The assistant's tools: look something up in the uploaded documents, show a picture the admin added, and tell the time. */
object KnowledgeTool {
    const val NAME = "search_knowledge_base"
    const val MAX_QUERY_CHARS = 500

    fun declaration(): JSONObject = JSONObject()
        .put("name", NAME)
        .put(
            "description",
            "Searches the documents uploaded to this app and returns the matching passages. When documents are available, call this for each " +
                "question about the organisation, its people, products, policies or any other topic the documents " +
                "might cover. Retry once with different words if the passages do not answer the question."
        )
        .put(
            "parameters",
            JSONObject().put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject().put(
                        "query",
                        JSONObject().put("type", "STRING").put(
                            "description",
                            "A complete search question that makes sense on its own, with pronouns replaced by what they " +
                                "refer to and names, numbers and dates kept exactly. If the user is not speaking English, " +
                                "add the key terms in English as well."
                        )
                    )
                )
                .put("required", JSONArray().put("query"))
        )

    fun declarations(): JSONArray =
        JSONArray().put(declaration()).put(ImageTool.declaration()).put(DateTimeTool.declaration())
}

/** Tells the model the date and time on the phone, which it cannot know by itself. */
object DateTimeTool {
    const val NAME = "get_date_time"
    private val format = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, h:mm a", Locale.ENGLISH)

    fun declaration(): JSONObject = JSONObject()
        .put("name", NAME)
        .put(
            "description",
            "Gets the current date, day of the week and time on this phone. Call this when the user asks for the " +
                "date, day or time, or when an answer depends on today's date."
        )

    fun answer(now: ZonedDateTime = ZonedDateTime.now()): String =
        "status=ok\nNow: ${format.format(now)}\nTime zone: ${now.zone.id} (UTC${now.offset.id})"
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
