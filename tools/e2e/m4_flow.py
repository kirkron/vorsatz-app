"""M4 end-to-end flow on the emulator (English locale): planning session → block written to the primary calendar.

Emulators have no Google account, and the calendar provider deletes calendars of accounts that don't exist, so a
fake "com.google" calendar doesn't survive. Instead the flow adds a LOCAL primary calendar and drops the debug-only
flag file files/e2e_write_local (SessionViewModel), which lets a local calendar stand in for the Google one.
It adds two events, creates tasks through the tunnel, then runs sessions:
  1. suggestions: set aside + Bring back, drag a card, Add, write (permission + confirm), foresight, end note,
     and checks the written event (title, [Vorsatz] marker, time zone, 15-min reminder) = M4 exit criterion;
  2. "Today stays as it is" (two-step), prep task from foresight (discarded);
  3. minimal mode with one task.
"""
import os, re, sys, time
from ui import adb, tap, type_text, expect, expect_absent, find, nodes, swipe, shot, texts, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data and adds a test calendar")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("m4_FAIL"))
    except Exception: pass
    _hook(t, v, tb)
sys.excepthook = _on_fail

PKG = "de.kronhardt.vorsatz"
ACC = "vorsatz.e2e"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)


def content_query(uri, projection, where):
    return sh("content", "query", "--uri", uri, "--projection", projection, "--where", f"\"{where}\"")


def setup_calendar():
    step("test calendar (fake Google primary) + events")
    sync = f"content://com.android.calendar/calendars?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
    if "Row:" not in content_query("content://com.android.calendar/calendars", "_id", f"account_name='{ACC}'"):
        out = sh("content", "insert", "--uri", f"'{sync}'",
                 "--bind", f"account_name:s:{ACC}", "--bind", "account_type:s:LOCAL", "--bind", "name:s:e2e",
                 "--bind", f"calendar_displayName:s:{ACC}", "--bind", "calendar_access_level:i:700",
                 "--bind", f"ownerAccount:s:{ACC}", "--bind", "visible:i:1", "--bind", "sync_events:i:1",
                 "--bind", "calendar_color:i:-12627531", "--bind", "isPrimary:i:1")
        print(out.strip())
    rows = content_query("content://com.android.calendar/calendars", "_id", f"account_name='{ACC}'")
    cid = re.search(r"_id=(\d+)", rows).group(1)
    # events and blocks from earlier runs would be found instead of this run's
    sh(f"content delete --uri 'content://com.android.calendar/events?caller_is_syncadapter=true&account_name={ACC}&account_type=LOCAL' --where \"calendar_id={cid}\"")
    now = int(sh("date", "+%s").strip())
    def event(title, start, minutes):
        if "Row:" in content_query("content://com.android.calendar/events", "_id", f"calendar_id={cid} AND title='{title}' AND dtstart={start * 1000}"):
            return
        ev_uri = f"content://com.android.calendar/events?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
        sh("content", "insert", "--uri", f"'{ev_uri}'", "--bind", f"calendar_id:i:{cid}", "--bind", f"title:s:{title}",
           "--bind", f"dtstart:l:{start * 1000}", "--bind", f"dtend:l:{(start + minutes * 60) * 1000}", "--bind", "eventTimezone:s:UTC")
    hour = now - now % 3600
    event("E2E_Lecture", hour + 2 * 3600, 60)                 # today, in two hours
    event("E2E_Board", hour + 7 * 86400 + 3600, 60)           # same time of day + 7 days
    return cid


def new_task(title, est="30 min", deadline="Tomorrow", first=None):
    tap("Tasks")
    tap("New task")
    expect("What do you want to get done?")
    type_text(title)
    tap("Next")
    tap("Yes, I know what to do")
    tap(est)
    tap(deadline)
    if deadline != "None":
        tap("Any time that day")
    tap("No, just once")
    expect("What’s the first tiny step?")
    if first:
        type_text(first); tap("Next")
    else:
        tap("Skip")
    expect("Anything else to remember?")
    tap("Skip")
    tap("Save")
    expect(title)


def snack(text, timeout=8):
    return expect(text, timeout=timeout)


# ------------------------------------------------------------------------------------------------ setup
step("fresh install state")
adb("shell", "pm", "clear", PKG, check=False)
for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s, "0")
sh("pm", "grant", PKG, "android.permission.READ_CALENDAR")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
cid = setup_calendar()
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(2)

step("tasks: seeded by the debug-only SeedReceiver (typing through the tunnel is m2_flow's job)")
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m4").strip().splitlines()[-1])
tap("Tasks")
expect("E2E_Seminar"); expect("E2E_Ink"); expect("E2E_Landlord")

# ------------------------------------------------------------------------------------------------ session 1
step("Today tab: plan card")
tap("Today", exact=True)
expect("Plan your day")
expect("Takes a few minutes.")
shot("m4_01_today_card")
tap("Plan now")
expect("Your day")
expect("1 / 2")
expect("E2E_Seminar · Open the PDF")
expect("Today stays as it is")
shot("m4_02_session_today")

step("Not today + Undo, then set aside again + Bring back")
n = find("E2E_Ink")
row = [x for x in nodes() if x["text"] == "Not today" and abs(x["cy"] - n["cy"]) < 120]
assert row, "no 'Not today' next to E2E_Ink"
adb("shell", "input", "tap", str(row[0]["cx"]), str(row[0]["cy"])); time.sleep(0.8)
snack("“E2E_Ink” set aside for today.")
tap("Undo")
expect("E2E_Ink")
time.sleep(1)
expect_absent("set aside for today.")
n = find("E2E_Ink")
row = [x for x in nodes() if x["text"] == "Not today" and abs(x["cy"] - n["cy"]) < 120]
adb("shell", "input", "tap", str(row[0]["cx"]), str(row[0]["cy"])); time.sleep(0.8)
snack("“E2E_Ink” set aside for today.")
tap("Set aside (1)")
expect("Set aside today")
shot("m4_03_set_aside")
tap("Bring back")
expect("E2E_Ink")

step("drag the Landlord card by its handle")
h = find("Drag to move E2E_Landlord")
adb("shell", "input", "swipe", str(h["cx"]), str(h["cy"]), str(h["cx"]), str(h["cy"] + 260), "900"); time.sleep(1)
print("after drag:", [t for t in texts() if t in ("Moved.", "No free time there, so it went back.")])
shot("m4_04_after_drag")

step("Add the seminar suggestion -> Continue -> permission -> confirm -> write")
s = find("E2E_Seminar · Open the PDF")
add = [x for x in nodes() if x["text"] == "Add" and abs(x["cy"] - s["cy"]) < 120]
adb("shell", "input", "tap", str(add[0]["cx"]), str(add[0]["cy"])); time.sleep(0.8)
snack("Added “E2E_Seminar · Open the PDF”.")
expect("1 new block")
shot("m4_05_added")
tap("Continue")
# system permission dialog (WRITE_CALENDAR)
for label in ("Allow", "ALLOW", "While using the app"):
    try:
        tap(label, timeout=4); break
    except AssertionError:
        continue
expect("Add 1 block to")
expect("Each gets a reminder 15 minutes before it starts.")
shot("m4_06_confirm")
tap("Add", exact=True)

step("foresight: sections, scroll to the end, Done")
expect("Same day, further out")
expect("In 1 week")
expect("E2E_Board")
shot("m4_07_foresight")
for _ in range(6):
    swipe(540, 1800, 540, 500, 250)
expect("In 4 weeks")
tap("Done")
expect("Day planned on purpose.")
expect("1 block added to your calendar.")
shot("m4_08_done")
tap("Close")

step("M4 exit criterion: the written event in the primary (Google) calendar")
rows = content_query("content://com.android.calendar/events", "_id:title:description:eventTimezone:dtstart:dtend:hasAlarm",
                     f"calendar_id={cid} AND title LIKE 'E2E_Seminar%'")
print(rows.strip())
assert "title=E2E_Seminar · Open the PDF" in rows, "title format"
assert "description=[Vorsatz]" in rows, "marker"
assert "hasAlarm=1" in rows, "hasAlarm"
eid = re.search(r"_id=(\d+)", rows).group(1)
start, end = map(int, re.search(r"dtstart=(\d+).*dtend=(\d+)", rows).groups())
assert end - start == 45 * 60 * 1000, f"duration {(end - start) / 60000} min"
rem = content_query("content://com.android.calendar/reminders", "minutes:method", f"event_id={eid}")
print(rem.strip())
assert "minutes=15" in rem and "method=1" in rem, "15-min alert reminder"
tz = sh("getprop", "persist.sys.timezone").strip()
assert f"eventTimezone={tz}" in rows, f"time zone {tz}"

step("Today tab: card says planned, the block shows as planned")
expect("Day planned")
expect("1 block added to your calendar.")
expect("E2E_Seminar · Open the PDF", exact=False)
shot("m4_09_today_planned")

# ------------------------------------------------------------------------------------------------ session 2
step("Plan again: the written task isn't suggested again; two-step 'Today stays as it is'")
tap("Plan again")
expect("Your day")
expect_absent("Add 1 block")
tap("Today stays as it is")
expect("Tap again to confirm")
shot("m4_10_armed")
tap("Tap again to confirm")
expect("Same day, further out")

step("prep task from foresight opens the tunnel prefilled, discard returns to the session")
tap("Add a prep task for E2E_Board")
expect("What do you want to get done?")
expect("Prepare: E2E_Board")
shot("m4_11_prep")
tap("Close")
tap("Discard")
expect("Same day, further out")
for _ in range(6):
    swipe(540, 1800, 540, 500, 250)
tap("Done")
expect("Confirmed as it was.")
tap("Close")

# ------------------------------------------------------------------------------------------------ session 3
step("minimal mode: one task, written")
tap("Plan again")
tap("Minimal")
expect("Pick at most one thing that must happen today")
shot("m4_12_minimal")
tap("E2E_Landlord", exact=False)
tap("Continue")
expect("Add 1 block to")
tap("Add", exact=True)
expect("Same day, further out")
for _ in range(6):
    swipe(540, 1800, 540, 500, 250)
tap("Done")
expect("1 block added to your calendar.")
tap("Close")
rows = content_query("content://com.android.calendar/events", "title", f"calendar_id={cid} AND description LIKE '[Vorsatz]%'")
assert rows.count("Row:") == 2, rows
print("\nM4 flow passed")
