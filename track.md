# Track Log

Is file me is project ke saare AI-assisted changes log hote hain.
Format: [YYYY-MM-DD HH:MM] [Claude/Gemini/Codex] [short line]
Naye entries neeche add hote hain. Purani lines edit mat karo.

---

[2026-10-31 07:07] [Claude] [Init: android skeleton, version catalog, Hilt, ObjectBox plugin, manifest]
[2026-10-31 07:18] [Claude] [Init: GitHub repo banaya, private, initial commit push]
[2026-10-31 07:32] [Claude] [Add: voice core port, Live client, session controller, key store, home UI, tests]
[2026-10-31 07:45] [Claude] [Add: Gemini cloud embedder (batch, retry, normalize), key test, app identity headers]
[2026-10-31 08:06] [Claude] [Add: ingest pipeline, chunker, docx/md/txt/pdf/OCR extractors, debug ingest receiver]
[2026-10-31 08:12] [Claude] [Docs: plan.md banaya, cloud embeddings aur Phase 0-3 status ke saath]
[2026-10-31 08:27] [Claude] [Add: Phase 4 ObjectBox store, ingest queue worker, BM25 index, 26 tests]
[2026-10-31 09:14] [Claude] [Add: Phase 5 hybrid vector+BM25 search with keyword fallback, 13 tests]
[2026-10-31 09:30] [Claude] [Add: Phase 6 auto system prompt, summaries, prompt versions, 20 tests]
[2026-10-31 09:41] [Claude] [Fix: PDF repeated spaces collapsed; fixtures ingest verified on phone]
[2026-10-31 10:00] [Claude] [Add: Phase 7 admin PIN gate, session length setting, Firebase telemetry wrapper, 15 tests]
[2026-10-31 10:12] [Claude] [Update: google-services.json added locally (gitignored), Firebase init verified on phone]
[2026-10-31 10:36] [Claude] [Add: Phase 8 admin UI (PIN gate, Documents, Prompt, Settings, Diagnostics), source chips, 4 tests]
[2026-10-31 10:46] [Claude] [Add: Phase 9 CI workflow, eval set and recall tests, debug eval receiver, privacy and release docs, AAB build]
[2026-10-31 10:54] [Claude] [Add: Nirman Labs branding (launcher icon, Home logo, developed by), female voices only, fixed name Nira]
[2026-10-31 11:01] [Claude] [Update: branded Home verified on phone, minified release (debug-signed) launches without crash]
[2026-10-31 11:47] [Claude] [Add: phone licence with one-time activation codes, owner Google sign-in, Firestore rules, 20 tests]
[2026-10-31 11:56] [Claude] [Update: firebase.json and .firebaserc for rules deploy, CLI and Firestore verified]
[2026-10-31 11:57] [Claude] [Update: owner email set, Firestore rules deployed to nira-695fe via CLI]
[2026-10-31 12:07] [Claude] [Update: removed owner Google sign-in from the app, codes now made with tools/nira-codes, simplified rules deployed]
[2026-10-31 12:16] [Claude] [Add: owner web page on Firebase Hosting for activation codes, rules and hosting deployed, service account key blocked by org policy]
[2026-10-31 12.24] [Claude] [Update: owner web page redesigned, emblem and favicon added, no-cache header, deployed]
[2026-10-31 12:36] [Claude] [Update: owner page moved to its own Hosting site nirmanlabassistant.web.app]
[2026-10-31 12:51] [Claude] [Update: transcript hataya, ultron jaisi voice wave home par lagayi]
[2026-10-31 12:51] [Claude] [Add: ultron style Gemini dataset formatting se chunking on upload]
[2026-10-31 12:54] [Claude] [Update: documents sirf PDF, ultron jaisa Upload PDF UI, limit 10 MB]
[2026-10-31 13:03] [Claude] [Remove: admin PIN aur gate screen, sab pages ab menu me]
[2026-10-31 13:03] [Claude] [Add: ultron jaisa left sidebar, About page, chunk-wise document edit]
[2026-10-31 13:06] [Claude] [Update: Prompt page halka kiya, cards aur collapsed instruction/versions]
[2026-10-31 13:10] [Claude] [Fix: prompt me document list aur owner wording hata, summary step band, prompt fixed size]
[2026-10-31 13:12] [Claude] [Update: Prompt page se version number aur Earlier versions hataye]
[2026-10-31 13:17] [Claude] [Update: ultron jaisa dark/light theme toggle aur developer-page style fields, buttons, cards]
[2026-10-31 13:20] [Claude] [Update: Home page ultron jaisa, gradient, greeting, ribbon, status line, bottom mic button]
[2026-10-31 13:22] [Claude] [Add: test jo pakadta hai ki Gemini calls sirf client ki key se hon, Firebase key se nahi]
[2026-10-31 13:24] [Claude] [Remove: Home se purane jawab ka source chip, ultron jaisa saaf rakha]
[2026-10-31 13:35] [Claude] [Add: document ki 2 line summary system prompt me, purane documents ka backfill]
[2026-10-31 13:35] [Claude] [Fix: Live session prewarm band, free plan ke session limit bachane ke liye]
[2026-10-31 13:39] [Claude] [Update: session notification ab call-style, Live with Nira, timer, Mute aur End, ultron jaisa]
[2026-10-31 13:48] [Claude] [Remove: dead code (2 unused stubs, helpers, string, firebase-config dep), stale PIN docs fixed]
[2026-10-31 13:57] [Claude] [Update: targetSdk 36, telemetry default OFF, privacy docs match]
[2026-10-31 14:08] [Claude] [Add: release keystore + signing config, release APK phone par install, sab changes commit]
[2026-10-31 14:17] [Claude] [Fix: Stop dabane par crash, band hote service par CallStyle notify reject ho raha tha]
[2026-10-31 15:06] [Claude] [Fix: release build me document search fail, R8 ObjectWithScore hata raha tha, keep rule add]
[2026-10-31 15:19] [Claude] [Remove: Search test page; Add: passages per answer, match strictness, nearby text settings; Update: About page]
[2026-10-31 15:19] [Claude] [Update: ultron ke comments aur kuch UI text saaf kiye, stack trace logging wapas halki]
[2026-10-31 17:49] [Claude] [Fix: key paste cleanup, crash-loop attempt limit for documents, clock set-back licence check]
[2026-10-31 18:05] [Claude] [Fix: Firestore rules check sizes and server time; Add: App Check provider in app]
[2026-10-31 18:23] [Claude] [Fix: match strictness now also limits keyword hits by word coverage]
[2026-10-31 18:43] [Claude] [Add: reply and search timing log lines for latency checks]
[2026-10-31 18:50] [Claude] [Update: silence before thinking state 900 ms to 500 ms]
[2026-10-31 18:58] [Claude] [Fix: safe admin actions, settings file corruption handler, no lost notices, session count after checks]
[2026-10-31 19:14] [Claude] [Add: Word, text and Markdown files can be added; progress detail shown; assistant no longer names sources]
[2026-10-31 19:31] [Claude] [Remove: prewarm, prompt change listener, source chips, image support, topics, unused event and add(file)]
[2026-10-31 19:53] [Claude] [Add: in-app update from GitHub releases, release workflow, nira-releases repo and secrets]
[2026-10-31 20:50] [Claude] [Update: arm64-only release APK (64 to 23 MB), resumable update download, faster release workflow]
[2026-10-31 21:07] [Claude] [Update: CI split into parallel test, lint and build jobs; no vital lint inside release builds]
[2026-10-31 21:35] [Claude] [Update: updates served from S3 + CloudFront (infra/updates.yml); release workflow publishes there via OIDC]
[2026-10-31 21:55] [Claude] [Fix: publish role trusts the repository's id-based GitHub subject; v1.0.2 published to AWS]
[2026-10-31 22:06] [Claude] [Update: more Gradle memory for the slow R8 step in release builds; v1.0.3 test release]
[2026-10-31 22:20] [Claude] [Update: update download fetched in 4 parallel ranges with one retry each]
[2026-10-31 22:53] [Claude] [Remove: material-icons-extended; 15 used icons drawn in NiraIcons]
[2026-11-01 00:18] [Claude] [Update: v1.0.5 tag pushed, release build shuru]
[2026-11-01 00:52] [Claude] [Remove: OCR aur PDFBox, PDF ab sirf Gemini padhta hai (APK 24 MB se 6.6 MB)]
[2026-11-01 00:53] [Claude] [Update: v1.0.6 tag pushed, 6.6 MB release]
[2026-11-01 01:01] [Claude] [Fix: track.md push ab CI nahi chalata, v1.0.6 release dobara]
[2026-11-01 07:15] [Claude] [Remove: unused serialization, navigation, splashscreen, tooling-preview deps]
[2026-11-01 07:23] [Claude] [Update: chunk embeddings ek ek karke, 90 per minute pacing, batch call hata di]
[2026-11-01 07:32] [Claude] [Docs: v1.0.7 release publish kiya]
[2026-11-01 07:45] [Claude] [Docs: README naya likha, repo description aur topics update kiye]
[2026-11-01 08:29] [Claude] [Add: picture library, show_image tool aur auto-closing image overlay on Home]
[2026-11-01 08:32] [Claude] [Docs: README me picture library feature add kiya]
[2026-11-01 08:32] [Claude] [Update: v1.1.0 release tag push kiya, picture library ke saath]
[2026-11-01 08:47] [Claude] [Update: Home se update card hata kar chhota pill, sidebar me Update page add kiya]
[2026-11-03 18:27] [Claude] [Update: v1.1.2 tag push kiya, API key paste fix ke saath release]
[2026-11-03 18:36] [Claude] [Update: Update page me har version ka card, Prompt page aur Model/retrieval settings user se hide]
[2026-11-03 18:38] [Claude] [Update: v1.2.0 tag push kiya, version cards aur hidden settings ke saath]
[2026-11-03 18:44] [Claude] [Fix: galat API key par clear error, model-picker wali purani line hatayi]
[2026-11-03 18:46] [Claude] [Fix: API key se dot hat jata tha, AQ. wali key ab poori save hoti hai]
[2026-11-03 18:46] [Claude] [Update: v1.2.1 tag push kiya, API key dot fix ke saath release]
[2026-11-05 21:10] [Claude] [Fix: PDF or text with a missing or rejected API key now shows a key message and can be retried; Add button off until a key is saved]
[2026-11-05 21:10] [Claude] [Remove: App Check (Play Integrity) and Play-only docs; Add: guard test so the app stays off Google Play; privacy policy now says whole documents go to Gemini]
[2026-11-30 18:52:08 IST] [Claude] Renamed Nira to Nandi across the NANDI project (package com.nandi.assistant, classes, resources, docs, owner tool, Firebase project refs); AWS/GitHub resource names and keystore alias kept.
[2026-11-30 18:53:58 IST] [Claude] Registered Android (com.nandi.assistant) and web apps in Firebase project nandi-assistant; replaced google-services.json and owner page web config.
[2026-11-30 18:57:55 IST] [Claude] Created public repo devxjitin/nandi-assistant, ran git init and pushed the initial commit to main.
[2026-11-30 18:59:08 IST] [Claude] Created Firestore default database (asia-south1) in nandi-assistant and deployed firestore.rules.
[2026-11-30 19:05:23 IST] [Claude] Removed the separate owner web page; activation codes now managed from the NandiVex platform; Firestore rules no longer allow owner Google access.
[2026-11-30 19:38:42 IST] [Claude] Added subscription expiry (validUntil) handling to the licence check: new EXPIRED state, renewal screen and unit test.
[2026-11-30 20:14:33 IST] [Claude] Changed expired-access message to one-time wording (no subscription).
[2026-11-30 20:35:08 IST] [Claude] Gemini key is tested with one real call before it is saved in Settings (Test and save); the key stays on the phone and is never sent to NandiVex.
[2026-11-30 20:38:50 IST] [Claude] Built the debug app and installed it on the CPH2699 phone over wireless debugging.
[2026-11-30 20:45:36 IST] [Claude] Replaced Nirman Labs launcher icon/emblem with the new Nandi mark, rebranded credits to NandiVex Technologies, and moved app theme to the NandiVex purple palette with pill buttons.
[2026-11-30 20:53:59 IST] [Claude] Added first-run Setup screen (activation code, Gemini key test-and-save, microphone/notification permissions) shown on Home until required steps are done.
[2026-11-30 20:56:44 IST] [Claude] Turned the Setup screen into a one-step-per-page wizard (progress bar, Continue/Back).
[2026-11-30 20:59:07 IST] [Claude] Locked navigation during setup: top bar/menu hidden, drawer gesture off, Back steps through setup pages.
[2026-11-30 21:05:44 IST] [Claude] Diagnosed activation check failure: Firebase Auth is not set up in project nandi-assistant (CONFIGURATION_NOT_FOUND); added error message to licence log. Needs Anonymous sign-in enabled in Firebase console.
[2026-11-30 21.19.52 IST] [Claude] Created test activation code via platform and verified on phone that activation succeeds and setup step 1 completes.
[2026-11-30 21.22.11 IST] [Claude] Limited the navigation drawer to 75% of screen width in NandiNavHost.kt.
[2026-11-30 21.24.34 IST] [Claude] Hid the system status bar (full-screen, swipe-down shows it briefly) in MainActivity.kt.
[2026-11-30 21.26.31 IST] [Claude] Restored the top spacing above the menu button (44dp) now that the status bar is hidden, in AppDrawer.kt.
[2026-11-30 21:30:51 IST] [Claude] Activation codes now store the buyer name from purchase; the app reads it on activation and greets the user by first name on Home.
[2026-11-30 21:32:30 IST] [Claude] Home greeting is now time-based (Good morning/afternoon/evening) with the buyer's first name, in HomeScreen.kt.
[2026-11-30 21:46:51 IST] [Claude] Activation code field now auto-formats (capitals, dash after 4 chars, pasted NANDI- prefix stripped, cursor kept at end); set 30-day expiry on test code QW5T58JD; verified real activation shows 'Good evening, Jitin!' on Home.
[2026-12-01 18:28:28 IST] [Claude] Activation codes are now 12 random characters shown as NANDI-XXXX-XXXX-XXXX; app requires the full code including NANDI (older 8-character codes still work); rules file allows both lengths (not deployed).
[2026-12-01 18:30:23 IST] [Claude] Deployed Firestore rules (codes of 8 or 12 characters) to nandi-assistant.
[2026-12-01 18:31:20 IST] [Claude] Built debug APK with the 12-character activation code format and installed it on the test phone.
[2026-12-01 18:33:55 IST] [Claude] Setup screen now shows the Nandi logo, a Welcome to Nandi title and a short subtitle; installed on the test phone.
[2026-12-01 18:35:31 IST] [Claude] Removed the 'phone has been removed by the owner' message from the activation card; it now always shows a short enter-your-code line.
[2026-12-01 18:37:31 IST] [Claude] Polished activation card text: left-aligned muted description, monospace code field with a full-code hint, smaller bottom gap; installed on the test phone.
[2026-12-01 18:38:31 IST] [Claude] Removed the full-code hint and the floating label from the activation field so the NANDI-XXXX-XXXX-XXXX placeholder always shows.
[2026-12-01 18:40:13 IST] [Claude] Activate button now needs the full 12-character code (NANDI plus 12); old 8-character form no longer enables it.
[2026-12-01 18:42:53 IST] [Claude] Added an 'activated' confirmation snackbar when a code is accepted (also when setup is already complete and Home opens at once); step 1 now says code accepted.
[2026-12-01 18:48:47 IST] [Claude] Firestore rules: revoked codes cannot be claimed by a phone; rules deployed.
[2026-12-01 18:55:46 IST] [Claude] Removed setup step 3 (permissions, now asked at app start); setup is 2 steps and opens Home once code and key are done.
[2026-12-01 18:58:47 IST] [Claude] Setup step 2: removed key hint line, added How to get it button with step-by-step Gemini key dialog.
[2026-12-01 19:00:17 IST] [Claude] Key help dialog: removed the AIza prefix mention, step now just says copy the key.
[2026-12-01 19:08:06 IST] [Claude] Key help dialog now has 8 steps with AI Studio screenshots (personal details masked), scrollable.
[2026-12-01 19:16:46 IST] [Claude] API key field now shows dots with an eye show/hide toggle, single Save button (tests key first, saves only if valid, else Invalid key), and voice list limited to male voices (default Charon); tests updated.
[2026-12-01 19:25:05 IST] [Claude] Added Privacy & Terms page to the sidebar (privacy policy, terms, no-refund note, support@nandivex.com); saved Gemini key now shows as dots in Settings.
[2026-12-01 19:27:25 IST] [Claude] Redesigned Privacy & Terms (two tabs, single divided card) and About page (one divided card) for a cleaner look.
[2026-12-01 19:29:05 IST] [Claude] Rebuilt Privacy & Terms as a list (Privacy Policy, Terms, Contact support) opening plain documents, and About as a clean info list (version, developer, website, support).
[2026-12-01 19:45:45 IST] [Claude] Rebuilt Knowledge (documents, pictures) and Settings pages in the grouped list style: section labels, list rows, dropdown rows, switch rows and action rows.
[2026-12-01 19:49:21 IST] [Claude] Replaced the plain dropdown menu in Settings with a modern bottom sheet (title, name with style subtitle, highlighted selected row with check mark).
[2026-12-03 17:46:04 IST] [Claude] Committed and pushed all pending Nandi app work to branch feature/nandi-rebrand-activation-ui after unit tests and debug build passed.
[2026-12-03 17:55:32 IST] [Claude] Merged nandi-assistant PR 1 (rebrand, activation flow, redesigned screens) into main after all CI checks passed.
[2026-12-03 17:59:18 IST] [Claude] Fixed GitHub security alerts: read-only workflow permissions in android.yml and patched uuid, fast-xml-parser and websocket-driver in tools/nandi-codes.
[2026-12-03 18:04:56 IST] [Claude] Merged nandi-assistant PR 2 (security alert fixes) into main after all CI checks passed.
[2026-12-03 18:20:28 IST] [Claude] Switched Nandi to gemini-4-live, added a user-selectable thinking level and Google's online male voice list in Settings; unit tests and debug build passed.
[2026-12-03 18:30:28 IST] [Claude] Merged nandi-assistant PR 3 (Gemini 4 Live, thinking level setting, library voices) into main after all CI checks passed.
[2026-12-03 18:43:48 IST] [Claude] Built and signature-checked Nandi 1.3.0 release APK locally; publishing blocked by missing GitHub secrets and old repo in the AWS publish role, added tools/set-release-secrets.ps1.
[2026-12-03 18:46:36 IST] [Claude] Updated the nira-updates stack so only v* tags of Nandivex-Technologies/nandi-assistant can publish app updates.
[2026-12-03 18:51:59 IST] [Claude] Merged nandi-assistant PR 4 and released Nandi v1.3.0 to the update server; published APK size and SHA-256 verified.
[2026-12-03 18:54:13 IST] [Claude] Installed a Nandi 1.3.0 debug build over wireless ADB on the test phone, keeping app data; it launched without a crash.
[2026-12-03 19:30:58 IST] [Claude] Removed the Nandi thinking level setting so voice always uses the fast level; tests passed and the debug build was installed on the test phone.
[2026-12-03 19:47:41 +05:30] [Claude] Fixed Nandi performance audit findings (idle ribbon redraws, parallel keyword search with early fallback, non-blocking session start with error recovery, queued document labels, latency logging); 236 unit tests passed and the debug build was installed on the test phone, with the idle frame comparison still pending.
[2026-12-03 19:57:26 +05:30] [Claude] Moved the Nandi Update card and release history into the About page and removed the separate Update menu item; 236 unit tests passed and the debug build was installed on the test phone. The idle ribbon frame comparison remains inconclusive.
[2026-12-03 20:01:31 +05:30] [Claude] Removed the Update heading on the Nandi About page, centred the update card and stopped showing the version twice; 236 unit tests passed and the result was checked with a phone screenshot.
[2026-12-03 20:09:34 +05:30] [Claude] Gave all Nandi voices app-specific names, removed the Language setting so replies follow the user's language; 237 tests pass, debug build installed, on-phone check pending.
[2026-12-03 20:12:17 +05:30] [Claude] Checked on phone that the Language setting is gone, the saved voice shows its new name and a live session connects without a fixed language; voice list screenshot not captured, and a test tap likely changed the selected voice to Jayant.
[2026-12-03 20:23:38 +05:30] [Claude] Added a Nandi profile page (plan, time left, email, mobile, activation code) and a platform-style account card with upward menu at the foot of the sidebar; 240 tests pass and checked on phone.
[2026-12-03 20:29:00 IST] [Claude] Opened the mic while the voice session is still connecting and buffered that audio, cutting the unheard start from about 1.4-1.7s to about 0.45s (242 tests pass, checked on phone, not committed).
[2026-12-03 20:30:07 IST] [Claude] Committed the profile page, faster session start and UI changes and opened nandi-assistant PR 5; Auto-fix and auto-merge not yet enabled, merge pending.
[2026-12-03 20:35:53 IST] [Claude] Merged nandi-assistant PR 5 into main after all 7 CI checks passed.
[2026-12-03 21:18:49 IST] [Claude] Pointed the app updater, release workflow, test and docs to updates.nandivex.com and added optional domain and certificate parameters to infra/updates.yml (branch feature/updates-custom-domain, not committed or deployed).
[2026-12-03 21:19:38 IST] [Claude] Requested the ACM certificate for updates.nandivex.com in us-east-1; waiting for the DNS validation record in Squarespace.
[2026-12-03 21:22:26 IST] [Claude] Verified the validation CNAME; the ACM certificate for updates.nandivex.com is now Issued.
[2026-12-03 21:32:52 IST] [Claude] Deployed the nira-updates stack with the updates.nandivex.com alias and certificate; the DNS CNAME is still pending.
[2026-12-03 21:32:52 IST] [Claude] Removed the Clear conversation option, added the get_date_time tool and showed Searching/Fetching in place of Thinking; unit tests and lintDebug passed (not committed).
[2026-12-03 21:36:53 IST] [Claude] Verified that updates.nandivex.com resolves to CloudFront and serves latest.json over HTTPS.
[2026-12-03 21:49:43 IST] [Claude] Merged nandi-assistant PR 6 (updates.nandivex.com domain) and PR 7 (date/time tool, tool status, removed Clear conversation) into main after all CI checks passed.
[2026-12-03 21:54:41 IST] [Claude] Released v1.4.0; the Release workflow passed and latest.json and the APK are served from updates.nandivex.com (not yet installed or tested on a phone).
[2026-12-03 21:57:18 IST] [Claude] Downloaded and checksum-verified the v1.4.0 APK; install over the phone's debug build failed on a signature mismatch, so nothing on the phone changed.
[2026-12-03 22:11:45 IST] [Claude] Installed the 1.4.0 debug build from main on the phone over the existing app (data kept) and confirmed Clear conversation is gone from Settings; voice status labels not yet verified.
[2026-12-04 09:44:35 IST] [Claude] UI refresh on branch feature/ui-refresh (not committed): direct profile tap and flat sidebar, Knowledge redesign with rendered document viewer and picture grid, About with What's new, animated gradient and page transitions, softer dark theme, voice-responsive wave, improved RAG prompts; unit tests pass and debug build installed on the phone.
[2026-12-04 09:52:42 IST] [Claude] Restructured the About page (latest release only under What's new), added the NandiVex Technologies developer line to the system prompt with a test, and applied the new horns-and-voice logo to the app icon and emblem; tests and build passed, installed on phone (uncommitted).
[2026-12-04 09:55:00 IST] [Claude] Committed the UI refresh, About page, prompt and logo changes and opened nandi-assistant PR 8 with Auto-fix on; CI running, not merged yet.
[2026-12-04 10:01:39 IST] [Claude] Squash-merged nandi-assistant PR 8 (UI refresh, About page, prompt developer line, new logo) into main after all 7 CI checks passed.
[2026-12-04 10:10:11 IST] [Claude] Released v1.5.0 by tagging main (89e80ef); the Release workflow passed and latest.json and the APK on updates.nandivex.com match in version, size and SHA-256 (release APK not installed on a phone).
[2026-12-04 10:17:32 IST] [Claude] Committed the pending PR 8 and v1.5.0 release log entries on branch chore/track-log-v150 for a PR into main.
[2026-12-04 10:20:45 IST] [Claude] Squash-merged nandi-assistant PR 9 (track.md log entries) into main after all 7 CI checks passed.
[2026-12-04 10:35:58 IST] [Claude] Redesigned the first-run setup screen (one title, card and main button per step, step dots, auto-advance after activation) on branch feature/setup-screen; tests and build passed, checked in a temporary side-by-side preview app that was then removed (uncommitted).
[2026-12-04 10:36:37 IST] [Claude] Committed the setup screen redesign on feature/setup-screen for a PR into main.
[2026-12-04 11:14:00 IST] [Claude] Corrected the in-app Privacy Policy and Terms (LegalScreen.kt) and docs/PRIVACY_POLICY.md to match the v1.5.0 code on branch fix/in-app-privacy-text; unit tests passed, not checked on a phone (uncommitted).
[2026-12-04 11:14:32 IST] [Claude] Committed the in-app privacy text corrections on fix/in-app-privacy-text for a PR into main.
[2026-12-04 10:45:04 IST] [Claude] Squash-merged nandi-assistant PR 10 (setup screen redesign) into main after all 7 CI checks passed.
[2026-12-04 10:50:38 IST] [Claude] Released v1.5.1 (setup screen redesign) by tagging main (844493a); the Release workflow passed and the published APK matches latest.json in size and SHA-256 (not installed on the phone, which was disconnected).
[2026-12-04 11:23:25 IST] [Claude] Squash-merged nandi-assistant PR 11 (in-app Privacy Policy and Terms corrections) into main after all checks passed; not released yet.
[2026-12-04 11:28:06 IST] [Claude] Released v1.5.2 (updated Privacy Policy and Terms) by tagging main (044c360); the Release workflow passed and the published APK matches latest.json in size and SHA-256 (not installed on a phone).
[2026-12-04 12:08:20 IST] [Claude] Committed the track.md log lines for PR 10, PR 11 and releases v1.5.1 and v1.5.2 on branch chore/track-log-v1.5.2 for a PR into main.
[2026-12-04 12:24:39 IST] [Claude] Squash-merged nandi-assistant PR 12 (track.md log entries) into main after all checks passed.
[2026-12-04 20:30:15 +05:30] [Claude] Added a Help & Support page (FAQs, Gemini key guide, pre-filled support email) and a help link on the setup screen in the Nandi app; unit tests and debug build pass, not tried on a phone, uncommitted on feature/help-support.
[2026-12-04 20:47:53 +05:30] [Claude] Added automatic releases: version in android/version.properties and notes in android/release-notes.txt, a PR version check, and an Auto release workflow that tags main and starts Release; set 1.6.0; scripts tested in a throwaway clone and debug build shows 1.6.0, uncommitted on ci/auto-release.
[2026-12-04 21:35:31 +05:30] [Claude] Added an in-app bug report form, kept contact to that one place, replaced the dark theme with one medium-light theme and set 1.7.0; opened PR from feature/bug-report.
[2026-12-05 07:49:27 +05:30] [Claude] Prepared Nandi 1.7.2 with the clearer not-found and search wording and added the performance audit document.
[2026-12-05 08:04:18 +05:30] [Claude] Squash-merged nandi-assistant PR #17 (1.7.2) after all checks passed; v1.7.2 release run still in progress.
[2026-12-05 08:05:45 +05:30] [Claude] Backed up the already-merged local edits and updated this folder to the latest main.
[2026-12-05 08:54:52 IST] [Claude] Updated Firebase BoM, google-services, DataStore, org.json, Gradle wrapper and moved summaries to gemini-3.5-flash-lite; tests, lint and release build passed.
[2026-12-09 18:41:41 IST] [Claude] Free trial plan detection now treats codes up to 10 days as a trial (Nandi trial is 7 days); test updated.
[2026-12-09 18:42:57 IST] [Claude] Raised Nandi version to 1.7.4 with release notes for the 7-day trial plan name.
[2026-12-09 18:56:23 IST] [Claude] Merged Nandi app PR 19 (release 1.7.4, 7-day trial plan name) after CI passed.
[2026-12-16 08:42:13 IST] [Claude] Android review fixes (release 1.8.0): import no longer drops unmarked lines, TXT/MD/DOCX chunk on phone, Embedding 2 input format with automatic re-index; 256 tests and lint passed.
[2026-12-16 08:59:37 IST] [Claude] Releases now keep only the last 3 APKs (release.yml step, nira-updates stack allows list/delete); 21 old APKs deleted from S3 with the user's approval.
[2026-12-16 09:32:35 IST] [Claude] Merged PR 20; Nandi 1.8.0 released and the 1.7.2 APK was removed automatically.
[2026-12-16 09:48:00 IST] [Claude] Release workflow now publishes new builds as staging.json for testing; release happens from the portal. Update bucket and publish role renamed from nira to nandi (old bucket kept).
