package com.nandi.assistant

import com.nandi.assistant.support.BugReport
import com.nandi.assistant.support.BugReportClient
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BugReportTest {

    private val good = BugReport("Mic stops", "The mic stops after one question.", " me@example.com ", appVersion = "1.7.0")

    @Test fun aFilledFormCanBeSentAndAHalfFilledOneCannot() {
        assertNull(good.problem())
        assertNotNull(good.copy(title = "x").problem())
        assertNotNull(good.copy(details = "short").problem())
        assertNotNull(good.copy(email = "not-an-email").problem())
    }

    @Test fun theReportIsPostedAsJson() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(201).setBody("""{"ok":true}"""))
            assertNull(runBlocking { BugReportClient.send(good, server.url("/bug-reports").toString()) })
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            val body = JSONObject(request.body.readUtf8())
            assertEquals("me@example.com", body.getString("email"))
            assertEquals("1.7.0", body.getString("appVersion"))
            assertEquals("", body.getString("activationCode"))
        }
    }

    @Test fun aRefusalIsExplainedInTheServersWords() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"Too many reports."}"""))
            server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
            val url = server.url("/bug-reports").toString()
            assertEquals("Too many reports.", runBlocking { BugReportClient.send(good, url) })
            assertEquals("Could not send the report. Please try again in a few minutes.", runBlocking { BugReportClient.send(good, url) })
        }
    }
}
