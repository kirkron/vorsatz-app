"""M7 end-to-end flow on the emulator (English locale): check-ins. Minimal and seeded (CLAUDE.md).

Seeds (SeedReceiver preset m7) a task with a block ending ~70 s from now and a "Plan: …" block from yesterday, in the
local test calendar (D-55). Then:
  1. the check-in notification appears at the block's end; "Done" completes the task (M7 exit criterion);
  2. Today shows the block as done; its check button takes it back (task open again) and re-completes it;
  3. the session starts with the Yesterday card; "Done" on the planning block opens the breakdown; one part is
     added, which shows up in the task list, and the parent lost its "needs planning" state.
"""
import os, re, sys, time
from ui import adb, tap, expect, expect_absent, find, nodes, swipe, shot, texts, type_text, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("m7_FAIL"))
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


step("fresh state, seeded check-in and yesterday's planning block")
sh("settings", "put", "secure", "enabled_accessibility_services", "''")   # a blocker left on by m5 would cover the shade
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
setup_calendar()
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m7").strip().splitlines()[-1]
print(out)
assert "seeded" in out, out

step("1. check-in notification at the block's end → Done completes the task")
sh("input", "keyevent", "KEYCODE_HOME")
time.sleep(80)
sh("cmd", "statusbar", "expand-notifications"); time.sleep(1.5)
t = expect("How did “E2E_Report” go?", timeout=30)
# silent notifications start collapsed: expand ours to show its actions
for _ in range(4):                                     # it may already be expanded; the shade can also re-collapse it
    if "Done" in texts(): break
    exp = [n for n in nodes() if n["desc"] == "Expand" or n["text"] == "Expand"]
    t = find("How did “E2E_Report” go?")
    exp = min(exp, key=lambda n: abs(n["cy"] - t["cy"]))
    sh("input", "tap", str(exp["cx"]), str(exp["cy"])); time.sleep(1.5)
shot("m7_01_checkin")
tap("Done")
time.sleep(1.5)
# D-96: the same notification now asks "compared to the plan?"
t = expect("“E2E_Report”: compared to the plan?", timeout=10)
exp = [n for n in nodes() if n["desc"] == "Expand" or n["text"] == "Expand"]   # silent: starts collapsed
if exp and "Longer" not in texts():
    exp = min(exp, key=lambda n: abs(n["cy"] - t["cy"]))
    sh("input", "tap", str(exp["cx"]), str(exp["cy"])); time.sleep(1)
shot("m7_01b_timing")
tap("Longer")
time.sleep(1.5)
expect_absent("compared to the plan?", exact=False, wait=3)
sh("cmd", "statusbar", "collapse")
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(1.5)
tap("Tasks")
time.sleep(1)
assert "E2E_Report" not in texts(), "the report task should be completed by the check-in"
expect("E2E_Thesis")

step("2. Today: the block shows as done; the check button takes it back and re-completes it")
tap("Today", exact=True)
expect("E2E_Report is done. Tap to take it back.")
shot("m7_02_today_done")
tap("E2E_Report is done. Tap to take it back.")
expect("Complete E2E_Report")
tap("Tasks"); expect("E2E_Report"); tap("Today", exact=True)
tap("Complete E2E_Report")
expect("compared to the plan?", exact=False)            # D-107: like the check-in
tap("Skip")
expect("“E2E_Report” done.")

step("3. Yesterday card → Done on the planning block → breakdown → one part")
tap("Plan now")
expect("Yesterday at a glance")
expect("1 block planned", exact=False)
shot("m7_03_yesterday")
tap("Done")
expect("Break it down")
expect("What’s the first part?")
type_text("E2E Part one")
tap("Next")
tap("15 min")                                           # no first step any more (D-67)
expect("Another part?")
tap("That’s all")
expect("Yesterday at a glance")
tap("Continue")
expect("Your day")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
tap("Leave")
tap("Tasks")
expect("E2E Part one")
shot("m7_04_tasks")
print("\nM7 flow passed")
