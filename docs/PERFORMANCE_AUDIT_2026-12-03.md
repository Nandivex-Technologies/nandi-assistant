# Nandi Android performance audit
3 December 2026 · CPH2699 · installed app 1.3.0 (10300)

## UI smoothness
Android gfxinfo recorded 219 janky frames out of 1,011 (21.66%). Median frame time was 10 ms, p95 44 ms and p99 85 ms. These are aggregate historical frames across the app. Screen attribution requires a trace. Profile idle Home, active voice and document scrolling separately. VoiceRibbon.kt lines 41–84 animate even when idle and rebuild ten bands of 64 samples each frame. Compare idle animation paused versus enabled and reuse per-frame geometry across bands. DocumentsTab.kt line 96 eagerly renders the document list. Test scrolling with a large library before switching to lazy rows.

## Reply latency
Device VoiceSession logs contained four usable speech-end to first received audio measurements, 619, 650, 675 and 783 ms. Speech end is detected locally. Speaker playback starts later. Other entries with -1 have a missing timing mark. One document turn logged 515 ms for embedding plus vector lookup, then 5,941 ms from tool answer to received audio. The largest observed delay on that turn was downstream of lookup. Record tool payload size, response submission, first audio receipt and first playback separately. Compare concise passages against current results with the same questions, preserving answer accuracy. HybridKnowledgeSearcher.kt lines 62–67 also serialize local ranking behind the vector lookup. Run lexical retrieval concurrently and evaluate an earlier fallback on slow networks.

## Session start and recovery
VoiceSessionController.kt lines 227–257 synchronously decrypt the saved key before publishing CONNECTING. Publish visual feedback immediately and move Keystore access to cancellable background work. A settings or prompt read exception in the startup coroutine is only logged by its exception handler and can leave CONNECTING visible. Handle initialization failure explicitly, release resources and expose Retry. Verify fast tap–cancel–tap, cold start and reconnect with a slow or failed prompt read. Measure tap to first UI feedback and tap to live microphone separately. Startup duration was not measured in this sample.

## Progress feedback
DocumentsTab.kt lines 81–88 and 137–165 select a queued item but label it Reading your document. Show Queued until extraction begins, retain indeterminate feedback while work size is unknown, and animate measured embedding progress between completed batches. Test queued, extracting, embedding, network wait and retry against actual worker state.

## Acceptance run
Proposed initial targets on this phone and stable Wi-Fi: visible tap feedback within 100 ms, tap-to-listening p95 under 2 s, ordinary speech-end-to-first-playback p95 under 1.5 s, document replies under 3 s p95, and under 5% janky frames per tested screen. Run 30 turns per reply type, separate cold and warm starts, and repeat recovery checks on a weak network. Keep response quality and successful reconnection counts beside latency. These are proposed targets.

The device evidence came from existing logs and accumulated frame statistics. No fresh spoken session or controlled benchmark was run. Source findings refer to the workspace checkout. Its exact equivalence to the installed binary was not verified.