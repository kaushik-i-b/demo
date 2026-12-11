# v2.1.1 — what was wrong in v2.1.0 and what changed

## 1. Google Play Protect blocked the WhatsApp-shared APK
**Cause (most likely combination):** a sideloaded, unknown-developer APK that (a) declares a
`NotificationListenerService` (can read every notification), (b) requests contacts, calendar, microphone,
media and usage-stats access, and (c) was signed with a generic Android *debug* certificate
(`CN=Android Debug`) that changed on every CI build. Play Protect's on-device scan treats that profile as
high risk. Crimson does not and will not try to evade Play Protect.

**Fix:**
- Two editions (product flavors). **Lite** (`com.crimson.ai.lite`) removes the notification listener and every
  sensitive permission from the merged manifest; the matching features are hidden with an explanation.
  **Full** (`com.crimson.ai`) keeps optional notification access behind a prominent in-app privacy
  disclosure and is the edition meant for Google Play (AAB provided).
- A real release key (`CN=Crimson AI`) generated once per branch in CI and persisted (cache, or repository
  secrets when configured) — see `SIGNING_AND_UPGRADES.md`.
- CI fails if either merged manifest violates the audit (`.github/scripts/verify-manifest.py`,
  output `dist/manifest-audit.txt`).
- Play Protect's decision is Google's; we cannot guarantee a sideloaded APK is never warned about. The
  supported path for the Full edition is Google Play (internal testing → production).

## 2. App drawer customisation did not visibly change the drawer
Findings from tracing Settings → DataStore → ViewModel → `DrawerScreen`:
- The write path itself worked (CI selected layouts through the drawer's own picker), but several
  **drawer settings did nothing in the drawer**: the PHOTO background was not implemented, and "grid
  density / show labels" in the DRAWER tab actually changed the *home screen* fields.
- Two of the six layouts (GRID and ONE-HANDED) were nearly indistinguishable.
- If Crimson is not the **default Home app**, changes are saved but the Home button opens another launcher,
  so nothing appears to change. v2.1.1 shows this prominently in Customise.
- Drag-and-drop could use stale header positions of categories that had scrolled away.

**Fix:** six genuinely different layouts (Grid, A–Z List, Smart categories, Compact, Folders, Search-first),
drawer-specific columns / icon size / labels, photo background, one-handed option, live previews that render
the real drawer composable, stale-drop fix, and emulator tests that check the *structure* of each layout
(tile columns, rows, headers, folders) plus screenshot differences — not just that a button was tapped.

## 3. Lock screen customisation did not produce the expected results
- **Real bug:** the companion clock read its settings with defaults (`companion = off`) on the first frame
  and closed itself immediately on the lock screen. Fixed (waits for real settings).
- The studio mixed three different things (Android wallpaper, Crimson's own clock, system settings) and
  presented Crimson clock styles in a way that could read as changing the system lock clock. Android does not
  allow that. v2.1.1 separates: **1 · Native lock wallpaper** (works, with crop and Android-confirmed
  result), **2 · Crimson companion clock** (experimental, opened by you), **3 · Native lock screen settings**
  (shortcuts to the system "Wallpaper & style" and lock screen settings, showing which app opens).
- Wallpaper results are now read back from `WallpaperManager` (wallpaper ids) and shown in the UI; the CI
  emulator also photographs Android's own lock screen after applying.
