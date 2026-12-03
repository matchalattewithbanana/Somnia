# Data portability and history reset (alpha.7)

Somnia exports the current visible journal as versioned JSON or spreadsheet CSV using Android's Storage Access Framework. The user selects the destination; files are not encrypted. A cloud-backed document provider may upload the file if selected. Somnia itself does not upload it.

## JSON backup

The format identifier is somnia-journal, version 1. Records include UTC epoch-millisecond start/end, source label and incomplete-evidence flag. This is a portable **journal snapshot**, not a complete app or raw database backup. Observations, diagnostics, suppressed intervals, device permissions, tracking preferences, goals and original internal IDs are not included. Restore preserves source labels and quality, creates new manual IDs, and does not enable tracking. Maximum input is 8 MiB and 20,000 records; timestamps must be positive, ordered, no longer than 48 hours and not in the future.

Restore is a single transaction. Exact interval matches retain local metadata. Identical duplicate rows in the file are collapsed. Conflicting overlaps in the backup or local journal reject the entire import. A final visibility check rejects records that conflict with retained evidence or previous suppression decisions, rather than silently importing invisible data. Explicit restore may bring back old intervals after a history reset.

CSV uses UTC ISO 8601 timestamps, whole elapsed seconds, source and incomplete flag; CSV import is not implemented.

## Clear history

An explicit confirmation deletes all session evidence, classification samples, phone intervals, manual entries, suppressions and delivery diagnostics in one Room transaction. Schema v5 adds a persisted cutoff at reset time. Subsequent automatic segments and phone intervals beginning before that cutoff, and samples timestamped before it, are ignored. A delayed batch received before or at cutoff is rejected. New post-reset events and diagnostics may appear if tracking remains enabled. This cutoff relies on the device wall clock; clock errors or incorrectly timestamped provider events can affect it. Existing backup files, Android usage history, provider-side information and OS permission settings are outside its scope.

Deletion is logical database deletion, not a guarantee of forensic storage sanitization. Files already exported are not removed. There is no undo for reset; export a journal first if needed.

## Verification

Five JVM JUnit methods and two Android integration methods cover planning, CSV, JSON round trip, restore conflicts and reset replay protection. A local Kotlin harness with the transfer algorithm and equivalent domain model definitions passed eight targeted assertions and 1,000 randomized assertions across 500 merge scenarios. Android JSON codec, Room migrations, file-picker and integration tests are not executed yet. Full Android CI is still pending.
