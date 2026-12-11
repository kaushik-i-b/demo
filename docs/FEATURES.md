# Feature status — Crimson AI 2.1 (dev)

## New in v2.1 (status from the CI emulator run; see `docs/v2.1/FEATURE_PERMISSION_MATRIX.md`)
| Feature | Status | Notes |
|---|---|---|
| Smart categorised drawer (package DB + Android category, Uncategorized fallback) | ✅ | 14 categories; no label guessing |
| 6 drawer layouts, fast scroll, edit mode (rename/create/reorder/delete/restore), drag to header | ✅ | |
| Per-app category overrides, recently installed, frequent apps | ✅ | Usage-access ranking 🟢 |
| Work profile tab, private folder (Crimson-only hiding, biometric) | 🟢 | Not a system app lock |
| Design tokens, 10 built-in themes, custom themes, import/export | ✅ | Contrast enforced |
| Personal photos (picker/share), crop/zoom/pan, dim, static blur, accent, auto-scrim | ✅ | Android lock/home wallpaper 🟢 |
| Photo widgets (several, each its own photo) | 🟢 | |
| Control Centre (swipe down), honest tiles, sliders, media, layout options, QS tile | ✅ | Global overlay ⛔ (omitted) |
| Notification dashboard (opt-in): categories, grouping, masking, actions, reply, dismiss | ✅ | Reply needs device 🟢 |
| Lock Screen Studio (8 clocks, previews, lock wallpaper) | ✅ | Companion clock 🧪 |
| Crimson Charge panel + Android screen saver | ✅ / 🟢 | |
| Crimson Edge sidebar | ✅ | |
| New commands + typo-tolerant search | ✅ | |
| Performance Lab v2.1 metrics | ✅ | |

---

# Feature status — Crimson AI 2.0 (dev)

**Legend:** ✅ implemented & emulator-tested · 🟢 implemented, needs real-device testing · 🟡 partial · 🧪 experimental · ⛔ unsupported (Android/OEM limits)

## Launcher & UI
| Feature | Status | Notes |
|---|---|---|
| Default home app, app launching, drawer, favourites, dock | ✅ | Emulator: install → HOME role → gestures → persistence after process kill |
| Visual styles: Crimson Cyberpunk, Stealth OLED, Glyph Matrix, Cyber HUD, Minimal Mono, Original Android, custom | ✅ | Theme Studio with live preview |
| Static-by-default visuals (animated HUD/background opt-in) | ✅ | |
| Typography (Tech / Dot-matrix / Clean), clock styles (HUD / Dot / Minimal), glow, scanlines | ✅ | |
| System wallpaper behind Crimson | 🟢 | FLAG_SHOW_WALLPAPER |
| Configurable gestures (home swipes, double tap; icon swipe up/down/double tap) | ✅ | System gesture edges excluded |
| Folders | 🟢 | Create/rename/ungroup from the app menu |
| Edge-to-edge, insets, high refresh only while animating | 🟢 | 120 Hz behaviour needs Phone (3) |

## Icon Studio
| Feature | Status | Notes |
|---|---|---|
| Neon / Stealth / Cyber HUD / Glyph Pixel / Original styles | ✅ | Uses Android 13+ official monochrome icon layers |
| Shape, corner, outline, background, accent, size, labels, spacing | ✅ | |
| Third-party icon packs (ADW/Nova appfilter) + per-app pack icon | 🟢 | Needs an installed pack |
| Per-app alias (rename) and hide | ✅ | |
| Notification dots, media-playing badge | 🟢 | Opt-in Notification access; counts only |
| Calendar date badge | ✅ | |
| App shortcuts in menu & search | ✅ | Requires Crimson as default home |
| Usage-ranked dock suggestions | ✅ | On-device launch counts |

## Universal Search
| Source | Status | Notes |
|---|---|---|
| Apps (fuzzy, aliases), Android settings pages, commands, history | ✅ | |
| App shortcuts (incl. WhatsApp's own chat shortcuts) | ✅ | |
| Contacts + call / SMS / WhatsApp-by-number actions | 🟢 | Permission flow emulator-tested |
| Photos & videos by name / album / folder | 🟢 | No face or content recognition (⛔) |
| Documents by file name (SAF folders, FTS4 index) | 🟢 | Contents are not indexed |
| Calendar events | 🟢 | |
| Notification content | ⛔ | Not implemented by design (privacy) |
| Semantic image/document search (embeddings) | ⛔ | Not in this build |

## Intelligence & voice
| Feature | Status | Notes |
|---|---|---|
| Deterministic commands from the brief (call, WhatsApp, resume, Goa photos, banking, Ultra, gaming profile, theme blue, flashlight, battery, Bluetooth settings, talk to ChatGPT, timer) | ✅ parsing / 🟢 execution | 18 unit tests |
| Confirmation for calls, messages, Ultra, profiles | ✅ | |
| ChatGPT / Gemini / Claude / Perplexity / Android assistant launch | 🟢 | Launch intent or ACTION_SEND; no private deep links |
| ChatGPT voice auto-start | ⛔ | No public intent; Crimson shows a hint instead |
| Push-to-talk (SpeechRecognizer, on-device preferred) + TTS | 🟢 | Mic released after every session |
| Quick Settings tiles: Ultra, AI assistant | 🟢 | |
| Assist intent handler | 🧪 | Depends on OEM assistant settings |
| On-device LLM | ⛔ | Interface only (`LanguageModelRuntime`); no model or runtime shipped |

## Power & performance
| Feature | Status | Notes |
|---|---|---|
| Central power policy (Performance / Balanced / Saver / Ultra) | ✅ | Unit-tested |
| Ultra home, auto thresholds 20/15/10/5 %, restore on charge | ✅ (manual) / 🟢 (auto) | Thresholds evaluated while Crimson is visible |
| Follow Android battery saver, thermal-aware effects | ✅ / 🟢 | |
| Performance Lab (startup, search latency, FrameMetrics, PSS, thermal, jobs) | ✅ | Values tagged measured / reported / estimate |
| CPU %, per-app battery, deep sleep, battery health % | ⛔ | Not exposed to launchers |

## Widgets, profiles, Glyph, backup
| Feature | Status | Notes |
|---|---|---|
| Native widget hosting (bind, configure, resize, reorder, pages, remove) | 🟢 | Emulator shows Crimson widgets; native needs device testing |
| Crimson widgets: clock, battery HUD, temp, charging, calendar, media, search, shortcuts, system, Glyph, profile | ✅ / 🟢 | |
| Widget stacking | ⛔ | Not in this build |
| Weather widget | ⛔ | Needs network; Crimson has no internet permission |
| Profiles (9) + editor + charging/night rules | ✅ | |
| Glyph Matrix: Crimson Battery toy, clock on long-press, app-matrix test | 🧪 | Built against Nothing SDK 2.0; **not tested on hardware** |
| Glyph Button → AI assistant | 🧪 | May be blocked by background-activity rules |
| Backup/restore (versioned JSON, validation), theme import/export | ✅ | Unit-tested codec |
