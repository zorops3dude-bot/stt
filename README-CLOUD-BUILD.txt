ABYSS - BUILD WITHOUT ANDROID STUDIO

This project includes a GitHub Actions workflow at .github/workflows/build-apk.yml.

To build the APK in GitHub's cloud:
1. Create/sign in to a GitHub account.
2. Create a new repository (for example: abyss-android).
3. Upload the CONTENTS of this Abyss folder to the repository (the .github folder must be included).
4. Open the repository's Actions tab.
5. Select "Build Abyss APK" and click "Run workflow" (or wait for the first push build).
6. When the run finishes successfully, open it and download the "Abyss-APK" artifact.
7. Extract the downloaded artifact. It contains app-debug.apk. Transfer it to your Android phone and install it.

This is a debug APK for initial testing, not a Play Store release. Android may ask you to allow installation from that source.

The current app is still a starter interface. Website catalogue importing, in-app video playback, and Google Cast are not yet implemented. Sources must permit catalogue access/playback; this project does not bypass DRM, logins, paywalls, or site restrictions.
