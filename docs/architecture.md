# Architecture

Status: proposed target, not implemented.

## Principles

Somnia is a local-first Android sleep estimator, not a medical instrument. Keep SQLite as the device's source of truth, with Room for schema validation, migrations, transactions and reactive queries. No server or account is necessary. Avoid a multi-module Gradle architecture until there is a concrete build or ownership reason.

## Ownership

- tracking/platform: Android permissions, Sleep API registration, callback decoding and platform recovery.
- tracking/domain: pure Kotlin sleep inference and reconciliation, independent of Android and persistence.
- data: durable observations, canonical sessions, user edits, migrations and queries.
- ui: screen state and user commands; no direct database or preference access.

A repository owns the atomic ingestion and reconciliation contract, not just DAO forwarding. The UI observes immutable state. The subscription controller is the single owner of registration state; user intent is distinct from provider acknowledgment and observed delivery.

## Data contracts

Use UTC epoch milliseconds for boundaries and record local zone context for display. Sleep interval semantics are half-open [start,end). Preserve source quality, provenance, and gaps; never claim an interval proves physiological sleep. Raw observations are immutable and deduplicated by a stable source-specific fingerprint; store reception time separately from event time. A no-detection event is diagnostic evidence, not a zero-duration sleep record.

Recommended tables (proposed):
- observations: stable key, source, event kind, event time, arrival time, validated payload and quality.
- sleep_sessions: stable ID, start/end, source, quality, lifecycle and revision.
- session_overrides: manual correction or deletion linked to stable session ID.
- tracking_state: desired state, last provider acknowledgment, latest delivery and failure reason.

Index session end time for descending history; index observation source and event time for bounded reconciliation windows. Verify query plans and avoid redundant indexes. Raw retention must be bounded, documented, and configurable only if needed. Never delete canonical history as a side effect of pruning raw evidence.

## Ingestion

Validate and normalize incoming provider data. In a single transaction insert the observation idempotently, update affected canonical sessions and relevant diagnostics. Acknowledge completion only after commit. Preserve ambiguous overlaps as evidence and surface a conflict; do not blindly union or silently discard. Manual corrections outrank inferred revisions. A replay of identical evidence must not inflate duration or resurrect user-deleted sessions.

## Recovery

Use serialized subscription operations and durable desired state; retry transient failures with bounded backoff. Reconcile on eligible startup and reboot; permission denial and missing Play services are explicit states. A successful subscription is not proof of recent delivery. Force-stop, device power restrictions and missing sensor data are limitations, not events to fabricate around.

## Verification

Test duplicate/reordered delivery, overlaps, clock changes, interrupted transactions, permission changes, enable/disable races, migration from v1, process recreation and missing Play services. Separate unit, database instrumentation and real-device tests. Measure detection error and battery before promising accuracy.

## Documentation

See [roadmap](roadmap.md), [privacy](privacy.md), and [initial audit](audit.md).
