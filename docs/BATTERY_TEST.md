# Reproducible battery comparison: Nothing Launcher vs Crimson v0.2 vs v2.0 dev vs v2.1 dev

Goal: compare launcher-induced idle drain under matched conditions. Results are observations, not guarantees.

## Conditions (keep identical across runs)
- Same phone, same OS build, battery 80–90 % at start, unplugged, ≥ 30 min after charging (temperature settled).
- Wi-Fi on (same network), mobile data on, Bluetooth off, location off, same brightness, same AOD/Glyph settings.
- Same apps installed and signed in; no media playing; Do Not Disturb on (fewer notification wakeups).
- Launcher under test set as default home; Crimson in its default BALANCED mode, animations off (default).
- Screen off for the whole window (e.g. 23:00 → 07:00). Repeat each launcher on ≥ 2 nights; rotate the order.

## Procedure (ADB on a computer)
```bash
adb shell dumpsys batterystats --reset          # start of window
adb shell dumpsys battery | grep level          # note start %
# … unplug, screen off overnight …
adb shell dumpsys battery | grep level          # end %
adb shell dumpsys batterystats > stats.txt      # full stats
adb shell dumpsys batterystats --checkin > stats.csv
```
Then inspect, for the launcher package (`com.crimson.launcher`, `com.crimson.launcher.dev` or `com.nothing.launcher`):
- `Wake lock` lines for the package (Crimson should show none),
- `Cpu time` for the package uid, `Jobs`/`JobScheduler` runs (Crimson's index job runs only while charging),
- Wakeup alarms (Crimson schedules none).
Optional: record a Perfetto trace (`adb shell perfetto -o /data/misc/perfetto-traces/idle.pftrace -t 10m sched freq idle power`)
for a 10-minute screen-off window and compare launcher-process CPU slices.

## Report
| Launcher | Start % | End % | Hours | %/hour | Launcher CPU time | Wake locks |
|---|---|---|---|---|---|---|
| Nothing Launcher | | | | | | |
| Crimson v0.2 | | | | | | |
| Crimson v2.0 dev | | | | | | |
| Crimson v2.1 dev | | | | | | |

## v2.1 scenarios (run each launcher through all three)
1. **Overnight standby** — as above, 8 h screen off.
2. **Daily use** — scripted 30 min: 20 app launches from the drawer, 10 searches, open Control Centre 10×,
   2 theme switches, notifications dashboard opened 5× (dashboard enabled). Measure `%/hour` and
   `dumpsys gfxinfo <pkg>` janky frames; read Performance Lab before/after.
3. **Photo wallpaper** — Personal Photo theme with blur level 2, then repeat scenario 2. Compare with the
   AMOLED theme to isolate photo cost (processing happens once; Lab shows import/blur ms and cache size).

Record Performance Lab values (cold/warm start, search P95, Control Centre open latency, frame P90/P99,
notification processing ms) alongside the battery table. Treat all numbers as observations for this phone,
OS build and usage, not guarantees.

Note: the earlier observation (14 % held over ~6 h standby) was uncontrolled; use this table for comparisons.
