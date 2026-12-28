# Bhumika AI v12.0 — Glassy Aurora Redesign & Core Reliability Rewrite

## Intent & Why
The user reported critical everyday reliability issues on Nothing OS / Android 14–15:
1. Scroll up/down/left/right fails or behaves inconsistently across apps.
2. Actions feel slow due to hardcoded delays and missed zero-API fast-paths falling through to LLM calls.
3. Top notification panel pull-down phrases miss or conflict with scroll-up.
4. Incoming call answer/end (`call utha` / `call kaat` / `kaat do`) fails to trigger or fails on swipe-based dialer UIs.
5. Theme/UI design and launcher logo feel dated and need a completely fresh flagship look (**Glassy Aurora / Flagship AI** — Approach B).
6. "All Access" setup misses `ANSWER_PHONE_CALLS` and **Battery Optimization Unrestricted**, leading Android/Nothing OS to silently kill Accessibility and Floating Bubble services.

## Goals
- **Hybrid Scroll & Gesture Engine (`VaaniAccessibilityService`)**:
  - Reliable **up / down / left / right** scrolling across Instagram Reels, YouTube, WhatsApp, Chrome, Settings, and launchers.
  - Overlay-safe dispatch (checks & avoids blocking focus, safe `18%–82%` coordinates avoiding Nothing OS edge-back).
  - Strategy chain: crisp tuned touch gesture (280ms eased swipe for lists/carousels, 210ms fling for Reels/Shorts) + `ACTION_SCROLL_FORWARD`/`BACKWARD` fallback whenever screen content tree fingerprint stays unchanged or gesture fails (never falsely reporting OK on dead vertical lists outside Instagram).
  - Dedicated `swipeHandleForCall(answer)` fallback for Nothing OS / Google Dialer swipe-to-answer/decline UIs.
- **Rebuilt Zero-API Command Router (`OfflineCommandRouter`)**:
  - Strict non-conflicting priority order:
    1. Notification Panel / Quick Settings (catches `"uper wala notification panel"`, `"upar wala panel"`, `"notification niche karo"`, `"status bar"`, `"control center"`, `"shade kholo"` BEFORE `"upar"` / `"niche"`).
    2. Call Answer / End (preserves `"kaat do"`, `"utha do"`, `"call utha"`, `"call kaat"`, `"phone kat"`, `"call receive"`, `"reject"` — fixes `fillerEnd` stripping `"do"`!).
    3. Directional Swipes & Scrolls (`scroll left`, `scroll right`, `scrol left`, `scrol right`, `swipe left/right/up/down`, Hindi `"स्क्रॉल लेफ्ट"`, `"स्क्रॉल राइट"`, `"लेफ्ट स्क्रॉल"`, `"बाएं"`, `"दाएं"` checked BEFORE generic `"स्क्रॉल"`).
    4. Navigation (`back`, `home`, `recents`, `screenshot`), Like, Tap, Flashlight, Brightness, Volume, Media, Panels, Alarms, Timers, Maps, YouTube Auto-Play, Google Search, Open App, Notes, Math, Direct Call.
- **Speed & Performance Optimization**:
  - Trim bloated hardcoded sleeps in `PhoneToolExecutor` (e.g., `1050ms` → `650ms`, `950ms` → `650ms`, `550ms` → `220ms`, `450ms` → `180ms`, `130ms` → `60ms`).
  - Default fastest production models with smart failover:
    - **Gemini**: default `gemini-3.8-flash`, fallback `gemini-3.5-flash-lite`, `gemini-flash-lite-latest`.
    - **Groq**: default `llama-3.3-70b-versatile`, fallback `qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b`.
  - Keep OkHttp connection pool warm and short overlay quiet-mode responses.
- **Glassy Aurora Theme & Brand-New Logo**:
  - New default theme: **`AURORA_GLASS`** — deep obsidian-midnight canvas (`#060913`), frosted slate glass surfaces (`#0E1526` / `#151F35`), electric cyan (`#22D3EE`) + aurora indigo-violet accents (`#8B5CF6`).
  - Update `VaaniTheme`, `CuteAmbientBackground` (new `AURORA` ambient glow), `MainActivity` paired toggle, and `FloatingBubbleService` / `LiveAgentOverlayController` palette.
  - Replace launcher icon artwork with newly generated studio-grade **Glassy Aurora geometric "B"** icon.
- **10-Point All Access Control Center (`StudioAccessTab`)**:
  - Live status + progress bar for **10** permissions/services:
    1. Screen Control (AccessibilityService)
    2. Notification Reader (NotificationListenerService)
    3. Battery Unrestricted (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) — NEW!
    4. Microphone (`RECORD_AUDIO`)
    5. Contacts (`READ_CONTACTS`)
    6. Place Calls (`CALL_PHONE`)
    7. Answer / End Calls (`ANSWER_PHONE_CALLS`) — NEW dedicated row & counter!
    8. Post Notifications (`POST_NOTIFICATIONS`)
    9. Floating Bubble Overlay (`SYSTEM_ALERT_WINDOW`)
    10. Brightness Control (`WRITE_SETTINGS`)
  - Plus Default Assistant shortcut, 1-Tap Request All Basic, App Info (Android 13+ Restricted Settings unlock), and Safety Notice.
- **Automated Verification**:
  - Add JUnit 4 unit tests in `app/src/test/java/com/vaani/assistant/OfflineCommandRouterTest.kt` covering every Hindi/Hinglish/English edge case (`kaat do`, `call utha`, `upar wala notification panel`, `scroll left/right/up/down`, Hindi `स्क्रॉल लेफ्ट`, YouTube/Google queries, math, notes).
  - Run `gradle testDebugUnitTest assembleDebug --no-daemon` in GitHub Actions workflow.

## Non-Goals / Constraints
- Banking, UPI, wallet, lock screen, and password field safety blocks remain strictly enforced.
- No root/Shizuku hacks required — uses official Android Accessibility, Telecom, Overlay, and Settings APIs.
- No live Android emulator in Termux; verification uses JUnit tests + clean GitHub Actions APK build + real-device install by user.

## Approaches Considered
1. **Small Patch Only**: Minimal regex tweaks — rejected because it leaves scroll false-OK bugs, missing permissions, dated UI/logo, and zero automated tests.
2. **Clean Subsystem Rewrite + Glassy Aurora Redesign (Selected)**: Preserves proven voice engines, stores, and 3D/2D avatar assets while cleanly rewriting accessibility scroll/call handling, intent routing, AI model defaults, Glassy Aurora theme/logo, 10-point All Access screen, and unit tests.
3. **Full Repo From Scratch**: Unnecessary rewrite risk and throws away working Sarvam/ElevenLabs/Gemini TTS and memory systems.
