package com.nandi.assistant.di

import com.nandi.assistant.knowledge.ingest.AndroidDocumentExtractor
import com.nandi.assistant.knowledge.ingest.DatasetFormatter
import com.nandi.assistant.knowledge.ingest.DocumentExtractor
import com.nandi.assistant.knowledge.ingest.GeminiDatasetFormatter
import com.nandi.assistant.knowledge.summary.DatasetSummarizer
import com.nandi.assistant.knowledge.summary.GeminiSummarizer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class IngestModule {
    @Binds abstract fun extractor(impl: AndroidDocumentExtractor): DocumentExtractor

    @Binds abstract fun formatter(impl: GeminiDatasetFormatter): DatasetFormatter

    @Binds abstract fun summarizer(impl: GeminiSummarizer): DatasetSummarizer
}
