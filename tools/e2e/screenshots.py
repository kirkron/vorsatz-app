"""README screenshots on the emulator, with realistic seeded data (SeedReceiver preset "demo").

SHOT_LANG=de switches the app to German (per-app language) with German demo data ("demo-de") and stops after the
Today screen: readme_today_de is the phone in the German social preview (brand/tools/make-readme-card.py).

Seeds a "Personal" calendar with a few events today and in the weeks ahead, six tasks, and a running lock with Chrome
blocked; then walks the morning flow and saves screenshots to $E2E_OUT (default: temp dir):
  readme_lock (block overlay on Chrome), readme_plan (planning with suggestions), readme_lookahead, readme_done,
  plus readme_today, readme_tasks, readme_about, readme_privacy, readme_impressum.
Copy the ones you want into docs/screenshots/. Emulator only: it wipes Vorsatz data.
"""
import os, re, sys, time
from ui import adb, tap, expect, find, shot, texts, swipe, nodes, finish_foresight, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

PKG = "de.kronhardt.vorsatz"
ACC = "demo.personal"
sh = lambda *a: adb("shell", *a, check=False)
only = sys.argv[1:]
LANG = os.environ.get("SHOT_LANG", "en")
# labels the flow taps or waits for, as in res/values{,-de}/strings_*.xml; demo calendar and its events
L = {
    "en": dict(cal="Personal", events=("Seminar", "Dinner with Sam", "Team meeting", "Dentist", "Project deadline", "Birthday dinner"),
               preset="demo", your_day="Your day", add="Add {}", water="Water the plants", feedback="Write seminar feedback",
               dismiss="Dismiss", cont="Continue", which_cal="Which calendar should your blocks go to?", next="Next",
               write_title="Add 2 blocks to", add_btn="Add", foresight="Tomorrow, and the same day further out",
               quiz="Quick check: when is", quiz_labels={1: "Tomorrow", 7: "In 1 week", 14: "In 2 weeks", 28: "In 4 weeks"},
               right="Right:", done="Done", continue_to="Continue to Chrome", suffix=""),
    "de": dict(cal="Privat", events=("Seminar", "Abendessen mit Sam", "Teambesprechung", "Zahnarzt", "Projektabgabe", "Geburtstagsessen"),
               preset="demo-de", your_day="Dein Tag", add="{} eintragen", water="Pflanzen gießen", feedback="Seminar-Feedback schreiben",
               dismiss="Schließen", cont="Weiter", which_cal="In welchen Kalender sollen deine Blöcke?", next="Weiter",
               write_title="2 Blöcke in", add_btn="Eintragen", foresight="Morgen, und der gleiche Tag weiter voraus",
               quiz="Kurz geprüft: Wann ist", quiz_labels={1: "Morgen", 7: "In 1 Woche", 14: "In 2 Wochen", 28: "In 4 Wochen"},
               right="Richtig:", done="Fertig", continue_to="Weiter zu Chrome", suffix="_de"),
}[LANG]


def q(uri, proj, where):
    return sh("content", "query", "--uri", uri, "--projection", proj, "--where", f"\"{where}\"")


def calendar():
    sync = f"content://com.android.calendar/calendars?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
    # always fresh, so the name matches the language (a run that stopped early leaves its calendar behind)
    sh(f"content delete --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' --where \"account_name='{ACC}'\"")
    sh("content", "insert", "--uri", f"'{sync}'", "--bind", f"account_name:s:{ACC}", "--bind", "account_type:s:LOCAL",
       "--bind", f"name:s:{L['cal']}", "--bind", f"calendar_displayName:s:{L['cal']}", "--bind", "calendar_access_level:i:700",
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
    e = L["events"]
    event(e[0], hour + 2 * 3600, 90)
    event(e[1], hour + 5 * 3600, 90)
    event(e[2], hour + 86400 + 3600, 60)
    event(e[3], hour + 7 * 86400 + 3600, 45)
    event(e[4], hour + 14 * 86400 + 3600, 60)
    event(e[5], hour + 28 * 86400 + 2 * 3600, 120)


CHROME = "com.android.chrome"
SERVICE = f"{PKG}/{PKG}.lock.BlockerService"


def log():
    return sh("logcat", "-d", "-s", "VorsatzBlocker:D", "VorsatzE2E:D")


def pos(tag, timeout=60):            # the first overlay after an install can take ~30 s on the emulator
    end = time.time() + timeout
    while time.time() < end:
        lines = [l for l in log().splitlines() if f"VorsatzE2E: {tag} " in l]
        if lines:
            return lines[-1].split(f"{tag} ")[1].split()[:2]
        time.sleep(0.5)
    raise AssertionError(f"no position for {tag}")


sh("logcat", "-G", "16M")
sh("pm", "clear", PKG)
sh("cmd", "locale", "set-app-locales", PKG, "--locales", "de-DE" if LANG == "de" else "en-US")
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
calendar()
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", L["preset"]).strip().splitlines()[-1])
sh("am", "force-stop", CHROME)
sh("settings", "put", "secure", "enabled_accessibility_services", SERVICE)
sh("settings", "put", "secure", "accessibility_enabled", "1")
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "block", CHROME, "--ez", "lock", "true").strip().splitlines()[-1])
time.sleep(2)

# 1. the alarm rang: Chrome is paused (screencap, not uiautomator: that would suspend the overlay)
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1.5)
sh("logcat", "-c")
sh("monkey", "-p", CHROME, "-c", "android.intent.category.LAUNCHER", "1")
x, y = pos("plan_now"); time.sleep(1.5)
print(shot("readme_lock"))

# 2. plan the day
sh("input", "tap", x, y)
expect(L["your_day"])
tap(L["add"].format(L["water"])); time.sleep(0.5)
try:
    tap(L["dismiss"], timeout=3)                              # the Undo snackbar's close button
except AssertionError:
    time.sleep(6)
time.sleep(1)
print(shot("readme_plan"))                                 # one block added, one suggestion still open
tap(L["add"].format(L["feedback"])); time.sleep(0.5)
tap(L["cont"])
if L["which_cal"] in texts():
    tap(f"{L['cal']} · demo.personal"); tap(L["next"])
expect(L["write_title"], exact=False)
tap(L["add_btn"], exact=True)

# 3. look ahead
expect(L["foresight"]); time.sleep(1)
print(shot("readme_lookahead" + L["suffix"]))
if LANG == "en":
    finish_foresight()
else:                                                      # finish_foresight() with the German labels
    for _ in range(8):
        swipe(540, 1800, 540, 500, 250)
    if any(t.startswith(L["quiz"]) for t in texts()):
        lines = [l for l in adb("logcat", "-d", "-s", "VorsatzE2E:D").splitlines() if "VorsatzE2E: quiz " in l]
        label = L["quiz_labels"][int(lines[-1].split("VorsatzE2E: quiz ")[1].split()[0])]
        chip = max((n for n in nodes() if n["text"] == label), key=lambda n: n["cy"])
        adb("shell", "input", "tap", str(chip["cx"]), str(chip["cy"])); time.sleep(0.8)
        expect(L["right"], exact=False)
    tap(L["done"])

# 4. done: apps are back
expect(L["continue_to"]); time.sleep(1)
print(shot("readme_done" + L["suffix"]))
tap(L["continue_to"]); time.sleep(2)

# extra pages
sh("am", "start", "-n", f"{PKG}/.MainActivity"); time.sleep(2)
print(shot("readme_today" + L["suffix"]))
if LANG != "en":
    only = ["today"]                                       # the other pages only in English
if only != ["today"]:
    tap("Tasks"); time.sleep(1.5); print(shot("readme_tasks"))
    tap("Settings"); time.sleep(1); tap("App"); time.sleep(1)
    tap("About Vorsatz"); time.sleep(1.5); print(shot("readme_about")); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    tap("Privacy policy"); time.sleep(1.5); print(shot("readme_privacy")); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    tap("Impressum"); time.sleep(1.5); print(shot("readme_impressum"))

# leave the emulator as the e2e flows expect it: blocker off, only their own test calendar
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("cmd", "locale", "set-app-locales", PKG, "--locales", "en-US")   # the e2e flows read English labels
sh(f"content delete --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' --where \"account_name='{ACC}'\"")
