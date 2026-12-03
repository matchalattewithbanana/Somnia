# Somnia

Privacy-first automatic sleep logging for Android.

Somnia estimates sleep using the Google Play services Sleep API. It stores records on-device, requires no account, and does not claim to measure sleep stages.

## Build
Open in Android Studio with JDK 17, Android SDK 35 and Gradle 8.11.1. With Gradle installed, run:
```sh
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```
A manually triggered GitHub Actions verification workflow is also provided. No release is published.

## Current scope
Opt-in automatic session logging, local persistence, exact-event deduplication, registration recovery after reboot, and a basic history UI. Google Play services is required. Sleep estimates may arrive hours after waking; no live or nap detection is claimed yet.

See [roadmap](docs/roadmap.md) and [privacy](docs/privacy.md).
