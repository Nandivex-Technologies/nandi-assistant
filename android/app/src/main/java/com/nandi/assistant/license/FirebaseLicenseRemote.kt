package com.nandi.assistant.license

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The licence on Firestore. Each phone signs in anonymously and gets an id. Using an activation code writes
 * devices/{id} and marks codes/{code} as used in one transaction. The security rules (firebase/firestore.rules) decide
 * who may do that, so the limit does not rely on this code being honest.
 */
@Singleton
class FirebaseLicenseRemote @Inject constructor(
    @ApplicationContext private val context: Context
) : LicenseRemote {

    override val available: Boolean by lazy {
        try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    override var lastOwnerName: String? = null
        private set

    override var lastProfile: LicenseProfile? = null
        private set

    private suspend fun uid(): String? {
        val auth = FirebaseAuth.getInstance()
        return auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid
    }

    /**
     * Reads the phone's code into [lastProfile] and says whether its plan has run out. Codes bought on the website carry
     * validUntil, the end of the paid period (the website's payment webhook moves it forward at every renewal). Codes
     * without it never expire. A failure to read the code is thrown to the caller, which treats it as "could not check"
     * rather than as an expiry.
     */
    private suspend fun subscriptionEnded(device: DocumentSnapshot): Boolean {
        val code = device.getString("code") ?: return false
        val codeSnap = FirebaseFirestore.getInstance().collection("codes").document(code).get(Source.SERVER).await()
        lastProfile = profileOf(code, codeSnap, device.time("activatedAt"))
        val until = codeSnap.getTimestamp("validUntil") ?: return false
        return until.toDate().time < System.currentTimeMillis()
    }

    private fun profileOf(code: String, snap: DocumentSnapshot, activatedAt: Long?): LicenseProfile {
        fun text(field: String) = (snap.get(field) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return LicenseProfile(
            code = code,
            name = text("name"),
            email = text("email"),
            phone = text("phone"),
            plan = text("plan"),
            note = text("note"),
            createdAt = snap.time("createdAt"),
            activatedAt = activatedAt,
            validUntil = snap.time("validUntil")
        )
    }

    private fun DocumentSnapshot.time(field: String): Long? = (get(field) as? Timestamp)?.toDate()?.time

    override suspend fun check(): CheckResult = try {
        val uid = uid() ?: return CheckResult.UNREACHABLE
        val ref = FirebaseFirestore.getInstance().collection("devices").document(uid)
        // Source.SERVER so an old cached copy cannot keep a removed phone alive.
        val snapshot = ref.get(Source.SERVER).await()
        if (!snapshot.exists()) {
            CheckResult.NOT_REGISTERED
        } else if (subscriptionEnded(snapshot)) {
            CheckResult.EXPIRED
        } else {
            runCatching { ref.update("lastSeen", FieldValue.serverTimestamp()).await() }
            CheckResult.REGISTERED
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "licence check failed: ${e.javaClass.simpleName}: ${e.message}")
        when {
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> CheckResult.NOT_REGISTERED
            else -> CheckResult.UNREACHABLE
        }
    }

    override suspend fun activate(code: String): ActivationResult = try {
        val uid = uid() ?: return ActivationResult.UNREACHABLE
        val db = FirebaseFirestore.getInstance()
        val codeRef = db.collection("codes").document(code)
        val deviceRef = db.collection("devices").document(uid)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(codeRef)
            if (!snapshot.exists()) return@runTransaction ActivationResult.INVALID_CODE
            val usedBy = snapshot.getString("usedBy")
            if (usedBy != null) return@runTransaction ActivationResult.ALREADY_USED
            val until = snapshot.getTimestamp("validUntil")
            if (until != null && until.toDate().time < System.currentTimeMillis()) return@runTransaction ActivationResult.INVALID_CODE
            lastOwnerName = snapshot.getString("name")?.trim()?.takeIf { it.isNotEmpty() }
            lastProfile = profileOf(code, snapshot, System.currentTimeMillis())
            transaction.update(codeRef, mapOf("usedBy" to uid, "usedAt" to FieldValue.serverTimestamp()))
            transaction.set(
                deviceRef,
                mapOf(
                    "code" to code,
                    "model" to "${Build.MANUFACTURER} ${Build.MODEL}".take(60),
                    "activatedAt" to FieldValue.serverTimestamp(),
                    "lastSeen" to FieldValue.serverTimestamp()
                )
            )
            ActivationResult.SUCCESS
        }.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "activation failed: ${e.javaClass.simpleName}")
        when {
            e is FirebaseNetworkException -> ActivationResult.UNREACHABLE
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE -> ActivationResult.UNREACHABLE
            else -> ActivationResult.FAILED
        }
    }

    private companion object {
        const val TAG = "License"
    }
}

@Singleton
class SharedPrefsLicenseCache @Inject constructor(@ApplicationContext context: Context) : LicenseCache {
    private val prefs = context.getSharedPreferences("nandi_license", Context.MODE_PRIVATE)

    override var activated: Boolean
        get() = prefs.getBoolean("activated", false)
        set(value) { prefs.edit().putBoolean("activated", value).apply() }

    override var revoked: Boolean
        get() = prefs.getBoolean("revoked", false)
        set(value) { prefs.edit().putBoolean("revoked", value).apply() }

    override var lastVerified: Long
        get() = prefs.getLong("last_verified", 0L)
        set(value) { prefs.edit().putLong("last_verified", value).apply() }

    override var ownerName: String?
        get() = prefs.getString("owner_name", null)
        set(value) { prefs.edit().putString("owner_name", value).apply() }

    override var profile: LicenseProfile?
        get() = prefs.getString("profile", null)?.let { saved ->
            runCatching {
                val json = JSONObject(saved)
                fun text(key: String) = json.optString(key).takeIf { it.isNotEmpty() }
                fun time(key: String) = if (json.has(key)) json.getLong(key) else null
                LicenseProfile(
                    json.getString("code"), text("name"), text("email"), text("phone"), text("plan"), text("note"),
                    time("createdAt"), time("activatedAt"), time("validUntil")
                )
            }.getOrNull()
        }
        set(value) {
            val json = value?.let {
                // put() leaves out a null value, which reads back as absent.
                JSONObject().put("code", it.code).put("name", it.name).put("email", it.email).put("phone", it.phone)
                    .put("plan", it.plan).put("note", it.note).put("createdAt", it.createdAt)
                    .put("activatedAt", it.activatedAt).put("validUntil", it.validUntil).toString()
            }
            prefs.edit().putString("profile", json).apply()
        }
}
