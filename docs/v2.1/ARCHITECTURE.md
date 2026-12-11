# Crimson AI v2.1 — architecture

v2.1 extends the v2.0 architecture rather than replacing it: one activity (`MainActivity`, same component
name since v0.1 so the default-home choice survives updates), Jetpack Compose UI, a lazy manual DI
container (`CrimsonApp`), one versioned JSON configuration (`LauncherSettings`, DataStore key
`config_json`) and the central power policy (`PowerRules.effective`). No DI framework, no network stack.

```
MainActivity ── LauncherRoot (Compose, Panel state machine)
   │                ├─ HomeScreen · DrawerScreen (6 layouts) · ControlCentreScreen · NotificationDashboard
   │                ├─ ThemeStudio · LockStudio · ChargeScreen · EdgeScreen · Search · Widgets · Lab · Settings
   │                └─ CompositionLocals: LocalCrimson (colours), LocalFontSet, LocalPhotoUi, LocalPhotoAccent
   └─ LauncherViewModel ── SettingsRepository (DataStore JSON, schema 4, typed upgrades)
                        ├─ AppRepository (LauncherApps, all user profiles, install time, Android category)
                        ├─ PhotoStore (private photo cache, analysis, blur, WallpaperManager)
                        ├─ SystemControls (honest read/write of system settings)
                        ├─ NotificationState ← CrimsonNotificationListener (opt-in, in memory)
                        └─ TelemetryRepository / Flashlight / SearchEngine / ActionRouter (v2.0)
Services (all user-initiated or system-bound, none persistent):
   QS tiles: Ultra · AI · Crimson Control · Crimson Clock     DreamService: Crimson Charge
   NotificationListenerService (opt-in)                         SharePhotoActivity (share target)
   CompanionClockActivity (experimental, showWhenLocked, off by default)
```

## New domain modules (pure Kotlin, unit-tested)
| File | Responsibility |
|---|---|
| `domain/PackageCategories.kt`, `Models.kt` (`Categorizer`) | Package database (~250 apps) → prefixes → Android `ApplicationInfo.category` → strict bank tokens → system flag → **Uncategorized**. No label guessing. |
| `domain/DrawerModel.kt` | Category ids (built-in or `c:<id>`), user overrides, rename/create/reorder/delete/restore, sections, recently installed, A–Z letters. |
| `domain/Themes.kt` | WCAG `Contrast`, `PhotoAnalyzer` (accent, brightness bands, calm band), 10 `BuiltInThemes`. |
| `domain/ControlCentre.kt` | `ControlId`/`ControlKind` (DIRECT / PANEL / SETTINGS / LAUNCH), CC layout settings, `NotificationRules` (categories, OTP + finance masking, clear-all eligibility). |
| `domain/LockCharge.kt` | 8 `LockClock` designs, lock/charge/edge settings, `ChargeMath` (Android estimate only). |
| `domain/ConfigCodec.kt` | JSON codec, `upgrade()` (2→3 drawer, 3→4 swipe-down), backup/theme export with validation. |

## Design tokens
`LookTokens` (dark/light, accent/secondary/background/surface/text overrides, corner style + scale, panel
opacity, border scale, shadow) layer on the v2.0 look fields (accent preset, typography, icon style,
clock, glow, texture, animation intensity). `colorsFor()` enforces contrast at runtime (text ≥ 7:1,
dim text ≥ 4.5:1, accents ≥ 3:1 against the background). `ThemeRuntime` holds corner/border/glow/shadow as
snapshot state, so every cached `neonPlate` / `ChamferShape` redraws when the theme changes — no restart.

## Photo pipeline
Photo Picker (no storage permission) → `PhotoStore.import`: one decode with `ImageDecoder` downsampled to
≤ 2560 px, JPEG copy + 640 px thumbnail in `filesDir/photos/<id>/`. Analysis runs once per
(photo, crop) on a 48-px-wide sample and is cached in `meta.json`. Blur is a 3-pass box blur on the
thumbnail, computed once per level and stored. Bitmaps live in an LRU bounded to 1/8 heap and are dropped
on `onTrimMemory`. Readability: scrim = max(user dim, minimum for 4.5:1 white text over the photo's 95th-
percentile brightness). Nothing leaves the device; originals are only read.

## Control Centre
State is only ever what Android reports (`SystemControls.read`). DIRECT tiles (torch, DND with access,
auto-rotate with "Modify system settings", Ultra) change the setting and are re-read at 0 / 350 / 1250 ms;
everything else opens the Android panel or settings page. While open, content observers on
Settings.System/Global/Secure and a resume observer refresh state; nothing runs while closed.

## Power policy integration
All v2.1 work is on demand: photo processing on change, notifications on listener callbacks, control
state while the panel is visible, usage stats when the drawer opens (only if enabled). No polling, wake
locks, foreground services, background inference or network. Static blur is skipped when the policy
disables decoration (Saver/Ultra/battery saver); Ultra hides Control Centre/Edge and keeps essentials.
