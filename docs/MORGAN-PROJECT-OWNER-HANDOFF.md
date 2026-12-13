# Morgan 1.88 | Handoff to the project owner

Hi, I need your help with three items that require access to Morgan’s original build environment, Firebase and Supabase. Please confirm which of these you manage and who owns the others. You can make the changes directly in your accounts. Please keep passwords, private keys and service-account files out of chat, Git and issue trackers.

**Please keep Morgan in test-only mode.** You can review, stage and verify the backend changes now. Please coordinate with me before deploying production changes. Do not publish an APK, approve a live release, send a production broadcast, change the signing identity or make an update mandatory.

## What is already working

[Source at commit 3840878](https://github.com/viratkohlifromdelhi-web/MORGAN/tree/3840878) · [Passing GitHub Actions run](https://github.com/viratkohlifromdelhi-web/MORGAN/actions/runs/49130533530) · [Download site](https://viratkohlifromdelhi-web.github.io/MORGAN/)

Code pushes to main build a test APK. GitHub Pages is enabled. The passing run deliberately skipped public release and manifest updates because the signing certificate did not match. The manifest has version code 0 until publication. The Android approval panel, prompt and broadcast client are implemented. The production backend rollout and end-to-end verification are outstanding.

## 1. Original builder — verify the signing identity

Please locate the keystore used for the [previous public APK](https://github.com/viratkohlifromdelhi-web/MORGAN/releases/tag/latest). Check the original build machine, Android debug keystore, CI signing configuration and backups. The original certificate identifies itself as Android Debug. Its name alone does not establish a match.

- Android package to preserve — `com.aistudio.morganchat.kmpzqx`
- Public APK signing certificate SHA-256 — `cff974314728f6f206a51dc0d9c82d82b346b807bfde017c6959cbd43f48c127`
- GitHub test build 89 certificate — `0a20777aea7851ae32165e5086e2151e16323d3c3794ef2bd6007f146767ee41`
- Local debug build certificate — `81db7cc87de9a593cf1015d76ff6be7860f492f200b3c2e32fc6721ec0c583c8`

Run these locally with your own paths. Enter the password at the prompt.

    keytool -list -v -keystore "PATH_TO_KEYSTORE"
    apksigner verify --print-certs "PATH_TO_ORIGINAL_APK"

Compare certificate SHA-256 values ignoring colons and capitalization. Confirm the matching entry is a PrivateKeyEntry and that its owner can sign with it. Reply with the fingerprint and whether the key is usable. If it is missing, stop here on signing and continue backend review. Do not generate a replacement or override MORGAN_SIGNING_SHA256.

Once we agree on the rollout, the key holder can configure KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD directly in GitHub Actions secrets. **Wait for confirmation first.** Configuring a matching key can enable public publication on the next push. Different installed signatures require separate upgrade plans. Keep mandatory updates off.

## 2. Firebase owner — stage the release gate

- [Firebase project](https://console.firebase.google.com/project/gen-lang-client-0754090753/overview) — `gen-lang-client-0754090753`
- Named Firestore database — `ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`
- Document — `app_config/release_gate`
- Expected admin — @aditya, Firebase UID `jbycNE0K3rT07ZJvW8fksmkRyUz2`

1. Verify the UID against Firebase Authentication. If it differs, pause and report the mismatch before granting access.
2. Save the current rules and any existing gate value privately. Review the [release gate rules](https://github.com/viratkohlifromdelhi-web/MORGAN/blob/3840878/firestore.rules#L251-L266) and [tests](https://github.com/viratkohlifromdelhi-web/MORGAN/blob/3840878/firestore.test.js). Merge the gate permissions into the named database’s existing rules. Scope the match to the exact release_gate document if other app_config documents are private. Preserve unrelated rules and check for overlapping write grants.
3. Test signed-in reads, anonymous denial, rejection of ordinary user writes, admin-only creation and updates, and rejection of a mismatched approvedBy. Use isolated test data. Leave an absent production gate absent.
4. Confirm these fields match the client. approvedVersionCode and approvedAt are integers, with approvedAt in epoch milliseconds. isMandatory is a boolean. approvedVersionName, apkUrl, downloadPageUrl, releaseNotes and approvedBy are strings. The backend may add broadcastedVersionCode and broadcastedAt.

## 3. Supabase owner — stage the notification function

[Supabase project](https://supabase.com/dashboard/project/tjzgdzsasqrqukgmacho) · [Proposed send-push function](https://github.com/viratkohlifromdelhi-web/MORGAN/blob/3840878/supabase/functions/send-push/index.ts)

1. Save the deployed function revision and gateway configuration. Compare the proposed code with production, retaining chat, game and invite behavior. No storage bucket or RTDB rules migration is requested.
2. Verify FIREBASE_SERVICE_ACCOUNT_JSON in the function secret store, FIRESTORE_DATABASE_ID matching the named database above, and FIREBASE_DATABASE_URL set to `https://gen-lang-client-0754090753-default-rtdb.firebaseio.com`. Confirm permissions to read user tokens and the gate, write broadcast metadata and send FCM messages. Do not put service-account credentials in the Android app.
3. Verify the gateway accepts the app’s publishable-key request and forwards x-firebase-token for Firebase identity verification. The broadcast action is `broadcast_approved_update`. Check that the server rejects an unverified caller, wrong UID or unapproved version and reads the approved release from Firestore.
4. **Use an isolated project containing only test tokens.** The function scans the users collection. A private group chat inside production does not limit recipients. Approval can notify everyone. Do not retry a live broadcast as a test.

## Joint acceptance and rollout

Use a separate staging build pointed at test services and a test manifest. Verify that only the admin sees a pending build, Test APK opens the intended file, optional approval updates the gate, and a test device receives the push. Check the notification tap, 12-hour Later option, exact approved download link and no prompt on an up-to-date device. Verify an in-place upgrade on a disposable device with a matching signature. A successful build alone does not verify delivery.

Send me the results below. We will review the changes together before production deployment. Keep the prior rules and function revision available for rollback. If a gate write succeeds but delivery fails, inspect the gate and delivery counts before retrying. A retry can duplicate notifications.

## Please reply using this checklist

- **Owner and scope** — which systems you control and who handles the rest
- **Original key** — matched / unavailable / still investigating, plus certificate fingerprint only
- **Firebase** — named database confirmed, admin UID verified, rules test result
- **Supabase** — function revision, isolated test result and delivery counts
- **Android** — device, installed version, upgrade result and whether data was preserved
- **Changes** — staging or production, PR link or redacted diff, rollback revision
- **Blockers** — what you need from me and what decision is required next

Please send the first update after the signing and access checks, even if backend testing is still pending.
