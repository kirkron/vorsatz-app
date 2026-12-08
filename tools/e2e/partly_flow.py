"""
D-108: partly done. Seeds (SeedReceiver preset m7) a task with a block today, then:
1. Today: tap the block → "Partly done" → "How much is left?" → Other… 3 h → the block shows "partly done".
2. Tasks: the task shows "Partly done today" and "3 h left"; its sheet offers "Partly done" again (marker only),
   Skip, Undo keeps the earlier state.
3. Done from the list clears the marker.
Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import re, sys, time
from ui import adb, tap, expect, expect_absent, find, nodes, shot, texts, type_text

PKG = "de.kronhardt.vorsatz"
ACC = "vorsatz.e2e"
T = "E2E_Report"


def sh(*a):
    return adb("shell", *a)


def step(s):
    print("—", s, flush=True)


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


step("fresh state, seeded block today")
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
setup_calendar()
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m7").strip().splitlines()[-1]
assert "seeded" in out, out
sh("am", "start", "-n", f"{PKG}/.MainActivity")

step("0. Today: block dialog → Not done (D-112) → shown neutrally, Undo")
expect("Plan your day", timeout=20); time.sleep(1.5)   # the lock hint card shifts the list as it appears
tap(T)
expect("How did it go?")
tap("Not done")
expect(f"“{T}”: not done.", timeout=10)
expect("not done", exact=False)
shot("partly_00_not_done")
tap("Undo", timeout=10)
time.sleep(1)
expect_absent("· not done", wait=1)

step("1. Today: block dialog → Partly → 3 h left")
tap(T)
tap("Partly")
expect(f"How much is left of “{T}”?")
tap("Other…")
expect("How much is left?")
tap("Hours")
type_text("3")
tap("OK")
expect(f"“{T}” partly done.", timeout=10)
expect("partly done", exact=False)
find(f"{T} partly done, mark as done")
shot("partly_01_today")

step("2. Tasks: marker and what is left")
tap("Tasks")
expect("Partly done today")
expect("3 h left")
shot("partly_02_tasks")
tap(T)
expect("Partly done")
tap("Partly done")
expect(f"How much is left of “{T}”?")
tap("Skip")
tap("Undo", timeout=10)
time.sleep(1)
expect("3 h left")                                   # Undo restored the task as it was

step("3. Done from the list clears the marker")
tap(f"Complete {T}") if any(f"Complete {T}" == v for v in texts()) else tap(T)
if "Complete" in texts() or "Done" in texts():
    tap("Done" if "Done" in texts() else "Complete")
time.sleep(1.5)
if "Skip" in texts(): tap("Skip")
expect_absent("Partly done today", wait=2)
print("partly_flow: OK")
