package com.nandi.assistant.di

import com.nandi.assistant.prompt.CurrentSettings
import com.nandi.assistant.settings.SettingsStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

@Module
@InstallIn(SingletonComponent::class)
object PromptModule {
    @Provides
    fun currentSettings(settings: SettingsStore): CurrentSettings = CurrentSettings { settings.settings.first() }
}
