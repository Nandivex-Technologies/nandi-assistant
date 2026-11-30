package com.nandi.assistant.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.nandi.assistant.knowledge.ingest.DocumentIngestor
import com.nandi.assistant.knowledge.ingest.IngestException
import com.nandi.assistant.knowledge.ingest.IngestStage
import com.nandi.assistant.knowledge.ingest.SourceStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Debug-only: runs the ingest pipeline on a file from the app's debug_in folder and logs a summary under the tag
 * NandiIngest, so extraction, OCR and chunking can be checked from adb without touching the UI.
 *
 *   adb shell am broadcast -n com.nandi.assistant/.debug.DebugIngestReceiver \
 *       -a com.nandi.assistant.debug.INGEST --es name sample.pdf --ez embed false
 *
 * The file text is never logged in full, only a short preview of the first and last chunk.
 */
@AndroidEntryPoint
class DebugIngestReceiver : BroadcastReceiver() {

    @Inject lateinit var sourceStore: SourceStore
    @Inject lateinit var ingestor: DocumentIngestor

    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("name") ?: return
        val embed = intent.getBooleanExtra("embed", false)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                run(context, name, embed)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun run(context: Context, name: String, embed: Boolean) {
        val file = File(context.filesDir, "debug_in/$name")
        if (!file.exists()) {
            Log.e(TAG, "RESULT name=$name error=file not found at ${file.path}")
            return
        }
        val started = SystemClock.elapsedRealtime()
        var stage: IngestStage? = null
        var stageStart = started
        val stageMs = linkedMapOf<IngestStage, Long>()
        val source = try {
            sourceStore.copyIn(file)
        } catch (e: IngestException) {
            Log.e(TAG, "RESULT name=$name error=${e.userMessage}")
            return
        }
        try {
            val onProgress = { p: com.nandi.assistant.knowledge.ingest.IngestProgress ->
                if (p.stage != stage) {
                    stage?.let { stageMs[it] = SystemClock.elapsedRealtime() - stageStart }
                    stage = p.stage
                    stageStart = SystemClock.elapsedRealtime()
                }
            }
            val prepared = ingestor.prepare(source, onProgress)
            val chunks = prepared.chunks
            val embedded = if (embed) ingestor.embed(prepared, onProgress) else null
            stage?.let { stageMs[it] = SystemClock.elapsedRealtime() - stageStart }
            val lengths = chunks.map { it.text.length }
            Log.i(
                TAG,
                "RESULT name=$name type=${source.type} bytes=${source.sizeBytes} title='${prepared.title}' " +
                    "pages=${prepared.pageCount} chunks=${chunks.size} " +
                    "chars=${lengths.sum()} minLen=${lengths.minOrNull()} maxLen=${lengths.maxOrNull()} " +
                    "embedded=${embedded?.chunks?.size} dims=${embedded?.chunks?.firstOrNull()?.vector?.size} " +
                    "stageMs=$stageMs totalMs=${SystemClock.elapsedRealtime() - started}"
            )
            fun preview(i: Int) = chunks[i].let { "#${it.index} h=${it.heading} p=${it.page} '${it.text.take(90).replace('\n', ' ')}'" }
            Log.i(TAG, "FIRST ${preview(0)}")
            if (chunks.size > 1) Log.i(TAG, "LAST ${preview(chunks.lastIndex)}")
        } catch (e: IngestException) {
            Log.e(TAG, "RESULT name=$name error=${e.userMessage}")
        } catch (e: Exception) {
            Log.e(TAG, "RESULT name=$name crash=${e.javaClass.simpleName}: ${e.message}", e)
        } finally {
            sourceStore.discard(source)
        }
    }

    private companion object {
        const val TAG = "NandiIngest"
    }
}
