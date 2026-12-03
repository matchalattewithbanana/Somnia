# Initial engineering audit

Reviewed main at 3272d3c5d86aabfe63502c52311d954ad438898c. Static review only: compilation, lint, runtime behavior and device battery consumption were not verified.

## Release blockers

| Priority | Location | Finding | Acceptance criterion |
| --- | --- | --- | --- |
| P0 | SleepStore.record | Non-identical overlapping intervals are silently dropped; first arrival wins | Preserve source evidence and reconcile deterministically; duplicate and reordered events never double-count |
| P0 | SleepTracking | Concurrent asynchronous enable/disable/recovery operations can acknowledge stale intent | Single owner serializes subscription operations; race tests cover stale completions |
| P0 | SleepReceiver | Only latest classification is retained; no replayable evidence | Persist bounded validated samples and diagnostics transactionally; replay is idempotent |
| P0 | Build | No verified compile, lint, or executed tests | Successful verification workflow and reproducible build instructions |
| P1 | SleepStore | No migration, reactive queries, or end-time index | Room migration preserves v1 data, Flow emits updates, query plan checked |
| P1 | MainActivity | UI owns preferences, data access and registration callbacks | Lifecycle-aware state owner and screen-only rendering |
| P1 | SleepReceiver | Not-detected events ignored; batch writes and diagnostic updates are separate | Persist meaningful status, errors, and committed batch state |
| P1 | BootReceiver | No bounded retry; async work lifetime not explicitly bounded | Recovery is observable and tested with permission revocation and provider failures |
| P1 | Privacy | No individual deletion, clear-history action or export | User controls implemented and tested, no hidden reimport |
| P2 | History | Hard limit of 100 rows | Paginated or range-based history and complete period aggregates |
| P2 | UI | Hardcoded strings, accessibility not tested | Resources and TalkBack/font-scale checks |

## Structural recommendation

Replace shared preference keys and callback coordination with a typed subscription state owner. Keep platform adapters small; put reconciliation policy in a pure domain module and persistence invariants in a cohesive data module. No pass-through use case classes, distributed infrastructure, or premature Gradle module proliferation.

## References

- [Google SleepSegmentEvent](https://developers.google.com/android/reference/com/google/android/gms/location/SleepSegmentEvent)
- [Google ActivityRecognitionClient](https://developers.google.com/android/reference/com/google/android/gms/location/ActivityRecognitionClient)
- [Android Room](https://developer.android.com/training/data-storage/room)

See [architecture](architecture.md) for the proposed design.
