# Distribution (v2.1.1)

- **Sideloading / sharing the file (WhatsApp, Drive…):** use **Crimson-AI-v2.1.1-Lite.apk**. Its manifest has no
  notification listener and no sensitive permissions (see `dist/manifest-audit.txt`).
- **Full edition:** intended for Google Play. Upload `Crimson-AI-v2.1.1-Full.aab` to an internal-testing
  track; testers install from Play. Complete the Play declarations: notification-listener use, Data safety
  ("no data collected or shared"), and a privacy policy matching the in-app disclosures.
- If Play Protect shows a warning for a sideloaded build, follow Play Protect's own options (for example
  "More details"). **Do not disable Play Protect**; Crimson's instructions never ask you to.
- Never re-share APKs from a chat app's cache for updates: download them from the GitHub Actions run (or
  `dist/`) and check the SHA-256 in `dist/sha256.txt`.
