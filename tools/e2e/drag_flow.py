"""Planning-grid drag check (D-84, D-85) on the emulator. Minimal and seeded (CLAUDE.md): tasks via SeedReceiver
preset m4, one calendar event, then only the drag itself is driven with raw motion events:

  1. an added block, held and dragged to the bottom edge, auto-scrolls the grid and lands much later than it started;
  2. a suggestion card dragged by its handle moves, without a snackbar.

Feel (smoothness, haptics) can't be checked here: try it on a phone.
"""
import os, re, sys, time
from ui import adb, tap, expect, find, nodes, shot, texts, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("drag_FAIL"))
    except Exception: pass
    _hook(t, v, tb)
sys.excepthook = _on_fail

PKG = "de.kronhardt.vorsatz"
ACC = "vorsatz.e2e"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)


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
    now = int(sh("date", "+%s").strip())
    hour = now - now % 3600
    ev_uri = f"content://com.android.calendar/events?caller_is_syncadapter=true\\&account_name={ACC}\\&account_type=LOCAL"
    sh("content", "insert", "--uri", f"'{ev_uri}'", "--bind", f"calendar_id:i:{cid}", "--bind", "title:s:E2E_Lecture",
       "--bind", f"dtstart:l:{(hour + 2 * 3600) * 1000}", "--bind", f"dtend:l:{(hour + 3 * 3600) * 1000}", "--bind", "eventTimezone:s:UTC")


def motion(kind, x, y):
    sh("input", "motionevent", kind, str(int(x)), str(int(y)))


def block_node(title):
    return next(n for n in nodes() if n["desc"].startswith(f"{title}, ") and "will be added" in n["desc"])


def block_start(title):
    """Start time of an added block, from its TalkBack label ("E2E_X, 9:05 AM – 9:50 AM, will be added. …")."""
    d = block_node(title)["desc"]
    return d.split(", ")[1].split(" – ")[0]


def minutes(hm):
    t = time.strptime(hm.replace(" ", " "), "%I:%M %p")
    return t.tm_hour * 60 + t.tm_min


step("fresh state, seeded tasks and one event")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
setup_calendar()
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(2)
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m4").strip().splitlines()[-1])
tap("Plan now")
expect("Your day")

step("1. hold an added block, drag it to the bottom edge: the grid scrolls and the block lands much later")
tap("Add E2E_Seminar")
time.sleep(1)
before = block_start("E2E_Seminar")
b = block_node("E2E_Seminar")
grid_bottom = max(n["cy"] for n in nodes() if n["text"] == "Continue") - 140    # just above the bottom bar
motion("DOWN", b["cx"], b["cy"])
time.sleep(0.9)                                                                  # long press picks it up
for k in range(1, 11):                                                           # move down in steps
    motion("MOVE", b["cx"], b["cy"] + (grid_bottom - b["cy"]) * k / 10)
    time.sleep(0.03)
time.sleep(2.5)                                                                  # hold at the edge: auto-scroll
motion("UP", b["cx"], grid_bottom)
time.sleep(1.5)
after = block_start("E2E_Seminar")
print(f"block: {before} -> {after}")
assert minutes(after) - minutes(before) >= 90, f"expected the edge to scroll the block well down: {before} -> {after}"
shot("drag_01_block_moved")

step("2. a suggestion dragged by its handle moves (no snackbar for moves)")
for _ in range(6):                                                               # back up to the morning
    sh("input", "swipe", "540", "900", "540", "1900", "150")
time.sleep(0.8)
for _ in range(12):                                                              # then down until the card shows
    if any(n["desc"] == "Drag to move E2E_Landlord" and 400 < n["cy"] < 1700 for n in nodes()):
        break
    sh("input", "swipe", "540", "1500", "540", "1100", "300"); time.sleep(0.6)
h = find("Drag to move E2E_Landlord")
card_before = next(t for t in texts() if " – " in t and t[0].isdigit() and t in [n["text"] for n in nodes() if abs(n["cy"] - h["cy"]) < 60])
target_y = h["cy"] - 300
motion("DOWN", h["cx"], h["cy"])
for k in range(1, 11):
    motion("MOVE", h["cx"], h["cy"] + (target_y - h["cy"]) * k / 10)
    time.sleep(0.03)
time.sleep(0.4)
motion("UP", h["cx"], target_y)
time.sleep(1.5)
h2 = find("Drag to move E2E_Landlord")
card_after = next(t for t in texts() if " – " in t and t[0].isdigit() and t in [n["text"] for n in nodes() if abs(n["cy"] - h2["cy"]) < 60])
print(f"suggestion: {card_before} -> {card_after}")
assert card_after != card_before, "the suggestion should have moved"
assert "Moved." not in texts(), "moves don't show a snackbar any more"
shot("drag_02_suggestion")

print("\nDrag flow passed")
