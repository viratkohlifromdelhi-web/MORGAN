# Morgan 1.87 • Android audit and verification

13 December 2026 · Build 88 · Based on MORGAN-main.zip, version 1.86 (87)

## What changed for friends using the app

**Group chat now gives typing priority.** A nonempty message draft, including a space or emoji, replaces the Truth or Dare stage and aura with a compact live pill at the top of chat. Tap it to reopen the game without losing your draft. The next edit restores the pill. Sending or clearing the draft restores the stage if a game is still running. The stage remembers manual collapse. Opening the keyboard alone leaves the panel available so the asker can type a challenge. Its scrollable area is capped at 38% of the current window height. The challenge text is held outside the panel. An unsent voice recording is discarded when the recording view closes.

**The APK is a debug build.** It uses the original package ID and Firebase client settings recovered from the bundled APK. Its signing certificate differs from the original APK. Android cannot install it over that copy. Test on a separate device without the old package. For a seamless update, sign with the original key. Removing an existing installation can erase local drafts, unsynced media and preferences.

## Follow-up change to approvals

The updated client requires a confirmed message from the current performer in this group after the prompt. It watches Firestore while the round is awaiting approval, excludes game announcements and pending or deleted messages, and reads the qualifying message from the server again before voting. A transaction checks the prompt, performer, round and phase. Older active rounds without a server prompt time require a fresh response after initialization. A live call alone does not count. Friends need the updated app for consistent behavior. The two database operations are separate and older clients do not enforce this check.

## Review method

The supplied archive contained 160 Kotlin files and 121,514 lines including tests. I inventoried the archive, checked the supplied audits against the source, traced the affected paths, compared edits to the original ZIP, compiled the Android app and exercised local tests. This review did not involve a live multiplayer group, physical phones or a manual inspection of every possible screen state. No production service was deployed or modified. The original Downloads archive is unchanged.

## Findings and fixes

| Priority | Observed problem | Change and principal source |
|---|---|---|
| High | A large game stage displaced messages and the composer. A collapsed wheel could stop the round. | ConversationPane.kt, TruthDareLiveStage.kt and TruthDareAnimations.kt now separate the draft and game timeline. The wheel resumes at elapsed time. A round can settle while the stage is hidden. |
| High | Simultaneous votes could each miss the other vote. Stale spin callbacks could overwrite later rounds. | TruthDareRepository.kt checks the round identity and phase, recomputes votes during RTDB transactions and advances the final score once. Announcements follow successful writes. |
| High | Taps waited for release, could vibrate twice or went silent after leaving a game. | MorganMotion.kt starts feedback on pointer down for sound-enabled bounce controls and preserves keyboard activation. FeedbackManager.kt caches vibrator features, keeps the shared pool, calls the audio API directly and tries a platform click while samples load. App.kt begins preload earlier. |
| High | Overlay animation pushed progress through the entire workspace on every frame. The exiting board could disappear immediately. | MorganOverlayHost.kt and MorganWorkspaceScreen.kt pass animation state to drawing layers and retain the last active board during exit. MessageContextOverlay.kt and MorganInAppNotificationBanner.kt retain outgoing content for the fade. |
| High | Local sending flags could leave a delivered bubble without gestures. Keyboard animation repeatedly restarted scrolling. | ConversationPane.kt rebinds gesture handlers as message state changes and reacts once to keyboard visibility while near the bottom. Recording and playback stop on overlay exit. |
| High | Cold replies could skip recipients, and a failed message could trigger an early notification. | ChatRepository.kt resolves missing recipients from Firestore and dispatches after commit. This can add network time before remote delivery. |
| High | Cached chat history had no reliable cursor. An old request could populate a new chat. | ChatWorkspaceViewModel.kt shows cached content first, refreshes a bounded live page, separates pending reconciliation from combine, cancels previous pagination and scopes uploads to the selected chat. Leaving a chat cancels an in-progress upload. |
| High | Multiple devices could take the same seat or commit moves based on stale state. | RoomTransaction.kt and the four game repositories compare lobby or turn state before committing common joins, moves, rolls and chess timeouts. Stale operations can require retry. |
| High | Ludo die animation restarted on every interim face, and victory could cover the last hop. | Both Ludo layouts now key rolling by its phase. Board motion gates alerts and the final celebration. A cancelled hop cannot reset its replacement. Idle pawn, shimmer and halo values are read in drawing. Equivalent token destinations are recognized. Forced fair-deck rolls reconcile the stored bag. Resolving a forced sandbox move no longer starts a Firebase connection. |
| High | Snakes could celebrate before landing. Dots lost animation on rematch. Closed rooms had poor recovery. | SnakesGameScreen.kt waits for the final roll and uses the live board theme. DotsGameScreen.kt resets per round and waits for move animation completion. Chess and Dots handle closed rooms. |
| Medium | Chess en passant faded the wrong square and a losing player heard the victory cue. | ChessGameScreen.kt locates the captured piece on the vacated rank and limits checkmate fanfare to the winner. |
| Medium | The voice-lock gesture could cancel itself. Voice bars, loading placeholders and stickers allocated or recomposed unnecessarily. | FloatingPillComposer.kt tracks lock within the gesture. RichMessageBlocks.kt, SignatureVisuals.kt, ShimmerSkeletons.kt and KineticStickers.kt defer animated reads. The voice orb uses layered circles. A paused note stays paused when speed changes. |
| Medium | A photo could briefly show an error icon during a normal load. Concurrent audio prefetch could cause another download. | MorganImage.kt shows the fallback only on failure or an empty URL and preserves meaningful URL parameters. MediaFileCache.kt lets callers await an existing transfer and propagates cancellation. |
| Medium | Cramped sheets, small icons, ignored OLED/accent preferences, repeated World retries and stale share previews. | Adjusted search, group receipts, blocked users, GIF, profile and palette layouts. Updated theme colors, enlarged selected targets, accounted for font scale and invalidated old Flex bitmaps on changes. AuthScreen.kt no longer restores a busy flag or passwords after recreation. |
| High | Only arm64-v8a was packaged. Debug shrinking complicated testing. | Added armeabi-v7a, x86 and x86_64. Kept minSdk 26 and targetSdk 36. Debug uses standard local signing when no project keystore exists. Release shrinking is enabled with conservative existing keep rules. Removed direct-boot startup for the affected component. |

## Verification

| Check | Result |
|---|---|
| Android debug assembly | Passed. APK signature verified. The distributed file matches the Gradle output. |
| Android JVM and Robolectric | 45 passed, 0 failed, 0 skipped. Includes local Ludo sandbox and cold launch. |
| Compact screen regression | On API 29 and 36, a 320 x 568 dp simulated window displayed the composer alongside an oversized game child, replaced the stage with the live pill on input, reopened it on tap without losing the draft, collapsed it on further typing and restored it on clearing. This exercises the Compose stage host with a test text field. |
| Local database emulators | Firestore 19/19 and Realtime Database 6/6 passed. |
| Push function | Deno type check passed. Remote delivery untested. |
| Native packaging | Four ABIs confirmed by APK inspection. Checked 16 KB ELF segment alignment on 64-bit libraries. |

Live pill update APK SHA-256 `C1E0A74A078E2C6F8620484670A9A09628DECC4721174BF98B0B6CB527E63A1D`

The initial source ZIP contained 67 modified files and 11 additions including this report and a reconstructed app/google-services.json for local builds. Keep that client configuration with the project. The original APK is omitted and the new APK is supplied separately. No signing key is included.

## What still needs a phone or a live session

- **Timing.** A sound-enabled bounce control now requests its press animation, audio and vibration from the same gesture. Independent OS scheduling, sample readiness, Bluetooth buffering, device motor response and display refresh still affect onset. Some controls use ordinary Compose clicks. Authoritative multiplayer outcomes still depend on network confirmation. No millisecond or frame-rate guarantee is supported by the available evidence.
- **Game sessions.** Test a close/rejoin, a round-two rematch, simultaneous joins, a late vote and a 3–4 player finish with real accounts. The host or performer needs an active chat client to settle Truth or Dare. Device clock skew and a fully disconnected group still merit server-side settlement. The first visible stage may be the prep screen while assets load.
- **Rendering.** Some paths still compute pawn positions during active hops. Verify Chess drag release, large stickers, very large font sizes, every touch target, Android split screen and repeated GIF/voice operations on a low-memory phone. A lightweight on-device frame trace and high-speed camera recording would establish real timing.
- **Build and services.** ADB reported no phone. No release-key build, remote sign-in, call, media upload, push delivery or battery test was performed. The local signing fingerprint may need registration for restricted APIs. Keep the original signing key private.
- **Backend.** Firestore and RTDB rule edits, push authentication and Storage SQL are local artifacts. They have no effect on an existing server until deployed. The existing media authentication mode remains the default. FIREBASE_STORAGE_AUTH=true requires configured Firebase integration and matching Storage policies. Existing public media URLs remain public. Do not roll out changed rules mid-match. Legacy Truth or Dare sessions lack the new members field. The push function needs the matching Firebase service account, database settings and FIREBASE_DATABASE_URL for game invites.
- **Accounts.** The client no longer writes passwords into profile records or audit logs and no longer displays them. Historical records remain on the service. Purge legacy copies separately and reset affected passwords. Admin profile removal no longer signs in as the user. Firebase Auth deletion requires a trusted administrator. The rules narrow access but do not enforce every game rule, vote or chat membership on a trusted server.

## Suggested next checks, in order

1. On a narrow Android 10 phone, enter a live group chat, type and erase a draft, send an emoji and switch between chat and the challenge editor. Repeat in landscape with large text. Verify that the composer is always reachable.
2. On a 120 Hz phone and a 60 Hz phone, compare cold launch, first press, repeated presses, chat reopen and post-game taps. Test silent mode and haptics-only settings separately.
3. Use two accounts to test message retries, image and voice uploads, rematches and reconnects. Confirm remote notification delivery after a successful write.
4. Run a signed release build and verify the upgrade path. Add on-device frame benchmarks, screenshots and accessibility checks to CI before assigning a new score.

## Rebuild locally

Use JDK 21, Android SDK Platform 36.1 and Build Tools 36.0.0. On Windows run the command below from the extracted source folder with JAVA_HOME and ANDROID_HOME configured.

    .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest

For the local database tests, install the development dependencies with npm install, start isolated Firestore and RTDB emulators on ports 8085 and 9011, then run npm test. The tests use demo projects and clear emulator data.
