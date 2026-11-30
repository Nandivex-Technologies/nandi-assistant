package com.nandi.assistant.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandi.assistant.knowledge.embedding.GeminiEmbedder
import com.nandi.assistant.license.ActivationResult
import com.nandi.assistant.license.LicenseManager
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.settings.ApiKeyStore
import com.nandi.assistant.settings.AssistantSettings
import com.nandi.assistant.settings.MatchStrictness
import com.nandi.assistant.settings.MicSensitivity
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.update.UpdateManager
import com.nandi.assistant.update.UpdateState
import com.nandi.assistant.voice.session.VoiceSessionController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val updates: UpdateManager
) : ViewModel() {

    val uiState = controller.uiState
    val voiceLevel = controller.voiceLevel

    /** Whether this phone may use the assistant. */
    val license: StateFlow<LicenseState> = licenseManager.state
    val hasKey: StateFlow<Boolean> = apiKeyStore.hasKey
    val settings: StateFlow<AssistantSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantSettings())

    /** Result of the last "Test key" press; null until one has run. */
    data class KeyTest(val running: Boolean = false, val message: String? = null)

    private val _keyTest = MutableStateFlow(KeyTest())
    val keyTest: StateFlow<KeyTest> = _keyTest.asStateFlow()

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

    /** Returns false if the key could not be saved securely on this device. */
    fun saveApiKey(key: String): Boolean = apiKeyStore.setKey(key)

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

    fun setVoice(name: String) = update { settingsStore.setVoice(name) }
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
    val activation: StateFlow<Activation> = _activation.asStateFlow()

    fun activate(code: String) {
        if (_activation.value.running) return
        _activation.value = Activation(running = true)
        viewModelScope.launch {
            val message = when (licenseManager.activate(code)) {
                ActivationResult.SUCCESS -> null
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
