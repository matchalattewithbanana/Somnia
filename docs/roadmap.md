# Roadmap

## Phase 1 — Reliability
- [x] Opt-in Sleep API registration and local history implementation
- [x] Basic validation, exact-event deduplication and overlap rejection
- [x] Reboot/app-update registration attempt and basic diagnostics
- [ ] Compile, lint and execute unit tests
- [ ] Add Gradle wrapper, CI verification, Room migrations and durable event ingestion
- [ ] Test process death, reboot, permission revocation, force-stop, no Play services and OEM power restrictions
- [ ] Add subscription retry and better recovery diagnostics
- [ ] Reconcile overlapping revisions instead of rejecting them
- [ ] Add session editing, deletion, and export

## Phase 2 — Experience
Material 3 Expressive, journal, charts, widgets, light/dark personalization, Health Connect.

## Phase 3 — Detection
Persist classification samples with bounded retention, build a tested state machine for naps and irregular schedules, allow manual feedback. Never infer REM/deep sleep from phone inactivity.

## Phase 4 — Validation
Compare estimated times against voluntary logs on real devices; report errors, gaps and battery usage. No accuracy claims before validation.
