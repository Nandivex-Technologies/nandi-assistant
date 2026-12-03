package com.nandi.assistant.license

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

enum class LicenseState {
    /** The first check has not finished. */
    CHECKING,

    /** This phone is registered. */
    ACTIVE,

    /** No activation code has been used on this phone yet. */
    NEEDS_ACTIVATION,

    /** The phone was registered but the owner removed it. */
    REVOKED,

    /** The check could not reach the server and the saved approval is too old, or there is none. */
    NEEDS_INTERNET,

    /** The build has no Firebase project, so there is nothing to check. Used for development builds. */
    NOT_REQUIRED,

    /** The phone is registered but its paid subscription has run out. Paying again makes it work without a new code. */
    EXPIRED
}

enum class CheckResult { REGISTERED, NOT_REGISTERED, UNREACHABLE, EXPIRED }

enum class ActivationResult { SUCCESS, INVALID_CODE, ALREADY_USED, UNREACHABLE, FAILED }

/** The server side of the licence: is this phone registered, and can a code register it. */
interface LicenseRemote {
    /** False when the build has no Firebase project. */
    val available: Boolean

    suspend fun check(): CheckResult

    /** [code] is already in its canonical form, see [ActivationCode]. */
    suspend fun activate(code: String): ActivationResult

    /** The name the buyer typed at purchase, read from the code during the last successful [activate]. */
    val lastOwnerName: String? get() = null

    /** The owner and plan details read during the last [check] or successful [activate]. */
    val lastProfile: LicenseProfile? get() = null
}

/** What the phone remembers between runs, so a short time offline does not lock it. */
interface LicenseCache {
    var activated: Boolean
    var revoked: Boolean

    /** Wall clock time of the last check that reached the server and found this phone registered. */
    var lastVerified: Long

    /** The buyer's name from the activation code, shown in the home greeting. */
    var ownerName: String?
        get() = null
        set(@Suppress("UNUSED_PARAMETER") value) {}

    /** The last details read from the server, so the Profile page also works offline. */
    var profile: LicenseProfile?
        get() = null
        set(@Suppress("UNUSED_PARAMETER") value) {}
}

/** Read by the voice session before it starts. */
interface LicenseGate {
    val isAllowed: Boolean
}

/**
 * Decides whether this phone may use the assistant. A phone is allowed after the owner's activation code was used on it,
 * until the owner removes it. The server is asked at start-up and when the app comes to the front. If it cannot be
 * reached, the last good answer counts for [GRACE_MS], so a short time offline does not stop the assistant.
 */
@Singleton
class LicenseManager internal constructor(
    private val remote: LicenseRemote,
    private val cache: LicenseCache,
    private val clock: () -> Long
) : LicenseGate {

    @Inject
    constructor(remote: LicenseRemote, cache: LicenseCache) : this(remote, cache, System::currentTimeMillis)

    companion object {
        const val GRACE_MS = 7L * 24 * 60 * 60 * 1000

        /** While active, the server is asked again only after this long. */
        const val RECHECK_MS = 15L * 60 * 1000

        /** How far back the clock may jump, for example when it syncs with the network, without counting as tampering. */
        const val CLOCK_SKEW_MS = 10L * 60 * 1000
    }

    private val mutex = Mutex()
    private var lastCheckAt = 0L

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    private val _ownerName = MutableStateFlow(cache.ownerName)
    val ownerName: StateFlow<String?> = _ownerName.asStateFlow()

    private val _profile = MutableStateFlow(cache.profile)
    val profile: StateFlow<LicenseProfile?> = _profile.asStateFlow()

    override val isAllowed: Boolean
        get() = _state.value == LicenseState.ACTIVE || _state.value == LicenseState.NOT_REQUIRED

    private fun initialState(): LicenseState = when {
        !remote.available -> LicenseState.NOT_REQUIRED
        cache.activated && withinGrace() -> LicenseState.ACTIVE
        cache.revoked -> LicenseState.REVOKED
        else -> LicenseState.CHECKING
    }

    // An age below zero means the phone's clock was set back. That must not stretch the offline period, so only a small
    // step back (clock corrections) is forgiven.
    private fun withinGrace() = (clock() - cache.lastVerified) in -CLOCK_SKEW_MS..GRACE_MS

    /** Asks the server. Does nothing if an active phone was checked a moment ago, unless [force] is set. */
    suspend fun refresh(force: Boolean = false) = mutex.withLock {
        if (!remote.available) {
            _state.value = LicenseState.NOT_REQUIRED
            return@withLock
        }
        val now = clock()
        if (!force && _state.value == LicenseState.ACTIVE && now - lastCheckAt < RECHECK_MS) return@withLock
        lastCheckAt = now
        when (remote.check()) {
            CheckResult.REGISTERED -> {
                saveProfile(remote.lastProfile)
                markActive()
            }
            CheckResult.NOT_REGISTERED -> {
                cache.profile = null
                _profile.value = null
                if (cache.activated || cache.revoked) {
                    cache.activated = false
                    cache.revoked = true
                    _state.value = LicenseState.REVOKED
                } else {
                    _state.value = LicenseState.NEEDS_ACTIVATION
                }
            }
            CheckResult.EXPIRED -> {
                saveProfile(remote.lastProfile)
                // Forget the last good check so the offline grace period cannot keep an ended subscription running.
                cache.lastVerified = 0L
                _state.value = LicenseState.EXPIRED
            }
            CheckResult.UNREACHABLE -> {
                _state.value = if (cache.activated && withinGrace()) LicenseState.ACTIVE else LicenseState.NEEDS_INTERNET
            }
        }
    }

    /** Tries a code the person typed. Returns what happened, and the state follows. */
    suspend fun activate(typed: String): ActivationResult {
        val code = ActivationCode.normalise(typed) ?: return ActivationResult.INVALID_CODE
        return mutex.withLock {
            val result = remote.activate(code)
            if (result == ActivationResult.SUCCESS) {
                remote.lastOwnerName?.let { cache.ownerName = it; _ownerName.value = it }
                saveProfile(remote.lastProfile)
                markActive()
            }
            result
        }
    }

    private fun saveProfile(read: LicenseProfile?) {
        if (read == null) return
        cache.profile = read
        _profile.value = read
    }

    private fun markActive() {
        cache.activated = true
        cache.revoked = false
        cache.lastVerified = clock()
        _state.value = LicenseState.ACTIVE
    }
}
