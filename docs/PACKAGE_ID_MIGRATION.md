# Android package identity migration

Jane's canonical Android application ID is:

`com.chronodisrup.zoi`

The previous in-repository value was `com.chronodisrupt.zoi` (with an extra `t`).

## Repository changes already applied

- Gradle namespace and application ID use the canonical package.
- Kotlin source packages and source directory use the canonical package.
- Manifest component names and the ACTION_ASSIST activity entry point resolve against the canonical package.
- Audiomack is explicitly declared in Android package visibility queries.
- The checked-in `google-services.json` package selector has been changed so the Android build can resolve a client while this migration is in progress.

## Required Firebase and Google configuration before testing account features

The checked-in Google Services file has only had its package selector aligned for build configuration. It still contains the Firebase Android app ID and Android OAuth client created for the old package. Changing the package selector in JSON does not recreate those registrations.

1. In Firebase Console, add a new Android app with package name `com.chronodisrup.zoi`.
2. Register the SHA-1 and SHA-256 fingerprints for the permanent release signing certificate. Also register the debug certificate used for local/debug testing if needed.
3. Download the new `google-services.json` and replace `zoi-android/app/google-services.json` in GitHub. Do not manually edit the Firebase app ID or OAuth client identifiers.
4. In Google Cloud/Firebase authentication configuration, verify that the Android OAuth client uses the new package and the correct signing SHA-1. Keep the existing web OAuth client used by the backend/admin flow if it is still the intended client.
5. Register the new Firebase Android app with App Check / Play Integrity. Update the backend `FIREBASE_APP_ID` to the new Android app ID only after the new client can obtain and verify tokens.
6. Confirm Firestore and Authentication work with a fresh install before enabling custom-backend App Check enforcement.
7. Update the Play Console app identity only if the old package has not already been published. A published Play app cannot change its application ID.

## Installation consequence

Android treats the corrected application ID as a different app identity. An APK built with the corrected ID will not install as an in-place update over an installation using the old ID. Remove the old test build before installing the new one. User data held under the old local app installation may not transfer automatically.

Do not treat the currently edited `google-services.json` as final production configuration. It is a temporary build-alignment step until Firebase provides the new file.
