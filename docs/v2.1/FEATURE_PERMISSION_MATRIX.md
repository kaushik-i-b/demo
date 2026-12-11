# v2.1 feature & permission matrix

Status key: **Verified (emulator)** = exercised by `.github/scripts/device-test.sh` on the Android 14 emulator
in CI · **Unit-tested** = covered by JVM tests · **Needs device** = requires the Phone (3) checklist.

| Feature | Permission / access | Requested when | Status |
|---|---|---|---|
| Smart categorised drawer, 6 layouts, overrides, custom categories | none | — | Verified (emulator) + unit-tested |
| Frequent apps (Crimson launch counts) | none | — | Unit-tested |
| Frequent apps from Android usage | `PACKAGE_USAGE_STATS` (special, user-granted) | Settings › Drawer toggle | Needs device |
| Work-profile tab, badged icons | none (LauncherApps) | — | Needs device with work profile |
| Private folder (Crimson-only hiding) | `USE_BIOMETRIC` | Unlock tap | Refusal without screen lock verified; biometric needs device |
| Themes, tokens, custom themes, import/export | none | — | Verified (emulator) + unit-tested |
| Personal photo backgrounds, photo widgets | Photo Picker (no permission) / share sheet | Pick / share | Share import verified on emulator |
| Android home / lock wallpaper | `SET_WALLPAPER` (normal) | Button tap | Needs device |
| Control Centre state + panels | `ACCESS_WIFI_STATE` (normal) | — | Verified (emulator) |
| Brightness, auto-rotate | `WRITE_SETTINGS` (special) | First use; tile opens the grant page | Verified (emulator, granted via appops) |
| Do Not Disturb | `ACCESS_NOTIFICATION_POLICY` (special) | First DND tap | Needs device |
| Notification dashboard, reply, dismiss | Notification access (special, opt-in) | "Enable notification dashboard" | Verified (emulator) |
| Lock Screen Studio previews | none | — | Verified (emulator) |
| Companion clock over keyguard (experimental) | none (showWhenLocked) | User opens it | Needs device |
| Crimson Charge panel / screen saver | none | Settings › Display › Screen saver | Panel verified; screen saver needs device |
| Crimson Edge (starred contacts) | `READ_CONTACTS` (already used by search) | Only if granted | Verified (emulator) without contacts |
| Commands & typo-tolerant search | none | — | Verified (emulator) + unit-tested |

Still **not** requested: INTERNET, location, phone state, CALL_PHONE, accessibility service,
SYSTEM_ALERT_WINDOW, foreground-service permissions, QUERY_ALL_PACKAGES beyond launcher visibility.
