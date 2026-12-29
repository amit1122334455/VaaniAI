# Bhumika AI v14.0 — Gemini Live Real-Time Call Mode

## Intent & Why
Make Bhumika's floating bubble and assistant feel like a real human phone call: low-latency bidirectional audio (`16 kHz` mic in, `24 kHz` natural voice out), instant barge-in interruption, expressive tone, and full A-to-Z phone task execution mid-call using existing Android tools — with zero dependency on Sarvam AI.

## Goals
- Connect directly to Gemini Live API (`BidiGenerateContent` WebSocket, `gemini-2.5-flash-native-audio-preview-12-2025`) using the user's existing Gemini API key (Free Tier supported).
- Stream 16 kHz mono PCM mic audio with `AcousticEchoCanceler` and live RMS waveform updates.
- Play 24 kHz mono PCM audio chunks with live playback amplitude driving the bubble's Liquid Orb waveform.
- Instant barge-in: server `interrupted` event (and local stop/close) immediately flushes the playback buffer.
- Execute Bhumika's existing `ToolRegistry` / `PhoneToolExecutor` tools directly from `toolCall` frames and return `toolResponse`, including vision screenshots (`look_at_screen`) and `ActionTraceStore` logging.
- Sensitive actions (`make_call`, `send_whatsapp_message`, `send_sms`) still require safety confirmation (both voice confirmation and HUD confirm button supported).
- Automatic fallback to the existing v13.8 STT → LLM → TTS pipeline if the Gemini key is missing or WebSocket fails.
- Preserve all v13.8 auto-scroll safety stops (`stopAutoScroll()` on close/app switch/screen off/45-step cap).

## Non-Goals / Anti-Goals
- Do not bypass banking/UPI/wallet/password safety rules in `VaaniAccessibilityService`.
- Do not remove existing Sarvam / ElevenLabs / Groq Whisper / OpenRouter options — keep them intact as fallback/optional modes.
- Do not leak API keys into logs, traces, or UI text.

## Approaches Considered
1. **Option 1 (Selected) — Hybrid Gemini Live WebSocket + Smart Tool Execution:** Native speech-to-speech (`BidiGenerateContent`), instant barge-in, existing `ToolRegistry.toGeminiToolsArray()` plugged straight in, and automatic fallback to v13.8 pipeline when Gemini key is absent or network drops.
2. **Option 2 — Turn-by-turn STT/LLM/TTS tuning only:** Keeps Sarvam voice but cannot deliver true real-time `<1s` streaming or native barge-in.

## Builder Decisions (v14.0.0, `versionCode = 39`)
- Add `liveCallMode: Boolean` preference (default `true` so Gemini key users get the call experience right away from the floating bubble, toggleable in `Studio → Voice`).
- Add `GeminiLiveProtocol.kt` (pure JVM JSON builder & parser for setup, realtime audio input, tool responses, and server events) with unit tests.
- Add `GeminiLiveClient.kt` (OkHttp WebSocket + AudioRecord/AEC + AudioTrack streaming + tool callback + graceful teardown).
- Wire `GeminiLiveClient` into `FloatingBubbleService.kt` with transparent fallback to `VoiceManager` + `AgentOrchestrator`.
