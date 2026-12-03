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

Speech generation uses the community `edge-tts` Python package to access Microsoft's online Edge Read Aloud service. It does not require an API key, but it does require internet access and is not an official Azure Speech API.

## Authentication and security

- Firebase Authentication supports anonymous guest sessions and email/password accounts.
- Firestore stores account profiles and cloud conversations under each user's UID.
- Chat and speech endpoints require a verified Firebase ID token.
- Chat and speech requests are rate-limited per account.
- The administrator dashboard at `/admin/` requires a server-managed Firebase custom claim and Firebase Admin credentials.
- Account deletion reauthenticates the user, deletes cloud conversations and profile data, deletes the Firebase Authentication account, and starts a new guest session.

Never commit OpenRouter keys, Firebase service-account credentials, keystores, or signing passwords.

## Android build

GitHub Actions builds the debug APK, release APK, and Android App Bundle (AAB). Release outputs are unsigned unless all four protected signing secrets are configured. Only a signed release build is suitable for distribution.

## Documentation

- [Administrator dashboard setup](docs/ADMIN_SETUP.md)
- [Full device and release testing checklist](docs/TESTING_CHECKLIST.md)
- [Release readiness](docs/RELEASE_READINESS.md)
- [Privacy policy draft](docs/PRIVACY_POLICY_DRAFT.md)

The privacy policy is a draft and must be reviewed, completed with a real support contact, and published before public release.
