package com.nandi.assistant

import android.app.Application
import com.nandi.assistant.knowledge.store.NandiWorkerFactory
import androidx.work.Configuration
import com.nandi.assistant.knowledge.store.KnowledgeLibrary
import com.nandi.assistant.prompt.PromptCoordinator
import com.nandi.assistant.settings.SettingsStore
import com.nandi.assistant.telemetry.Telemetry
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class NandiApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: NandiWorkerFactory
    @Inject lateinit var library: KnowledgeLibrary
    @Inject lateinit var prompts: PromptCoordinator
    @Inject lateinit var settingsStore: SettingsStore
    @Inject lateinit var telemetry: Telemetry

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Documents left half done when the app was closed go back to work.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { library.resume() }
        // The system prompt follows the documents: any add, delete or switch rebuilds it.
        prompts.start()
        // Crash reports and counters follow the admin's choice. They stay off until this runs.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            settingsStore.settings.map { it.telemetryEnabled }.distinctUntilChanged().collect { telemetry.setEnabled(it) }
        }
    }
}
