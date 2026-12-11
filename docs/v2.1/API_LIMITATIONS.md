# Android API limitations that shape v2.1

- **Wi-Fi, Bluetooth, mobile data, airplane mode, hotspot, NFC, location, battery saver**: apps targeting
  Android 10+ cannot toggle these. Crimson tiles show Android's real state and open the system panel or
  settings page; they never show a successful toggle that did not happen. Hotspot state has no public read
  API, so its tile always says "OPEN SETTINGS".
- **Brightness / auto-rotate** need the user-granted "Modify system settings" access; without it the slider
  is replaced by an Allow button and the tile opens the grant page.
- **Do Not Disturb** needs "Do Not Disturb access".
- **Android's own Quick Settings shade** cannot be replaced. Crimson adds tiles to it and keeps it intact
  (swipes starting in the status-bar area are left to Android).
- **Lock screen**: Android lets apps set only the lock wallpaper. Crimson cannot change the system lock
  clock, PIN/fingerprint UI, emergency call button or notification privacy. The companion clock is an
  ordinary activity allowed over the keyguard; it does not unlock anything and is labelled experimental.
- **Global overlay Control Centre**: omitted. A system-wide pull-down would need `SYSTEM_ALERT_WINDOW` or an
  accessibility service and would risk drawing over authentication, payment and permission screens, so it
  is not built (see Known issues).
- **Usage statistics** require the special Usage access grant; without it Crimson uses its own launch counts.
- **Private folder** hides apps inside Crimson only; the apps remain visible in Android Settings, the share
  sheet and other launchers. It is not a system-level app lock.
- **Notifications**: actions and direct reply use the PendingIntents/RemoteInputs the posting app provides;
  apps that omit them cannot be replied to from Crimson.
- **Charging**: time-to-full comes from `BatteryManager.computeChargeTimeRemaining` and is absent when Android
  has no estimate. Battery history is what Crimson observed while visible (no background sampling).
- **Screen saver** scheduling (when charging/docked) is controlled by Android settings, not Crimson.
- **Subject-aware clock placement** is a local heuristic (calmest band of the photo), not subject recognition.
