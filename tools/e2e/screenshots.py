"""README screenshots on the emulator (English locale), with realistic seeded data (SeedReceiver preset "demo").

Seeds a "Personal" calendar with a few events today and next week, plus six tasks; then saves screenshots of
Today, Tasks, the planning session, About and the privacy policy to $E2E_OUT (default: temp dir).
Copy the ones you want into docs/screenshots/. Emulator only: it wipes Vorsatz data.
"""
import os, re, sys, time
from ui import adb, tap, expect, find, shot, texts, swipe, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

PKG = "de.kronhardt.vorsatz"
ACC = "demo.personal"
sh = lambda *a: adb("shell", *a, check=False)
only = sys.argv[1:]


def q(uri, proj, where):
    return sh("content", "query", "--uri", uri, "--projection", proj, "--where", f"\"{where}\"")


def calendar():
    sync = f"content://com.android.calendar/calendars?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
    if "Row:" not in q("content://com.android.calendar/calendars", "_id", f"account_name='{ACC}'"):
        sh("content", "insert", "--uri", f"'{sync}'", "--bind", f"account_name:s:{ACC}", "--bind", "account_type:s:LOCAL",
           "--bind", "name:s:Personal", "--bind", "calendar_displayName:s:Personal", "--bind", "calendar_access_level:i:700",
           "--bind", f"ownerAccount:s:{ACC}", "--bind", "visible:i:1", "--bind", "sync_events:i:1",
           "--bind", "calendar_color:i:-11751600", "--bind", "isPrimary:i:1")
    cid = re.search(r"_id=(\d+)", q("content://com.android.calendar/calendars", "_id", f"account_name='{ACC}'")).group(1)
    sh(f"content delete --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' --where \"calendar_id={cid}\"")
    # leftovers of the e2e flows' test calendar
    sh("content delete --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name=vorsatz.e2e&account_type=LOCAL' --where \"title LIKE 'E2E%'\"")
    now = int(sh("date", "+%s").strip())
    hour = now - now % 3600
    ev_uri = f"content://com.android.calendar/events?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
    def event(title, start, minutes):
        sh("content", "insert", "--uri", f"'{ev_uri}'", "--bind", f"calendar_id:i:{cid}", "--bind", f"title:s:'{title}'",
           "--bind", f"dtstart:l:{start * 1000}", "--bind", f"dtend:l:{(start + minutes * 60) * 1000}", "--bind", "eventTimezone:s:UTC")
    event("Seminar", hour + 2 * 3600, 90)
    event("Dinner with Sam", hour + 5 * 3600, 90)
    event("Dentist", hour + 7 * 86400 + 3600, 45)
    event("Project deadline", hour + 14 * 86400 + 3600, 60)


sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
calendar()
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "demo").strip().splitlines()[-1])
sh("am", "start", "-n", f"{PKG}/.MainActivity")
time.sleep(3)
print(texts())
print(shot("readme_today"))

tap("Tasks"); time.sleep(1.5); print(texts()); print(shot("readme_tasks"))
sh("input", "keyevent", "KEYCODE_BACK"); sh("am", "start", "-n", f"{PKG}/.MainActivity"); time.sleep(2)
print(texts()); tap("Plan now"); time.sleep(2); print(texts()); print(shot("readme_plan1"))

tap("Add Water the plants"); time.sleep(1); print(shot("readme_plan2"))
tap("Leave planning"); time.sleep(1); print(texts())
tap("Leave"); time.sleep(1)
tap("Settings"); time.sleep(1); tap("Planning"); time.sleep(1); print(texts())
tap("Calendars"); time.sleep(1.5); print(texts()); print(shot("readme_calendars"))
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("App"); time.sleep(1); print(texts())
tap("About Vorsatz"); time.sleep(1.5); print(shot("readme_about")); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("Privacy policy"); time.sleep(1.5); print(shot("readme_privacy")); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("Impressum"); time.sleep(1.5); print(shot("readme_impressum"))

# leave the emulator as the e2e flows expect it: only their own test calendar
sh(f"content delete --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' --where \"account_name='{ACC}'\"")
