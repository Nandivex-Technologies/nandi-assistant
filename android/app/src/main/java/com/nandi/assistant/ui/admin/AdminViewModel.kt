package com.nandi.assistant.ui.admin

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandi.assistant.knowledge.images.ImageAddResult
import com.nandi.assistant.knowledge.images.ImageException
import com.nandi.assistant.knowledge.images.ImageLibrary
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.store.AddResult
import com.nandi.assistant.knowledge.store.LibraryImage
import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DocumentEditor
import com.nandi.assistant.knowledge.store.KnowledgeLibrary
import com.nandi.assistant.prompt.AutoSystemPromptProvider
import com.nandi.assistant.prompt.PromptCoordinator
import com.nandi.assistant.prompt.PromptRepository
import com.nandi.assistant.prompt.PromptVersion
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.telemetry.Telemetry
import com.nandi.assistant.telemetry.TelemetryEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val library: KnowledgeLibrary,
    private val promptRepository: PromptRepository,
    private val promptCoordinator: PromptCoordinator,
    private val promptProvider: AutoSystemPromptProvider,
    private val settingsStore: SettingsStore,
    private val telemetry: Telemetry,
    private val editor: DocumentEditor,
    private val imageLibrary: ImageLibrary,
    private val apiKeyStore: ApiKeyStore
) : ViewModel() {

    /** Documents are prepared with the person's own Gemini key, so none can be added before a key is saved. */
    val hasKey: StateFlow<Boolean> = apiKeyStore.hasKey

    val datasets: StateFlow<List<Dataset>> = library.datasets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val images: StateFlow<List<LibraryImage>> = imageLibrary.images
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun imageFile(id: Long): java.io.File = imageLibrary.fileOf(id)

    // A channel keeps every notice until the snackbar shows it, so adding many files at once loses none.
    private val _messages = Channel<String>(Channel.UNLIMITED)

    /** One-off notices for a snackbar. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private fun notify(text: String) {
        _messages.trySend(text)
    }

    /** Runs a change in the background. A failure becomes a notice instead of closing the app. */
    private fun launchSafely(failure: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify(failure)
            }
        }
    }

    // ---- The open document ----

    /** The document that is open. [blocks] is null until its text is read. [saving] and [error] belong to an edit's save. */
    data class DocumentState(
        val id: Long,
        val blocks: List<DocumentEditor.Block>? = null,
        val title: String = "",
        val editing: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null
    )

    private val _document = MutableStateFlow<DocumentState?>(null)
    val document: StateFlow<DocumentState?> = _document.asStateFlow()

    fun openDocument(id: Long) {
        _document.value = DocumentState(id)
    }

    /** Reads the text of the open document. Called once it is ready, which may be while it is already on screen. */
    fun loadDocument(id: Long) {
        launchSafely("The document could not be opened.") {
            val view = editor.load(id)
            if (view == null) notify("This document is no longer there.")
            val current = _document.value
            if (current?.id == id) _document.value = view?.let { current.copy(title = it.title, blocks = it.blocks) }
        }
    }

    fun setEditing(editing: Boolean) {
        val current = _document.value ?: return
        if (!current.saving) _document.value = current.copy(editing = editing, error = null)
    }

    fun closeDocument() {
        if (_document.value?.saving != true) _document.value = null
    }

    fun saveEdit(title: String, blocks: List<DocumentEditor.Block>) {
        val current = _document.value ?: return
        if (current.saving) return
        _document.value = current.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                editor.save(current.id, title, blocks)
                _document.value = DocumentState(current.id)
                loadDocument(current.id)
                notify("Document saved.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: IngestException) {
                _document.value = current.copy(saving = false, error = e.userMessage)
            } catch (e: Exception) {
                _document.value = current.copy(saving = false, error = "The document could not be saved.")
            }
        }
    }

    // ---- The open picture ----

    private val _openPicture = MutableStateFlow<Long?>(null)
    val openPicture: StateFlow<Long?> = _openPicture.asStateFlow()

    fun openPicture(id: Long) {
        _openPicture.value = id
    }

    fun closePicture() {
        _openPicture.value = null
    }

    // ---- Documents ----

    fun addDocuments(uris: List<Uri>) {
        if (!apiKeyStore.hasKey.value) {
            notify(NO_KEY_MESSAGE)
            return
        }
        viewModelScope.launch {
            for (uri in uris) {
                try {
                    when (val result = library.add(uri)) {
                        is AddResult.Added -> {
                            telemetry.log(TelemetryEvent.DATASET_ADDED)
                            notify("Added ${result.title}. It will be ready shortly.")
                        }
                        is AddResult.Duplicate -> notify("Already added as ${result.existingTitle}.")
                    }
                } catch (e: IngestException) {
                    notify(e.userMessage)
                } catch (e: Exception) {
                    notify("A file could not be added.")
                }
            }
        }
    }

    fun setEnabled(dataset: Dataset, enabled: Boolean) =
        launchSafely("The document could not be switched.") { library.setEnabled(dataset.id, enabled) }

    fun retry(dataset: Dataset) =
        launchSafely("The document could not be queued again.") { library.retry(dataset.id) }

    fun delete(dataset: Dataset) = launchSafely("The document could not be deleted.") {
        library.delete(dataset.id)
        telemetry.log(TelemetryEvent.DATASET_DELETED)
        notify("Deleted ${dataset.title}.")
    }

    // ---- Images ----

    /** The picture the admin just picked, waiting for its title and description. [error] belongs to its save. */
    data class NewImage(val uri: Uri, val saving: Boolean = false, val error: String? = null)

    private val _newImage = MutableStateFlow<NewImage?>(null)
    val newImage: StateFlow<NewImage?> = _newImage.asStateFlow()

    fun pickedImage(uri: Uri) {
        _newImage.value = NewImage(uri)
    }

    fun cancelNewImage() {
        if (_newImage.value?.saving != true) _newImage.value = null
    }

    fun saveNewImage(title: String, description: String) {
        val current = _newImage.value ?: return
        if (current.saving) return
        _newImage.value = current.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                when (val result = imageLibrary.add(current.uri, title, description)) {
                    is ImageAddResult.Added -> notify("Added picture ${result.title}.")
                    is ImageAddResult.Duplicate -> notify("Already added as ${result.existingTitle}.")
                }
                _newImage.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImageException) {
                _newImage.value = current.copy(saving = false, error = e.message)
            } catch (e: Exception) {
                _newImage.value = current.copy(saving = false, error = "The picture could not be added.")
            }
        }
    }

    fun updateImage(image: LibraryImage, title: String, description: String): Boolean {
        if (description.isBlank()) {
            notify("Write a short description, so the assistant knows when to show it.")
            return false
        }
        launchSafely("The picture could not be saved.") {
            imageLibrary.update(image.id, title, description)
            notify("Picture saved.")
        }
        return true
    }

    fun setImageEnabled(image: LibraryImage, enabled: Boolean) =
        launchSafely("The picture could not be switched.") { imageLibrary.setEnabled(image.id, enabled) }

    fun deleteImage(image: LibraryImage) = launchSafely("The picture could not be deleted.") {
        imageLibrary.delete(image.id)
        notify("Deleted ${image.title}.")
    }

    // ---- Prompt ----

    data class PromptView(val text: String = "", val persona: String = "", val version: Int = 0, val history: List<PromptVersion> = emptyList())

    private val _prompt = MutableStateFlow(PromptView())
    val prompt: StateFlow<PromptView> = _prompt.asStateFlow()

    /** Reads the prompt the assistant would use right now, the saved persona and the version history. */
    fun loadPrompt() {
        viewModelScope.launch {
            _prompt.value = withContext(Dispatchers.IO) {
                PromptView(
                    text = promptProvider.build(settingsStore.settings.first()),
                    persona = promptRepository.personaOverride().orEmpty(),
                    version = promptRepository.currentVersion(),
                    history = promptRepository.history()
                )
            }
        }
    }

    /** Blank goes back to the generated persona. */
    fun savePersona(text: String) {
        viewModelScope.launch {
            promptCoordinator.setPersona(text)
            notify(if (text.isBlank()) "Using the generated persona." else "Persona saved.")
            loadPrompt()
        }
    }

    fun setTelemetryEnabled(enabled: Boolean) =
        launchSafely("The setting could not be saved.") { settingsStore.setTelemetryEnabled(enabled) }

    fun setSessionMinutes(minutes: Int) =
        launchSafely("The setting could not be saved.") { settingsStore.setSessionMinutes(minutes) }

    companion object {
        const val NO_KEY_MESSAGE = "Add your Gemini API key in Settings before adding documents."
    }
}
