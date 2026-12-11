# Signing and upgrade compatibility (v2.1.1)

| Build | App id | Signed with | Updates in place from |
|---|---|---|---|
| v0.2 stable | com.crimson.launcher | CI debug key | — |
| v2.0 dev | com.crimson.launcher.dev | CI debug key (crimson-v2 cache) | — |
| v2.1.0 dev | com.crimson.launcher.dev | CI debug key (changed per build) | — |
| **v2.1.1 Full** | **com.crimson.ai** | **Crimson AI release key** | future v2.1.x+ Full |
| **v2.1.1 Lite** | **com.crimson.ai.lite** | **Crimson AI release key** | future v2.1.x+ Lite |

v2.1.1 uses **new app ids**, so it installs *next to* older Crimson builds instead of failing on a signature
mismatch. Move your setup with a backup: in v2.1.0 › CFG › System › Backup & restore › Save backup file, then
restore it in v2.1.1 (the v2.1.0 format is upgraded automatically, e.g. ONE-HANDED → COMPACT + one-handed).
Uninstall the old builds when you are happy.

## Persistence
- CI generates one RSA-4096 release key for the branch the first time it builds and stores it (with a random
  password) in the GitHub Actions cache; every later build of the branch is signed with the same key. The
  certificate fingerprint of each build is in `dist/signing-cert.txt` — compare it before updating.
- Caches are per branch and can be evicted after 7 days of no use. For permanent, cross-branch stability add
  repository secrets `CRIMSON_RELEASE_KEYSTORE_B64` (base64 keystore), `CRIMSON_RELEASE_KS_PASS` and optionally
  `CRIMSON_RELEASE_KEY_ALIAS`; the workflow uses them automatically and never prints them.
- **Google Play:** upload the AAB with **Play App Signing**; the CI key then acts as the upload key (keep a
  copy of it, or create a dedicated upload key and put it in the secrets above).
