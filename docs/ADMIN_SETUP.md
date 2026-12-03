# Jane administrator dashboard

The operations dashboard is served by the Jane backend at `/admin/`. It is protected by a Firebase Authentication ID token carrying the server-managed custom claim `admin: true`; the administrator's email must also be verified.

## 1. Configure Firebase web sign-in

1. Open Firebase Console for project `jane-a599a`.
2. In Project settings, add a Web app if the project does not already have one.
3. Copy that Web app's Web API key.
4. In Authentication -> Sign-in method, make sure Email/Password is enabled.

The Web API key is public Firebase client configuration. It is not an administrator credential. Never put a service-account private key in the dashboard.

## 2. Configure the backend on Render

Set these environment variables on the Jane Core service:

- `FIREBASE_PROJECT_ID=jane-a599a`
- `FIREBASE_WEB_API_KEY=<the Web app API key>`
- `FIREBASE_SERVICE_ACCOUNT_JSON=<the complete service-account JSON on one line>`
- `FIREBASE_APP_ID=<Android Firebase App ID from Project settings -> General -> Your apps>` (required when App Check enforcement is enabled)
- `FIREBASE_APP_CHECK_REQUIRED=false` initially; set to `true` only after registering the Android app and deploying a build that sends valid App Check tokens.
- `REDIS_URL=<private Redis connection URL>` (required for shared rate limiting across multiple backend instances)
- `CORS_ALLOWED_ORIGINS=https://your-trusted-web-origin.example` (optional, comma-separated browser origins; the default permits the Jane backend origin only)

Create the service-account JSON from Firebase Console -> Project settings -> Service accounts -> Generate new private key. Keep the downloaded file private. Do not commit it to Git, upload it to the repository, or paste it into chat. The backend uses it for token-revocation checks, App Check token verification when enabled, and administrator account operations.

After setting the variables, redeploy Jane Core. Keep `FIREBASE_APP_CHECK_REQUIRED=false` until the updated Android build has been installed and App Check tokens are verified in backend logs.

## 3. Configure App Check for the Android client

1. In Firebase Console, open Security -> App Check and register the Android app package `com.chronodisrupt.zoi` with the Play Integrity provider. Copy its Firebase App ID from Project settings -> General -> Your apps.
2. Link the Google Play Console app to the same Google Cloud project and enable the Play Integrity API.
3. Register the SHA-256 fingerprint(s) for the signing certificate used by the installed build. For Play-distributed releases, use the Play App Signing certificate fingerprint; register the debug signing fingerprint separately for debug builds.
4. Debug APKs use Firebase's debug App Check provider. Install a debug build, copy the debug token from Logcat, and register it under the app's App Check debug tokens. Treat that token as a secret and never ship it.
5. Release APKs use Play Integrity. Install the release-signed app through the intended distribution channel and verify that valid App Check tokens reach Jane Core.
6. Only after the updated client is deployed and verified, set `FIREBASE_APP_ID` to that exact Android Firebase App ID and `FIREBASE_APP_CHECK_REQUIRED=true` on Render, then redeploy the backend.

The backend checks App Check tokens on authenticated chat and speech endpoints when enforcement is enabled. After monitoring confirms legitimate traffic is passing, also enable App Check enforcement for Cloud Firestore because Jane syncs conversations directly from the Android client. The admin dashboard uses its separate Firebase admin-claim flow. If enforcement is enabled before the new client and Firebase registrations are ready, chat, wake-word, and speech requests will be rejected.

## 4. Grant the first administrator

Use a trusted computer with Python and the Firebase service-account file. From the `zoi-backend` directory:

```bash
pip install -r requirements.txt
export GOOGLE_APPLICATION_CREDENTIALS="/secure/path/to/firebase-service-account.json"
python scripts/set_admin_claim.py FIREBASE_USER_UID
```

Replace `FIREBASE_USER_UID` with the UID of the account that should administer Jane. Find the UID in Firebase Console -> Authentication -> Users. Do not use an email address in place of the UID.

To revoke administrator access:

```bash
python scripts/set_admin_claim.py FIREBASE_USER_UID --revoke
```

The user must sign out and sign in again after a claim change so Firebase issues a refreshed ID token. The administrator account must have a verified email address before the dashboard accepts its token. The claim script refuses to grant admin access to an account whose email is not verified. App Check enforcement also requires the Android app ID and Firebase Admin service-account credentials; the backend rejects valid tokens issued to a different Firebase app.

## 5. Open the dashboard

Visit `https://YOUR-JANE-BACKEND.onrender.com/admin/`, sign in with the administrator email and password, and load the account list when needed.

The dashboard provides:
- Backend uptime and provider configuration
- Per-process chat, speech, and administrator request counters
- Current active-account/request counts
- Account email verification and access status
- Account disable/enable controls

The dashboard does not expose users' conversations. Account disable/enable operations are protected by both the administrator custom claim and the server-side Firebase Admin SDK.

When `FIREBASE_SERVICE_ACCOUNT_JSON` is configured, the backend also checks Firebase token revocation and disabled-account status on authenticated requests. Without that credential, it falls back to public-certificate ID-token verification, which validates token signature and expiry but cannot immediately detect revocation.

## Operational limitations

- Chat (20/minute), speech (60/minute), and administrator API operations (30/minute) use per-account sliding-window limits. With `REDIS_URL`, enforcement and last-minute dashboard activity metrics are shared across backend instances and survive process restarts. Without it, Jane uses a process-local fallback that resets on restart and is not suitable for multiple instances. The dashboard's since-restart counters remain local to the process serving the dashboard request, so they are operational indicators, not billing records.
- The dashboard is an internal operations tool, not a public user-facing page. Keep the administrator claim restricted to trusted operators and protect the Render service-account environment variable.
- Disabling an account blocks future Firebase-authenticated API requests once its ID token is rejected/expired or refreshed. It does not erase that user's Firestore data.
