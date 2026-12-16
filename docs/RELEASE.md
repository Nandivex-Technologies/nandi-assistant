# Releasing Nandi

Nandi is never published on Google Play. It is installed by hand and updated through the in-app updater (see the last section). Each client uses their own Gemini API key.

## One time

1. Create a release keystore and keep it somewhere safe and backed up. Losing it means being unable to update the app.

   ```bash
   keytool -genkeypair -v -keystore nandi-release.jks -alias nandi -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Put the signing values in `android/local.properties` (gitignored). Never commit them.

   ```
   RELEASE_STORE_FILE=../nandi-release.jks
   RELEASE_STORE_PASSWORD=...
   RELEASE_KEY_ALIAS=nira
   RELEASE_KEY_PASSWORD=...
   ```

3. In the Firebase console, add the release SHA-1 to the Android app, and download `google-services.json` into `android/app/`. For a client, use their own Firebase project so crash reports go to them.
4. Tell the client to restrict their Gemini key in Google AI Studio to this app (package `com.nandi.assistant` and the release SHA-1). The app sends both with every request.

## Each release

1. Raise `versionName` in `android/version.properties` and write `android/release-notes.txt`.
2. Run the checks.

   ```bash
   cd android
   ./gradlew :app:testDebugUnitTest :app:lintRelease
   ```

3. Build a signed APK for direct installs.

   ```bash
   ./gradlew :app:assembleRelease
   ```
4. Install the signed release build on a phone and run the smoke test below. The release build is minified, so document adding and the database must be checked there and not only in debug.
5. Publish through the update server, see the last section.

## Smoke test on a release build

1. Open the app, paste the Gemini key and press Test key.
2. Add a text PDF, a scanned PDF and a Word file. Each reaches Ready.
3. In Diagnostics, search for something that is in a document and something that is not.
4. Start a conversation and ask a question from a document. The answer names the document and the source label shows under the conversation.
5. Delete a document and check that the Prompt tab no longer lists it and a question about it gets "not covered".
6. Switch the internet off, add a document and see Waiting for internet, then switch it on and see it finish.
7. If Firebase is built in, trigger a test crash and check it appears in Crashlytics without any key or document text.

## Tuning retrieval

Add the sample handbook files in the admin screen, then on a debug build run:

```bash
adb shell am broadcast -n com.nandi.assistant/.debug.DebugEvalReceiver -a com.nandi.assistant.debug.EVAL
adb logcat -d -s NandiEval
```

The log shows hit or miss for each question and the overall recall. If semantic questions miss, raise `Retrieval.MAX_DISTANCE`. If unrelated questions get passages, lower it.

## Publishing an update

A new version is **not** offered to phones by itself. The workflow puts it on the update server for testing
(`staging.json`). A manager downloads it from the Nandi page of the portal, installs and tests it, and presses
**Release**, which makes it `latest.json`. A build with a problem is never released: raise the version and build again
(Android does not install an older version over a newer one).

Releases are built by GitHub Actions (`.github/workflows/release.yml`) and published on an update server: a private S3 bucket
behind CloudFront (`infra/updates.yml`, stack `nandi-updates` in `ap-south-1`), reached at `https://updates.nandivex.com`.
Only the three newest APKs are kept there; each release removes older ones for good.
The app reads `latest.json` from there and
offers a newer version on the home screen. Android always asks the person to confirm the install, and it accepts the file only
if it is signed with the same key as the installed app. The app also checks the file size and SHA-256 from `latest.json`.

1. In the pull request, raise `versionName` in `android/version.properties` and write what is new in
   `android/release-notes.txt`. The `version` check fails a pull request that changes the app without both. Pull requests
   that change only docs, tests or logs need neither.
2. Merge it. The Auto release workflow (`.github/workflows/auto-release.yml`) tags `main` with that version and starts
   the Release workflow on the tag. Nothing is tagged by hand. The version code is made from the name (1.2.0 is 10200),
   and minor and patch numbers stay below 100.
3. To make everyone update before using the app again, set `minVersion` in `android/version.properties`. Installed
   builds older than that show only the update card. Empty it again in a later release if it is no longer wanted.
4. The workflow builds and signs the APK, checks its signature, waits for the tests of that commit to pass, then uploads
   `apk/nandi-<version>.apk` and finally `latest.json` to the bucket. It signs in to AWS with GitHub's OIDC token and the
   role `nandi-release-publisher`, which can be used only by `v*` tags of this repository and can only write `apk/*` and
   `latest.json`. No AWS key is stored anywhere.

The workflow needs these Actions secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`RELEASE_KEY_PASSWORD` and `GOOGLE_SERVICES_JSON_BASE64`. Every release must be signed with the same keystore, or phones
refuse the update.

To recreate the update server in another AWS account:

```bash
aws cloudformation deploy --region ap-south-1 --stack-name nandi-updates --template-file infra/updates.yml   --capabilities CAPABILITY_NAMED_IAM   --parameter-overrides GitHubOidcProviderArn=arn:aws:iam::<account>:oidc-provider/token.actions.githubusercontent.com
```

Then put the new bucket name in `release.yml`.

### The domain

`updates.nandivex.com` is a CNAME to the CloudFront address (stack output `DistributionDomain`). DNS for `nandivex.com`
is edited in Squarespace Domains. To set it up again:

1. Request a certificate for `updates.nandivex.com` in ACM in `us-east-1` with DNS validation, add the validation CNAME
   it shows, and wait until it is Issued. Keep that record, ACM uses it to renew the certificate.
2. Deploy the stack with `DomainName=updates.nandivex.com CertificateArn=<certificate arn>` added to
   `--parameter-overrides`.
3. Add the `updates` CNAME and check that `https://updates.nandivex.com/latest.json` opens.

The app only downloads from the address built into it (`UpdateManager.kt`, the same as `UPDATES_URL` in `release.yml`).
A build made for another address cannot update itself to this one and has to be installed by hand once.
