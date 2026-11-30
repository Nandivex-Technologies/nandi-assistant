package com.nandi.assistant.di

import com.nandi.assistant.knowledge.search.HybridKnowledgeSearcher
import com.nandi.assistant.knowledge.search.ImageSearcher
import com.nandi.assistant.prompt.AutoSystemPromptProvider
import com.nandi.assistant.voice.session.ImageFinder
import com.nandi.assistant.voice.session.KnowledgeSearcher
import com.nandi.assistant.voice.session.SystemPromptProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** The seams the voice session reads from: document search and the system prompt. */
@Module
@InstallIn(SingletonComponent::class)
abstract class VoiceModule {
    @Binds abstract fun knowledgeSearcher(impl: HybridKnowledgeSearcher): KnowledgeSearcher

    @Binds abstract fun imageFinder(impl: ImageSearcher): ImageFinder

    @Binds abstract fun promptProvider(impl: AutoSystemPromptProvider): SystemPromptProvider
}
