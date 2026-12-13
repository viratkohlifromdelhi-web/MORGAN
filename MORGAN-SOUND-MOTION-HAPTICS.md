# Morgan • Sound, touch and motion redesign

**Implementation brief for the next coding agent · Morgan 1.87 (88) · Android 10 and newer**

Start in the extracted `MORGAN-main` project. Read this file through the acceptance tests before editing. This is a design specification. Numbers below are first-pass tuning targets unless explicitly identified as existing code. Implement the whole interaction, including cancellation, disabled states, settings, reduced motion and tests. Leave the backend, package ID, signing, database schema and game rules alone. Preserve the project’s existing minimum SDK 26. Build a test APK separately from the known working build.

## 1. The experience to build

Imagine tapping the cloth cover of a small notebook. A button gives a little under your finger. When the action takes effect, there is one soft contact and a small change of light at the point you touched. A message leaves with the sound of a short brush over paper. A game piece has a little more weight. Only a completed game gets a celebration.

Three moments should make the difference obvious in a side-by-side comparison.

1. **Switching chats.** A row darkens under the finger. A completed tap makes a short, muted contact. The avatar and title remain legible while the new conversation slides in by 18 dp. Dragging down the list produces zero clicks and zero vibration.
2. **Sending during Truth or Dare.** The first typed character immediately replaces the stage with a live status pill at the top of chat. Send makes a single soft air sound and a light tick. The paper plane lifts 3 dp as the pending bubble appears. The stage returns quietly. Network acknowledgement only changes the receipt.
3. **Landing a game move.** The piece visibly touches the board, the shadow tightens, a soft wooden contact plays and the player feels one tap. A capture replaces the normal landing sound. Remote moves are quieter and do not shake the spectator’s phone.

**Priority order** is user intent, readable UI, immediate visual response, reliable cancellation, tactile clarity, then sound. If any channel is unavailable, continue the other channels. Never delay a click or game move to wait for audio.

## 2. Start with the actual source

Paths below are relative to `app/src/main/java/com/example/` unless marked otherwise. Search by symbol because line numbers will move.

| Existing location | What to inspect and change |
|---|---|
| `data/FeedbackManager.kt` | `Sfx.UI_TAP` currently has 0.42 gain. `synthUiTap()` generates 26 ms with a 1 ms attack, peak 0.65 and a changing sine phase. The phase expression multiplies a changing frequency by time, so the instantaneous frequency differs from its comment. Replace the generator and gain together. |
| `playUiTap()` | Current 35 ms guard, primitive tick scale 0.48, fallback 10 ms at amplitude 90, and cold `FX_KEY_CLICK` fallback. Remove the platform audio fallback. A missing sample should cost only that one sound. |
| `prepareAndLoadAllSounds()`, `sfxVaultDir()` | Persistent `filesDir/sfx_vault/sfx_v7` reuses existing WAVs. Changing Kotlin alone can leave old sounds installed. Raw resources can override the generator. Verify both paths. |
| `ui/theme/MorganMotion.kt` | `morganBounceClick` defaults to scale .94 and haptics on. Its sound-enabled path fires on initial pointer down before scroll arbitration. The silent path can still call TextHandleMove. `morganBounceCombinedClick` has a separate haptic path. Unify ownership. |
| `ui/components/FloatingPillComposer.kt`, `ui/ChatWorkspaceViewModel.kt` | Text and voice send have feedback at several boundaries. The current send scale goes through .85 and 1.06. Trace the exact call graph before removing duplicates. Preserve standalone sends from other entry points. |
| `data/AppNotificationManager.kt`, `data/NotificationActionReceiver.kt` | Make one owner responsible for each foreground or background message. Keep notification channel and inline reply behavior independent of foreground UI effects. |
| `ui/theme/Theme.kt`, `Color.kt` | Runtime accent overrides the base primary. Material secondary can equal primary. Resolve success, gold and danger explicitly. Inspect both Material and Morgan theme providers. |
| `ui/MorganWorkspaceScreen.kt`, `ui/MorganOverlayHost.kt` | Retain existing layer-based transitions and outgoing content. Drive shared progress once. Never run a second screen animation inside the first. |
| `ui/ConversationPane.kt`, `truthdare/TruthDareLiveStage.kt`, `TruthDareAnimations.kt` | Keep the existing draft visibility rule, height cap, manual collapse, retained challenge draft and elapsed-time wheel behavior. |
| `ui/MagazineProfileScreen.kt`, `ludo/LudoSoundEffects.kt`, game settings | Bind settings to the same values. Preserve existing sound and vibration preferences on upgrade. |

A source scan found **264 textual references** to `FeedbackManager.playUiTap`, including 34 in ContactProfileScreen, 23 in ConversationPane, 22 in TruthDareLiveStage and 20 in MagazineProfileScreen. These are search hits, not a count of proven double clicks. Review nested parents, child modifiers and callbacks together. Run this inventory from the project root before and after the work.

```powershell
rg -n 'playUiTap|playMessageSent|playMessageReceived|playEmojiPop|playInvalidAction' app/src/main/java
rg -n 'performHapticFeedback|LocalHapticFeedback|playSoundEffect|\.vibrate\(|SoundPool|ToneGenerator' app/src/main/java
rg -n 'morganBounce|combinedClickable|onLongClick|detectTapGestures|pointerInput' app/src/main/java
rg -n 'sfx_v7|sfx_ui_tap|sfx_vault|keep_morgan|sfxVaultDir' app
```

Keep a migration table in the implementation PR with screen, control, previous owner, new event, trigger and test. Do not bulk-replace every tap with the same sound.

## 3. One action, one owner

Introduce these small units. Adapt names to the existing package style. Keep `FeedbackManager` as the single Android audio and vibration backend.

| Proposed file | Responsibility |
|---|---|
| `data/feedback/FeedbackSpec.kt` | Immutable event enum, sample ID, gain, haptic kind, priority, cooldown group, source and motion token. Define the catalog once. |
| `data/feedback/FeedbackPolicy.kt` | Pure Kotlin decision taking event, time, current preferences, device capabilities and foreground context. Returns allowed channels. Inject clock and fake sinks in tests. |
| `data/feedback/SoftEffects.kt` | Deterministic, mono PCM generators for the short nonmusical effects in section 4. No Context or dependency on Compose. |
| `ui/theme/MorganFeedback.kt` | Expose a remembered controller to UI. Share one interaction source between the visible control and its clickable. Resolve motion and colors in the UI. Never hold a View or Activity in a singleton. |
| `ui/theme/MorganMotion.kt` | Central movement definitions and backwards-compatible modifiers. Deprecate ambiguous boolean combinations after migrating callers. |
| `ui/components/FeedbackSettings.kt` | One settings sheet shared by profile and in-game entry points. Preview through the actual production policy. |

### Event flow

- **Press** updates appearance immediately. Use the control’s existing interaction source. A scrollable row can display pressed state after scroll arbitration. Do not play audio or vibrate from an unconditional Initial-pass down. For fixed buttons, show the visual response on the first frame. Release and cancellation both restore the resting appearance.
- **Commit** is the accepted click, selection change, local enqueue or resolved landing defined in the tables. Create one event at that boundary. In the same main-thread turn, change the visual target, issue the ready SoundPool request and request the haptic. Do not await a frame, disk, Firebase, the animation end or audio completion. A blocked action never prevents navigation or an accessibility announcement.
- **Result** is separate only when there is genuinely new information. A failed send gets a visible retry affordance. A successful network echo of a local message stays quiet. Backend retries must never replay local taps.
- **Cancel** clears transient UI and any pending preview. No release sound, no error, no vibration. Scrolling, dragging outside, second-pointer cancellation, navigating away and disabled controls are test cases.
- **Keyboard, TalkBack and switch access** enter through the same semantic click. They skip the pressed pose if there is no press. Keep button roles, labels, state descriptions, focus order and a visible focus indicator. A long press owns its action and suppresses the short click.
- **Animation contact** uses one timeline. On the first crossing of the contact point, dispatch the impact once with the move ID. For a reduced-motion jump, commit immediately. For a late join or replay snapshot, draw the resolved state silently.

Suggested control flow, expressed as pseudocode. The reducer accepts the action synchronously and schedules any I/O independently.

```kotlin
onClick {
    val accepted = actions.tryAccept(intent) ?: return@onClick
    val event = accepted.feedbackEvent ?: return@onClick
    // Accepted state has already changed. Never run the action twice.
    feedback.dispatch(event, clock.nowNanos())
}

dispatch(event, now) {
    if (!seen.markIfNew(event.id, event.kind, now)) return
    val decision = policy.resolve(event, prefs.current, environment.current, now)
    if (decision.audio && samples.isReady(event.sample)) audio.tryPlay(event, decision.gain)
    if (decision.haptic) haptics.tryPerform(event.haptic)
}
```

Keep the UI state change independent of the dispatcher. Isolate failures in each sink. Use a monotonic clock for cooldowns. Serialize deduplication on the main thread. Use a bounded 128-entry recent-event cache with a 5 s expiry for transient duplicate callbacks. Track the last applied server revision per active room separately. Never rely on expiry to suppress old reconnect snapshots.

| Event | Stable identity | Owner |
|---|---|---|
| Button, toggle or tab | New local action sequence per accepted activation | Semantic click or value-change handler |
| Outgoing message | Conversation + local client message ID | First insertion into local pending state, including in-game chat |
| Incoming message | Conversation + server message ID | Visible chat if focused, otherwise foreground banner or system notification, exactly one |
| Game | Room + match/round + move revision + contact kind | Visible board’s move timeline, initialized silently at current revision |
| Wheel | Session + spin ID + crossed segment index or final result | Visible wheel timeline. A separately handled settlement may update hidden state. |
| Reaction | Message ID + action sequence + added/removed | Local reaction reducer. Ignore reflected listener updates. |

For purely navigational clicks, the accepted navigation command owns the cue. Never emit from a composable body, a recomposition, a generic destination observer or a constantly changing animation value. Skip haptic and sound on first composition, restore, pagination, old messages, configuration changes and list recycling.

## 4. The sound set

Use short **nonmusical contact and air effects**. Ordinary interactions have no bell, bright glass, whistle, sharp digital chirp, stereo sweep, echo, voice or melody. Keep the explicit soundboard separate. Never pick a soundboard sting for routine UI. The only difference between repeated ordinary taps should come from what the user touches. Avoid random pitch and volume changes.

### Exact first-pass sample recipes

Render at 48,000 Hz, mono PCM16 little endian, using the existing WAV writer. The peak column is the maximum absolute sample value **before** SoundPool. Gain is the **single** base multiplier passed through `Sfx.volume`. Use playback rate 1.0. Do not normalize a second time. Rows list duration, attack, decay time constant and final fade in milliseconds. Each row is one isolated effect.

| ID and intended texture | Total / attack / decay / fade (ms) | Noise center / bandwidth (Hz) | Peak | Gain | Use |
|---|---|---|---:|---:|---|
| FELT · fingertip on cloth | 42 / 3 / 9 / 8 | 650 / 600 | .30 | .22 | Ordinary buttons and chat rows |
| LATCH · padded sliding catch | 52 / 3 / 13 / 9 | 810 / 690 | .32 | .23 | Selected tab, toggle on, menu choice |
| CLOSE · leather cover closing | 48 / 4 / 11 / 9 | 495 / 440 | .30 | .19 | Toggle off, collapse, remove |
| PAPER · a short paper flick | 78 / 6 / 19 / 14 | 1080 / 950 | .34 | .25 | Local send |
| BRUSH · a distant sleeve rustle | 72 / 8 / 18 / 14 | 780 / 740 | .30 | .18 | Incoming message in open conversation |
| BUBBLE · soft rubber contact | 63 / 4 / 14 / 12 | 720 / 410 | .36 | .25 | Reaction added, positive vote |
| GRIP · thumb on soft cork | 50 / 4 / 12 / 10 | 560 / 510 | .33 | .21 | Long press, attachment selection |
| WOOD · rounded board contact | 58 / 3 / 14 / 10 | 620 / 520 | .36 | .25 | Game landing, chess move |
| HEAVY · thicker wood block | 84 / 4 / 22 / 15 | 450 / 390 | .40 | .28 | Capture, final die impact |
| GRAIN · tiny dry texture | 27 / 3 / 6 / 6 | 900 / 780 | .24 | .16 | Wheel detent, intermediate pawn contact |
| STOP · folded cloth against wood | 86 / 5 / 20 / 16 | 520 / 450 | .36 | .23 | Explicit rejected action |
| PUFF · air escaping a cushion | 115 / 9 / 30 / 22 | 970 / 880 | .38 | .25 | Completed box, home, wheel result |

At normal settings the existing nominal tap peak is .65 × .42 = .273. FELT targets .30 × .22 = .066, about **12.3 dB lower in digital peak**. Perceived loudness varies with the envelope, speaker and hardware volume. Use listening tests to tune. Do not translate this number into a claimed percentage of perceived loudness.

### Reproducible generator

Generate an independent deterministic noise buffer per effect. A band-limited transient gives texture without a pitched ring. No external sound downloads are needed. Implement the following on a worker during asset preparation or render once during development and package the WAVs. Pick one authoritative source per effect.

1. Use `N = round(totalMs * 48)`. Seed Kotlin `Random` with a stable explicit integer for each table row, 4101 through 4112 in order. For each sample draw `x = 2 * nextDouble() - 1`. Reset all filter state between effect files, keeping state across frames inside a file.
2. Apply one constant-peak bandpass biquad. Let `w = 2π * center / 48000`, `Q = center / bandwidth`, `alpha = sin(w) / (2 * Q)`. Divide all coefficients by `1 + alpha`. Before division use `b0 = alpha, b1 = 0, b2 = -alpha, a1 = -2*cos(w), a2 = 1-alpha`. Compute `y = b0*x + b1*x1 + b2*x2 - a1*y1 - a2*y2` and shift history. Use Double for coefficients and filter state.
3. Round the top end with two cascaded one-pole low-pass stages at 1950 Hz for FELT, CLOSE, GRIP, WOOD, HEAVY and STOP, 2500 Hz for the rest. Each stage uses `k = 1 - exp(-2π * cutoff / 48000)` and `state += k * (input - state)`. For PAPER, use a single continuous noise buffer with an extra gentle gain ramp from .72 to 1 over the first 18 ms. Do not concatenate transients.
4. Let `t = i / 48.0` in ms, `remaining = (N - 1 - i) / 48.0`, `smooth(u) = v*v*(3-2*v)` with `v = clamp(u,0,1)`. Multiply by `smooth(t/attack) * exp(-max(0,t-attack)/decay) * smooth(remaining/fade)`. The first and last samples must be zero. Do not trim the soft attack.
5. Scale once by `peak / max(abs(buffer))` with a zero guard. Reject non-finite samples, clipping and unexpected silence. Write to a temporary file in the destination directory, close it, then atomically replace the completed WAV. Failed generation must leave a usable prior file or skip playback.
6. Listen at low and normal media volume on a small phone speaker and wired headphones. If FELT is too dull on a budget phone, move its center to 730 Hz first. If harsh, lower its cutoff to 1600 Hz. Compare one change at a time. Avoid adding a high-frequency click for clarity.

### Resource migration and real-time behavior

- Reuse `UI_TAP`, `MSG_SENT`, `MSG_RECEIVED` and `EMOJI_POP` as aliases for FELT, PAPER, BRUSH and BUBBLE. Give other effects explicit stable resource names such as `sfx_ui_latch`. Keep a single definition for each sample. Check `res/raw/keep_morgan.xml` if using dynamic lookups. Test a shrunk build when signing permits.
- For generated files bump `CACHE_DIR_NAME` to `sfx_v8`. Load only from that version. Check whether raw resource overrides shadow any new generator. Validate the expected PCM format and data length before reuse. After successful preparation, remove only your own obsolete generated files in the old version directory. Never clear other app files or user media.
- Preload FELT, LATCH, CLOSE, PAPER and BRUSH before dice, soundboard or other game effects. Keep `SILENT_WARMUP` genuinely silent. Mark an ID ready only after successful load completion for the current pool generation. On failure, log once in debug. Do not play a delayed sample after the tap has ended.
- Keep the existing shared pool and its 12-stream ceiling. Track logical active slots separately. Allow one routine UI sound and up to two simultaneous board effects. Prefer dropping a lower-priority cue to cutting off a short audible tail. No waiting queue. A zero stream ID is a failed play, never a reason to replay the cue.
- Remove the explicit `AudioManager.FX_KEY_CLICK` fallback. Check for a second native click from the hosting View or Compose clickable on actual devices. Where a duplicate is confirmed, disable only the native sound at the smallest appropriate host boundary and verify ordinary native controls and accessibility still work. Never change the system volume.
- Final per-channel gain is `clamp(baseGain × categoryLevel × originFactor × duck, 0, 1)`. Normal category level is 1. Remote board factor .45, local factor 1. During live voice set routine sounds to zero and board effects to .20. During microphone recording mute all app effects, including previews. While a voice note plays set routine effects to .20. If contexts overlap choose the smallest duck factor. Replace the existing automatic voice multiplier for migrated sounds so it is applied once.
- Honor app mute, quiet mode and applicable system audio settings. Never force a route, seize audio focus for taps, bypass interruption policy or increase volume for Bluetooth. Existing deliberate soundboard playback stays opt-in and stops on mute. Background notifications remain under Android notification-channel settings.

### Priority and repetition policy

| Group | Priority | Minimum interval | Collision rule |
|---|---:|---:|---|
| UI contact | 1 | 75 ms | First accepted cue wins. Still execute every accepted action. |
| Wheel grain and intermediate hops | 1 | 85 ms | Skip missed contacts. No catch-up burst after a slow frame. |
| Selection and reaction | 2 | 85 ms | Replace generic tap at the source. |
| Incoming | 2 | 450 ms per visible conversation | One soft sound for a burst. Update all messages. |
| Local send | 3 | 100 ms | No generic button contact. Separate from the incoming cooldown. |
| Board landing and local turn | 3 | 110 ms | Capture or home takes precedence over a routine landing. |
| Invalid action and match result | 4 | 400 ms, once per result ID | Never stack invalid, disabled and generic cues. |

Resolve simultaneous meanings in the reducer **before** sending a cue. Cooldowns are a safety net. A global recent-tap check must never drop an unrelated send or swallow the UI action. Do not introduce a wait window to guess whether another event will arrive.

## 5. Haptics that stay comfortable

Keep vibration independently switchable. A setting called Sound off must not silence vibration. A setting called Haptics off must include all custom taps, menu holds, wheel ticks, game effects and previews. Respect disabled system touch feedback. Do not override global user settings or request privileged access.

| Code | Feeling | Supported primitive at Gentle | One-shot fallback with amplitude control | Without amplitude control |
|---|---|---|---|---|
| H0 | Quiet | None | None | None |
| H1 | Fingertip | TICK .16 | 6 ms, 28/255 | Skip routine vibration |
| H2 | Selection snaps home | TICK .24 | 8 ms, 40/255 | A single framework selection haptic if appropriate, otherwise skip |
| H3 | Object placed | CLICK .30 | 10 ms, 56/255 | One framework click or contextual confirmation if available |
| H4 | Boundary or refusal | CLICK .32 | 12 ms, 62/255 | One supported rejection haptic, otherwise skip |
| H5 | Deliberate finish | CLICK .40 | 14 ms, 72/255 | One confirmation haptic, otherwise skip |

- Query capabilities once per device configuration. Guard composition APIs on API 30+ and individual primitive availability. On Android 10 use amplitude-controlled one-shots where supported or an appropriate framework haptic. Respect the existing SDK 26 floor. Do not assume a supported primitive simply because the SDK is new. Skip safely on absent or inaccessible hardware.
- Use one path per cue. When a framework control already produces the desired long-press haptic, do not add a second vibrator call. Audit both `LocalHapticFeedback` and direct vibrator usage with app haptics disabled. Do not vibrate on every animation frame or after focus is lost.
- Gate routine pulses globally at 85 ms. Give H3–H5 priority over a pending low-priority cue without delaying input. Do not queue, cancel and restart the motor on every rapid tap. A platform request does not prove the motor actually moved.
- Recording start gives one H2 **before** microphone capture when possible, otherwise stay silent. Avoid feedback during an active recording. Recording stop and send may use a single H2 after capture closes. No vibration on a live waveform or every second of a timer.
- Use the lightest pulse that survives a blind test on at least two motors. On a device where H1 becomes a coarse buzz, prefer H0 for routine taps. Keep the higher categories distinguishable without increasing their duration beyond 18 ms.

## 6. Color and motion system

Keep Morgan’s warm editorial identity. Make a press feel like a patch of light passing over the surface. Reserve strong contrast for the selected item. Let the conversation, avatars and board remain the visual focus.

### Semantic colors

The triples below follow Espresso / Oat / Carnival. Values specify the intended base palette. Resolve user accents and the OLED preference at runtime. Use the currently selected theme for each screen including custom chat themes.

| Role | Espresso | Oat | Carnival | Application |
|---|---|---|---|---|
| Canvas | #141210 | #F6F3EC | #102A43 | Screen background |
| Surface | #1E1B18 | #FFFFFF | #1A3E60 | Composer, cards and navigation |
| Raised | #292521 | #ECE7DC | #214A70 | Sheet, menu, focused input |
| Ink | #F5F0E6 | #191C1A | #F3F8FC | Titles, primary text, neutral state overlay |
| Accent | #E06D44 | #1D4D3B | #89FF9A | Selected indicator, primary action, active ring |
| On base accent | #141210 | #FAF8F4 | #081B0F | Text and icons on solid accent fills |
| Success | #7FA88B | #276348 | #6EF594 | Confirmed, ready, Truth and safe landing |
| Gold | #E2B866 | #865A0C | #F6D97A | Dare, active player, achievement |
| Danger | #FF9188 | #A3342A | #FF8D99 | Error icon, destructive confirmation and recording |
| Focus | #F3C589 | #345A9A | #B8E9FF | Keyboard focus ring only |

1. Add semantic success, gold, danger and focus roles where absent. Preserve original shared palettes outside migrated surfaces. Apply `accentSwatchColor` when an accent override is selected. In Carnival verify the default accent path explicitly, since the current override can select Espresso’s terracotta. Preserve intentional user overrides.
2. Derive foreground for any custom solid fill by testing contrast with dark ink and light cream and choosing the higher result. Calculate relative luminance from linearized sRGB. For each normalized channel use `c / 12.92` when `c <= .04045`, otherwise `((c + .055)/1.055)^2.4`. Luminance is `.2126R + .7152G + .0722B`. Ratio is `(lighter + .05)/(darker + .05)`. Test the final composited background. Target at least 4.5:1 for normal text and 3:1 for meaningful icons and focus boundaries. Darken or lighten the role locally when it fails.
3. A neutral press overlays Ink at 6% on dark or 5% on light. Selected chips use Accent at 14% with a 1 dp Accent outline at 55%. Add a check or underline for selection. Errors use Danger at 10% plus an icon and text. Avoid color-only meaning. Focus is a 2 dp ring with 2 dp spacing. Disabled controls keep their shapes and readable labels while losing the accent halo and all feedback.
4. OLED uses black canvas and surface with #080808 raised cards. Use a 1 dp Ink hairline at 16% to separate stacked layers. Avoid animating a full-screen black-to-white flash. Keep the existing board colors for seat identity and give each seat a symbol or label.

### Motion tokens

Use dp for translations, not raw pixels. Positive horizontal motion below means toward the logical end. Mirror in RTL. Use a single normalized progress value for elements that must end together. Durations refer to system animation scale 1.0.

| Token | Implementation at normal motion |
|---|---|
| P · small control | Down to scale .968 and neutral overlay in 55 ms. Up to 1 with spring damping .86 and stiffness 780. No overshoot larger than 1.008. |
| R · wide row | No whole-row scale. Fade neutral overlay in 65 ms, out 95 ms. Leading icon only goes to .975 while pressed. |
| T · tab and selected chip | Indicator x and width follow a single 185 ms ease-out. Icon rises 1.5 dp and returns over 155 ms. Crossfade label tint over 120 ms. |
| N · navigation | Incoming x from +18 dp to 0, alpha .82 to 1 over 210 ms. Outgoing x to −6 dp and alpha to .86. Pop reverses over 175 ms. Keep the old screen until the new one covers it. |
| S · sheet | From +24 dp and alpha 0 to rest over 205 ms. Scrim to 32% black in 160 ms. Exit in 155 ms. Follow drag directly while the user is touching it. |
| B · new bubble | From +6 dp, .985 scale and alpha .35 to rest in 145 ms. Anchor at the sending edge. Only the newly inserted visible bubble animates. |
| E · reaction | Scale .82 → 1.07 at 90 ms → 1 at 190 ms. One 1 dp accent ring expands 5 dp while fading to zero. No permanent glow. |
| V · validation | Error border fades in 95 ms. Icon moves 0 → −2 → +2 → 0 dp in 145 ms on explicit submission only. Leave text and caret still. |
| G · board contact | On contact squash piece to scaleX 1.035 and scaleY .965 at 40 ms. Restore by 130 ms. Reduce shadow radius 20% at contact. Keep the hitbox fixed. |
| Q · quiet change | Opacity only over 90 ms. No hardware effect. |
| F · result | Reveal result card from .975 scale and +8 dp to rest in 230 ms. One clipped gold rim sweep over 360 ms, then static. |

Use `CubicBezierEasing(.2f, 0f, 0f, 1f)` for arrivals and `CubicBezierEasing(.4f, 0f, 1f, 1f)` for exits. Use keyframes for E, G and V. Do not delay action execution for a minimum press duration. Reverse interrupted animations from current progress. A tap released before the next frame may use a brief overlay decay without imposing a synthetic hold.

**Compose implementation.** Read animated scale, translation and alpha inside `graphicsLayer { }`. Draw state overlays, borders and shadows in `drawBehind` or `drawWithCache`. Read changing values in the draw lambda. Keep stable layout bounds and at least a 48 × 48 dp interactive area around small icons. Cache paths and brushes by size and theme. Avoid a separate graphics layer for every idle list item. Run one clock per active timeline. Stop infinite animations for invisible tabs, paused games and background screens. Keep text sharp by avoiding scale on long paragraphs or whole screens.

**Reduced motion.** Follow system animation scale and add an in-app Reduce motion switch. System animations off always wins. Replace springs, translation, particle effects, scale and shakes with a static highlight and state change. Allow an 80 ms fade only when animation is enabled. Do not multiply scale twice when Compose already applies the system setting. Skip intermediate wheel and hop effects on a jump to the destination. Never hold an invisible game at the start of an animation.

## 7. Component implementation matrix

Each row gives the **single** cue to use. A dash means silence. H0 means no motor. The color column describes a small local change on the named surface. Inherit the palette from section 6. Skip the sound for any interaction already handled by an OS picker, the keyboard, a notification channel or a system dialog.

### Navigation, profiles and general controls

| Component and trigger | Sound | Touch | Motion and color |
|---|---|---|---|
| Bottom navigation or rail, different destination | LATCH | H2 | T. Accent capsule follows measured bounds. Content shifts only 8 dp in tab direction over 160 ms. |
| Reselect current tab | — | H0 | No bounce. If reselect scrolls to top, scroll once and show the active indicator. |
| Upper filter or segmented selection | LATCH | H1 | T with 140 ms travel. Highlight selected label and underline it. |
| Chat row, contact row or group row opens | FELT | H1 | R then N. Keep unread badge stable until the read state changes. |
| Avatar opens profile | FELT | H1 | P then N. Add a 1 dp Accent rim during press. Suppress parent row action. |
| App bar back or close button | CLOSE | H1 | P plus reversed N or S. System back gesture itself stays silent. |
| Add, create group, invite or primary CTA | FELT | H2 | P. Solid Accent with contrast-tested foreground. Busy state keeps width and label baseline. |
| Search, field focus, cursor movement, typing, clearing search | — | H0 | Focus outline appears in 100 ms. Keep keyboard feedback entirely under keyboard control. |
| Toggle on / off | LATCH / CLOSE | H2 / H1 | Thumb travels in 145 ms, track fills Accent or returns to Raised. Emit only on changed value. |
| Slider drag | — | H0 | Follow finger exactly. Show numeric value. Optional H1 only on crossing a labeled preset, at most once per 120 ms. |
| Overflow or context menu opens | GRIP | H2 | S adapted to 6 dp from trigger, 135 ms. Use Raised surface. |
| Long press a row or bubble | GRIP | H2 | Lift selected surface by 2 dp in 95 ms, scrim 18%. Preserve standard long-press timeout. |
| Select multiple items | LATCH | H1 | Check draws in 110 ms. Selection count crossfades. Range selection emits once. |
| Swipe to archive, mute or reply | — | H2 | Only on first threshold crossing. Rearm after moving 12 dp back below threshold. No additional release cue. |
| Pull-to-refresh | — | H1 | Once when armed. Indicator follows finger. Completion fades quietly. |
| Save profile or accept a request | LATCH | H2 | P on commit. Success check appears only after confirmation. No second sound. |
| Block, leave, delete | CLOSE | H3 | Only on final explicit confirmation. Danger label and outlined icon. Remove row after acceptance. |
| Validation failure or rejected local action | STOP | H4 | V. Announce the specific reason. Repeated invalid keystrokes never trigger it. |
| Auth, permissions, World feed, admin and diagnostics | FELT | H1 | P for enabled explicit controls. R for rows. Loading, permission results, automatic retries and feed impressions stay quiet. |
| Flex preview, theme or palette choice | LATCH | H1 | T on swatch. Preview color crossfades 155 ms. Regenerate expensive content after selection, off the interaction path. |

### Conversation, attachments and voice

| Component and trigger | Sound | Touch | Motion and color |
|---|---|---|---|
| Composer changes mic to send | — | H0 | Crossfade icons over 105 ms with 3 dp vertical travel inside a fixed 48 dp target. Keep cursor and keyboard stable. |
| Text, sticker, image, voice or game-chat send accepted | PAPER | H2 | Plane lifts 3 dp toward end and 3 dp up over 85 ms, returns by 155 ms. B for first pending bubble. Exactly one cue per batch. |
| Edit accepted | LATCH | H1 | Small check replaces pencil in 125 ms. Update the existing bubble in place. |
| Pending → delivered → read | — | H0 | Crossfade receipt over 110 ms. Ink secondary → Success with a distinct double-check shape. No bubble replay. |
| Network send failure | — | H0 | Persistent Danger retry chip with message text. Never shake the entire chat. An explicit retry uses FELT/H1 once. |
| Incoming live message in open chat | BRUSH | H0 | B if pinned near bottom. If scrolled up, keep position and update the new-message pill. Mute during active typing. |
| Other conversation foreground banner | BRUSH | H0 | From −10 dp over 175 ms. One badge count updates in place. Suppress if a system notification owns it. |
| Emoji added by double tap or picker | BUBBLE | H2 | E at the reaction chip. Suppress normal bubble tap. Removal uses CLOSE/H1 with 105 ms shrink and fade. |
| Emoji, GIF or sticker tray opens | GRIP | H1 | S. Search and pagination remain quiet. A sticker chosen for immediate send uses PAPER only. |
| Attachment picker or media viewer opens | FELT | H1 | S for picker. Viewer fades over 150 ms, with a shared thumbnail only when bounds are known. |
| Photo selection check | LATCH | H1 | Success ring draws in 120 ms. Zoom, pan, drag, seek and image load remain quiet. |
| Voice note play or pause | — | H1 | Icon crossfades 90 ms. Progress uses real playback time. No overlay sound on speech. |
| Hold to record | — | H2 | Danger dot fades in on actual recording state. No repeating ring. Follow microphone rules in section 5. |
| Lock, slide to cancel or discard | — | H0 | Lock slides 6 dp into place, discard region turns Danger. On cancellation restore composer in 130 ms. |
| Join or leave live voice | — | H2 | On actual state change, avatar gets a 1.5 dp Success border or returns to neutral. Mute toggle uses visual confirmation and H1 only. |

### Truth or Dare in group chat

Keep the existing `DockedStageHost` contract. The chat composer and the challenge editor have different drafts. A challenge being typed inside the game must never cause the game to hide itself.

| Component and trigger | Sound | Touch | Motion and color |
|---|---|---|---|
| First nonempty chat draft, including a space or emoji | — | H0 | Replace the panel with a compact live pill at the top of the conversation. Keep the 48 dp touch target. Remove aura, pointer input and accessibility nodes. Keep the chat list anchor and composer visible. |
| Chat draft becomes empty | — | H0 | Restore previous expanded or collapsed preference if session still active. Q on content only. No entry cue or scroll jump. |
| Manual collapse / expand | CLOSE / LATCH | H1 | 135 ms chevron rotation and Q. Keep accessible expand action. Preserve the 38% maximum stage height. |
| Choose Truth | BUBBLE | H2 | Success outline and check. Card rises 2 dp over 115 ms. Unchosen card stays readable. |
| Choose Dare | LATCH | H2 | Gold outline and spark symbol. Same travel and timing as Truth. |
| Start spin accepted | GRIP | H2 | Button compresses with P. Wheel follows authoritative spin start and duration. Disable repeat requests. |
| Visible wheel passes a peg | GRAIN | H0 | Move the pointer 3° and back in 65 ms. Cap to one cue per 85 ms, then 120 ms near the end. Skip crossed pegs from dropped frames. |
| Selected segment settles | PUFF | H3 | Gold arc hugs selected segment for 220 ms. Selected name crossfades in 120 ms. Suppress peg at landing. Haptic only for active local participants. |
| Submit challenge, answer or vote | PAPER for text, LATCH for vote | H2 | Check appears on accepted choice. Keep counters aligned with tabular numerals. No cue from other voters. |
| Round ends | — | H0 | F in compact form. Show score delta beside the name. Avoid a second celebration if landing just played. |

**Live pill and approval.** While typing, show the round and phase in the pill. A tap temporarily reopens the game without discarding the draft. Resume the pill on the next edit. Preserve manual collapse on clearing. Keep Approve disabled until the current performer sends a confirmed group message after the prompt. Ignore announcement cards, old, empty, pending and deleted messages. Recheck the response against the server before committing approval. No tap sound or haptic while disabled.

**Hidden-stage rule.** Hidden, backgrounded or manually collapsed wheels produce no peg sounds or delayed landing effects. Settlement and voting continue according to current game logic. On return, seek to the current state, seed the previous angle and last seen result, and skip all past crossings. If a new round started while typing, render that round. Never resurrect a finished session. On short landscape windows, if the stage leaves less than 96 dp for messages after reserving the measured composer and insets, show only a 48 dp expand row. If even that cannot fit, place the accessible expand action in the app bar.

### Game lobbies and boards

| Component and trigger | Sound | Touch | Motion and color |
|---|---|---|---|
| Seat selected, ready or team choice | LATCH | H2 | T. Seat color stays constant. Success check appears when ready. |
| Match prep, countdown and reconnect | — | H0 | Q for labels, progress reflects actual readiness. Skip countdown beeps. |
| Local turn begins | GRIP | H2 | Gold outline draws around player over 175 ms. Suppress if already indicated by the local action or match result. |
| Dice roll request accepted | — | H1 | P. Rotate only the die artwork using one timeline per roll ID. Interim network faces cannot restart it. |
| Final die settles | WOOD or HEAVY for six | H3 | G on final contact. Gold ring for six. Never add a second roll-six cue. |
| Ludo token selected | LATCH | H1 | Seat-color rim and legal destination markers in 105 ms. |
| Ludo or Snakes intermediate hop | GRAIN | H0 | Use a 4 dp arc, local progress `4p(1-p)`. Play at most every other landing, respecting cooldown. |
| Ordinary final pawn landing | WOOD | H2 | G. Keep board static. No shake or flash. |
| Unlock, safe square or home | PUFF | H3 | Success rim, 170 ms. Home uses Gold. Replace final ordinary contact. |
| Capture | HEAVY | H3 | Captured pawn fades to .25 while shrinking to .88 in 125 ms, then returns to base. Never flash the whole screen. |
| Ladder or snake | WOOD at destination | H2 | Follow path with eased progress. Accent path for ladder, Danger outline for snake. Skip intermediate rattle. |
| Chess piece pick, drag, legal markers | — | H1 | On successful pickup only. Piece lifts 3 dp. Legal dots fade in in 85 ms. Hover is silent. |
| Chess move, castle or capture | WOOD / WOOD / HEAVY | H2 / H2 / H3 | G when destination is reached. One event for both castle pieces. En passant removes the actual captured square. |
| Chess check, promotion or mate | STOP for local king in check, PUFF for promotion | H3 | Danger king outline and text for check. Gold border for promotion. Mate goes straight to result policy. Never layer the ordinary move cue. |
| Dots line / completed box | GRAIN / PUFF | H1 / H3 | Draw line in 95 ms. Fill box with seat tint at 22% over 150 ms. One impact for a double box. |
| Match result | PUFF for local win, otherwise — | H5 for local win, otherwise H0 | F only after last board movement. Draw and loss use a neutral Raised card. One result per match. No automatic encore. |
| Explicit soundboard | Existing selected clip only | H1 | Tiny play indicator appears when playback starts. No generic click, repeated vibration pattern or automatic replay. Stop on mute or leaving. |

For remote moves multiply gain by .45 and use H0. A local player receiving a new turn or being placed in check can still receive the local alert. Resolve overlapping events in this order — terminal result, local check, capture/home, special landing, routine contact, intermediate grain. The final movement stays visible. Suppress lesser effects when the higher-priority result belongs to the same contact. Keep board timing and authoritative game state independent of the effects.

## 8. Settings and previews

Add **Profile → Sound & touch** below the existing feedback controls. Reuse the current preference storage. Keep the game toolbar switches connected to the same master values. Do not silently turn sound or vibration back on when updating.

| Setting | Default on upgrade | Exact behavior |
|---|---|---|
| Sounds | Existing master value | Off stops app effects and cancels pending previews immediately. Do not play a switch-off sound. |
| Everyday taps | Soft | Off 0, Whisper .55, Soft 1, Clear 1.25. Applies to contacts and selections. Clear still uses the soft sample. |
| Messages | Soft | Off 0, Whisper .55, Soft 1, Clear 1.15. Separate from notification channels. |
| Game effects | Soft | Off 0, Whisper .55, Soft 1, Clear 1.15. Respect remote and voice multipliers. |
| Soundboard | Existing master governs until explicitly changed | Add independent enable and volume cap. Existing explicit clips keep their identity. Never autoplay on opening settings. |
| Haptics | Existing master value | Off cancels app-controlled pulses. No preview when off. |
| Strength | Gentle | Light .65, Gentle 1, Firm 1.25. Multiply primitive scale or fallback amplitude once, cap at .50 or 90/255. Keep durations fixed. |
| Reduce motion | Follow system | User can reduce further. Never override a disabled system animation setting. |
| Quiet while typing | On | Suppress incoming foreground effects while local draft is nonempty. Keep outgoing acceptance feedback. |

Place three labeled preview buttons under the controls — **Tap**, **Send** and **Game piece**. Use the production FELT/H1, PAPER/H2 and WOOD/H2 events. Each preview shows the matching animation on a small demo card. Each click previews once. No automatic sequence, background playback or duplicate switch sound. The settings sheet should scroll at 200% font size, expose current values to TalkBack and work in landscape. Include **Restore gentle defaults**. Preserve both master switches on reset.

## 9. Synchronization and performance checks

### What to measure

Add a debug-only ring buffer of 256 event records. Store anonymous event ID, source kind, event kind, monotonic acceptance timestamp, visual target change, audio request, haptic request, first observed frame, sample readiness, playback failure and suppression reason. Never store chat text, user IDs, voice data or media. Use one monotonic timebase for app timestamps. Do not subtract timestamps from different Android clocks without conversion.

| Test | Engineering target | How to interpret it |
|---|---|---|
| Accepted action → dispatch of ready channels | p95 ≤ 4 ms on a warm test device | Application scheduling only. Exclude deliberate gameplay travel and record exceptions. |
| Sound request ↔ haptic request | p95 ≤ 2 ms in the same dispatch | Measure issue times separately from hardware onset. |
| Accepted action → visible state | Aim for next rendered frame, p95 within two frames | Inspect with a frame trace. Nominal refresh periods are 16.67 / 11.11 / 8.33 ms at 60 / 90 / 120 Hz. |
| Game contact | Exactly one impact per resolved contact | Compare timeline crossing, visual state and event record. No stale effects after resume. |
| Canceled gestures, old messages and muted channels | Zero unintended cues | Verify with fake sinks and actual device playback. |
| Sustained scroll and repeated tab switches | No new frame misses relative to baseline, aim below 1% janky frames on reference hardware | Compare the same build type, device, refresh mode and scripted workload. Count missed deadlines with frame timing tools. |
| Physical synchronization | Aim for ≤ 25 ms median spread between visible contact, audible onset and motor onset on a reference phone speaker | A design goal to measure, never an assertion of zero latency. Report p95 and outliers. Separate Bluetooth runs. |

Run 30 warm presses per device and route, and at least five process-cold launches. Save p50, p95, maximum, number of suppressed or failed requests and test conditions. Use a profileable release-like build for performance comparisons. A debug build is useful for correctness. For external timing, record the display with high-speed video and use synchronized microphone and contact-sensor recordings if available. A log of `SoundPool.play` only records the request. Without physical evidence, label physical onset **unmeasured**. Never add arbitrary fixed Bluetooth offsets or delay the visual to mask a slow audio route.

### Automated test cases to add

1. **SoftEffectsTest** checks deterministic output, sample count, finite values, silent endpoints, peak tolerance ±.002 and no clipping for each recipe. Verify the final FELT peak after base gain is at most .067. Compare 3–8 kHz band energy with the old tap at matched playback settings and inspect the waveform for discontinuities.
2. **FeedbackPolicyTest** uses a fake clock and recording sinks. Exercise every master/category combination, remote origin, ducking, recording, missing vibrator, sample not ready, zero stream ID, rapid input and concurrent incoming versus outgoing. With taps at 0, 20 and 80 ms, expect three accepted actions and two routine sounds. H1 at 80 ms remains suppressed by its separate 85 ms gate.
3. **FeedbackOwnershipTest** verifies exactly one cue for child avatar inside a clickable chat row, double-tap reaction, long press, keyboard click, accessibility activation and one send echoed by the listener. Verify zero sound and vibration on canceled scroll, drag outside, disabled control, unchanged selection and initial composition.
4. **FeedbackCacheTest** seeds a legacy v7 tap. Upgrade, restart and check that v8 is used. Simulate a truncated file, a missing raw override, interrupted generation, stale pool callback and a cold tap. Verify no delayed or system click.
5. **DockedStageComposeTest** extends the existing API 29 and 36 tests. Cover emoji, whitespace, manual collapse, editing the challenge, typing during a spin, clearing after game end and a nonempty draft across rotation. The first character must reclaim the space. Verify no peg or result effect after hidden settlement.
6. **GameContactTest** advances a fake timeline past several contact points at once. Verify one final cue, no missed-frame burst, capture precedence, rematch reset, no duplicate result on reconnect and no local haptic for ordinary remote movement.
7. **Motion and layout** use Compose’s controlled test clock to inspect press, interruption, restore and reduced motion. Capture three themes at 320 × 568 dp, 360 × 800 dp, landscape, large font and OLED. Check that a 48 dp target remains tappable at its edge during the press animation.

### Listening and device test script

- Start with the phone speaker at a comfortable low volume. Compare the old and new build at identical settings. Tap a row ten times, switch six tabs, scroll without opening a row, type a sentence, send it, react, then play one board turn. Ask whether contacts feel sharp, late, repetitive, too weak or ambiguous. Repeat at normal volume without changing anything else.
- Test Android 10 with a basic vibrator, Android 11 with limited primitives, Android 12+ with stronger hardware and a recent 90/120 Hz device. Include a phone with amplitude control unavailable if possible. Check speaker, wired audio and Bluetooth separately. Test battery saver, silent mode, interrupted audio, rotation, background/foreground and reconnect.
- Start recording and tap nearby controls. The recorded clip must contain no app-generated contact sounds. Play a voice note and navigate. Confirm that playback volume recovers after the note and that sound settings survive process death.
- If a channel is too strong, tune it in isolation. Start with FELT gain .22 → .18, then H1 scale .16 → .12. If the visual feels rubbery, increase damping .86 → .94 before shortening duration. Keep a record of the selected values and devices.

## 10. Delivery sequence for the implementing AI

**Pass 1 — Fix the harsh tap.** Capture baseline counts. Replace FELT, lower H1, remove the explicit cold click, migrate the cache and verify mute behavior. Test existing installed data and a clean install. This is the first independently reviewable change.

**Pass 2 — Establish ownership.** Add policy tests, migrate the shared modifiers, then review the high-count screens from section 2. Remove redundant calls only after tracing their callers. Preserve keyboard, long press and screen-reader semantics. Search again for bypasses.

**Pass 3 — Make daily use consistent.** Implement palette resolution, motion tokens, tabs, overlays, chat, voice, compact stage and preview settings. Check that first-character collapse to the live pill remains immediate and typing never produces Morgan tap effects.

**Pass 4 — Make games feel physical.** Migrate the wheel, game lobbies and four boards to contact-based events. Keep remote effects quiet. Verify gameplay with animations off and with an interrupted timeline.

**Pass 5 — Prove the result.** Run the following from the project root using the project’s configured Android SDK and JDK. Fix failures and report existing unrelated failures separately. Keep a copy of the prior APK outside `releases` before assembly because `syncRepoApk` updates that directory.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue
```

Run available connected tests on an authorized test device. Do not uninstall a user’s existing build to work around signing. If the original signing key is unavailable, use a clean test device. Keep generated test WAVs and recordings out of source control unless they are intentionally packaged app resources.

### Definition of done

- [ ] Ordinary taps use the soft contact at every migrated call site. The first press after launch skips unready audio cleanly.
- [ ] The settings panel independently controls each channel. Text entry, scrolling, cancellation and hidden stages never create unintended feedback.
- [ ] A send produces one cue. Remote acknowledgement, message history and reconnect do not repeat it.
- [ ] Gameplay contacts and visual landings share an event. No generic click precedes the dedicated impact on the same action.
- [ ] Both existing and new tests have recorded results. List every remaining direct feedback call and its reason.
- [ ] Provide a changed-file summary, screenshots or short screen recordings where available, device and route matrix, exact tuning values, build output and known limitations. Separate measured results from design targets. Do not claim a 10× speedup or universal zero latency without evidence.
