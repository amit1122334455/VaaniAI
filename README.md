# Bhumika AI — Hands-Free Android Voice Companion

A native Kotlin / Jetpack Compose personal AI assistant built with a muted matte editorial dark palette (`#0B0C0E` charcoal, `#E6E3DC` bone, `#B8B1A6` stone, `#D65C56` dusty red).

## Flagship 4-Tab Navigation
- **Vaani (Companion)**: Live interactive 3D avatar stage, mood pill, voice orb, animated conversation & safety confirmations.
- **Hub (Commands & Routines)**: One-tap quick controls (Torch, Status, Mute, Alarm, Timer, Screenshot), Smart Routines (*Good Morning*, *Focus Mode*, *Night Mode*, *Social Check*), and categorized WhatsApp/Instagram/Phone/Cute command chips.
- **Memory (Notes & Memory)**: Dedicated notes, scheduled reminders & long-term memory facts screen.
- **Studio (Voice Studio & Settings)**: Live 3D avatar preview with mood test buttons (*Smile*, *Laugh*, *Shy*, *Warm*), AI provider/keys, voice engines, language, behavior toggles & live permissions/Phase 2 checklist.

## Phase 1 Features (Included)
- **Cute Stylized 3D Companion Avatar (`VaaniAvatar3D`)**: Pure Jetpack Compose 60–120fps matte-ceramic 3D-shaded companion with natural blinking, autonomous gaze, spring head-tilt, twitching ears, rosy blushing cheeks, floating hearts/sparkles/thinking dots, tap-to-giggle & double-tap-to-blush interactions, and **real-time lip-sync**!
- **Expressive Cute Voice Engine**:
  - **Gemini 2.5 Native TTS** (`Leda`, `Aoede`, `Kore`, `Zephyr`) using the same Gemini API key — speaks warmly, playfully, giggles/laughs, and sounds shy with live PCM `AudioTrack` RMS lip-sync!
  - **ElevenLabs Flash v2.5** optional slot for ultra-real expressive voice.
  - **Emotion-tuned Android TTS** offline fallback.
- **Emotion Engine**: Sweet, playful, slightly shy best-friend personality with automatic `[happy]` / `[laugh]` / `[shy]` / `[love]` / `[curious]` / `[surprised]` / `[sleepy]` mood sync between AI text, 3D avatar, and voice.
- **Multi-provider AI Tool Calling**: Gemini, Groq, and OpenRouter (bring your own free/paid API key).
- **Offline Command Router**: Works even without an API key or internet for everyday actions (flashlight, battery/time/date, volume, alarms, timers, media controls, open apps, YouTube/Google search, notes, math, direct dial).
- **22 Real Android Tools (Phase 1)**: Open apps (fuzzy match), list apps, flashlight, volume, brightness, device status, alarms, timers, contact lookup, calls, WhatsApp, SMS, media controls, settings panels, web search, notes, scheduled notification reminders, long-term memory, clipboard, and safe math evaluator.
- **8 Hands-Free Screen & Notification Tools (Phase 2 — Included!)**:
  - `AccessibilityService` (`VaaniAccessibilityService`): `read_screen`, `tap_element`, `double_tap_screen` (Instagram/Reels/Shorts like!), `type_text` (WhatsApp/Insta DMs/comments + Send), `scroll_screen`, `global_action` (Back/Home/Recents/Notifications/Quick Settings/Screenshot). Automatically skips banking/UPI/wallet apps, lock screen, and password fields.
  - `NotificationListenerService` (`VaaniNotificationService`): `read_notifications`, `reply_notification` (direct inline voice reply with confirmation).
- **Safety Confirmations**: Calls, WhatsApp, and SMS ask for confirmation (tap or voice "haan" / "nahi").
- **Hindi / Hinglish / English**: Speech recognition + TTS auto-handles Devanagari and Roman Hinglish.
- **Hands-Free Triggers**:
  - Floating draggable orb bubble (`SYSTEM_ALERT_WINDOW`)
  - Default Digital Assistant trigger (long-press power/home button via `ASSIST` intent)
  - Quick Settings Tile (`Vaani AI`)

## Total: 30 Real Android Tools
Both Phase 1 and Phase 2 are now complete and ready to compile via GitHub Actions.

## Build APK via GitHub Actions
Push this repository to GitHub (branch `main`). `.github/workflows/android-build.yml` automatically builds and uploads the `VaaniAI-debug-apk` artifact using JDK 17 + Gradle 8.9.
