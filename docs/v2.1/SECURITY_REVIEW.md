# v2.1 security & privacy review

| Requirement | How v2.1 meets it |
|---|---|
| Non-destructive launcher | Uses only public launcher APIs; never removes or modifies other apps; Nothing Launcher stays installed. |
| No root / Shizuku / mandatory accessibility / system modification | None used or requested. |
| No authentication bypass | Companion clock uses `showWhenLocked` only, never `requestDismissKeyguard`, no PIN/fingerprint imitation; finishes on touch or when stopped. Private folder uses the platform BiometricPrompt and refuses to unlock without a secure screen lock. |
| No photo collection / upload | Photo Picker or explicit share only; private downsampled copies in app storage; no INTERNET permission. |
| No ads / hidden analytics / unnecessary internet | No SDKs for either; no INTERNET permission in the manifest. |
| Progressive permissions | Every special access is requested from the feature that needs it and is optional; denial paths verified on emulator (restricted toggle opens Android settings, state unchanged; revoked notification access empties the dashboard). |
| Notification privacy | Contents in memory only; OTPs and financial text replaced before display; never logged (verified via logcat), never in backups (unit-tested); lock-screen privacy untouched. |
| Honest system state | Tiles display only Android-reported state (unit + emulator verified). |
| Emergency access & notifications preserved | Ultra keeps the emergency dialer; Android shade untouched; Crimson never intercepts or auto-dismisses notifications (critical items excluded from clear-all). |
| Safe configuration recovery | Versioned JSON with typed upgrades; invalid/newer files rejected on import; reset to defaults available. |
| Return to original launcher | Default-home switch documented in-app and in docs; separate app ids. |
| Secrets | No `.env`, keystores or credentials in this branch; `.gitignore` covers them; CI keystore from secret/cache only; the `.env` tracked on `main` was not opened (rotate + purge before going public). |
| Glyph SDK licensing | See COMMERCIAL_READINESS.md. |
| Exported components | MainActivity (home; accepts only Crimson panel names), SharePhotoActivity (image share), QS tiles and dream service (system-permission protected), notification listener (BIND permission). Companion clock activity is not exported. |
