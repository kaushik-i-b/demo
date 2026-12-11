#!/usr/bin/env python3
"""Audit the merged manifests of the built APKs (Lite and Full) and fail CI on any violation.

Usage: verify-manifest.py <aapt2> <lite.apk> <full.apk> <out.txt>
"""
import re, subprocess, sys

aapt2, lite, full, out = sys.argv[1:5]

SENSITIVE = {
    "android.permission.READ_CONTACTS", "android.permission.READ_CALENDAR", "android.permission.RECORD_AUDIO",
    "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO",
    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED", "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.PACKAGE_USAGE_STATS",
}
NEVER = {  # in neither edition
    "android.permission.INTERNET", "android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS",
    "android.permission.READ_CALL_LOG", "android.permission.CALL_PHONE", "android.permission.READ_PHONE_STATE",
    "android.permission.SYSTEM_ALERT_WINDOW", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.REQUEST_INSTALL_PACKAGES", "android.permission.QUERY_ALL_PACKAGES", "android.permission.MANAGE_EXTERNAL_STORAGE",
    "android.permission.FOREGROUND_SERVICE", "android.permission.WAKE_LOCK", "android.permission.BIND_ACCESSIBILITY_SERVICE",
    "android.permission.RECEIVE_BOOT_COMPLETED",
}
NOTIF_BIND = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
ACCESSIBILITY_BIND = "android.permission.BIND_ACCESSIBILITY_SERVICE"

def dump(apk):
    badging = subprocess.run([aapt2, "dump", "badging", apk], capture_output=True, text=True).stdout
    tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk], capture_output=True, text=True).stdout
    perms = set(re.findall(r"uses-permission: name='([^']+)'", badging))
    pkg = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    target = re.search(r"targetSdkVersion:'(\d+)'", badging)
    services = re.findall(r'E: service.*?\n(?:.*\n)*?.*A: http://schemas.android.com/apk/res/android:name\(0x01010003\)="([^"]+)"', tree)
    binds = set(re.findall(r'android:permission\(0x01010006\)="([^"]+)"', tree))
    actions = set(re.findall(r'A: http://schemas.android.com/apk/res/android:name\(0x01010003\)="(android\.[^"]*(?:NotificationListenerService|AccessibilityService)[^"]*)"', tree))
    return dict(pkg=pkg.groups() if pkg else None, target=target.group(1) if target else None, perms=perms, binds=binds, actions=actions, tree=tree)

lines, errors = [], []
def check(cond, msg):
    lines.append(("PASS  " if cond else "FAIL  ") + msg)
    if not cond: errors.append(msg)

for name, apk in (("LITE", lite), ("FULL", full)):
    d = dump(apk)
    lines.append(f"== {name}: {apk}")
    lines.append(f"   package/versionCode/versionName: {d['pkg']}   targetSdk: {d['target']}")
    lines.append("   permissions: " + ", ".join(sorted(d['perms'])))
    lines.append("   protected bindings: " + ", ".join(sorted(d['binds'])))
    check(not (d['perms'] & NEVER), f"{name}: none of the never-allowed permissions ({', '.join(sorted(d['perms'] & NEVER)) or 'none present'})")
    check(ACCESSIBILITY_BIND not in d['binds'], f"{name}: no accessibility service")
    check("SMS" not in " ".join(d['perms']), f"{name}: no SMS permissions")
    if name == "LITE":
        check(NOTIF_BIND not in d['binds'], "LITE: no NotificationListenerService (BIND_NOTIFICATION_LISTENER_SERVICE absent)")
        check("android.service.notification.NotificationListenerService" not in d['tree'], "LITE: no notification-listener intent filter")
        check(not (d['perms'] & SENSITIVE), "LITE: no sensitive runtime/special permissions (" + (", ".join(sorted(d['perms'] & SENSITIVE)) or "none") + ")")
        check(d['pkg'] and d['pkg'][0].endswith(".lite"), "LITE: separate application id (*.lite)")
    else:
        check(NOTIF_BIND in d['binds'], "FULL: optional notification listener present (user must grant access)")

open(out, "w").write("\n".join(lines) + "\n\nRESULT: " + ("OK" if not errors else "VIOLATIONS: " + "; ".join(errors)) + "\n")
print("\n".join(lines))
sys.exit(1 if errors else 0)
