# Migration & rollback (v2.0 → v2.1)

## Upgrade
1. In v2.0: Settings › System › Backup & restore › **Save backup file** (keeps a v2.0-format copy).
2. Install `Crimson-AI-v2.1-dev.apk` (same app id `com.crimson.launcher.dev`).
   **Signing note:** GitHub Actions caches are per branch, so the `crimson-v2.1` builds were signed with a
   different CI dev key than the `crimson-v2` builds. Android will refuse to update v2.0 dev in place
   ("App not installed" / signature conflict). Uninstall Crimson v2 Dev first, install v2.1, then restore the
   backup from step 1 (Settings › System › Backup & restore › Restore). The APK's certificate fingerprint is
   in `dist/signing-cert.txt`. To make future dev builds update in place, add a repository secret
   `CRIMSON_DEV_KEYSTORE_B64` (base64 of a keystore with alias `androiddebugkey`, passwords `android`);
   the workflow already uses it when present and never prints it.
3. On first start the config is upgraded automatically:
   - schema 2→3: drawer settings added; old categories MEDIA/TOOLS/OTHER read as Entertainment/Utilities/Uncategorized;
   - schema 3→4: if swipe-down was still the old default (search) it now opens the Control Centre;
     a custom swipe-down choice is kept. Search stays on the command bar and in the drawer.
4. Your stable Crimson (`com.crimson.launcher`) and Nothing Launcher are untouched.

## Rollback
- **Fastest:** Settings › Apps › Default apps › Home app → choose Nothing Launcher or stable Crimson.
- **Back to v2.0 dev:** Android does not allow installing an older version over a newer one, so uninstall
  v2.1 dev, install v2.0 dev, then restore the backup from step 1. (A v2.1 config can contain values v2.0
  does not know; restoring the v2.0 backup avoids that.)
- **Reset v2.1 to defaults without uninstalling:** Settings › System › Backup & restore › Reset, or clear the
  app's storage in Android Settings.
- If the CI signing key ever changes, Android refuses the update — uninstall first (see `docs/LIMITATIONS.md`).
