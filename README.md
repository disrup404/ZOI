# Jane

Jane is an Android AI assistant backed by a Python FastAPI service.

## Repository layout

- `zoi-android/`: Kotlin Android application.
- `zoi-backend/`: FastAPI service for chat, model routing, speech generation, and protected administrator APIs.
- `docs/`: architecture, privacy draft, administrator setup, and release-readiness notes.

## Backend deployment

The backend is configured for Render using `render.yaml`.

Required for normal chat operation:
- `OPENROUTER_API_KEY`: API key used by Jane Core for chat completions.
- `FIREBASE_PROJECT_ID`: Firebase project ID (`jane-a599a`), defaults to this value in the backend.

Required to enable the administrator dashboard and account-management controls:
- `FIREBASE_WEB_API_KEY`: Firebase Web app API key used by administrator sign-in.
- `FIREBASE_SERVICE_ACCOUNT_JSON`: private service-account JSON used by Firebase Admin account-management endpoints.

Optional environment variables:
- `OPENROUTER_MODEL`: fallback model for all modes. Defaults to `openrouter/auto`.
- `OPENROUTER_CHAT_MODEL`, `OPENROUTER_WRITE_MODEL`, `OPENROUTER_CODE_MODEL`, `OPENROUTER_RESEARCH_MODEL`, `OPENROUTER_THINK_MODEL`: per-mode overrides.
- `EDGE_TTS_VOICE`: Microsoft Edge Read Aloud voice. Defaults to `en-US-AriaNeural`.
- `REDIS_URL`: shared rate-limit storage for multi-instance production. Without it, rate limits are process-local.
- `SENTRY_DSN` and `SENTRY_ENVIRONMENT`: optional privacy-filtered backend error monitoring.
- `FIREBASE_APP_ID` and `FIREBASE_APP_CHECK_REQUIRED`: App Check verification configuration. Keep enforcement disabled until the corrected Android app is registered and valid tokens are confirmed.

Speech generation uses the community `edge-tts` Python package to access Microsoft's online Edge Read Aloud service. It does not require an API key, but it does require internet access and is not an official Azure Speech API.

## Authentication and security

- Firebase Authentication supports anonymous guest sessions and email/password accounts.
- Firestore stores account profiles and cloud conversations under each user's UID.
- Chat and speech endpoints require a verified Firebase ID token.
- Chat and speech requests are rate-limited per account.
- The administrator dashboard at `/admin/` requires a server-managed Firebase custom claim and Firebase Admin credentials.
- Account deletion reauthenticates the user, deletes cloud conversations and profile data, deletes the Firebase Authentication account, and starts a new guest session.

Never commit OpenRouter keys, Firebase service-account credentials, keystores, or signing passwords.

## Android identity and build

- Canonical application ID: `com.chronodisrup.zoi`.
- Jane's default-assistant entry point is `MainActivity` handling Android's `ACTION_ASSIST` intent. It opens the voice-input flow.
- The optional wake keyword is `Jane`, including natural phrases such as “Hey Jane” or “Jane, open WhatsApp”. Keyword spotting runs locally through sherpa-onnx, but microphone and detection reliability still require physical-device testing.
- GitHub Actions verifies the package identity and builds the debug and release APK variants.
- Without the persistent release keystore, CI publishes a temporary-debug-signed `jane-testing-apk` for fresh-install testing only. It cannot be used for in-place upgrades or Play distribution.
- With all four persistent signing secrets configured, CI publishes the signed release APK and AAB. Only those persistent-key artifacts are suitable for release.
- The checked-in Google Services file is not the final Firebase configuration for the corrected package. Follow [the package migration guide](docs/PACKAGE_ID_MIGRATION.md) and replace it with the file downloaded for the new Firebase Android app before testing Auth, Google sign-in, and App Check.

## Documentation

- [Administrator dashboard setup](docs/ADMIN_SETUP.md)
- [Full device and release testing checklist](docs/TESTING_CHECKLIST.md)
- [Release readiness](docs/RELEASE_READINESS.md)
- [Android package migration](docs/PACKAGE_ID_MIGRATION.md)
- [Wake-word integration](docs/WAKE_WORD.md)
- [Privacy policy draft](docs/PRIVACY_POLICY_DRAFT.md)

The privacy policy is a draft and must be reviewed, completed with a real support contact, and published before public release.
