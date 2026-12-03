# Reliability implementation (alpha.2)

Room v2 retains the original SQLite sessions table and adds an end-time index, classification samples and latest delivery diagnostics. Samples have a composite deduplication key and are pruned after 30 days during ingestion. Failed detections lack a provider timestamp; only latest receipt is tracked, not a count of distinct failed detections. Segment evidence is retained indefinitely.

The journal projection prefers complete estimates, then longer intervals, then earlier boundaries. Exact matches upgrade quality. Ambiguous overlaps are preserved in storage and counted in the UI; no arbitrary union is generated. This heuristic is not yet validated and does not support manual overrides. All segment rows are observed for now, with indexed sorting and O(n log n) selection.

WorkManager schedules serialized provider registration and removal with exponential backoff (up to six attempts). Desired tracking state is separate from the process-local provider acknowledgment. Reopening the app triggers reconciliation when needed. Registration is not proof of delivery. In-flight batches may complete after opt-out. A force-stopped app may require a manual launch. A stalled provider task may delay subsequent provider operations; a later opt-out nevertheless disables new local ingestion once persisted.

Room migration, reconciliation and idempotence tests are included but not yet executed on Android. Broadcast work is time bounded; Android or the provider may not redeliver an interrupted callback. Future work includes durable ingress under process death, manual editing/deletion, better recovery queue diagnostics, stable session identities, time-zone context and nap detection.

See [architecture](architecture.md) for the broader target and [roadmap](roadmap.md) for outstanding work.
