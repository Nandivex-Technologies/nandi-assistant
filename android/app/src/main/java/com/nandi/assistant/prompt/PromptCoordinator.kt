package com.nandi.assistant.prompt

import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.knowledge.store.ImageStore
import com.nandi.assistant.knowledge.store.KnowledgeStore
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.voice.session.SystemPromptProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The settings as they are right now. */
fun interface CurrentSettings {
    suspend fun get(): AssistantSettings
}

/** The system prompt the voice session starts with, always built from the documents as they are right now. */
@Singleton
class AutoSystemPromptProvider @Inject constructor(
    private val store: KnowledgeStore,
    private val repository: PromptRepository,
    private val imageStore: ImageStore
) : SystemPromptProvider {

    override suspend fun systemInstruction(settings: AssistantSettings): String = withContext(Dispatchers.IO) { build(settings) }

    fun build(settings: AssistantSettings): String {
        val documents = store.searchableDatasets().map { DocumentLine(it.title, it.summary) }
        val imageTitles = imageStore.searchable().map { it.title }
        return PromptComposer.compose(settings, documents, repository.personaOverride(), imageTitles)
    }
}

/**
 * Watches the documents. When a document is added, deleted, switched on or off, renamed, or gets its summary, the prompt is rebuilt
 * after a short pause (so a batch of uploads causes one rebuild) and saved as a new version. A running voice session
 * keeps the instruction it started with; the next one uses the new prompt.
 */
@Singleton
class PromptCoordinator @Inject constructor(
    private val store: KnowledgeStore,
    private val imageStore: ImageStore,
    private val provider: AutoSystemPromptProvider,
    private val repository: PromptRepository,
    private val currentSettings: CurrentSettings
) {
    companion object {
        const val DEBOUNCE_MS = 2_000L
    }

    var debounceMs: Long = DEBOUNCE_MS

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    @OptIn(FlowPreview::class)
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            // The prompt lists each searchable document's title and summary and each enabled picture's title,
            // so rebuild when any of those change.
            combine(
                store.datasets.map { list ->
                    list.filter { it.enabled && it.status == DatasetStatus.READY }.map { listOf(it.id, it.title, it.summary) }
                },
                imageStore.images.map { list -> list.filter { it.enabled }.map { listOf(it.id, it.title) } }
            ) { documents, pictures -> documents to pictures }
                .distinctUntilChanged()
                .debounce { debounceMs }
                .collect { refresh("documents changed") }
        }
    }

    /** The admin changed the persona line. Blank goes back to the generated one. */
    suspend fun setPersona(text: String?) {
        withContext(Dispatchers.IO) { repository.setPersonaOverride(text) }
        refresh("persona changed")
    }

    /** Rebuilds the prompt and, if it differs from the saved one, stores it as a new version. Returns whether it changed. */
    suspend fun refresh(reason: String): Boolean = withContext(Dispatchers.IO) {
        repository.record(provider.build(currentSettings.get()), reason)
    }
}
