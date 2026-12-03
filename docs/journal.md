# Journal and corrections (alpha.4)

The Room v3 migration adds manual_sessions and suppressed_intervals. Previous evidence is preserved. Manual records have UUIDs, provenance (manual, corrected, accepted), and half-open UTC intervals. The UI displays local time; ambiguous or nonexistent local times are rejected by the text editor. The editor uses minute precision.

Add, edit, remove, accept and dismiss are transactional commands. Edit/remove and candidate review require an exact current projection match to reject stale UI actions. Manual records cannot overlap other manual records. Manual intervals override entire overlapping automatic estimates; no automatic clipping or merging is performed. Removing/dismissing an interval stores a suppression that also hides later overlapping provider estimates, even if boundaries change. Entire estimates are hidden rather than shortened; a neighboring estimate that overlaps the suppression can therefore disappear. This conservative policy avoids invented sleep and repeat entries but may undercount. Manually adding a record can restore sleep within a suppressed range.

The journal and review queue are derived together from a transactional snapshot. User records are durable even after classification retention expires. Removing an entry is not physical erasure of underlying provider data; full erasure, undo/suppression management, import/export and merge/split remain planned. There is no adaptive model training yet.

Tests cover manual precedence, replay, adjacency and candidate dismissal. A standalone Kotlin harness compiled local copies of the domain source and passed six targeted checks plus 1,000 randomized scenarios (three assertions per scenario). This does not verify the Android or Room integration. Android migration and transaction tests are written but not yet run.

See [privacy](privacy.md), [inference](inference.md) and [roadmap](roadmap.md).
