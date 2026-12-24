# LAHIKA — Edge AI

LAHIKA is a lightweight Android application project focused on private, on-device AI.

## Current build

- Native Android application using Kotlin.
- Jetpack Compose user interface.
- Minimum Android version: Android 8.0 (API 26).
- Application ID: `site.taagc.lahika`.
- Dark navy interface with gold accents.
- Initial chat UI is in place.

## Current limitation

The chat interface is a foundation only. A local language model and inference runtime have not yet been integrated, so the app does not generate AI answers yet. The next implementation stage will add an on-device inference engine and model management.

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 35 installed, then sync Gradle and run the `app` configuration.

A GitHub Actions workflow builds the debug APK on pushes and pull requests.
