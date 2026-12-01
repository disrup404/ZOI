# Jane

Jane is an Android AI assistant backed by a Python FastAPI service.

## Repository layout

- `zoi-android/`: Kotlin Android application.
- `zoi-backend/`: FastAPI service for chat, model routing and speech generation.
- `docs/`: architecture and implementation notes.

## Backend deployment

The backend is configured for Render using `render.yaml`.

Required environment variable:

- `OPENROUTER_API_KEY`: API key used by Jane Core for chat completions.

Optional environment variables:

- `OPENROUTER_MODEL`: fallback model for all modes. Defaults to `openrouter/auto`.
- `OPENROUTER_CHAT_MODEL`, `OPENROUTER_WRITE_MODEL`, `OPENROUTER_CODE_MODEL`, `OPENROUTER_RESEARCH_MODEL`, `OPENROUTER_THINK_MODEL`: per-mode overrides.
- `EDGE_TTS_VOICE`: Microsoft Edge Read Aloud voice. Defaults to `en-US-AriaNeural`.

Speech generation uses the community `edge-tts` Python package to access Microsoft's online Edge Read Aloud service. It does not require an API key, but it does require internet access and is not an official Azure Speech API.

## Android build

The GitHub Actions workflow builds the debug APK and uploads it as an artifact. Backend changes also run dependency, import and Python syntax checks.

## Security note

The current mobile client calls the hosted backend directly. Before public release, add proper user authentication and server-side abuse controls. Do not treat a secret embedded in the APK as a secure credential.
