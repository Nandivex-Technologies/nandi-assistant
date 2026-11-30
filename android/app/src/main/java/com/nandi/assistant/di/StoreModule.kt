package com.nandi.assistant.di

import com.nandi.assistant.knowledge.store.ImageStore
import com.nandi.assistant.knowledge.store.IngestScheduler
import com.nandi.assistant.knowledge.store.KnowledgeStore
import com.nandi.assistant.knowledge.store.ObjectBoxImageStore
import com.nandi.assistant.knowledge.store.ObjectBoxKnowledgeStore
import com.nandi.assistant.knowledge.store.WorkIngestScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class StoreModule {
    @Binds abstract fun store(impl: ObjectBoxKnowledgeStore): KnowledgeStore

    @Binds abstract fun imageStore(impl: ObjectBoxImageStore): ImageStore

    @Binds abstract fun scheduler(impl: WorkIngestScheduler): IngestScheduler
}
