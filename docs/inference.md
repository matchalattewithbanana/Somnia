# Experimental sleep inference (alpha.3)

The inference engine is a pure Kotlin replay of retained Google Sleep API classification samples. It is independent of Google segment generation, but still depends on Google classification delivery. It does not run a continuous sensor service or require additional permissions.

## Current policy

- Sort by event time; identical timestamps use the lowest valid confidence.
- Start a candidate on confidence 80 or above. Establish onset only after at least three consecutive high samples spanning at least 30 minutes.
- Confidence 30 or below begins possible awakening. Two low samples spanning at least five minutes close the candidate at the first low sample. Renewed high confidence cancels a possible awakening.
- A gap over 20 minutes invalidates the current episode; a lack of recent high evidence also invalidates it except while confirming a recent low-confidence transition. An episode exceeding 18 hours is abandoned.
- Only closed episodes appear. Episodes under three hours are labeled possible short sleep / nap, not proven naps.
- Exclude candidates that overlap any provider segment, including incomplete or conflicting segments. Do not merge with journal history or add to sleep totals.

All thresholds are provisional engineering heuristics, not clinically validated values or personalized settings. Phone inactivity can still be mistaken for sleep. There is no REM, deep-sleep, heart-rate, live sleep state, automatic acceptance, or non-Google sensor fallback.

## Data lifecycle

Candidates are derived from the existing Room samples and segments; no new persistent schema is needed. The projection updates as new evidence arrives, including delayed and out-of-order delivery. It may disappear if a provider segment arrives or raw samples are pruned. Raw retention is nominally 30 days and pruning occurs during ingestion. No candidate is written into the canonical journal.

## Verification

Nine JUnit test methods cover the core cases and deterministic replay. A standalone Kotlin harness using a local copy of the committed logic passed ten targeted checks and 100 shuffled replays. Android compilation, integration tests, real-device false-positive rates and battery impact remain unverified.

## Next

Add stable manual session identities and review actions; ensure deletion cannot cause reappearance through replay; test calibration against voluntary sleep diaries; introduce explicit phone-use evidence and a non-Google adapter only after validating its platform and privacy implications.
