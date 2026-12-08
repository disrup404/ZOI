# Jane Core

FastAPI backend for the Jane Android assistant. It keeps the OpenRouter key on the server and exposes authenticated chat and speech APIs.

## Deploy

Use Render -> New + -> Blueprint and select this repository. Render reads the root `render.yaml`.

Set these environment variables in the Render service:
- `OPENROUTER_API_KEY`
- `FIREBASE_PROJECT_ID` (defaults to `jane-a599a`)
- `FIREBASE_WEB_API_KEY` (Firebase Web app API key, required for dashboard sign-in)
- `FIREBASE_SERVICE_ACCOUNT_JSON` (private service-account JSON, required for admin account listing and account disable/enable)

Optional:
- `OPENROUTER_MODEL` (defaults to `openrouter/auto`)
- `OPENROUTER_CHAT_FALLBACK_MODELS`, `OPENROUTER_WRITE_FALLBACK_MODELS`, `OPENROUTER_CODE_FALLBACK_MODELS`, `OPENROUTER_RESEARCH_FALLBACK_MODELS`, and `OPENROUTER_THINK_FALLBACK_MODELS` (optional comma-separated model IDs, tried in order if the primary model fails)
- `OPENROUTER_FALLBACK_MODELS` (optional shared fallback list used when a mode-specific list is empty)
- `EDGE_TTS_VOICE` (defaults to `en-US-AriaNeural`)

Check `/health` after deployment. It should return status `ok` and indicate whether the AI provider key is configured.

## Administrator dashboard

The dashboard is available at `/admin/`. It uses Firebase Email/Password sign-in and requires the server-managed custom claim `admin: true`. See [ADMIN_SETUP.md](../docs/ADMIN_SETUP.md) for Firebase setup, service-account handling, and the script for granting or revoking the claim.

Administrator account operations require the private Firebase Admin service-account JSON in the backend environment. Never commit that credential to Git or place it in the Android app.

## Security

- Chat and speech endpoints require a valid Firebase Authentication ID token.
- Chat and speech requests are rate-limited per Firebase UID.
- Administrator endpoints require a verified Firebase ID token with the custom `admin` claim.
- Account listing and disable/enable operations use Firebase Admin SDK credentials.
- The rate limiter and operational counters are in memory and reset on process restart. Use a shared store before scaling to multiple backend instances.

Never commit an OpenRouter key, Firebase service-account credential, or other private secret.
