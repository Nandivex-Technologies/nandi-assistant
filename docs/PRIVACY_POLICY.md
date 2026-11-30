# Privacy Policy for Nandi

This is a draft for the app owner to review, fill in the bracketed parts and publish at a public web address. Nandi is not distributed through Google Play. It is not legal advice.

Last updated: [date]
App owner: Nirman Labs ([contact email])

## What the app does

Nandi is a voice assistant that answers questions only from documents that the owner of the app adds to it. The owner adds a personal Google Gemini API key in the app, and the app uses that key to talk to Google.

## What stays on the device

- The documents, their text sections, the search vectors made from them and the generated descriptions are stored only in the app's private storage on the phone.
- The Gemini API key is stored encrypted with a key held in the Android Keystore.
- The conversation shown on screen is kept in memory and is gone when the app closes.

## What is stored in Firebase

To make sure the app runs only on phones approved by the owner, each phone signs in to Firebase without an account (an anonymous id) and, after the owner gives it an activation code, stores a small record with that id, the phone model, the code and the times of activation and last use. The owner can see and delete these records. No documents, questions or audio are stored there.

Nothing from this list is uploaded to the app owner or to any server run by the app owner.

## What is sent to Google

The app sends the following to Google's Gemini services, using the API key the owner entered:

- **Voice conversations.** While a conversation is running, microphone audio and the assistant's spoken replies travel to and from the Gemini Live API.
- **Document text.** When a document is added, the whole PDF (or the full text of a Word, text or Markdown file) is sent to a Gemini text model, which splits it into sections. The text of those sections is then sent to the Gemini embedding API to create search vectors, and a short excerpt is sent to a Gemini text model to write a one or two sentence description. Picture descriptions are sent to the embedding API too; the pictures themselves stay on the phone.
- **Questions.** When the assistant looks something up, the text of the question is sent to the embedding API.

Google handles this data under its own terms for the Gemini API and for the account that owns the key. Please read those terms. Depending on the plan of the key, Google may keep or use API data differently.

## Crash reports and statistics

If the app was built with Firebase and the setting "Send crash reports" is on, the app sends crash reports (the technical stack trace) and a few counts such as "a document was added" to Firebase. These never contain questions, document text or the API key. The setting is off by default and can be turned on or off in Settings.

## Permissions

- **Microphone** to hear questions.
- **Internet** to reach Google.
- **Notifications** to show that a conversation or document preparation is running.
- **Foreground service** so a conversation or a large document can continue with the screen off.

## Deleting data

Deleting a document in the admin screen removes it, its sections and its vectors from the phone. Removing the API key in settings deletes the saved key. Uninstalling the app or clearing its storage removes everything the app keeps.

## Children

The app is not directed to children.

## Changes and contact

If this policy changes, the date above changes. Questions go to [contact email].
