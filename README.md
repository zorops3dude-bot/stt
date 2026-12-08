# Abyss Android app — starter build

Abyss is a Kotlin + Jetpack Compose Android Studio project. It targets Android 10 (API 29) and newer.

## Open and build
1. Install Android Studio on your Windows PC.
2. Extract this folder.
3. In Android Studio choose **Open** and select the `Abyss` folder (the one containing `settings.gradle.kts`).
4. Allow Gradle to sync and install the Android SDK Platform 35 if prompted.
5. To create an APK, choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
6. Android Studio will show the generated APK location, normally `app/build/outputs/apk/debug/app-debug.apk`.

## Current starter features
- Abyss deep-ocean blue / cyan interface.
- Home screen with featured banner and placeholder poster cards.
- Movies, Series and My List navigation.
- Add Website screen with URL validation and opening saved websites in the browser.
- Portrait and landscape responsive layout.
- Minimum Android API 29 (Android 10).

## Not implemented yet
- Automatic catalogue extraction / metadata and poster import.
- Embedded video playback.
- Google Cast / Android TV playback.
- Persistent storage for saved sources and lists.

Those features require per-site supported integrations and compatible playback endpoints. This starter intentionally does not bypass DRM, logins, paywalls, or site access restrictions. Placeholder cards are design placeholders, not real movie listings.
