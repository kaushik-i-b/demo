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

Not requested: INTERNET, location, phone state, CALL_PHONE (calls open the dialer), accessibility service, usage stats.
