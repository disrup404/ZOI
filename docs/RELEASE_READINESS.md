# Jane Release Readiness

This document tracks release preparation, separate from the functional test checklist.

## Backend and Firebase configuration

- [ ] Set `OPENROUTER_API_KEY` in Render.
- [ ] Confirm `FIREBASE_PROJECT_ID=jane-a599a`.
- [ ] Register a Firebase Web app and set `FIREBASE_WEB_API_KEY` in Render.
- [ ] Set `FIREBASE_SERVICE_ACCOUNT_JSON` in Render using a private service-account JSON. Never commit it.
- [ ] Enable Email/Password and Anonymous sign-in in Firebase Authentication.
- [ ] Publish and verify the Firestore rules in `firestore.rules`.
- [ ] Grant the first administrator custom claim using `zoi-backend/scripts/set_admin_claim.py`.
- [ ] Open `/admin/` over HTTPS and verify that the dashboard can list and disable/enable accounts.
- [ ] Configure `REDIS_URL` for shared rate limiting before public multi-instance traffic; the process-local fallback is for development or a single-process preview.
- [ ] Register the Android app with Firebase App Check / Play Integrity, configure the release signing SHA-256, set `FIREBASE_APP_ID` and `FIREBASE_SERVICE_ACCOUNT_JSON`, verify debug and release client tokens, then set `FIREBASE_APP_CHECK_REQUIRED=true` in Render before wider public traffic.
- [ ] After App Check metrics show valid traffic, enable Firebase App Check enforcement for Cloud Firestore because the Android client writes conversation data directly.

## Android release package

- [ ] Create and securely back up a persistent release signing keystore.
- [ ] Add these GitHub Actions repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`.
- [x] CI now signs a device-testing APK with the temporary debug certificate when the persistent keystore is absent, verifies the APK signature, and publishes it as `jane-testing-apk`. This certificate is not stable across CI runs, so this artifact is for fresh-install testing only and cannot be relied on for future in-place updates.
- [x] CI no longer publishes an unsigned APK under the release artifact name or publishes an AAB unless the persistent release keystore is configured.
- [ ] Never commit the keystore or passwords. Production/release APKs and AABs require all four persistent signing secrets.
- [x] Set the app target SDK to Android 16 / API 36, the current Google Play requirement for new apps and updates from 31 August 2026.
- [ ] Test Android 16 edge-to-edge layout, keyboard, system bars, overlays, and foreground-service behavior on a real Android 16 device.
- [x] Set the canonical Android package name to `com.chronodisrup.zoi` in Gradle, Kotlin source packages, manifest component references, the ACTION_ASSIST activity entry point, and the checked-in Google Services package selector. The Firebase Android app registration and OAuth Android client still need to be recreated/updated for this package and the permanent signing certificate; replace `google-services.json` with the newly downloaded file before release.
- [ ] Build and install a signed release APK, and validate the signed Android App Bundle (AAB) intended for Play Console, not only the debug artifact.
- [ ] Verify the release build on multiple Android versions and at least one low-memory device.
- [ ] Confirm wake-word and overlay foreground-service declarations comply with current Android and Play policies.
- [ ] Review every permission and provide clear in-app explanations for microphone, overlay, notification access, screen capture, and file access.

## Privacy, support, and store listing

- [ ] Publish a final privacy policy at a stable public URL. The draft in `docs/PRIVACY_POLICY_DRAFT.md` requires review and a real contact address.
- [ ] Add a real support contact and publish clear instructions for the in-app registered-account and guest-data deletion controls.
- [ ] Verify both deletion flows on a device, including Firestore conversation/profile cleanup and local cache reset.
- [ ] Complete Google Play Data safety declarations based on actual SDK behavior and provider contracts.
- [ ] Confirm the minimum age and child-safety requirements.
- [ ] Prepare screenshots, app description, feature graphic, and store listing.
- [ ] Review OpenRouter, Firebase, Render, and Edge TTS terms, pricing, retention, and service limits.
- [ ] Set up production monitoring, error alerts, backups, and an incident-response contact.
- [ ] Confirm the Render free-tier sleep/availability behavior is acceptable or select a production plan.

## Release decision

Do not call Jane production-ready until the configuration items above are complete, a signed release build has passed the full device test checklist, and the privacy/store disclosures have been reviewed.
