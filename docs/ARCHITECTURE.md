# Crimson AI 2.0 — Architecture

Single Android app module (Kotlin, Jetpack Compose, Canvas). No DI framework, no analytics, no network
permission. Every module is created lazily, so disabled modules never initialise.

```
MainActivity ──► LauncherRoot (Compose) ──► panels (home, drawer, search, widgets, lab, …)
      │                 │
      │                 └─ ExtraPanels  ◄── launcher/Modules.kt (wires optional modules)
      ▼
LauncherViewModel ──► PowerPolicy (domain/Power.kt)  ◄── every module reads PowerState
      │
      ├─ data/        AppRepository (LauncherApps), IconCache, SettingsRepository (DataStore JSON), Telemetry
      ├─ search/      SearchEngine + providers, SearchDb (SQLite FTS4), DocumentIndexer (+ JobScheduler job)
      ├─ commands/    LocalCommandEngine, IntentParser   (pure Kotlin, unit-tested)
      ├─ intelligence/ActionRouter, Assistants, Voice (SpeechRecognizer/TTS), ModelRuntime (interface)
      ├─ widgets/     WidgetHostManager (AppWidgetHost), WidgetGrid (pure)
      ├─ glyph/       GlyphFrames (pure) + GlyphSupport/CrimsonBatteryToy (src/glyph, uses Nothing SDK)
      ├─ icons/       IconPacks (ADW/Nova appfilter)
      ├─ power/       Flashlight, Quick Settings tiles (Ultra, AI)
      ├─ notifications/ CrimsonNotificationListener (opt-in counts + media session)
      ├─ perf/        PerfStats (startup, search), FrameMonitor (FrameMetrics)
      └─ domain/      Config (versioned, serialisable), ConfigCodec (backup/theme), Profiles, Models
```

| Module (brief) | Package / files |
|---|---|
| Core launcher | `MainActivity`, `launcher/`, `data/AppRepository` |
| UI & design system | `ui/theme`, `ui/components`, `graphics/` |
| Search engine | `search/` |
| Intelligence engine | `commands/`, `intelligence/ActionRouter`, `intelligence/Assistants` |
| Voice engine | `intelligence/Voice.kt` |
| Power management | `domain/Power.kt` (pure policy), `power/` |
| Performance diagnostics | `perf/`, `ui/lab` |
| Widget engine | `widgets/`, `ui/widgets` |
| Icon engine | `data/IconCache`, `icons/`, `ui/components/AppIcon` |
| Theme engine | `ui/theme`, `ui/theme_studio`, `domain/ConfigCodec` |
| Glyph integration | `glyph/` + `src/glyph` / `src/noglyph` source sets |
| Profiles | `domain/Profiles.kt`, `ui/profiles` |
| Privacy & permissions | progressive requests in `ui/search/SearchSettingsScreen`, `VoiceHooks` |
| Backup & restore | `domain/ConfigCodec`, `ui/backup` |

## Central power policy
`PowerRules.effective(settings, systemSaver, thermalStatus, charging)` → `PowerState`
(animations, decorative, indexing, ai, widgetsLive, glyph, sampleMs). The UI collects it only while
visible (`WhileSubscribed`), so evaluating it costs nothing in standby. Modules check it before work:
HUD/background animation, document indexing, telemetry sampling period, widget host listening, AI/voice,
Glyph frames, icon badges.

## Configuration
One `@Serializable LauncherSettings` document (schema 2) stored as JSON in DataStore. v0.1/v0.2 settings
are migrated on first read. The same codec produces backups (personal data stripped by default) and
theme files (look & feel only), with schema validation on import.

## Data flow per keystroke (search)
`searchQuery` → debounce 90 ms → `mapLatest` (cancels the previous query) → providers run in parallel on
`Dispatchers.Default`/`IO` with a 900 ms timeout each → `Ranking.sections` → LRU cache (24 queries).
Latency is measured and shown in Performance Lab.

## Glyph SDK handling
Nothing's AAR is licensed and not redistributable, so it is never committed. CI downloads it from
Nothing's official repository at a pinned commit and verifies SHA-256. With the AAR present the
`src/glyph` source set is compiled; otherwise `src/noglyph` (stubs). Nothing classes are only touched
after a runtime check (Android 13+, manufacturer Nothing, Glyph service present).
