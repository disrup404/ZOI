# Jane system architecture

Status: implementation architecture, December 2026

## Product

Jane is a general-purpose Android AI assistant with text chat, voice interaction, an optional floating companion, and permission-controlled phone actions. The repository is still named `ZOI`, but the product name shown to users is Jane.

## Android client

- Kotlin and Jetpack Compose provide the application interface.
- Firebase Authentication supports guest and registered accounts.
- Cloud Firestore stores user-scoped conversation history.
- Firebase App Check is initialized in the Android application. Production enforcement remains a deployment step and must not be enabled until the new Firebase Android app registration and signing fingerprints are correct.
- Android intents handle app launching, alarms, timers, contacts, SMS/email/WhatsApp drafts, calendar event editors, and document selection.
- The default assistant entry point is the exported `MainActivity` handling `android.intent.action.ASSIST`. It starts Jane's voice-input flow. The incomplete custom `VoiceInteractionService` implementation has been removed.
- The optional wake-word service uses sherpa-onnx locally for keyword spotting. The microphone stream for keyword spotting is processed on-device. Speech recognition and subsequent assistant requests use the configured Android speech-recognition provider and Jane Core.
- The floating robot is an optional user-controlled foreground service.
- Sentry captures technical crash/error diagnostics with user content and default PII disabled.

## Backend

- FastAPI runs on Render at the configured Jane Core service URL.
- OpenRouter provides model access and mode-based routing for Chat, Write, Code, Research, and Think.
- Edge TTS provides speech audio.
- Firebase Admin verifies Firebase Authentication tokens and, when configured, App Check tokens.
- Redis can provide shared rate limiting. Without `REDIS_URL`, the backend falls back to process-local rate limiting, which is not suitable for horizontally scaled production traffic.
- Sentry captures privacy-filtered backend diagnostics.

## Trust boundaries

1. The Android app authenticates the user with Firebase Authentication.
2. The backend validates the Firebase ID token before serving protected chat operations.
3. App Check provides an additional app/device attestation signal. It is not a replacement for user authentication and does not override Google Play Protect.
4. The backend proposes device actions. Android validates and executes supported actions locally.
5. Sensitive actions remain user-mediated. Jane opens native confirmation surfaces and must not claim that a draft, event, alarm, or message was saved/sent until the user or operating system confirms it.
6. Firestore rules isolate user documents by authenticated UID.

## Current limitations and release gates

- Wake-word detection is experimental and must be proven on the target Infinix device. A successful CI build does not prove microphone capture or acoustic detection.
- The `ACTION_ASSIST` activity entry point must be tested on the target device and in Android's Default digital assistant settings.
- The canonical package ID is `com.chronodisrup.zoi`. The checked-in Google Services file is only a temporary package-selector alignment until the new Firebase Android app registration file is downloaded and installed.
- Release signing, Firebase OAuth registration, App Check registration/enforcement, Firestore enforcement, production rate limiting, privacy policy, store disclosures, and multi-device testing remain release gates.
- Device actions that open an Android editor or composer require the user to finish the operation. Opening the editor is not equivalent to saving or sending.

## Engineering rules

- Keep device actions in deterministic Android code, not arbitrary model-generated commands.
- Validate model action arguments before invoking Android APIs.
- Prefer narrow Android package visibility declarations over `QUERY_ALL_PACKAGES`.
- Do not log prompts, conversation text, notification contents, or personal identifiers to monitoring systems.
- Add regression tests for pure parsing, validation, and routing logic where possible.
- Treat real-device tests as required for permissions, audio, OEM background behavior, and external-app handoffs.
