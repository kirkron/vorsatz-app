"""
D-127/D-129/D-130: Today shows a task done without a block (its ✓ takes it back, with Undo); a task due today on an
already planned day gets "Plan it in", which opens the session with it suggested; the look-ahead offers "Today" for a
task due next week, a buffer before an appointment and a lighter day after it. Seeds with the "deadlines" preset and
one appointment tomorrow. Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import re, time
from datetime import datetime, timedelta
from ui import adb, tap, expect, expect_absent, nodes, shot, swipe, finish_foresight, type_text

PKG = "de.kronhardt.vorsatz"
ACC = "vorsatz.e2e"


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
    return cid


def by_desc(desc):
    n = next(n for n in nodes() if n["desc"] == desc)
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"])); time.sleep(0.8)


def scroll_to(label, down=True):
    for _ in range(10):
        if any(n["text"].startswith(label) or n["desc"].startswith(label) for n in nodes()):
            return
        swipe(540, 1700, 540, 900, 300) if down else swipe(540, 900, 540, 1700, 300)
    raise AssertionError(f"not found: {label}")


step("fresh state, seeded")
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
cid = setup_calendar()
tomorrow10 = (datetime.now() + timedelta(days=1)).replace(hour=10, minute=0, second=0, microsecond=0)
ms = int(tomorrow10.timestamp() * 1000)
sh(f"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{cid} --bind title:s:E2E_Dentist "
   f"--bind dtstart:l:{ms} --bind dtend:l:{ms + 3600000} --bind eventTimezone:s:Europe/Berlin")
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "deadlines").strip().splitlines()[-1]
assert "deadlines seeded" in out, out
sh("am", "start", "-n", f"{PKG}/.MainActivity")

step("D-130: done without a block shows on Today; its ✓ takes it back, Undo")
expect("Day planned", timeout=20); time.sleep(1.5)
scroll_to("E2E_DoneUnplanned")
expect("done at", exact=False)
shot("deadlines_00_done_entry")
by_desc("E2E_DoneUnplanned is done. Tap to take it back.")
expect("“E2E_DoneUnplanned” is open again.", timeout=10)
expect_absent("done at")
tap("Undo", timeout=10); time.sleep(1)
scroll_to("E2E_DoneUnplanned")
expect("done at", exact=False)

step("D-127: due today on a planned day → Plan it in → the session suggests it")
scroll_to("“E2E_DueToday” is due today", down=False)
shot("deadlines_01_due_card")
tap("Plan it in")
expect("Your day", timeout=20)
expect("E2E_DueToday")
shot("deadlines_02_session")
tap("Add E2E_DueToday")
tap("Continue")
for label in ("Allow", "ALLOW", "While using the app"):
    try:
        tap(label, timeout=3); break
    except AssertionError:
        continue
expect("Add 1 block to")
tap("Add", exact=True)

step("D-129: look-ahead: buffer before an appointment, a lighter day after it, bring a task forward")
expect("Tomorrow, and the same day further out", timeout=20)
by_desc("What to do about E2E_Dentist")
tap("Buffer before or after…")
expect("Buffer for E2E_Dentist")
tap("Add to calendar")
expect("Buffer before “E2E_Dentist” is in the calendar.", timeout=10)
by_desc("What to do about E2E_Dentist")
tap("Lighter day after")
expect("will be a lighter day (E2E_Dentist)", timeout=10)
scroll_to("E2E_DueNextWeek", down=True)
row = next(n for n in nodes() if n["text"].startswith("E2E_DueNextWeek"))
btn = min((n for n in nodes() if n["text"] == "Today"), key=lambda n: abs(n["cy"] - row["cy"]))
adb("shell", "input", "tap", str(btn["cx"]), str(btn["cy"])); time.sleep(1)
expect("“E2E_DueNextWeek” is planned for", timeout=10)
shot("deadlines_03_foresight")
finish_foresight()
expect("Day planned on purpose.", timeout=10)
tap("Close")

step("the due card is gone; the buffer is in the calendar")
expect("Day planned", timeout=10); time.sleep(1)
expect_absent("is due today")
rows = sh("content query --uri content://com.android.calendar/events --projection title --where " + '"calendar_id=' + cid + '"')
assert "Buffer: E2E_Dentist" in rows, rows

step("D-132: a task added for today on a planned day asks at once; Plan it in skips the re-check")
tap("Tasks")
tap("New task")
type_text("E2E_JustCameUp")
tap("Next")
tap("Yes, I know what to do")
tap("15 min")
expect("Is there a deadline?")
tap("Today", exact=True)
tap("Any time that day")
tap("No, just once")
tap("Skip")
tap("Save")
expect("“E2E_JustCameUp” is due today", timeout=10)
shot("deadlines_04_ask_after_save")
tap("Plan it in")
expect("Your day", timeout=20)
expect_absent("Still fine", wait=0.5)
expect("E2E_JustCameUp")
print("deadlines flow OK")
