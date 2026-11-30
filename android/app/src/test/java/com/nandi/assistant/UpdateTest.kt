package com.nandi.assistant

import com.nandi.assistant.update.AppVersion
import com.nandi.assistant.update.DownloadPlan
import com.nandi.assistant.update.ReleaseFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private val hash = "a".repeat(64)

    private fun feed(extra: String = "", version: String = "1.2.3", sha: String = hash) =
        """{"version":"$version","notes":"Faster answers.","apkUrl":"https://d2rqvri6z03d73.cloudfront.net/apk/nandi-$version.apk","apkBytes":1000,"sha256":"$sha"$extra}"""

    @Test fun versionNamesBecomeVersionCodes() {
        assertEquals(10203, AppVersion.codeOf("1.2.3"))
        assertEquals(10203, AppVersion.codeOf("v1.2.3"))
        assertEquals(100, AppVersion.codeOf("0.1.0"))
        assertNull(AppVersion.codeOf("1.2"))
        assertNull(AppVersion.codeOf("latest"))
        assertTrue(AppVersion.codeOf("1.10.0")!! > AppVersion.codeOf("1.9.9")!!)
    }

    @Test fun theFeedIsReadWithItsChecksumAndMinimumVersion() {
        val info = ReleaseFeed.parse(feed(extra = ""","minVersion":"1.1.0""""))!!
        assertEquals("1.2.3", info.versionName)
        assertEquals(10203, info.versionCode)
        assertEquals(hash, info.sha256)
        assertEquals(10100, info.minVersionCode)
        assertEquals(1000L, info.apkBytes)
        assertEquals("Faster answers.", info.notes)
        assertTrue(info.apkUrl.endsWith("nandi-1.2.3.apk"))
    }

    @Test fun aFeedWithoutAMinimumVersionStillWorks() {
        assertNull(ReleaseFeed.parse(feed())!!.minVersionCode)
        assertNull(ReleaseFeed.parse(feed(extra = ""","minVersion":"""""))!!.minVersionCode)
    }

    @Test fun feedsThatCannotBeUsedAreIgnored() {
        assertNull(ReleaseFeed.parse(feed(sha = "not-a-hash")))
        assertNull(ReleaseFeed.parse(feed(version = "nightly")))
        assertNull(ReleaseFeed.parse("""{"version":"1.2.3"}"""))
        assertNull(ReleaseFeed.parse("not json"))
    }

    @Test fun theVersionHistoryIsReadNewestFirst() {
        val history = ReleaseFeed.parseHistory(
            feed(extra = ""","history":[{"version":"1.0.0","date":"2026-10-31","notes":"First."},{"version":"1.2.3","date":"2026-11-03","notes":"Faster."},{"version":"oops"}]""")
        )
        assertEquals(listOf("1.2.3", "1.0.0"), history.map { it.versionName })
        assertEquals("2026-11-03", history.first().date)
        assertEquals("Faster.", history.first().notes)
    }

    @Test fun aFeedWithoutHistoryGivesAnEmptyList() {
        assertTrue(ReleaseFeed.parseHistory(feed()).isEmpty())
        assertTrue(ReleaseFeed.parseHistory("not json").isEmpty())
    }

    @Test fun aDownloadIsSplitIntoRangesThatCoverEveryByteOnce() {
        val size = 22_619_567L
        val ranges = DownloadPlan.ranges(size, 4)
        assertEquals(4, ranges.size)
        assertEquals(0L, ranges.first().first)
        assertEquals(size - 1, ranges.last().last)
        ranges.zipWithNext().forEach { (a, b) -> assertEquals(a.last + 1, b.first) }
        assertEquals(size, ranges.sumOf { it.last - it.first + 1 })
        assertEquals(listOf(0L..9L), DownloadPlan.ranges(10, 1))
    }
}
