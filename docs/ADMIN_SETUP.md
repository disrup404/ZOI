# Jane administrator dashboard

The operations dashboard is served by Jane Core at `/admin/`. Sign-in uses Firebase Email/Password authentication. Access is granted only when the Firebase ID token is valid, its email is verified, and the normalized email address appears in the backend's `ADMIN_EMAILS` environment variable.

## 1. Configure Firebase sign-in

1. Open Firebase Console for project `jane-a599a`.
2. In Project settings, add a Web app if the project does not already have one.
3. Copy that Web app's Web API key.
4. In Authentication -> Sign-in method, enable Email/Password.
5. Create a normal Jane account for each administrator and verify its email address.

The Web API key is public Firebase client configuration. It is not an administrator credential. Never put a service-account private key in the dashboard.

## 2. Configure Jane Core on Render

In the Jane Core service's Environment settings, set:

- `FIREBASE_PROJECT_ID=jane-a599a`
- `FIREBASE_WEB_API_KEY=<Firebase Web app API key>`
- `ADMIN_EMAILS=you@example.com`

For multiple administrators, separate verified email addresses with commas:

```text
ADMIN_EMAILS=you@example.com,another-admin@example.com
```

Use the exact email addresses of the Firebase accounts, with no quotes. Matching is case-insensitive and whitespace around entries is ignored. Only verified email addresses on this list are allowed into the dashboard.

Keep the Firebase Admin service-account credential in Render as `FIREBASE_SERVICE_ACCOUNT_JSON`. It is required for listing accounts and disabling/enabling accounts, and enables token-revocation checks. Generate it in Firebase Console -> Project settings -> Service accounts -> Generate new private key. Store it only in Render's secret environment variable. Never commit it to GitHub, upload it to the repository, or paste it into chat.

After saving environment variables, redeploy Jane Core.

## 3. Open the dashboard

Visit `https://zoi-core.onrender.com/admin/` and sign in with one of the verified Firebase accounts listed in `ADMIN_EMAILS`.

If access is denied, check that:
- The email is verified in Firebase Authentication.
- The email is included in Render's `ADMIN_EMAILS` value.
- The Render service has redeployed after the environment variable was changed.

The dashboard provides:
- Backend uptime and provider configuration
- Per-process chat, speech, and administrator request counters
- Current active-account/request counts
- Account email verification and access status
- Account disable/enable controls

The dashboard does not expose users' conversations. Account disable/enable operations are protected by the email allowlist and Firebase Admin SDK.

## Operational notes

- Keep `ADMIN_EMAILS` restricted to trusted operators. Anyone who can access one of those verified Firebase accounts can administer Jane.
- Keep `FIREBASE_SERVICE_ACCOUNT_JSON` private. It grants privileged access to Firebase Authentication.
- Chat, speech, and administrator rate limits use Redis when `REDIS_URL` is configured. Without Redis, rate limits and recent activity metrics are process-local and reset on restart.
- App Check enforcement should remain disabled until the Android app is registered and the installed client is confirmed to send valid App Check tokens. See the deployment checklist before enabling it.
- Disabling an account blocks future Firebase-authenticated API requests after token refresh/revocation checks. It does not erase that user's Firestore data.
