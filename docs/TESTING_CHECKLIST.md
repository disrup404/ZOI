# Jane Full Functional Testing Checklist

**Purpose:** Run this checklist on real devices before wider release. CI success proves that code compiles and backend unit tests pass; it does not prove that Android permissions, external apps, audio routing, Firebase project settings, or device actions work on a phone.

Record the device model, Android version, app build/commit, backend URL, and date when testing. Mark each item only after observing the expected result.

## 0. Test setup

- [ ] Install the latest CI debug APK on the Infinix Hot 50i (Android 14).
- [ ] Also test on an Android 16 device or emulator because the app now targets API 36.
- [ ] Confirm Render is deployed from the intended `main` commit and `/health` responds.
- [ ] Publish the current `firestore.rules` to the Firebase project before account deletion tests.
- [ ] Confirm Anonymous and Email/Password providers are enabled in Firebase Authentication.
- [ ] Configure `FIREBASE_WEB_API_KEY` and `FIREBASE_SERVICE_ACCOUNT_JSON` before admin account-management tests.
- [ ] Create a test guest account and a separate registered test account.
- [ ] Use test contacts and test destinations. Do not send messages or place calls to real people without permission.

## 1. Install, onboarding, and interface

- [ ] Install and launch Jane without a crash.
- [ ] Confirm the welcome screen appears on first launch and does not repeat after completion.
- [ ] On a compact display and with enlarged system font/display size, confirm the welcome screen scrolls and its continue button remains reachable.
- [ ] Confirm the profile avatar shows the correct account initial and opens the account/profile screen directly.
- [ ] Confirm the navigation menu button opens the sidebar independently of the profile avatar.
- [ ] Open and close the side navigation drawer.
- [ ] Open the profile/account screen from the avatar and drawer.
- [ ] Press Android system Back from the account screen and confirm it returns to chat without exiting Jane.
- [ ] Start a new chat and confirm the previous conversation remains in history.
- [ ] Open an older conversation and confirm its messages restore correctly.
- [ ] From the empty-chat greeting screen, open each of the three recent conversation cards and confirm the selected history is restored.
- [ ] Confirm all retained conversations (up to the local history limit) are reachable from the drawer.
- [ ] Switch between Chat, Write, Code, Research, and Think modes.
- [ ] Confirm the selected mode is reflected in the next request.
- [ ] Test multiline text input, keyboard appearance, scrolling, and send behavior.
- [ ] Copy an assistant response.
- [ ] Share an assistant response through Android's share sheet.
- [ ] Confirm long conversations remain scrollable and the newest message is reachable.
- [ ] Rotate the device and confirm the layout remains usable.
- [ ] Check status bar, navigation bar, display cutout, and gesture navigation insets on Android 16.
- [ ] Confirm the composer and account form remain visible when the keyboard opens.

## 2. Voice experience and response speed

**Implementation note:** Chat and voice-screen text now update incrementally as model tokens arrive. Device actions are still validated from the final stream event before Android executes them. Speech begins after the final model response, then the audio itself is streamed and long replies are split into sequential chunks. Model-token streaming has not yet been connected directly to TTS, so measure first-token and first-audio latency separately.

- [ ] Grant microphone permission and start voice input from the microphone button.
- [ ] Confirm the dedicated Jane Voice screen opens and shows the listening state.
- [ ] Speak a request and confirm the recognized text is sent to Jane.
- [ ] Confirm the assistant's text begins appearing before the full model response has finished generating.
- [ ] Confirm Jane's spoken response plays in the Voice screen.
- [ ] Confirm the Voice screen stays open after Jane finishes speaking.
- [ ] Press Android system Back while Voice is open; confirm listening is cancelled, playback stops, and chat is shown.
- [ ] Press the Voice screen back and close controls while listening; confirm the unfinished utterance is discarded rather than submitted.
- [ ] On a compact display and with enlarged font/display settings, confirm voice controls stay visible while conversation content can scroll.
- [ ] Use TalkBack to confirm the voice status, start/stop microphone, close, switch-to-text, navigation, profile and message-composer controls have meaningful spoken labels.
- [ ] On the account screen, confirm the password eye control toggles visibility and announces Show password / Hide password.
- [ ] Tap the microphone while Jane is speaking and confirm playback stops immediately.
- [ ] Tap the microphone while listening and confirm listening cancels without submitting a partial utterance.
- [ ] Start voice input again after cancellation and confirm the microphone can be reacquired.
- [ ] Switch from Voice to text and confirm the pending request is cancelled safely.
- [ ] Interrupt during TTS network startup and confirm the in-flight audio HTTP call is cancelled, not left waiting for the read timeout.
- [ ] Switch to another saved chat while a response is streaming; confirm the partial reply disappears and no tokens leak into the newly opened chat.
- [ ] Close the Voice screen and confirm microphone/listening resources are released.
- [ ] Test a short reply and a long reply; confirm speech plays without waiting for one large completed audio file.
- [ ] Test a reply long enough to be split into multiple speech chunks; confirm chunks play in order without overlap or gaps.
- [ ] Test a cold backend start and a warm backend start; record first-response and first-audio latency.
- [ ] Test after the app has been idle for several minutes and confirm microphone-start warmup does not break the request.
- [ ] Test interruption repeatedly during the first, middle, and final speech chunks.
- [ ] Test with network latency and a temporary network loss; confirm a clear error appears and Jane does not claim a response was delivered.
- [ ] Test audio through phone speaker, wired/Bluetooth headphones, and after audio route changes.
- [ ] Confirm no ElevenLabs API dependency is required; Edge TTS remains the configured speech path.

## 3. Wake word, overlay, and default assistant

- [ ] Enable and disable Voice Activation from Jane's settings.
- [ ] Grant microphone/foreground-service permission when requested.
- [ ] Confirm the setting shows Starting while the microphone/model initializes, changes to On only after AudioRecord is recording, and returns to Off with a friendly error if startup fails.
- [ ] Confirm the Sherpa ONNX wake-word listener starts only after the user enables it.
- [ ] Confirm the listener stops when disabled and does not compete with foreground microphone input.
- [ ] Stop wake-word listening from its notification, return to Jane, and confirm the Voice Activation toggle updates to Off.
- [ ] Test wake-word detection with the screen on and after returning from another app.
- [ ] Use wake word to open an app, set an alarm, and set a timer; confirm Clock/app screens open and alarms are not claimed saved before confirmation.
- [ ] Test wake-word phone actions while Jane is backgrounded with overlay permission off; confirm Jane explains Android's launch restriction instead of claiming the action succeeded.
- [ ] Ask a multi-step wake-word request; confirm Jane tells the user to open the app and review the plan rather than executing it silently.
- [ ] Ask wake word to prepare a direct SMS; confirm the SMS composer opens with a draft and does not send automatically.
- [ ] Test the floating robot overlay enable/disable flow.
- [ ] Confirm the overlay can be moved and does not block important Android controls.
- [ ] Confirm disabling the overlay stops its foreground service.
- [ ] Stop the overlay service outside Jane, return to the app, and confirm its toggle reflects the actual service state.
- [ ] Set Jane as the Android default assistant through system settings. The app qualifies through MainActivity's ACTION_ASSIST intent filter and should open the voice-input flow.
- [ ] Invoke Jane through the system assistant gesture/button with Jane closed and already open; confirm ACTION_ASSIST opens or resumes Jane and starts voice input.
- [ ] Confirm microphone permission is requested cleanly on first assistant invocation.
- [ ] Switch the default assistant back to another app and confirm Jane no longer intercepts the assistant gesture.

## 4. Phone actions and confirmations

- [ ] Ask Jane to open a common installed app by name.
- [ ] Ask Jane to set an alarm; verify the alarm appears in Android Clock. The previously confirmed alarm path must remain working.
- [ ] Ask Jane to create a timer and verify the timer appears in the system timer UI.
- [ ] Ask Jane to open contacts and select a test contact.
- [ ] Ask Jane to prepare a phone call and confirm Android's call UI opens without silently placing a call.
- [ ] Ask Jane to prepare an SMS and confirm the native composer opens with the intended recipient and text.
- [ ] Ask Jane to prepare a WhatsApp message and confirm the correct contact/chat is selected with text prefilled.
- [ ] Ask Jane to prepare an email and confirm the mail composer contains the intended recipient, subject, and body.
- [ ] Ask Jane to create a calendar event and confirm the native calendar flow shows the correct details.
- [ ] Ask Jane to open a user-selected file.
- [ ] Ask Jane to read a supported text file and verify the extracted content.
- [ ] Cancel a file picker, then run another contact action; confirm no stale picker state affects the next action.
- [ ] Run a contact action after a WhatsApp/SMS action and confirm the old pending contact state is cleared.
- [ ] Grant notification access and test notification sharing while enabled.
- [ ] Disable notification sharing and confirm notification content is no longer included.
- [ ] Start screen capture through Android's permission prompt and confirm Jane only receives the screen after explicit approval.
- [ ] Deny microphone, notification, file, and screen-capture permissions individually; confirm Jane explains the missing permission without crashing.
- [ ] Test multi-step task plans: review the plan, start each step manually, return to Jane, continue, and stop the remaining steps.
- [ ] Confirm sending messages, saving events, and placing calls still require the relevant Android confirmation or user action.
- [ ] Confirm Jane never reports an action as completed when Android only opened a composer or permission screen.

## 5. Account handling and cloud history

- [ ] Start in guest mode and confirm Jane creates an anonymous Firebase session.
- [ ] Create an email/password account from the guest session and confirm the UID/history is retained.
- [ ] Confirm registration sends an email verification message.
- [ ] Resend the verification email from the account screen.
- [ ] Verify the email externally, return to Jane, and use the refresh-status action.
- [ ] Sign out to a new guest session and confirm the registered account's cloud history remains saved.
- [ ] Sign in to the registered account again and confirm its cloud conversations restore.
- [ ] Sign in to a different account and confirm the previous account's local conversations are not exposed.
- [ ] During account switching, confirm the old account's chat list is not briefly shown and new messages are blocked until local history ownership is resolved.
- [ ] Sign out of the second account and verify the correct guest/account cache is restored.
- [ ] Trigger password reset and confirm Firebase sends the reset email.
- [ ] Enter an incorrect password and confirm sign-in fails without switching account state.
- [ ] Delete a test account using the correct password; confirm reauthentication succeeds.
- [ ] Confirm all Firestore conversation documents and the profile document for that UID are deleted.
- [ ] Confirm the Firebase Authentication account is deleted and Jane starts a new guest session.
- [ ] Confirm local chat caches for the deleted UID are removed and are not restored into the new guest session.
- [ ] Attempt account deletion with an incorrect password; confirm deletion is refused and the account remains.
- [ ] Test account deletion with more than 400 cloud conversations if the account can be populated that far; confirm batched deletion completes.
- [ ] Confirm account deletion still works after the updated Firestore rules are published.

## 6. Backend authentication, limits, and security

- [ ] Send a chat request with a valid Firebase ID token; confirm it succeeds.
- [ ] Send a chat request without an Authorization bearer token; confirm HTTP 401.
- [ ] Send a chat request with an invalid or expired token; confirm HTTP 401.
- [ ] Send speech requests without a token; confirm they are rejected.
- [ ] Confirm the Android chat client automatically attaches the Firebase ID token.
- [ ] With App Check enforcement enabled, confirm chat and speech requests include a valid `X-Firebase-AppCheck` token.
- [ ] Confirm requests with a missing or invalid App Check token are rejected when `FIREBASE_APP_CHECK_REQUIRED=true`.
- [ ] Confirm App Check enforcement remains disabled until debug tokens are registered and the Play Integrity release app has been verified.
- [ ] After enabling Firestore App Check enforcement, verify guest profile creation, conversation saves, conversation loads, and account deletion still work.
- [ ] Confirm streamed TTS audio uses the authenticated OkHttp request and does not place tokens in URLs.
- [ ] Send more than 20 chat requests for one UID inside one minute; confirm HTTP 429 and a Retry-After header.
- [ ] Send more than 60 speech requests for one UID inside one minute; confirm HTTP 429.
- [ ] Confirm limits are isolated per Firebase UID and chat/speech buckets are separate.
- [ ] With Firebase Admin credentials configured, disable a test account and confirm its token is rejected by revocation/disabled-user checking.
- [ ] Confirm an ordinary authenticated user cannot access `/v1/admin/overview` or `/v1/admin/users`.
- [ ] Confirm no OpenRouter key or Firebase service-account private key is embedded in the APK or repository.
- [ ] Review Render logs for token leakage, secrets, or excessive personal data.
- [ ] Confirm backend health remains available after a redeploy and after an idle/cold start.

## 7. Administrator dashboard

- [ ] Register a Firebase Web app and set `FIREBASE_WEB_API_KEY` in Render.
- [ ] Set the private `FIREBASE_SERVICE_ACCOUNT_JSON` environment variable in Render.
- [ ] Grant the admin custom claim to the intended administrator UID using `scripts/set_admin_claim.py`.
- [ ] Sign in at `/admin/` with the administrator email/password.
- [ ] Confirm a normal user without the admin claim is denied.
- [ ] Confirm the overview displays uptime, request metrics, provider status, and configured models.
- [ ] Load the account list and test pagination.
- [ ] Disable a test account and confirm it becomes disabled.
- [ ] Enable the test account and confirm it becomes active.
- [ ] Attempt to disable the current administrator account and confirm the API refuses.
- [ ] Confirm the dashboard never displays private conversation contents.
- [ ] Revoke the admin claim and confirm the next refreshed token no longer grants dashboard access.

## 8. Release package and publication readiness

- [ ] Confirm CI builds the debug APK.
- [ ] Confirm CI builds the release APK.
- [ ] Confirm CI builds the Android App Bundle (AAB).
- [ ] Configure all four GitHub signing secrets and verify CI produces signed release artifacts.
- [ ] Verify the signed AAB in Play Console's internal testing track before public rollout.
- [ ] Confirm target SDK is Android 16 / API 36.
- [ ] Test the signed release build on Android 14 and Android 16.
- [ ] Confirm the app's version code/name are final and increment correctly for future updates.
- [ ] Publish a complete privacy policy with a real support/privacy contact; the repository draft is not sufficient.
- [ ] Complete Play Console Data safety and permission declarations.
- [ ] Confirm the store listing, screenshots, age rating, and support details are complete.
- [ ] Verify App Check enforcement and a shared rate-limit store before wider public traffic.
- [ ] Verify backup, monitoring, incident response, and Render plan/availability are adequate for launch.

## Result record

- Device(s):
- Android version(s):
- App commit:
- Debug/release artifact:
- Backend deployment/commit:
- Tester:
- Date:
- Failed tests and reproduction steps:
