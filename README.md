# LAHIKA — Personal Edge AI

LAHIKA is a native Android assistant project built by TAAGC. Its goal is to combine on-device AI, user-authorized phone actions, and social-account integrations.

## Current Android foundation

- Kotlin + Jetpack Compose.
- Application ID: `site.taagc.lahika`.
- Minimum Android version: API 26 (Android 8.0).
- Dark navy and metallic-gold interface.
- GitHub Actions debug APK build workflow.

## Implemented in this stage

- Persistent autonomous-mode preference (enabled by default).
- Initial phone action shortcuts: dialer, SMS composer, camera, Wi-Fi settings and device settings.
- Notification Access settings shortcut and an opt-in Android NotificationListenerService scaffold.
- Social app launcher for WhatsApp, WhatsApp Business, Facebook, Instagram, TikTok, Telegram and X.
- Central action-risk policy: only low-impact actions may be executed without confirmation in autonomous mode.

## Important capability boundaries

This stage does **not** silently place calls, send SMS, read private app databases, publish social posts, or collect social account passwords. Phone shortcuts open Android's own user-facing screens. Notification access requires the user to enable it in Android settings.

The social integration currently launches installed apps. Reading messages, publishing content, and managing accounts require supported official provider APIs, OAuth authorization, and each provider's permissions and policies.

The on-device AI inference runtime is not integrated yet. Therefore the autonomous-mode switch currently stores the user's preference and establishes the product policy; it is not yet a background AI agent that independently plans and executes arbitrary tasks.

## Build

Open the repository in Android Studio with JDK 17 and Android SDK 35 installed, sync Gradle, then run the `app` configuration.

GitHub Actions builds a debug APK on pushes and pull requests. The build must complete successfully before an APK is considered verified.
