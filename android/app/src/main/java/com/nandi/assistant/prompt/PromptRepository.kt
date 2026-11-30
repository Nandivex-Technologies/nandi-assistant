package com.nandi.assistant.prompt

import android.content.Context
import com.nandi.assistant.knowledge.store.ObjectBoxKnowledgeStore
import com.nandi.assistant.knowledge.store.PromptStateEntity
import com.nandi.assistant.knowledge.store.PromptStateEntity_
import com.nandi.assistant.knowledge.store.PromptVersionEntity
import com.nandi.assistant.knowledge.store.PromptVersionEntity_
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** A system prompt the app has used, newest first in [PromptRepository.history]. */
data class PromptVersion(val version: Int, val text: String, val reason: String, val createdAt: Long)

/** Keeps the admin's persona line and the last few system prompts, so a change can be seen afterwards. */
@Singleton
class PromptRepository internal constructor(private val boxStore: BoxStore) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(ObjectBoxKnowledgeStore.openShared(context))

    private val stateBox = boxStore.boxFor(PromptStateEntity::class.java)
    private val versionBox = boxStore.boxFor(PromptVersionEntity::class.java)

    fun personaOverride(): String? = stateBox.get(STATE_ID)?.personaOverride?.takeIf { it.isNotBlank() }

    /** Blank clears it, which returns the persona to the generated one. */
    fun setPersonaOverride(text: String?) {
        boxStore.runInTx {
            val state = stateBox.get(STATE_ID) ?: PromptStateEntity()
            state.personaOverride = text?.trim()?.takeIf { it.isNotEmpty() }
            stateBox.put(state)
        }
    }

    /** Saves [text] as a new version if it differs from the current one. Returns true when it did. */
    fun record(text: String, reason: String): Boolean = boxStore.callInTx {
        val state = stateBox.get(STATE_ID) ?: PromptStateEntity()
        val hash = sha256(text)
        if (hash == state.currentHash) return@callInTx false
        state.currentHash = hash
        state.version += 1
        state.updatedAt = System.currentTimeMillis()
        stateBox.put(state)
        versionBox.put(PromptVersionEntity(version = state.version, text = text, reason = reason, createdAt = state.updatedAt))
        val stale = versionBox.query().order(PromptVersionEntity_.version).build().use { it.findIds() }
            .dropLast(KEEP_VERSIONS)
        if (stale.isNotEmpty()) versionBox.removeByIds(stale)
        true
    }

    fun history(): List<PromptVersion> =
        versionBox.query().orderDesc(PromptVersionEntity_.version).build().use { it.find() }
            .map { PromptVersion(it.version, it.text, it.reason, it.createdAt) }

    fun currentVersion(): Int = stateBox.get(STATE_ID)?.version ?: 0

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val STATE_ID = 1L
        const val KEEP_VERSIONS = 10
    }
}
