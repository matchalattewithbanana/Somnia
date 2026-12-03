# Privacy (development draft)

Somnia uses Android activity recognition permission to receive estimated sleep segments and classifications from Google Play services. It stores session boundaries, missing-data status, classification samples (confidence, device motion and ambient light), delivery timestamps and detection diagnostics locally. Samples older than 30 days are pruned on new ingestion; segment evidence is retained. It has no account, advertising or custom network client; Google Play services is an external dependency subject to Google's own policies. Android backup is disabled for this prototype. Disabling tracking saves the requested state and schedules subscription removal; a batch already in progress may finish; existing records remain. Clearing app storage or uninstalling deletes local records. Journal removal and dismissal retain raw evidence and persistent suppression intervals to prevent replay; they do not erase the underlying data. Manual records and edits are stored locally. Full-history logical deletion and journal export are implemented; per-record physical erasure remains planned. No microphone, location or contacts permission is requested by Somnia's own manifest. The merged manifest must be audited before release.


## Optional phone activity tracking
With explicit opt-in and Android Usage Access, Somnia queries recent screen activity and startup/shutdown events to derive possible sleep intervals. App names, activity names and content are not retained. Derived inactivity intervals are stored locally and pruned after 30 days during collection. Disabling stops new collection, but does not erase prior suggestions. See [phone-only tracking](phone-tracking.md).


Personal sleep goals are stored locally in app preferences. Statistics and typical sleep times are derived on-device from the current journal; unaccepted candidates are excluded. No statistics are uploaded by Somnia.


## Data portability and reset
JSON and CSV journal exports are unencrypted and written only to a user-selected destination. A chosen cloud-backed file provider may sync them. Clear history removes stored sleep evidence, manual entries, suggestions and diagnostics and persists a time cutoff to reject old automatic evidence. It does not delete exported files, system usage history or provider data, and is not forensic storage sanitization. Tracking settings remain unchanged. See [data portability](data-portability.md).
