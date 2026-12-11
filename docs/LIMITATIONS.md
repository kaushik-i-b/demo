# Known Android & Nothing OS limitations

- A launcher cannot change CPU frequency, kill other apps, read per-app battery use, deep-sleep time,
  system CPU/GPU load or battery health %. Crimson shows none of these.
- Ultra mode only governs Crimson's own work. Use Android battery saver (linked in the app) for system-wide savings.
  Calls, alarms and notifications are unaffected.
- Auto-Ultra thresholds and profile rules are evaluated while Crimson is on screen; Crimson never wakes the
  phone to monitor the battery.
- Third-party widgets may refresh in the background on their own. Some Nothing widgets can only be hosted by
  Nothing Launcher.
- App shortcuts (and WhatsApp chat shortcuts) are only available while Crimson is the default home app.
- WhatsApp: Crimson opens chats by phone number via wa.me; it cannot read WhatsApp contacts or messages.
- ChatGPT has no public "start in voice" intent; Crimson opens the app (or shares text to it) and shows a hint.
- Android's documents access: only folders you pick via the system picker; only file names are indexed.
- Glyph: Glyph Toys are bound by Nothing OS when selected on the Glyph Button carousel. Starting an
  activity from a toy service (Glyph Button → AI) may be blocked. Glyph LEDs are white.
- Glyph SDK licence: non-commercial use only without Nothing's written permission.
- Signing: v2.1 builds are signed with a per-branch CI key unless the `CRIMSON_DEV_KEYSTORE_B64` secret is set
  (see docs/v2.1/MIGRATION_ROLLBACK.md). CI builds use a CI-cached keystore. If the cache expires (≈7 days without builds) a new key is
  generated and you must uninstall before installing the next build. The dev build has its own
  application id (`com.crimson.launcher.dev`), so it never replaces your existing Crimson.
