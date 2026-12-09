package com.nandi.assistant

import com.nandi.assistant.license.ActivationCode
import com.nandi.assistant.license.ActivationResult
import com.nandi.assistant.license.CheckResult
import com.nandi.assistant.license.LicenseCache
import com.nandi.assistant.license.LicenseManager
import com.nandi.assistant.license.LicenseProfile
import com.nandi.assistant.license.LicenseRemote
import com.nandi.assistant.license.LicenseState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseTest {

    private class FakeRemote(
        override var available: Boolean = true,
        var check: CheckResult = CheckResult.NOT_REGISTERED,
        var activation: ActivationResult = ActivationResult.SUCCESS
    ) : LicenseRemote {
        var checks = 0
        var activations = mutableListOf<String>()
        override var lastProfile: LicenseProfile? = null
        override suspend fun check(): CheckResult { checks++; return check }
        override suspend fun activate(code: String): ActivationResult { activations += code; return activation }
    }

    private class MemoryCache : LicenseCache {
        override var activated = false
        override var revoked = false
        override var lastVerified = 0L
        override var profile: LicenseProfile? = null
    }

    private var now = 10_000_000_000L
    private val remote = FakeRemote()
    private val cache = MemoryCache()
    private fun manager() = LicenseManager(remote, cache) { now }

    // ---- codes ----

    @Test fun generatedCodesAreTwelveCharactersWithoutLookAlikes() {
        repeat(200) {
            val code = ActivationCode.generate()
            assertEquals(12, code.length)
            assertTrue(code.none { it in "01OIL" })
            assertEquals(code, ActivationCode.normalise(ActivationCode.display(code)))
        }
    }

    @Test fun codesDoNotRepeatInPractice() {
        assertEquals(500, (1..500).map { ActivationCode.generate() }.toSet().size)
    }

    @Test fun typedCodesAreNormalised() {
        assertEquals("ABCD2345WXYZ", ActivationCode.normalise("NANDI-ABCD-2345-WXYZ"))
        assertEquals("ABCD2345WXYZ", ActivationCode.normalise("  nandi abcd 2345 wxyz "))
        assertNull(ActivationCode.normalise("NANDI-ABCD-2345")) // too short: only the full twelve characters count
    }

    @Test fun badCodesAreRejected() {
        assertNull(ActivationCode.normalise(""))
        assertNull(ActivationCode.normalise("ABC"))
        assertNull(ActivationCode.normalise("ABCD2345WXYZ")) // the NANDI prefix is required
        assertNull(ActivationCode.normalise("NANDI-ABCD-234"))
        assertNull(ActivationCode.normalise("NANDI-ABCD-2345-WXY"))
        assertNull(ActivationCode.normalise("NANDI-ABCD-2345-WXYO"))
    }

    @Test fun codesAreShownInGroups() {
        assertEquals("NANDI-ABCD-2345-WXYZ", ActivationCode.display("ABCD2345WXYZ"))
        assertEquals("NANDI-ABCD-23", ActivationCode.formatTyping("nandiabcd23"))
    }

    // ---- profile ----

    private val day = 24L * 60 * 60 * 1000

    @Test fun thePlanIsNamedFromTheCodeOrItsNote() {
        val website = LicenseProfile("C", note = "Website: Asha <asha@example.com>", createdAt = 0, validUntil = 30 * day)
        assertEquals("Paid", website.planName)
        assertEquals("asha@example.com", website.contactEmail)
        val trial = LicenseProfile("C", note = "Free trial: Asha <asha@example.com>", createdAt = 0, validUntil = 7 * day)
        assertEquals("Free trial", trial.planName)
        assertEquals("Paid", trial.copy(validUntil = 31 * day).planName)
        assertEquals("Complimentary", LicenseProfile("C", plan = "free").planName)
        assertEquals("Lifetime", LicenseProfile("C", note = "for a friend").planName)
        assertNull(LicenseProfile("C", note = "call <a@b.com> later").contactEmail)
    }

    @Test fun timeLeftCountsDaysThenHours() {
        val profile = LicenseProfile("C", validUntil = 30 * day)
        assertEquals("30 days left", profile.timeLeft(1))
        assertEquals("1 day left", profile.timeLeft(29 * day))
        assertEquals("2 hours left", profile.timeLeft(30 * day - 2 * 60 * 60 * 1000))
        assertEquals("Ended", profile.timeLeft(30 * day))
        assertEquals("No end date", LicenseProfile("C").timeLeft(0))
    }

    @Test fun theProfileIsKeptForOfflineUseAndDroppedWhenThePhoneIsRemoved() = runBlocking {
        remote.check = CheckResult.REGISTERED
        remote.lastProfile = LicenseProfile("C", name = "Asha")
        val license = manager()
        license.refresh()
        assertEquals("Asha", manager().profile.value?.name)
        remote.check = CheckResult.NOT_REGISTERED
        license.refresh(force = true)
        assertNull(license.profile.value)
        assertNull(cache.profile)
    }

    // ---- state ----

    @Test fun withoutFirebaseNothingIsRequired() = runBlocking {
        remote.available = false
        val license = manager()
        assertEquals(LicenseState.NOT_REQUIRED, license.state.value)
        assertTrue(license.isAllowed)
        license.refresh()
        assertEquals(0, remote.checks)
    }

    @Test fun aNewPhoneNeedsActivation() = runBlocking {
        val license = manager()
        assertEquals(LicenseState.CHECKING, license.state.value)
        assertFalse(license.isAllowed)
        license.refresh()
        assertEquals(LicenseState.NEEDS_ACTIVATION, license.state.value)
        assertFalse(license.isAllowed)
    }

    @Test fun aRegisteredPhoneIsActive() = runBlocking {
        remote.check = CheckResult.REGISTERED
        val license = manager()
        license.refresh()
        assertEquals(LicenseState.ACTIVE, license.state.value)
        assertTrue(license.isAllowed)
        assertTrue(cache.activated)
        assertEquals(now, cache.lastVerified)
    }

    @Test fun aGoodCodeActivatesThePhone() = runBlocking {
        val license = manager()
        license.refresh()
        assertEquals(ActivationResult.SUCCESS, license.activate("nandi-abcd-2345-wxyz"))
        assertEquals(listOf("ABCD2345WXYZ"), remote.activations)
        assertEquals(LicenseState.ACTIVE, license.state.value)
        assertTrue(cache.activated)
    }

    @Test fun aMalformedCodeNeverReachesTheServer() = runBlocking {
        val license = manager()
        assertEquals(ActivationResult.INVALID_CODE, license.activate("oops"))
        assertTrue(remote.activations.isEmpty())
    }

    @Test fun aUsedCodeLeavesThePhoneInactive() = runBlocking {
        remote.activation = ActivationResult.ALREADY_USED
        val license = manager()
        license.refresh()
        assertEquals(ActivationResult.ALREADY_USED, license.activate("NANDI-ABCD-2345-WXYZ"))
        assertEquals(LicenseState.NEEDS_ACTIVATION, license.state.value)
        assertFalse(cache.activated)
    }

    @Test fun aRemovedPhoneStopsAndSaysSo() = runBlocking {
        remote.check = CheckResult.REGISTERED
        val license = manager()
        license.refresh()
        remote.check = CheckResult.NOT_REGISTERED
        license.refresh(force = true)
        assertEquals(LicenseState.REVOKED, license.state.value)
        assertFalse(license.isAllowed)
        assertFalse(cache.activated)
        assertTrue(cache.revoked)
    }

    @Test fun theRemovedMessageSurvivesARestart() = runBlocking {
        cache.revoked = true
        assertEquals(LicenseState.REVOKED, manager().state.value)
    }

    @Test fun aNewCodeAfterRemovalWorksAgain() = runBlocking {
        cache.revoked = true
        val license = manager()
        license.refresh()
        license.activate("NANDI-ABCD-2345-WXYZ")
        assertEquals(LicenseState.ACTIVE, license.state.value)
        assertFalse(cache.revoked)
    }

    // ---- offline ----

    @Test fun anActivePhoneSurvivesAShortTimeOffline() = runBlocking {
        remote.check = CheckResult.REGISTERED
        manager().refresh()
        now += 3 * 24 * 60 * 60 * 1000L
        remote.check = CheckResult.UNREACHABLE
        val restarted = manager()
        assertEquals("fast start inside the grace period", LicenseState.ACTIVE, restarted.state.value)
        restarted.refresh()
        assertEquals(LicenseState.ACTIVE, restarted.state.value)
    }

    @Test fun anApprovalTooOldNeedsTheInternet() = runBlocking {
        remote.check = CheckResult.REGISTERED
        manager().refresh()
        now += LicenseManager.GRACE_MS + 1_000
        remote.check = CheckResult.UNREACHABLE
        val restarted = manager()
        assertNotEquals(LicenseState.ACTIVE, restarted.state.value)
        restarted.refresh()
        assertEquals(LicenseState.NEEDS_INTERNET, restarted.state.value)
        assertFalse(restarted.isAllowed)
    }

    @Test fun aClockSetBackDoesNotExtendTheOfflinePeriod() = runBlocking {
        remote.check = CheckResult.REGISTERED
        manager().refresh()
        now -= 30L * 24 * 60 * 60 * 1000
        remote.check = CheckResult.UNREACHABLE
        val restarted = manager()
        assertNotEquals(LicenseState.ACTIVE, restarted.state.value)
        restarted.refresh()
        assertEquals(LicenseState.NEEDS_INTERNET, restarted.state.value)
        assertFalse(restarted.isAllowed)
    }

    @Test fun aSmallClockCorrectionIsForgiven() = runBlocking {
        remote.check = CheckResult.REGISTERED
        manager().refresh()
        now -= 60_000
        remote.check = CheckResult.UNREACHABLE
        assertEquals(LicenseState.ACTIVE, manager().state.value)
    }

    @Test fun aNeverActivatedPhoneOfflineNeedsTheInternet() = runBlocking {
        remote.check = CheckResult.UNREACHABLE
        val license = manager()
        license.refresh()
        assertEquals(LicenseState.NEEDS_INTERNET, license.state.value)
    }

    @Test fun aPhoneBackOnlineRecoversFromNeedsInternet() = runBlocking {
        remote.check = CheckResult.UNREACHABLE
        val license = manager()
        license.refresh()
        remote.check = CheckResult.REGISTERED
        license.refresh(force = true)
        assertEquals(LicenseState.ACTIVE, license.state.value)
    }

    // ---- how often the server is asked ----

    @Test fun anActivePhoneIsNotCheckedAgainWithinFifteenMinutes() = runBlocking {
        remote.check = CheckResult.REGISTERED
        val license = manager()
        license.refresh()
        license.refresh()
        now += 5 * 60 * 1000L
        license.refresh()
        assertEquals(1, remote.checks)
        now += LicenseManager.RECHECK_MS
        license.refresh()
        assertEquals(2, remote.checks)
        license.refresh(force = true)
        assertEquals(3, remote.checks)
    }

    @Test fun anEndedSubscriptionStopsThePhoneAndCannotRunOfflineOnTheGrace() = runBlocking {
        remote.check = CheckResult.REGISTERED
        val license = manager()
        license.refresh()
        assertEquals(LicenseState.ACTIVE, license.state.value)
        remote.check = CheckResult.EXPIRED
        license.refresh(force = true)
        assertEquals(LicenseState.EXPIRED, license.state.value)
        assertFalse(license.isAllowed)
        remote.check = CheckResult.UNREACHABLE
        assertNotEquals(LicenseState.ACTIVE, manager().state.value)
        remote.check = CheckResult.REGISTERED // paid again: same code works
        license.refresh(force = true)
        assertEquals(LicenseState.ACTIVE, license.state.value)
    }

    @Test fun aRemovalIsNoticedOnTheNextRealCheck() = runBlocking {
        remote.check = CheckResult.REGISTERED
        val license = manager()
        license.refresh()
        remote.check = CheckResult.NOT_REGISTERED
        now += LicenseManager.RECHECK_MS + 1
        license.refresh()
        assertEquals(LicenseState.REVOKED, license.state.value)
    }
}
