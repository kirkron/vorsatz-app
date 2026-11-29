"""Backup round trip (D-86) on the emulator. Minimal and seeded (CLAUDE.md): tasks via SeedReceiver preset m4, then

  1. Settings → App → Export data → the system file picker saves the zip (Downloads);
  2. the app's data is wiped (pm clear);
  3. Settings → App → Import data → pick the zip → confirm → Vorsatz restarts with the tasks back, and the planned
     blocks (preset m7, in the local test calendar) still point at the same calendar events.

With MIGRATE_APK=<release apk>, step 2 instead uninstalls the (debug) app and installs that APK: the debug → release
migration (different signatures). The debug build must be installed when the flow starts.
"""
import os, re, sys, time
from ui import adb, tap, expect, expect_absent, find, nodes, shot, texts, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("backup_FAIL"))
    except Exception: pass
    _hook(t, v, tb)
sys.excepthook = _on_fail

PKG = "de.kronhardt.vorsatz"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)


def fresh():
    sh("pm", "clear", PKG)
    for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
        sh("pm", "grant", PKG, f"android.permission.{p}")
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(2)


ACC = "vorsatz.e2e"


def setup_calendar():
    where = '"' + f"account_name='{ACC}'" + '"'
    query = lambda: sh("content query --uri content://com.android.calendar/calendars --projection _id --where " + where)
    if "Row:" not in query():
        sh(f"content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' "
           f"--bind account_name:s:{ACC} --bind account_type:s:LOCAL --bind name:s:e2e --bind calendar_displayName:s:{ACC} "
           f"--bind calendar_access_level:i:700 --bind ownerAccount:s:{ACC} --bind visible:i:1 --bind sync_events:i:1 "
           f"--bind calendar_color:i:-12627531 --bind isPrimary:i:1")
    cid = re.search(r"_id=(\d+)", query()).group(1)
    sh(f"content delete --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' "
       + '--where "calendar_id=' + cid + '"')


def links():
    """(title, calendarId, eventId) of every planned block, read from a copy of the app's database (+ WAL)."""
    import sqlite3, tempfile
    d = tempfile.mkdtemp()
    for suffix in ("", "-wal", "-shm"):
        data = adb("exec-out", "run-as", PKG, "cat", f"databases/vorsatz.db{suffix}", binary=True, check=False)
        if data and not data.startswith(b"cat:"):
            open(os.path.join(d, "v.db" + suffix), "wb").write(data)
    con = sqlite3.connect(os.path.join(d, "v.db"))
    try:
        return [tuple(map(str, r)) for r in con.execute("SELECT title, calendarId, eventId FROM planned_blocks ORDER BY id")]
    finally:
        con.close()


def open_app_settings():
    tap("Settings")
    tap("App")
    expect("Export data")


step("fresh state, seeded tasks; old backups removed")
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
sh("rm", "-f", "/sdcard/Download/vorsatz-backup-*.zip")
fresh()
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
setup_calendar()
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m4").strip().splitlines()[-1])
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m7").strip().splitlines()[-1])
tap("Tasks")
expect("E2E_Seminar")
before = links()
print("block links before:", before)
assert before and all(int(ev) > 0 for _, _, ev in before), before

step("1. export through the system file picker")
open_app_settings()
tap("Export data")
time.sleep(2)
# DocumentsUI: make sure we're in Downloads, then Save
if "Downloads" not in texts():
    try:
        tap("Show roots", timeout=3); tap("Downloads")
    except AssertionError:
        pass
tap("SAVE")
expect("Exported.", timeout=10)
files = sh("ls", "/sdcard/Download/").split()
print("backup files:", [f for f in files if f.startswith("vorsatz-backup")])
assert any(f.startswith("vorsatz-backup") for f in files)

MIGRATE = os.environ.get("MIGRATE_APK")
if MIGRATE:
    step(f"2. migrate: uninstall the debug build, install {os.path.basename(MIGRATE)}")
    adb("uninstall", PKG, check=False)
    adb("install", MIGRATE)
    for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
        sh("pm", "grant", PKG, f"android.permission.{p}")
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(2)
else:
    step("2. wipe the app")
    fresh()
tap("Tasks")
expect_absent("E2E_Seminar")

step("3. import → confirm → restart → tasks back")
open_app_settings()
tap("Import data")
time.sleep(2)
name = next(f for f in files if f.startswith("vorsatz-backup"))
if name not in texts():
    try:
        tap("Show roots", timeout=3); tap("Downloads")
    except AssertionError:
        pass
tap(name)
expect("Replace everything?")
shot("backup_01_confirm")
tap("Replace and restart")
time.sleep(4)
tap("Tasks")
expect("E2E_Seminar"); expect("E2E_Ink"); expect("E2E_Landlord")
shot("backup_02_restored")
if MIGRATE:
    print("block links after: not readable (release builds aren't debuggable, so run-as can't read the database)")
else:
    after = links()
    print("block links after: ", after)
    assert after == before, "same phone: blocks must keep their calendar and event ids"

print("\nBackup flow passed")
