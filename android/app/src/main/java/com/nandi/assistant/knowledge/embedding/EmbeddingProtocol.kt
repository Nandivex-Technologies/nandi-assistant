package com.nandi.assistant.knowledge.embedding

import org.json.JSONArray
import org.json.JSONObject

/** Pure request and response JSON for the Gemini embedding REST API, apart from the network so it can be unit tested. */
object EmbeddingProtocol {

    /** gemini-embedding-2 takes no taskType field: the task is written into the text. */
    fun queryText(query: String): String = "task: search result | query: $query"

    fun singleBody(model: String, text: String, dimensions: Int): JSONObject = JSONObject()
        .put("model", "models/$model")
        .put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text))))
        .put("outputDimensionality", dimensions)

    fun parseSingle(raw: String, dimensions: Int): FloatArray {
        val values = try {
            JSONObject(raw).getJSONObject("embedding").getJSONArray("values")
        } catch (e: Exception) {
            throw EmbeddingFormatException("The embedding response had no vector.")
        }
        return vectorOf(values, dimensions)
    }

    private fun vectorOf(values: JSONArray, dimensions: Int): FloatArray {
        if (values.length() != dimensions) {
            throw EmbeddingFormatException("Expected $dimensions dimensions but received ${values.length()}.")
        }
        return EmbeddingMath.l2Normalize(FloatArray(dimensions) { values.getDouble(it).toFloat() })
    }
}
