# Nandi, a document-grounded voice assistant for Android

Nandi is an Android voice assistant that answers only from the documents you give it. Upload a PDF, DOCX, TXT or Markdown file, then talk to Nandi in real time and she replies from what is in your files, not from general knowledge. It is a retrieval-augmented generation (RAG) app built with Kotlin, Jetpack Compose and the Gemini API, made by Nirman Labs (nirmanlabs.com).

## What it does

- Real-time voice conversation through Gemini Live, using an API key the user pastes into the app.
- Document ingestion for PDF (up to 10 MB, scanned ones too), DOCX, TXT and Markdown. Gemini reads PDFs directly, so there is no on-phone OCR.
- Semantic search over your documents with Gemini embeddings (`gemini-embedding-2`, 768 dimensions). Text and vectors are stored only on the phone, in ObjectBox with an HNSW index.
- A picture library. Add images with a description and ask Nandi to show one (for example "show me the school image"). It appears over the Home screen and closes by itself when the next question is not about a picture. Images stay on the phone and only the description is embedded.
- The assistant system prompt is rebuilt automatically whenever a document is added, removed or toggled.
- Documents are prepared one at a time and each chunk is embedded one request at a time, paced under the 100 requests per minute Gemini limit.
- In-app updates from a private S3 bucket behind CloudFront, with a parallel download and a SHA-256 check.
- Per-phone activation codes, managed from the NandiVex platform (Firebase Auth and Firestore).

## Tech stack

Kotlin, Jetpack Compose and Material 3, Hilt, WorkManager, ObjectBox, OkHttp, Gemini Live and Gemini embeddings, Firebase (Crashlytics, Analytics, Auth, Firestore, App Check), AWS (S3, CloudFront, CloudFormation), GitHub Actions. Minimum Android version is 8.0 (API 26).

## Repository layout

| Path | What is in it |
|---|---|
| `android/` | The Android app and its unit tests |
| `firebase/` | Firestore rules and the phone licence notes |
| `tools/nandi-codes/` | Command line helper for activation codes |
| `infra/` | CloudFormation template for the update server |
| `docs/` | Privacy policy draft and release guide |
| `.github/workflows/` | CI tests and the tag-driven release |
| `track.md` | Log of every change made to the project |

## Build

You need JDK 17 and the Android SDK (compileSdk 36).

```bash
cd android
./gradlew :app:testDebugUnitTest assembleDebug
```

Two optional files are gitignored.

- `android/local.properties` holds `sdk.dir` and the `RELEASE_*` signing values.
- `android/app/google-services.json` turns on Firebase. The app builds without it.

## Releasing

Raise `versionName` in `android/version.properties` and write `android/release-notes.txt` in the pull request. Merging it into `main` tags that version and starts the release workflow, which builds a signed APK, waits for the tests on that commit, uploads it to the update server and publishes `latest.json`. See `docs/RELEASE.md` for the one-time signing setup. Nandi is distributed only through this in-app updater and is never published on Google Play.

## Gemini key

The user pastes their own key in the settings screen and can press Test key to check it. In Google AI Studio the key can be restricted to this app's package name and signing SHA-1. The app sends `X-Android-Package` and `X-Android-Cert` with every request, so a restricted key is accepted.

## Privacy

When a document is added, its text is sent to Gemini to be formatted and embedded, and each spoken question is sent the same way when the assistant searches. Nothing is uploaded for storage, because chunks and vectors stay in the on-device database. Adding documents therefore needs an internet connection. See `docs/PRIVACY_POLICY.md`.

## Branding

The assistant is called Nandi and speaks with a male voice only. The name, company and credit line are in `BrandConfig.kt`. The launcher icon and the Home screen use the Nirman Labs emblem (`res/drawable-nodpi/nirman_emblem.png` and `ic_launcher_foreground.png`). To brand the app for another client, change `BrandConfig.kt`, replace those two images and set the colour in `res/values/colors.xml`.

## Credits and licence

Voice, audio and retrieval code is adapted from the `ultron-android` project. Voice and embeddings use the Gemini API under the key holder's own Google terms. This is a private project and no open source licence is granted.
