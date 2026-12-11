# Known issues & experimental features (v2.1)

## Experimental (off by default, labelled in the UI)
- Companion clock over the keyguard (Lock Screen Studio).
- Smart clock position from the photo's calmest band (heuristic).
- Charge animation (runs only while charging and outside battery saver).
- Frequent apps from Android usage statistics.

## Omitted by design
- Global (system-wide) overlay Control Centre — would need an overlay or accessibility service and could draw
  over authentication/payment/permission screens.

## Known issues
- Drag-and-drop between categories works on visible headers only; for distant categories use the app menu's
  CATEGORY option.
- Built-in theme "Adaptive Glass" without a home photo uses the system wallpaper with translucent panels.
- Corner style applies to Crimson plates; a few Android-styled sheets keep their own shapes.
- Battery history in Charge/Lab covers only time Crimson was visible.
- The emulator cannot verify biometrics, DND access, lock-wallpaper rendering, Glyph, or 120 Hz frame pacing —
  see the Phone (3) checklist.
