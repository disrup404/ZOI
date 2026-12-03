# Jane Privacy Policy - Draft for Review

**Status:** This is an implementation-based draft, not a publication-ready legal policy. Replace the contact placeholder, confirm all third-party retention terms, and obtain legal review before publishing or submitting Jane to an app store.

**Effective date:** [Insert publication date]

## Information Jane processes

Jane processes information needed to provide its assistant features:

- Account information such as Firebase user ID, email address, display name, and whether the session is anonymous.
- Conversations and messages that the app synchronizes to the user's Firestore account.
- Device actions requested by the user, such as preparing alarms, timers, calendar events, calls, SMS, WhatsApp messages, and email drafts. Jane hands these actions to Android's system interfaces; it does not silently send messages or place calls.
- Voice input transcribed by the Android speech-recognition service. The recognized text is sent to Jane Core when the user submits it.
- Text selected by the user for file reading, and screenshots the user explicitly shares with Jane.
- Recent notification content only when the user enables notification sharing and grants Android notification access.
- The app obtains and sends an app/device attestation token with authenticated chat and speech requests. Jane Core validates that token when App Check enforcement is enabled.
- Technical request information required to operate the backend, including authenticated account identity and short-lived request timestamps used for rate limiting. When Redis is configured, per-account request timestamps are stored in the configured Redis service and expire with the rate-limit window; otherwise they are held in backend memory. Administrator dashboard requests are counted separately for operational security. These records are not a conversation history or a persistent activity profile.

## How information is used

Information is used to answer requests, perform user-approved device actions, maintain account sessions, synchronize conversations, generate speech, protect the backend from excessive requests, and operate administrator account-management functions.

## Service providers

Jane currently relies on:
- Firebase Authentication and Cloud Firestore for account identity and cloud conversation storage.\n- Firebase App Check with Google Play Integrity for app/device attestation when enabled.
- Render to host Jane Core.
- A Redis service may be used for short-lived, shared rate-limit timestamps when configured by the operator.
- OpenRouter to route AI requests to the configured language model.
- Microsoft's Edge Read Aloud service through the Edge TTS library to generate spoken replies.
- The Android device's configured speech-recognition provider for voice transcription.

Information sent to these providers is subject to their own terms and privacy policies. Confirm each provider's current data handling and retention settings before publication.

## Permissions and user choice

- Microphone access is used when the user starts voice input or enables wake-word functionality. When wake-word listening is enabled, Jane's sherpa-onnx keyword model analyzes audio locally on the device to detect the wake phrase; that detection audio is not sent to Jane Core. After a wake phrase is detected, Android's configured speech-recognition provider transcribes the command, and Jane sends the transcript to its backend.
- Notification access is optional and notification content is shared only when the user enables the setting.
- Screen capture requires the Android system's explicit permission flow.
- Files are read only after the user chooses a file through Android's system picker.
- Contacts are selected through Android's contact picker when a contact-based action is requested.
- The floating assistant overlay requires the user's permission and can be disabled in Jane's settings.

## Storage and retention

Conversation history is stored locally on the device and, for the signed-in Firebase account, in that account's Firestore data. Short-lived rate-limit timestamps are stored in Redis when configured and expire with the rate-limit window; otherwise, they are held in backend memory and reset when the process restarts. Operational since-restart counters remain process-local.

When a registered user chooses Delete Account, Jane reauthenticates the user, deletes the user's Firestore conversation documents and profile document, deletes the Firebase Authentication account, and starts a new guest session. Guest users can choose Delete Guest Data to delete the anonymous Firebase account and its cloud conversations and profile. In both cases, local caches associated with the deleted identity are cleared and Jane starts a fresh guest session. Third-party providers may retain information under their own policies.

## Security

Jane requires a valid Firebase Authentication ID token for chat and speech endpoints, applies per-account request limits, and can require Firebase App Check attestation tokens from the registered Android app. Administrator endpoints are restricted to Firebase accounts with a server-managed administrator custom claim. Administrator account operations also require Firebase Admin SDK credentials on the backend.

No internet-connected service can guarantee absolute security. Users should avoid sharing passwords, payment credentials, or other highly sensitive information in conversations.

## Children's privacy

[Confirm the intended minimum age and add the appropriate child-safety and parental-consent terms before publication.]

## Changes and contact

This policy may be updated as Jane's features and providers change.

Privacy contact: **[Insert an official support/privacy email address before publication]**
