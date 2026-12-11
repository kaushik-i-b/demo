# Installing Crimson AI 2.1 (dev) on Nothing Phone (3)

No Android Studio needed.

1. Open the latest successful run of **Build APK** on the `crimson-v2.1` branch in GitHub Actions and download
   the artifact **Crimson-AI-v2.1-dev.apk** (or use the file sent in chat).
2. On the phone: open the APK → allow "Install unknown apps" for your browser/file manager when asked → Install.
   It installs as **Crimson v2.1 Dev** next to any stable Crimson or Nothing Launcher and updates a v2.0 dev
   install in place (save a backup in v2.0 first — see `docs/v2.1/MIGRATION_ROLLBACK.md`).
3. Open **Crimson v2.1 Dev** and tap **SET CRIMSON AS DEFAULT HOME** (or Settings › Apps › Default apps › Home app).
4. Optional, in Crimson: CFG › SYSTEM › Universal search sources (contacts, photos, calendar, folders),
   CFG › ICONS › Notification dots, CFG › SYSTEM › Glyph Matrix › Add to Glyph Toys.
5. Quick Settings tiles: edit the shade and add **Crimson Ultra**, **AI Assistant**, **Crimson Control** and **Crimson Clock**.
6. Optional: Settings › Display › Screen saver › **Crimson Charge**.

**Switch back:** Settings › Apps › Default apps › Home app › Nothing Launcher (or CFG › SYSTEM in Crimson).
Uninstalling Crimson v2.1 Dev also returns you to your previous launcher.

## Real-device test checklist
- [ ] Home, drawer, search, widgets, gestures (all four swipes + double tap) with gesture navigation on
- [ ] 120 Hz while HUD animates; drops when idle (Developer options › Show refresh rate)
- [ ] Ultra: manual, Quick Settings tile, auto threshold, restore on charge, emergency dialer
- [ ] Contacts: "call <name>", WhatsApp action opens the right chat
- [ ] Voice: mic permission prompt, offline recognition, mic indicator disappears after each session
- [ ] Native widgets: add, configure, resize, survive reboot
- [ ] Glyph: add **Crimson Battery** in Glyph Toys, check battery %, long-press clock, Ultra turns it off
- [ ] Overnight drain test (see BATTERY_TEST.md)

Full v2.1 device checklist: `docs/v2.1/PHONE3_CHECKLIST.md`.
