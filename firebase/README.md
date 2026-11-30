# Phone licence for Nandi

The app only works on phones that the owner has approved with a one-time activation code. The person using the app only types the code. There is no login inside the app. The owner makes and removes codes on a web page.

## Owner page

https://nandi-assistant.web.app (source in `web/owner`). Sign in with the owner Google account, press Create, then copy the code and send it, for example on WhatsApp. The same page lists every code, the phone that used it and when it was last seen, and removes a phone (it stops at its next check) or a code.

The owner account is named in `firestore.rules` (`isOwner()`). The page itself is public, but the rules let only that account read or change codes and phones.

## One time setup

1. **Authentication, Sign-in method.** Anonymous (for phones) and Google (for the owner page) are on.
2. **Firestore Database.** Created in production mode.
3. **Deploy rules and the page** with the Firebase CLI after `firebase login`:

   ```bash
   firebase deploy --only firestore:rules,hosting --project nandi-assistant
   ```

## How it works

- A phone signs in anonymously and, with a code, writes `devices/{its id}` and marks `codes/{code}` as used in one transaction. The rules let this happen only for a code nobody has used.
- Each launch the app reads its own `devices/{id}`. If the record is gone the phone is blocked. A phone that cannot reach the internet keeps working for 7 days after its last good check.
- Phones cannot list, create or delete codes, or see other phones.

## Optional script

`tools/nandi-codes` does the same from a terminal with a service account key, for projects where Google allows key creation. In this project key creation is blocked by an organization policy, so use the web page.

## App Check

Not used. Its Play Integrity check only passes for apps installed from Google Play, and Nandi is never published there.
Do not turn on App Check enforcement for Firestore or Authentication in the Firebase console: every phone would fail the
licence check.

## Limits of this design

The rules stop people from using a code twice or making their own codes. Someone with a rooted phone and a changed copy of the app could still switch off the check inside the app. For stronger protection the check would need to run in a Cloud Function, which needs the paid Blaze plan.
