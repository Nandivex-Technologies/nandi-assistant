package com.nandi.assistant.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandi.assistant.knowledge.embedding.GeminiEmbedder
import com.nandi.assistant.knowledge.embedding.KeyCheck
import com.nandi.assistant.license.ActivationResult
import com.nandi.assistant.license.LicenseManager
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.settings.ApiKeyFormat
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.settings.AssistantOptions
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.settings.MatchStrictness
import com.nandi.assistant.settings.MicSensitivity
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.update.UpdateManager
import com.nandi.assistant.update.UpdateState
import com.nandi.assistant.voice.live.LibraryVoice
import com.nandi.assistant.voice.live.VoiceLibrary
import com.nandi.assistant.voice.session.VoiceSessionController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Thin bridge between the screens and the session controller. The controller is an app-wide singleton, so a
 * running conversation survives this view model being recreated by a configuration change.
 */
@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val controller: VoiceSessionController,
    private val apiKeyStore: ApiKeyStore,
    private val settingsStore: SettingsStore,
    private val embedder: GeminiEmbedder,
    private val licenseManager: LicenseManager,
    private val updates: UpdateManager,
    private val voiceLibrary: VoiceLibrary
) : ViewModel() {

    private val _libraryVoices = MutableStateFlow<List<LibraryVoice>>(emptyList())

    /** Extra male voices from Google for the chosen language; empty until [loadVoices] finds some. */
    val libraryVoices: StateFlow<List<LibraryVoice>> = _libraryVoices.asStateFlow()

    fun loadVoices(languageCode: String) {
        viewModelScope.launch { _libraryVoices.value = voiceLibrary.maleVoices(languageCode) }
    }

    val uiState = controller.uiState
    val voiceLevel = controller.voiceLevel

    /** Whether this phone may use the assistant. */
    val license: StateFlow<LicenseState> = licenseManager.state
    /** The buyer's name from the activation code, or null for phones activated without one. */
    val ownerName: StateFlow<String?> = licenseManager.ownerName
    val hasKey: StateFlow<Boolean> = apiKeyStore.hasKey
    val settings: StateFlow<AssistantSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantSettings())

    /** Result of the last "Test key" press; null until one has run. */
    data class KeyTest(val running: Boolean = false, val message: String? = null)

    private val _keyTest = MutableStateFlow(KeyTest())
    val keyTest: StateFlow<KeyTest> = _keyTest.asStateFlow()

    init {
        // Whenever the phone lands on the setup screen because it has no valid access, the saved Gemini key goes away,
        // so the next person starts clean. Checking and offline states do not count: a working phone keeps its key.
        viewModelScope.launch {
            licenseManager.state.collect { state ->
                val setupNeeded = state == LicenseState.NEEDS_ACTIVATION || state == LicenseState.REVOKED || state == LicenseState.EXPIRED
                if (setupNeeded && apiKeyStore.hasKey.value) {
                    controller.stop()
                    apiKeyStore.clearKey()
                }
            }
        }
    }

    fun onMicTapped() = controller.onMicTapped()
    fun onMuteToggled() = controller.onMuteToggled()
    fun onDismissError() = controller.onDismissError()
    fun onNewConversation() = controller.clearConversation()
    fun onCloseImage() = controller.closeImage()

    fun onAppForegrounded() {
        viewModelScope.launch { licenseManager.refresh() }
        viewModelScope.launch { updates.check() }
    }

    /** A newer build, if one was found. */
    val update: StateFlow<UpdateState> = updates.state

    val releaseHistory = updates.history

    /** The button on the update card: download first, then open the installer. */
    fun onUpdateTapped() {
        if (updates.state.value is UpdateState.Ready) updates.install() else updates.download()
    }

    /** The "Check for updates" button on the Update page. */
    fun onCheckUpdates() {
        viewModelScope.launch { updates.check(force = true) }
    }

    /**
     * Tests a key the person typed with one real call to Google and saves it only if it works. The key stays on this
     * phone: it is never sent to NandiVex, only to Google. [onSaved] runs on success, so the field can be cleared.
     */
    fun testAndSaveApiKey(typed: String, onSaved: () -> Unit) {
        if (_keyTest.value.running) return
        val clean = ApiKeyFormat.clean(typed)
        if (clean == null) {
            _keyTest.value = KeyTest(message = "Invalid key. It does not look like a complete API key, so it was not saved.")
            return
        }
        _keyTest.value = KeyTest(running = true)
        viewModelScope.launch {
            val result = embedder.checkKey(clean)
            _keyTest.value = when {
                result == KeyCheck.InvalidKey -> KeyTest(message = "Invalid key. Google did not accept it, so it was not saved.")
                result != KeyCheck.Valid -> KeyTest(message = "${result.message()} The key was not saved.")
                apiKeyStore.setKey(clean) -> { onSaved(); KeyTest(message = "The key works and is saved on this phone.") }
                else -> KeyTest(message = "The key works, but this phone could not store it securely. Try again or restart the app.")
            }
        }
    }

    /** The saved key, so Settings can show it (as dots) in the field. */
    fun savedKey(): String? = apiKeyStore.getKey()

    fun removeApiKey() {
        controller.stop()
        apiKeyStore.clearKey()
        _keyTest.value = KeyTest()
    }

    /** Makes one real embedding call with the saved key and reports what Google said. */
    fun testApiKey() {
        if (_keyTest.value.running) return
        _keyTest.value = KeyTest(running = true)
        viewModelScope.launch { _keyTest.value = KeyTest(message = embedder.checkKey().message()) }
    }

    fun setVoice(name: String) = update {
        if (AssistantOptions.isApprovedVoice(name)) settingsStore.setVoice(name)
        else if (_libraryVoices.value.any { it.id == name }) settingsStore.setLibraryVoice(name)
    }
    fun setThinkingLevel(level: AssistantOptions.ThinkingLevel) = update { settingsStore.setThinkingLevel(level) }
    fun setLanguage(code: String) = update { settingsStore.setLanguage(code) }
    fun setLiveModel(id: String) = update { settingsStore.setLiveModel(id) }
    fun setMicSensitivity(value: MicSensitivity) = update { settingsStore.setMicSensitivity(value) }
    fun setBargeIn(enabled: Boolean) = update { settingsStore.setBargeIn(enabled) }
    fun setTopChunks(count: Int) = update { settingsStore.setTopChunks(count) }
    fun setMatchStrictness(value: MatchStrictness) = update { settingsStore.setMatchStrictness(value) }
    fun setNearbySections(enabled: Boolean) = update { settingsStore.setNearbySections(enabled) }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    /** Result of the last activation attempt, shown under the code box. */
    data class Activation(val running: Boolean = false, val message: String? = null)

    private val _activation = MutableStateFlow(Activation())
    private val _activated = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires once when a code was accepted, so the app can say so even when setup is already finished and Home opens at once. */
    val activated: SharedFlow<Unit> = _activated.asSharedFlow()
    val activation: StateFlow<Activation> = _activation.asStateFlow()

    fun activate(code: String) {
        if (_activation.value.running) return
        _activation.value = Activation(running = true)
        viewModelScope.launch {
            val message = when (licenseManager.activate(code)) {
                ActivationResult.SUCCESS -> { _activated.tryEmit(Unit); null }
                ActivationResult.INVALID_CODE -> "That code does not look right. Check it and try again."
                ActivationResult.ALREADY_USED -> "That code has already been used on another phone."
                ActivationResult.UNREACHABLE -> "No internet connection. Connect and try again."
                ActivationResult.FAILED -> "The code could not be activated. Try again, or ask the owner."
            }
            _activation.value = Activation(message = message)
        }
    }

    fun retryLicenseCheck() {
        viewModelScope.launch { licenseManager.refresh(force = true) }
    }
}
