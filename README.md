# Crimson AI Launcher — v0.2.0

A native Kotlin / Jetpack Compose Android home-screen launcher with an original cyberpunk
"AI command centre" design, tuned for Nothing Phone (3). No internet permission, no data collection.

## Features
- **Home command centre** — CRIMSON wordmark, live network/battery/date status, compact system indicators.
- **Animated Canvas HUD** — concentric rings, rotating segmented arcs, radial ticks, 270° battery ring, seconds orbit, targeting brackets, scan sweep.
- **Real telemetry only** — battery %, temperature, voltage, health, charge source, time-to-full (when Android reports it), RAM, storage, connectivity. Unsupported values are hidden. CPU/GPU load and network speed are *not* shown because public APIs don't expose them.
- **Real app icons** — neon-monochrome mode uses each app's official Android 13+ monochrome icon layer where available (luminance-tinted foreground otherwise), or original colours.
- **App drawer** — 4/5-column lazy grid, instant search, categories (incl. finance detection), recents, long-press menu (pin, dock, app info), empty state with "run as command".
- **Favourites & dock** — pin/unpin, reorder, up to 5 dock apps. First-run dock is resolved from your actual default dialer, messages, browser, camera and an installed AI app.
- **Offline command bar** — "open whatsapp", "launch camera", "show battery", "find banking apps", "open calculator", "search …". Pluggable `CommandEngine` interface for a future on-device LLM.
- **Gestures** — swipe up drawer, down command, left dashboard, right favourites, long-press customize, double-tap configurable. System back/home gesture zones are excluded, and every gesture has a visible button.
- **Procedural background** — AMOLED static / minimal HUD / full cyber (particles, perspective grid, digital rain, circuit traces, neural links, scanning light). Pauses when hidden, in battery saver, or with reduced motion.
- **Themes** — Crimson, Neural Cyan, Matrix Green, Quantum Violet, Nothing Mono, custom hue; icon size, grid density, animation intensity, haptics. Persisted with DataStore.

## Install
Download `dist/crimson-ai-crimson-v0.2.apk` (or the Actions artifact), install, open **Crimson AI** and tap
**SET CRIMSON AS DEFAULT HOME**.

**Switching back:** Settings → Apps → Default apps → Home app → Nothing Launcher (or CFG → *Default home app* in Crimson).

### Signing note
CI signs with a keystore cached in GitHub Actions (never committed). v0.1 was signed with a different
throwaway key, so **uninstall v0.1 once before installing v0.2**. Later CI builds share the cached key and
install as updates — unless the cache is evicted (after ~7 days without a build), in which case uninstall again.

## Nothing Glyph
Not implemented in v0.2. The Glyph Matrix SDK is distributed separately by Nothing (not via Maven) and is
not bundled here; integration is planned only against Nothing's documented public API. Glyph LEDs are white.

## Build
JDK 17, Android SDK 35, Gradle 8.9: `gradle assembleRelease testDebugUnitTest`.
Package layout: `ui/{home,drawer,dashboard,settings,command,components,theme}`, `graphics`, `data`, `domain`, `launcher`, `commands`.

Fonts: Orbitron, Rajdhani, Doto — SIL Open Font License 1.1 (see `app/src/main/assets/licenses`).
