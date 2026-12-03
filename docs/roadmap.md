# Roadmap

## Phase 1 — Reliability
- [x] Opt-in Sleep API registration and local history implementation
- [x] Basic validation, exact-event deduplication and overlap rejection
- [x] Reboot/app-update registration attempt and basic diagnostics
- [ ] Compile, lint and execute unit tests
- [x] Implement Room migration and transactional event ingestion
- [ ] Verify exported schema, Gradle wrapper and CI
- [ ] Test process death, reboot, permission revocation, force-stop, no Play services and OEM power restrictions
- [x] Implement serialized subscription operations, retry and delivery diagnostics
- [ ] Validate recovery and permission changes on device
- [x] Retain and deterministically select non-overlapping estimates
- [ ] Validate conflict policy against real data; implement manual resolution
- [x] Implement manual entry, editing, removal from journal and candidate review
- [ ] Verify v3 migration and replay protection on Android
- [x] Implement JSON journal backup/restore, CSV export and logical full-history reset
- [ ] Verify v5 migration, file picker and reset replay protection on Android
- [ ] Add suppression management, per-record erasure, merge/split and complete archive backup

## Phase 2 — Experience
- [x] Add calendar-day statistics, configurable goals and observed schedule summaries
- [ ] Add heatmaps, richer charts and Material 3 Expressive navigation
- [ ] Add widgets, appearance customization and Health Connect.

## Phase 3 — Detection
- [x] Retain classification samples with ingestion-time pruning
- [x] Add conservative candidate inference and separate review projection
- [x] Write inference regression tests; standalone Kotlin harness passed
- [ ] Validate Android integration and real-world nap/false-positive performance
- [x] Implement persistent acceptance, correction and dismissal
- [x] Add descriptive sleep-pattern summaries from recorded main episodes
- [ ] Add adaptive detector calibration and richer phone-use evidence
- [x] Implement opt-in phone-only inactivity suggestions using Android usage events
- [ ] Verify v4 migration, usage permission, scheduling and real-world false positives
- [ ] Never infer REM/deep sleep from phone inactivity.

## Phase 4 — Validation
Compare estimated times against voluntary logs on real devices; report errors, gaps and battery usage. No accuracy claims before validation.
