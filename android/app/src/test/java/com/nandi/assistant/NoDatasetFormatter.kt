package com.nandi.assistant

import com.nandi.assistant.knowledge.ingest.DatasetFormatter
import com.nandi.assistant.knowledge.ingest.ExtractedDocument
import com.nandi.assistant.knowledge.ingest.StoredSource

/** Never formats, so the ingestor takes the local extraction and chunker path. */
object NoDatasetFormatter : DatasetFormatter {
    override suspend fun format(source: StoredSource, extracted: ExtractedDocument?): String? = null
}
