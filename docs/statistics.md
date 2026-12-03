# Statistics and goals (alpha.6)

The statistics screen is available from the journal. Select 7, 30 or 90 calendar days ending today. Today's result is partial. A personal daily goal (4–12 hours, in 30-minute increments) is stored on-device and defaults to 8 hours; it is a user tracking target, not a medical recommendation.

## Calculation policy

Only current journal entries contribute; unaccepted suggestions and suppressed records do not. Overlaps are defensively unioned so time is never counted twice. An interval crossing local midnight contributes its elapsed time to each respective day. The reporting zone is the current device zone; changing it may redistribute historical totals. The underlying elapsed duration is unchanged. Day boundaries use zone rules and actual elapsed milliseconds, including daylight-saving transitions.

The recorded-day average divides by the number of days with any logged time; missing days are not zero-sleep measurements. Because calendar days are used, a single overnight session can contribute to two recorded days. This is not an average per night or per session. The goal count uses the same calendar-day definition. No clinical sleep deficit or stage estimates are generated.

## Observed schedule

Select the longest complete record lasting at least three hours per local wake date. Shorter episodes are not used for this summary. At least five qualifying records are required. A circular mean handles times near midnight; widely dispersed schedules suppress the typical time. These patterns describe existing records, not a recommended schedule. No detector thresholds are changed by this feature. Past records are interpreted in the current zone; per-session original time zones remain planned.

## Verification

Five JUnit test methods have been added. The local Kotlin compiler executed a standalone harness with a copy of the statistics implementation and matching journal model definitions: 11 targeted assertions and 600 randomized assertions across 300 generated cases passed. Randomized tests compare interval-union totals with an independent minute-coverage bitmap and check permutation invariance. This is not a full Android build or a Room test.

The manually triggered Android verification workflow compiles both the app and instrumentation test APK, runs JVM tests and lint, and archives reports and generated schemas. It does not execute instrumented tests or publish an APK. A successful CI run and a device test remain outstanding.

See [roadmap](roadmap.md) and [journal](journal.md).
