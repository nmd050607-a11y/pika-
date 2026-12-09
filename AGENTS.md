# AGENTS.md — Pika (P.I.K.A.) Voice Assistant

## Project Overview

**Pika (P.I.K.A.)** is a Jarvis-inspired, real-time bidirectional Android voice assistant powered by the **Gemini Live API** (`BidiGenerateContent` WebSocket protocol, defaulting to `models/gemini-3.8-live`). It streams 16 kHz microphone audio to Gemini and plays back 24 kHz native voice audio with live dual-speaker transcription (User + Assistant), an audio-reactive Arc-Reactor Orb, Voice Activity Detection (VAD), Smart Echo Guard, and in-app raw diagnostics.

- **Package / Namespace:** `com.example` (`applicationId = "com.aistudio.jarvislive.jx7q2m"`)
- **Tech Stack:** Kotlin, Jetpack Compose, Material 3, OkHttp WebSocket, Android `AudioRecord` / `AudioTrack`, Jetpack DataStore Preferences
- **Current App Version:** `versionCode = 1`, `versionName = "1.0"` (in `app/build.gradle.kts`)

---

## File Map (What Each File Does)

> Note on naming: This codebase uses modular domain packages under `app/src/main/java/com/example/` (for example, `GeminiLiveClient.kt` serves as the LiveSession layer, `JarvisAudioEngine.kt` as AudioIO, `JarvisOrb.kt` as OrbView, and `SettingsRepository.kt` as Prefs).

- **`app/src/main/java/com/example/MainActivity.kt`**
  App entry point. Configures dark edge-to-edge system bars (`enableEdgeToEdge`) and mounts `JarvisTheme` + `JarvisScreen`.

- **`app/src/main/java/com/example/live/GeminiLiveClient.kt`** *(LiveSession)*
  Manages the Gemini Live `BidiGenerateContent` WebSocket (`v1beta` / `v1alpha`). Sends the initial `setup` payload (model, male/female voice config, `realtimeInputConfig` VAD, `inputAudioTranscription`, `outputAudioTranscription`, and system instruction), streams 16 kHz PCM audio and text turns, parses incoming 24 kHz PCM audio chunks and live transcripts, enforces a 15-second handshake timeout, emits redacted raw diagnostics, and provides `probeAvailableLiveModels()` (`GET /models`).

- **`app/src/main/java/com/example/audio/JarvisAudioEngine.kt`** *(AudioIO)*
  Full-duplex audio pipeline. Captures 16 kHz mono 16-bit PCM via `AudioRecord` (`VOICE_COMMUNICATION`, hardware `AcousticEchoCanceler` + `NoiseSuppressor`), plays 24 kHz mono 16-bit PCM via `AudioTrack` bound to the same `audioSessionId`, applies the client-side VAD noise gate + silence tail, enforces **Smart Echo Guard** (speakerphone playback gating + 480 ms tail cooldown, auto-bypassed when headphones are connected), and computes normalized RMS levels for Orb animation.

- **`app/src/main/java/com/example/data/SettingsRepository.kt`** *(Prefs)*
  DataStore Preferences persistence (`jarvis_settings`) storing the user-entered Gemini API key, voice persona (`Orus` male default), Live model ID, API endpoint version (`v1beta` / `v1alpha`), system prompt, Smart Echo Guard toggle, VAD settings (`VadSensitivity`, `vadSilenceDurationMs`, `vadAllowInterruption`), and Raw Errors UI toggle.

- **`app/src/main/java/com/example/viewmodel/JarvisViewModel.kt`**
  MVVM coordinator bridging `SettingsRepository`, `GeminiLiveClient`, and `JarvisAudioEngine`. Manages `ConnectionState`, live streaming `TranscriptMessage` bubbles, timestamped debug trace logs, raw error details, and model probing.

- **`app/src/main/java/com/example/ui/components/JarvisOrb.kt`** *(OrbView)*
  Custom Jetpack Compose `Canvas` Arc-Reactor Orb that animates rotation speed, radial spectrum bars, color state, and core pulse from live input/output audio RMS amplitude.

- **`app/src/main/java/com/example/ui/JarvisScreen.kt`**
  Adaptive main HUD screen (portrait stacked layout on phones; two-pane Orb + Transcript layout on wide/tablet screens), `RECORD_AUDIO` runtime permission launcher, Top HUD (Raw Logs & Settings buttons), Start/Stop + Mute + Speaker control deck, and inline Error Banner.

- **`app/src/main/java/com/example/ui/components/TranscriptChatSection.kt`**
  Auto-scrolling live transcript chat list showing real-time streaming User and Pika bubbles plus an active-session text input bar.

- **`app/src/main/java/com/example/ui/components/SettingsSheet.kt`**
  Modal bottom sheet for API key entry, endpoint version, Live model probe (`Check Models`), voice selection, VAD controls, Smart Echo Guard toggle, Raw Errors toggle, and system instruction.

- **`app/src/main/java/com/example/ui/components/RawErrorLogSheet.kt`**
  Modal diagnostics sheet showing the latest raw WebSocket/HTTP error and full connection trace with copy-to-clipboard support.

- **`app/src/main/java/com/example/ui/theme/{Color.kt, Theme.kt, Type.kt}`**
  Obsidian & Arc-Reactor Cyan Material 3 theme using bundled fonts (`Orbitron`, `Plus Jakarta Sans`, `JetBrains Mono` in `app/src/main/res/font/`).

- **`.github/workflows/build-apk.yml`**
  GitHub Actions workflow that restores `debug.keystore` from `debug.keystore.base64`, builds the debug APK, copies it to `Pika-latest.apk`, and publishes it directly to GitHub Releases.

---

## Build & APK Output

- **Exact Build Command:**
  ```bash
  ./gradlew :app:assembleDebug
  ```
  *(In CI / non-interactive environments: `./gradlew :app:assembleDebug --no-daemon`)*

- **Gradle Output Path:**
  `app/build/outputs/apk/debug/app-debug.apk`

- **Where the Built APK Is Copied / Published:**
  - **Workspace build output mirror:** `.build-outputs/app-debug.apk`
  - **GitHub Actions CI (`.github/workflows/build-apk.yml`):** Copies `app/build/outputs/apk/debug/app-debug.apk` to `./Pika-latest.apk` and uploads it directly as a GitHub Release asset under the `latest` tag (`releases/latest/download/Pika-latest.apk`) so Chrome downloads the `.apk` directly without ZIP extraction.

---

## Mandatory Engineering Rules

1. **Always Build After Every Change:**
   After any code, resource, or Gradle change, run `./gradlew :app:assembleDebug` (and/or `compile_applet`) and verify the build succeeds before finishing.

2. **Bump `versionName` By One Point After Code Changes:**
   Whenever modifying application code or releasing a new build, increment `versionName` in `app/build.gradle.kts` by one minor point (e.g., `"1.0"` → `"1.1"` → `"1.2"`) and increment `versionCode` accordingly.

3. **Never Hardcode or Log API Keys:**
   - Never put a Gemini API key or secret into source code, `strings.xml`, `build.gradle.kts`, `metadata.json`, or `.env.example`.
   - Never print or expose raw API keys in `Log.*`, `DebugLog` traces, WebSocket URL logs, or UI error/diagnostic panels—always redact keys (e.g., `AIza...xxxx`).
