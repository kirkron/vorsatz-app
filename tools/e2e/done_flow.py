"""
D-117/D-118/D-119: Settings → Planning. The pace setting is a switch; Completed tasks brings a task back or deletes it
(each with Undo); the keep-for limit deletes what is older. Seeds with the "insights" preset (done tasks, one of them
40 days old). Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import time
from ui import adb, tap, expect, expect_absent, shot, find, nodes, swipe, texts

PKG = "de.kronhardt.vorsatz"


def sh(*a):
    return adb("shell", *a)


def step(s):
    print("—", s, flush=True)


def present(label):
    return any(n["text"] == label for n in nodes())


def seen_when_scrolled(label):
    """Scrolls the list to its end; True if [label] showed up on the way."""
    found = present(label)
    for _ in range(5):
        swipe(540, 1900, 540, 700, 300)
        found = found or present(label)
    for _ in range(5):
        swipe(540, 700, 540, 1900, 200)
    return found


step("fresh state, seeded")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "insights").strip().splitlines()[-1]
assert "pace seeded" in out, out
sh("am", "start", "-n", f"{PKG}/.MainActivity")
expect("Plan now", timeout=20); time.sleep(1)
tap("Settings")
tap("Planning")

step("the pace setting is a switch")
expect("On: from what you finished on earlier days", exact=False)
tap("Learn how many tasks to suggest")
expect("Off:", exact=False)
tap("Learn how many tasks to suggest")
expect("On:", exact=False)
shot("done_00_planning")

step("completed tasks: bring back, undo")
tap("Completed tasks")
expect("done 0")
shot("done_01_list")
assert seen_when_scrolled("Old finished task")
tap("Bring back")                      # the first row: the most recent, "done 0"
expect("“done 0” is back in your tasks")
assert not present("done 0")
tap("Undo")
expect("done 0")

step("delete, undo")
tap("Delete")
expect("“done 0” deleted")
assert not present("done 0")
tap("Undo")
expect("done 0")

step("keep for 30 days deletes the old one")
adb("shell", "input", "keyevent", "BACK"); time.sleep(0.8)
tap("Keep completed tasks and history")
tap("30 days")
expect("Deletes what’s older now", exact=False)
tap("Save")
expect("30 days")
tap("Completed tasks")
expect("done 0")
time.sleep(1)
assert not seen_when_scrolled("Old finished task"), "older than 30 days: deleted"
shot("done_02_after_keep")
print("done_flow: OK")
