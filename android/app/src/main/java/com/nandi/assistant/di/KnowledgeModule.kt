package com.nandi.assistant.di

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.embedding.GeminiEmbedder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class KnowledgeModule {
    @Binds abstract fun embedder(impl: GeminiEmbedder): Embedder
}
