# Family Connect — Android starter

Native Android / Jetpack Compose starter for a private five-member family calling app.

## Current status
- Android project scaffold and initial UI are included.
- Five member slots and voice/video/group-call entry buttons are UI previews only.
- **Real calling is not implemented yet.** The buttons do not place calls.
- Firebase project credentials have not been configured and no tested APK is available yet.

## Build
Open this folder as an Android Studio project, or run `gradle assembleDebug` with JDK 17 and Android SDK 35.

The repository workflow `.github/workflows/family-connect-android.yml` builds the debug APK and uploads it as a GitHub Actions artifact.

## Required next steps
1. Create a Firebase project and register Android package `com.familyconnect.app`.
2. Add `google-services.json` securely and configure Firebase Auth, Firestore and FCM.
3. Enforce the five approved accounts using trusted backend rules; never use open Firestore rules.
4. Implement WebRTC signaling, call state, group-call strategy and incoming-call notifications.
5. Provision TURN with short-lived credentials. Firebase free tier does not include TURN relay; reliable TURN may cost money.
6. Test on five physical Android devices, including background/locked-screen calls and restrictive networks.

Never commit service-account keys or permanent TURN credentials.
