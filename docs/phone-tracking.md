# Optional phone-only tracking (alpha.5)

Somnia can now create review suggestions without Google Play services using Android UsageStatsManager. This is an optional, independently enabled mode; Google tracking may be left disabled.

The user must explicitly enable phone tracking and grant Usage Access in system settings. The collector examines screen interactive/non-interactive and device startup/shutdown event types only. It does not read or persist package names, activity names, message content, microphone audio, or location. Android's older usage query returns other events as well; these are ignored.

## Collection
WorkManager requests periodic scans approximately every 30 minutes and an opportunistic scan when the app is resumed. Timing is not exact; Android power management, force-stop, revoked access, or missing OS event history can prevent collection. The first scan never queries before the stored opt-in timestamp. A scan reads at most the preceding 48 hours. No service is continuously running. Disable stops new scans, and previously collected suggestions remain available for review. Usage Access can also be revoked in system settings.

Closed screen-off intervals of 1–16 hours are possible sleep suggestions. Missing start/end events, known reboot boundaries and conflicting simultaneous transitions invalidate the affected interval. Missing OS events can still produce false positives. The collector preserves prior evidence on an empty result; a nonempty query replaces the overlapping scan window by start timestamp. Only derived closed intervals are persisted in Room v4; they are pruned after 30 days when new phone evidence is ingested.

## Journal
Phone-only suggestions are clearly labeled and do not count toward recorded sleep unless accepted. Overlapping Google segment or classification evidence, manual records and suppression decisions take precedence. The screen-only method cannot reliably tell sleep apart from studying, being away from a phone, or listening to music. It does not provide sleep stages or live sleep detection.

## Verification
Five JUnit methods and a Room integration test cover the new policy and candidate acceptance. A standalone Kotlin harness using a local copy of the phone inactivity algorithm passed eight targeted assertions plus 100 shuffled-event checks. Android compilation, schema migration execution, permission behavior, actual delivery timing and battery use are not verified.

See [journal](journal.md), [privacy](privacy.md), and [inference](inference.md).
