# Permissions

| Permission | Type | When requested | Why |
|---|---|---|---|
| ACCESS_NETWORK_STATE | normal | install | Network indicator only (no INTERNET permission) |
| READ_CONTACTS | runtime | when you enable Contacts in Search Sources | Contact search, "call/message Nick" |
| READ_CALENDAR | runtime | when you enable Calendar (search or widget) | Event search, calendar widget |
| READ_MEDIA_IMAGES / VIDEO / VISUAL_USER_SELECTED (READ_EXTERNAL_STORAGE ≤ Android 12) | runtime | when you enable Photos & Videos | Gallery search by name/album |
| RECORD_AUDIO | runtime | first tap on MIC | Push-to-talk only; recognizer destroyed after each session |
| SET_ALARM | normal | install | Hand timers to the Clock app |
| com.nothing.ketchum.permission.ENABLE | Nothing | install (Nothing phones) | Glyph Matrix |
| Notification access | special, opt-in | Icons settings | Unread dots + media controls (counts only) |
| Storage Access Framework folders | per-folder grant | Search Sources › Add folder | Document name index |

| ACCESS_WIFI_STATE | normal | install | Control Centre reads Wi-Fi on/off (v2.1) |
| SET_WALLPAPER | normal | install | Apply a picked photo as Android home/lock wallpaper on request (v2.1) |
| USE_BIOMETRIC | normal | install | Private folder unlock via BiometricPrompt (v2.1) |
| WRITE_SETTINGS | special, opt-in | first brightness/auto-rotate use | Brightness slider, auto-rotate tile (v2.1) |
| ACCESS_NOTIFICATION_POLICY | special, opt-in | first DND tap | Do Not Disturb tile (v2.1) |
| PACKAGE_USAGE_STATS | special, opt-in | Settings › Drawer | Frequent apps from Android usage (v2.1, optional) |

See `docs/v2.1/FEATURE_PERMISSION_MATRIX.md` for the full v2.1 matrix.

Not requested: INTERNET, location, phone state, CALL_PHONE (calls open the dialer), accessibility service, overlay (SYSTEM_ALERT_WINDOW), foreground services.
