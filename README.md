# Morgan — Android Chat App

## Download APK Directly on Android

Tap either link below from your phone to download the latest Morgan APK:

- **[Download Morgan APK (Direct from Repo)](releases/morgan-latest.apk?raw=true)** — or open `releases/morgan-latest.apk` in the file list above
- **[Download Morgan APK (GitHub Releases)](../../releases/latest/download/morgan-latest.apk)**

### One-Time GitHub Setup (Required for Firebase)
AI Studio does not push `app/google-services.json` to GitHub for security. To ensure GitHub-built APKs connect to Firebase and launch cleanly:
1. Open your GitHub repository → **Settings → Secrets and variables → Actions → New repository secret**.
2. Name it `GOOGLE_SERVICES_JSON` and paste the contents of `app/google-services.json` (from AI Studio or Firebase Console).
3. Push an update or tap **Actions → Build & Publish Morgan APK → Run workflow**.

### Firebase Security Rules (Two Separate Tabs in Firebase Console)
Morgan uses **both** Cloud Firestore and Firebase Realtime Database, and each tab uses a different syntax:
- **Cloud Firestore (`firestore.rules`)** — Paste [`firestore.rules`](firestore.rules) into **Firebase Console → Build → Firestore Database → Rules** (starts with `rules_version = '2';`).
- **Realtime Database (`database.rules.json`)** — Paste [`database.rules.json`](database.rules.json) into **Firebase Console → Build → Realtime Database → Rules** (JSON format starting with `{ "rules": { ... } }`, used for multiplayer Ludo rooms and online presence).

> **Note:** Pasting `firestore.rules` into the **Realtime Database → Rules** tab will trigger syntax errors on lines 1 and 3 because Realtime Database only accepts JSON (`database.rules.json`).

> **Installing on Android:** When installing a sideloaded APK outside the Play Store, Google Play Protect may prompt to scan the app—this is normal for debug-signed builds. Tap **More details → Install anyway** (or allow the scan to finish) to install. Future updates reuse the same cached signing key so they install cleanly over the previous version.
