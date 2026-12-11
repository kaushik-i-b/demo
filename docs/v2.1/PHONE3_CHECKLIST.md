# Nothing Phone (3) physical-device checklist (v2.1)

Run on Nothing OS (Android 16/17 build installed on the phone). Record pass/fail + notes.

## Install & safety
- [ ] Install `Crimson-AI-v2.1-dev.apk` over v2.0 dev: settings, dock, pins and widgets kept; swipe-down now opens Control Centre.
- [ ] Settings › Apps › Default apps › Home app: switch to Nothing Launcher and back — both work.
- [ ] Emergency call from the system lock screen works with Crimson as home.
- [ ] Lock-screen notification privacy unchanged (hidden content stays hidden).

## Drawer
- [ ] Categories look right for your installed apps (note any wrong ones → package + expected category).
- [ ] All 6 layouts; fast-scroll; drag an app onto a category header; rename / create / delete / restore.
- [ ] Work profile tab (if a work profile exists); badged icons.
- [ ] Private folder: unlock with fingerprint; locks again after leaving Crimson.
- [ ] Usage access toggle → frequent apps reflect real usage.

## Themes & photos
- [ ] Each of the 10 themes; text readable on light themes; status-bar icons dark on light themes.
- [ ] Pick a photo (Photo Picker), zoom/pan, blur 1–3, dim; set Android home + lock wallpaper.
- [ ] Very large photo (≥ 50 MP) imports without lag spikes or crashes.
- [ ] Multiple photo widgets with different photos.

## Control Centre & notifications
- [ ] Swipe down on home opens Control Centre; status-bar swipe still opens Android's shade.
- [ ] Wi-Fi / Bluetooth / NFC / location / hotspot tiles open Android UI and show the real state afterwards.
- [ ] Torch, DND (after access), auto-rotate & brightness (after access) change and reflect real state.
- [ ] Add "Crimson Control" and "Crimson Clock" tiles to Android Quick Settings; both open correctly.
- [ ] Notification dashboard: WhatsApp reply works; OTP SMS shows "Verification code hidden"; bank SMS masked.
- [ ] Revoke notification access: dashboard empties immediately.

## Lock, charge, edge
- [ ] Lock Studio previews all 8 clocks; lock wallpaper applied.
- [ ] Companion clock (enable → Crimson Clock tile on the lock screen): appears over keyguard, tap returns, phone stays locked.
- [ ] Crimson Charge panel while charging; screen saver selected in Settings › Display › Screen saver.
- [ ] Glyph panel still works (battery toy) with Glyph enabled.
- [ ] Edge from the handle; right/left-handed; starred contacts dial.

## Performance (Performance Lab › V2.1 SUBSYSTEMS + startup/frames)
- [ ] Record cold start, warm start, P95 search, Control Centre open latency, frame P90 at 120 Hz.
- [ ] Overnight standby per `docs/BATTERY_TEST.md` (v2.1 row).
