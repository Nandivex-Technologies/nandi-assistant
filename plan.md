# Nandi - Android RAG Voice Assistant

Plan ka updated version, 2026-10-31. Phase 0 se 3 ka code ban chuka hai, aage ka kaam neeche hai.

## 1. Kya bana rahe hain

Client ke liye ek Android voice assistant jo sirf uske uploaded documents se jawab deta hai (PDF, scanned PDF, images, DOCX, TXT, MD). Client apni Gemini API key app ke andar paste karta hai. Documents upload ya delete hote hi assistant ka system prompt apne aap badal jaata hai.

Base code `devxjitin/ultron-android` (local `X:\KIRA`) se liya gaya hai. Phone control, MCP, YouTube aur AWS wala hissa chhod diya hai.

## 2. Final decisions

| Cheez | Decision |
|---|---|
| Voice | Gemini Live, raw WebSocket, client ki apni key |
| Embeddings | Gemini cloud API, `gemini-embedding-2`, 768 dimensions, wahi key |
| Storage | Chunks aur vectors sirf phone ke ObjectBox me (HNSW index). Cloud par kuch store nahi hota |
| Firebase | Sirf build time par (Crashlytics, Analytics, Remote Config). AI calls usse nahi jaati |
| File types | PDF text, scanned PDF, images (OCR), DOCX, TXT, MD |
| Usage | Admin (PIN) aur User mode |
| Stack | Kotlin, Compose, Hilt, WorkManager, ObjectBox 5.4.2, AGP 8.13.2 |

Pehle plan me EmbeddingGemma (on-device, LiteRT) tha. Wo hata diya gaya. Isse kya badla:
- LiteRT, tokenizer aur 180 MB model delivery ka kaam khatam.
- Document add karne ke liye internet chahiye. Search me bhi bole gaye sawal ko embed karne ke liye network lagta hai.
- Document ka text chunks me Google ko jaata hai. Privacy policy aur Play data safety form me likhna hoga.
- Embedding model Gemini ka hai, to Gemma license ka jhanjhat nahi.

## 3. Ab tak ka status

Repo: https://github.com/devxjitin/nira-rag-voice-assistant (private). 76 unit tests pass hain.

| Phase | Kaam | Status |
|---|---|---|
| 0 | Gradle skeleton, version catalog, Hilt, ObjectBox plugin | Done |
| 1 | Voice core: mic, player, Live client, session controller, key store, home UI | Done. Phone par launch aur settings dialog dekha. Asli voice session test nahi hua |
| 2 | Gemini embedder, retries, Test key, app identity headers | Done. Asli key ke saath test nahi hua |
| 3 | Chunker, extractors, OCR, ingestor, debug receiver | Code done. PDF aur OCR phone par test nahi hue |
| 4 | ObjectBox store, ingest queue worker, BM25 | Code done, 102 unit tests pass. WorkManager aur notification phone par test nahi hue |
| 5 | Retrieval aur grounding | Code done, 115 unit tests pass. Distance threshold abhi tune nahi hua, phone par test nahi hua |
| 6 | Auto system prompt | Code done, 135 unit tests pass. Summary model aur chalti session ka refresh device par test nahi hue |
| 7 | Security, admin PIN, Firebase | Code done, 150 unit tests pass. PIN ki screen Phase 8 me. Firebase project nandi-695fe se phone par init ho gaya (Crashlytics 21.0.1), test crash aur analytics events baaki |
| 8 | Admin aur user UI | Code done, 154 unit tests pass. Home aur PIN screen phone par dekhe. Documents, Prompt, Settings, Diagnostics tabs PIN ke baad phone par test nahi hue. Baaki: text input, chunk preview, About/licenses, theme aur BrandConfig |
| Licence | Activation code se phone approval (app me koi login nahi), codes owner web page se (nandi-695fe.web.app) | Code done, 185 unit tests pass. Rules deploy ho gaye. Activation card phone par dikha. Owner page par Google login, code banana, phone par activate test baaki |
| Brand | Nirman Labs logo, Nandi, sirf female voice, developed by | Phone par Home dekha, sahi. Minified release (debug-signed) bina crash ke khula. 165 unit tests pass |
| 9 | Tests, eval, CI, release | Code aur docs done, 159 unit tests pass, AAB 37 MB ban gaya. CI abhi GitHub par chala nahi (push nahi hua). Minified release phone par aur eval recall asli key ke saath baaki |

Code ka layout (`com.nandi.assistant`)
- `voice/audio`, `voice/live`, `voice/session`: mic, player, Live WebSocket, `VoiceSessionController`, `CommunicationAudio`, foreground service.
- `knowledge/embedding`: `Embedder`, `GeminiEmbedder`, protocol JSON, retry rules, `KeyCheck`.
- `knowledge/ingest`: `Chunker`, parsers, `DocumentExtractor` (PdfBox aur ML Kit OCR), `SourceStore`, `DocumentIngestor`.
- `settings`: `ApiKeyStore` (Android Keystore AES-GCM), `SettingsStore`, options.
- `src/debug`: `DebugIngestReceiver`, adb se ingest chalane ke liye. Release build me nahi jaata.
- `.github/workflows/android.yml` (CI), `docs/` (PRIVACY_POLICY, PLAY_DATA_SAFETY, RELEASE), `eval` questions `app/src/test/resources/eval/handbook.json` aur `DebugEvalReceiver`.

## 4. Jo abhi verify nahi hua

Ye sab phase aage badhne se pehle device par dekhna chahiye.

1. Voice session end to end (connect, mic, reply, barge-in, reconnect, notification). Model IDs `gemini-3.8-live` aur `gemini-3.1-flash-live-preview` KIRA se copy kiye hain.
2. Test key button. Isse ye teen cheezein ek saath check hongi: `gemini-embedding-2` ka naam, `batchEmbedContents` ka request shape (nahi chala to code single calls par fallback karta hai), aur restricted key ke saath headers.
3. Restricted key ke saath Live WebSocket handshake (`X-Android-Package`, `X-Android-Cert`).
4. Ho gaya (2026-10-31, phone CPH2699): text, scanned aur mixed PDF, locked PDF (saaf error), DOCX, MD, TXT, photo aur Hindi image sab sahi ingest hue, har ek 2 second se kam me. Known: Devanagari OCR kabhi Latin akshar galat padhta hai (jaise "cho০se"), Hindi fixture bina text shaping ke bana tha isliye matra ka order bigda. Asli Hindi scan se dobara dekhna hai.
5. Minified release build par PdfBox aur ML Kit. Abhi PdfBox ke liye broad keep rule hai.

## 5. Bacha hua kaam

### Phase 4. ObjectBox store aur ingest worker
- ObjectBox hi single source of truth. KIRA me data DataStore JSON me tha aur har change par poora index dobara banta tha, wo nahi karna.
- Entities: `DatasetEntity` (title, type, pages, status, error, summary, topics, `sha256`, enabled, createdAt), `ChunkEntity` (datasetId, index, heading, page, text, embeddingModel, `@HnswIndex(dimensions = 768, COSINE)` vector), `PromptStateEntity`.
- HNSW dimensions `GeminiEmbedder.DIMENSIONS` ke barabar rakhne hain. Model badle to `embeddingModel` dekh ke re-index.
- Ek document ek transaction me save hota hai. Delete me chunks, dataset aur file ek saath hatte hain.
- Duplicate upload `sha256` se pakadna. File `incoming/` se `datasets/<id>/` me jaati hai, taaki re-index ho sake.
- `IngestWorker` (WorkManager, foreground notification): status `QUEUED`, `EXTRACTING`, `EMBEDDING`, `SUMMARIZING`, `READY`, `FAILED`. Crash ke baad adhoore document ke chunks hata ke dobara shuru.
- Embedding ke 429 aur network failure par document `FAILED` na ho, `WAITING_FOR_NETWORK` jaisi retry-able state me jaaye.
- BM25 index startup par ObjectBox se lazy banta hai aur dataset change par update hota hai.

Phase 4 me jo bana (`knowledge/store`, `knowledge/search`)
- `ObjectBoxKnowledgeStore` (har write ek transaction), `KnowledgeLibrary` (add, duplicate check, retry, delete, enable), `IngestProcessor` (queue drain), `IngestWorker` aur `NandiWorkerFactory` (ek hi unique chain, network constraint), `Bm25Index` aur `KeywordIndex` (store revision badle to rebuild).
- `PromptStateEntity` Phase 6 me aayega. Status `SUMMARIZING` bhi tab.
- Known gap: network failure ke baad retry par document ka extract/OCR dobara chalta hai, kyunki chunks embed hone tak save nahi hote.

### Phase 5. Retrieval aur grounding
- KIRA ka `RagSearchEngine` port: HNSW top-k aur BM25, reciprocal rank fusion (k = 60), padosi chunks ke saath context (3000 chars tak).
- Naya: query embedding fail ya time out (5 second) ho to sirf BM25 se jawab, taaki voice turn na toote.
- `NoKnowledgeSearcher` ko asli `KnowledgeSearcher` se replace karna (`VoiceModule` me ek binding badalni hai).
- Distance threshold (KIRA ka 0.5) `gemini-embedding-2` ke liye eval set se tune karna.
- Sirf `enabled` datasets search hote hain. Strict mode default: documents me na mile to saaf bolna, general knowledge se jawab nahi.
- Jawab me source chips (document ka naam aur page).

Phase 5 me jo bana (`knowledge/search`): `HybridKnowledgeSearcher` (HNSW + BM25, RRF), `Retrieval` (pure steps), `KnowledgeToolResponse`, `SourceRef` list `lastSources` (chips Phase 8 me dikhengi). Query embed 6 second se zyada le ya fail ho to keyword-only. Strict mode abhi hamesha on hai, admin toggle Phase 8 me.

### Phase 6. Auto system prompt
- Ingest ke end me har dataset ka summary aur topics Gemini text model se banana, `DatasetEntity` me save. Offline ya fail ho to title aur top headings se simple summary.
- Prompt = fixed hissa (naam, language, grounding policy) aur dynamic hissa (persona line, "knowledge scope" list).
- Dataset fingerprint badle to 2 second debounce ke baad regenerate (bulk upload me ek hi baar). Add, delete aur enable toggle teeno par.
- Zero datasets par safe default prompt. Admin override aur lock, last 10 versions aur rollback.
- Prompt badle to `onSystemPromptChanged()` call hota hai (warm session drop). Chalti conversation turn khatam hone ke baad reconnect hoti hai.

Phase 6 me jo bana (`prompt`, `knowledge/summary`): `PromptComposer` (fixed rules + persona + documents ki list), `AutoSystemPromptProvider`, `PromptCoordinator` (2 second debounce, naya version save, `onSystemPromptChanged()`), `PromptRepository` (last 10 versions), `GeminiSummarizer` (`gemini-2.5-flash-lite`, model naam verify nahi hua) aur offline fallback. Document se aaya text prompt me jaane se pehle ek line me flatten hota hai (prompt injection se bachav).
Simplify kiya: persona override ka alag Lock toggle nahi, override set hai to wahi use hota hai. Rollback button nahi, history sirf dekhne ke liye. Chalti session apni purani instruction par rehti hai jab tak reconnect na ho (search phir bhi sahi chalti hai kyunki delete hue document ke chunks hat jaate hain).

### Phase 7. Security aur Firebase
- Admin PIN (PBKDF2), 5 galat attempts par 30 second lockout, optional biometric. Key aur voice settings admin ke peeche.
- Firebase: Crashlytics (PII off), minimal Analytics (opt-out), Remote Config. Key kabhi logs ya Crashlytics me nahi jaani chahiye.
- 15 minute ki session cap ko setting banana (kiosk ke liye lamba chahiye ho sakta hai).
- Conversation history abhi sirf memory me hai. Rakhni hai ya nahi, client se poochna.

### Phase 8. UI
- User mode: voice screen, transcript, source chips, text input fallback.
- Admin mode: Datasets (upload, progress, enable, delete, re-index, chunk preview), Prompt, Settings, Diagnostics ("Try a search" box), About (licenses).
- Theme KIRA se, client ke liye `BrandConfig` (white-label).

### Phase 9. Quality aur release
- KIRA ke tests port: chunking, hybrid retrieval, tool response, prompt. Naye tests: `PromptComposer`, ObjectBox delete transaction, PIN.
- 30 se 50 sawal ka RAG eval set, recall@5 measure karna.
- CI (`.github/workflows`): lint, unit tests, `assembleRelease`. `.gitattributes` me `gradlew` LF par pinned hai.
- Release: AAB aur ABI split (debug APK 85 MB, release 61 MB hai). Signing `local.properties` ke `RELEASE_*` se. Minified build device par test.
- Free tier ke embedding quota me bade PDF ingest dheere honge. Client ko paid key ya dheeri ingest ki baat batani hai.
- Privacy policy aur Play data safety form (mic audio aur document text Google ko jaata hai).

## 6. Verification (end to end)

1. `./gradlew :app:testDebugUnitTest lint assembleDebug` green.
2. Phone par key paste, Test key pass.
3. Admin me text PDF, scanned PDF aur DOCX upload. Progress `READY` tak, Diagnostics me chunk count dikhe, "Try a search" sahi chunks de.
4. Voice me document ka sawal poocho, jawab document se aaye aur source dikhe. Bahar ka sawal poocho, strict mode me mana kare.
5. Ek dataset delete karo. 2 se 3 second me prompt ka version badle, scope se naam hate, us document ka sawal ab `no_match` de. Sab delete karo to default "no knowledge" prompt aaye.
6. Prompt lock karke dataset add karo. Persona wahi rahe, sirf scope update ho.
7. Internet band karke ingest try karo. Document `WAITING_FOR_NETWORK` me jaaye, online aate hi poora ho. Sawal poochho to BM25 se jawab aaye.
8. Release AAB R8 ke saath install, smoke test, Crashlytics me test crash dikhe aur usme key na ho.

## 7. Time estimate (bacha hua)

| Phase | Kaam | Samay |
|---|---|---|
| 4 | Store aur worker | 3 se 4 din |
| 5 | Retrieval | 2 din |
| 6 | Prompt | 2 din |
| 7 | Security aur Firebase | 2 din |
| 8 | UI | 3 se 4 din |
| 9 | Tests, eval, release | 3 se 4 din |
| | Device verification (section 4) | 1 se 2 din |

Mota andaza 3 se 4 hafte ek developer ke liye.
