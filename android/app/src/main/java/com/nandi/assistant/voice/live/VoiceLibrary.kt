package com.nandi.assistant.voice.live

import android.util.Log
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.util.AppIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** One extra male voice from the online library, under the name this app shows for it. */
data class LibraryVoice(val id: String, val name: String, val detail: String)

/** Reads the voices offered beyond the built-in ones, with the key saved on this phone. */
@Singleton
class VoiceLibrary @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val identity: AppIdentity
) {
    private val client = HttpClients.shared.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()

    /** The male voices of the Indian library. Empty when there is no key or Google cannot be reached. */
    suspend fun maleVoices(): List<LibraryVoice> = withContext(Dispatchers.IO) {
        val key = apiKeyStore.getKey() ?: return@withContext emptyList()
        try {
            val url = "$URL?type=prebuilt&gender=male&language_code=$LIBRARY_LOCALE&page_size=$PAGE_SIZE"
            val request = identity.apply(Request.Builder().url(url).header("x-goog-api-key", key)).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) parse(response.body?.string().orEmpty()) else emptyList()
            }
        } catch (e: Exception) {
            Log.w("VoiceLibrary", "voice list failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    companion object {
        private const val URL = "https://generativelanguage.googleapis.com/v1beta/voices"
        private const val PAGE_SIZE = 100
        /** Which part of the library is listed. It does not limit the language spoken in a conversation. */
        private const val LIBRARY_LOCALE = "hi-IN"

        /** Names given to library voices, so the service's own labels are never shown. At least one per listed voice. */
        private val NAMES = """
            Aakash Aarav Abhay Abhinav Advait Ajay Akhil Alok Aman Amar
            Amit Amol Anay Aniket Anirudh Ankit Ansh Anuj Arnav Arun
            Ashwin Atharv Atul Avinash Ayush Bharat Bhaskar Bhavesh Chetan Chirag
            Daksh Darshan Deepak Devansh Dhruv Dinesh Divyansh Eklavya Girish Gopal
            Hardik Harsh Hemant Himanshu Hitesh Indrajit Jatin Jayant Kailash Kamal
            Kartik Karan Kaushal Keshav Kiran Krish Kunal Lakshya Lalit Lokesh
            Madhav Mahesh Mayank Mihir Mohan Mohit Mukesh Nakul Naman Naveen
            Neeraj Nikhil Nilesh Nitin Om Pankaj Parth Pavan Piyush Pranav
            Prateek Praveen Raghav Rahul Rajat Rajeev Rakesh Ramesh Ranveer Ravi
            Rishabh Ritesh Sachin Sameer Sandeep Sanjay Saurabh Shantanu Shreyas Shubham
            Sumit Sunil Suraj Tanmay Tarun Tejas Uday Ujjwal Utkarsh Vaibhav
            Vedant Vijay Vinay Vineet Vishal Vivek Yatin Yogesh
        """.trim().split(Regex("\\s+"))

        /**
         * Keeps only entries marked male, whatever the filter returned. Names are handed out in id order, so the same
         * list always gets the same names. Anything unreadable gives an empty list.
         */
        fun parse(body: String): List<LibraryVoice> {
            val voices = runCatching { JSONObject(body).optJSONArray("voices") }.getOrNull() ?: return emptyList()
            return (0 until voices.length()).mapNotNull { voices.optJSONObject(it) }
                .filter { it.optString("id").isNotBlank() && it.optString("gender").equals("male", ignoreCase = true) }
                .sortedBy { it.optString("id") }
                .take(NAMES.size)
                .mapIndexed { i, voice -> LibraryVoice(voice.optString("id"), NAMES[i], tone(voice.optString("pitch"))) }
        }

        private fun tone(pitch: String): String = when (pitch.lowercase()) {
            "low" -> "Deep tone"
            "medium" -> "Balanced tone"
            "high" -> "Bright tone"
            else -> ""
        }
    }
}
