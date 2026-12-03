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
Opt-in automatic session logging, Room persistence, transactional ingestion, conflict-aware history, reactive UI, manual journal corrections and subscription recovery. Google Play services is required for Google-based sleep tracking only; optional phone-only inactivity suggestions use Android Usage Access. Sleep estimates may arrive hours after waking; experimental short-sleep/nap candidates are shown separately and excluded from journal totals; no live or validated nap detection is claimed.

See [data portability](docs/data-portability.md), [statistics](docs/statistics.md), [phone-only tracking](docs/phone-tracking.md), [journal](docs/journal.md), [inference](docs/inference.md), [implementation](docs/implementation.md), [roadmap](docs/roadmap.md) and [privacy](docs/privacy.md).
