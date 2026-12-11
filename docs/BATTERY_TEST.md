# Reproducible battery comparison: Crimson v0.2 vs Crimson v2.0 dev vs Nothing Launcher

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

Note: the earlier observation (14 % held over ~6 h standby) was uncontrolled; use this table for comparisons.
