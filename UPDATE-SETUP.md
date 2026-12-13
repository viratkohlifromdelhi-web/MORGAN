# Morgan 1.88 • Release setup

The source includes the release pipeline, admin review UI, approved update prompts, and push handler. No repository, credentials or deployed backend were changed by this local build.

## One-time activation

1. Use the extracted MORGAN-main directory as the repository root. Keep the application ID com.aistudio.morganchat.kmpzqx and the same permanent signing certificate used by installed copies. Compare certificate SHA-256 fingerprints with apksigner before distribution. A debug-signed APK cannot upgrade a copy signed with a different certificate.
2. Configure GitHub Pages to use GitHub Actions. Allow the workflow to publish releases and commit docs/latest.json on main. Configure KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD and GOOGLE_SERVICES_JSON or GOOGLE_SERVICES_JSON_BASE64 in Actions secrets. Retain the existing Agora, media and Firebase configuration listed in release-apk.yml. Keep signing material outside Git. Use public release assets accessible to your users.
3. CI derives the Pages address from the owner and repository. For a custom domain set UPDATE_PAGE_URL as a repository variable. For a local build set the same environment variable before building. Without a configured URL the standalone debug build can read the Firestore gate but cannot discover GitHub candidates. The initial manifest code 0 indicates no release.
4. Deploy the included Firestore rules to the named database ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81 in gen-lang-client-0754090753. Review existing live rules first. Deploy the updated Supabase send-push function in tjzgdzsasqrqukgmacho with the existing Firebase service account configured via FIREBASE_SERVICE_ACCOUNT_JSON, matching FIRESTORE_DATABASE_ID and FIREBASE_DATABASE_URL. Preserve the existing function gateway setup for publishable-key requests. The handler verifies the Firebase ID token and checks the admin UID and approved gate.
5. Distribute the first signed updater-enabled build manually to devices without this feature. Test a higher build number with a test group before making any update mandatory.

## Each release

Increment VERSION_CODE and VERSION_NAME in version.properties before pushing a build to main. The final commit message supplies the public release notes. Only use public-facing text. Release assets are versioned to avoid silently replacing an approved APK. A docs-only push does not start a release.

The public site and GitHub Releases expose candidate builds to anyone with access. Only the admin client checks latest.json. In the Super Admin panel, unlock the existing PIN if configured, review and test the candidate, edit the in-app notes, choose mandatory only after testing, then select Approve & Notify All Users. The console shows a retry action if the request fails. Firestore approval and push delivery are separate operations. A successful FCM request does not guarantee device delivery. Partial delivery and retries can produce missed or duplicate notifications.

Signed-in users see the approved version in the workspace. Update Now opens the exact approved APK in the browser, even if the public page changes. Android requires a user-confirmed installation. Later pauses an optional prompt for 12 hours for that version. Tapping an update notification reopens the gate. A mandatory update blocks the workspace while the installed version is behind. If a bad mandatory update was approved, the project administrator can clear isMandatory in the gate and publish a corrected build with a higher code. Android does not normally downgrade in place.
