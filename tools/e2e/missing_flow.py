"""
D-122: "Not today" asks what's missing (Fogg 2009) instead of pushing a task down. Seeds (SeedReceiver preset "missing")
a task set aside twice in the last two weeks, then: planning → "Not today" a third time → "What's missing?" →
too big → "Just start for 10 minutes" (Undo snackbar); the Tasks tab shows the help. Then the prompt: Tasks →
the task → "What's missing?" → "The right moment" → "Yes, let me know"; a forced free-time check posts the
notification "Time for …?" (the emulator's calendar is empty, so the time is free now).
Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import time
from ui import adb, tap, expect, expect_absent, shot

PKG = "de.kronhardt.vorsatz"


def sh(*a):
    return adb("shell", *a)


def step(s):
    print("—", s, flush=True)


step("fresh state, a task set aside twice")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "missing").strip().splitlines()[-1]
assert "missing seeded" in out, out
sh("am", "start", "-n", f"{PKG}/.MainActivity")

step("the third “Not today” asks what's missing")
expect("Plan now", timeout=20)
tap("Plan now")
tap("Not today: Fix the shelf", timeout=15)
expect("What’s missing?", timeout=5)
expect("Three times “Not today” in two weeks", exact=False)
shot("missing_01_sheet")
tap("It’s too big or too complicated")
expect("What would make it easier?")
shot("missing_02_ability")
tap("Just start for 10 minutes")
expect("From now on, Vorsatz suggests 10 minutes of “Fix the shelf”.", timeout=5)
expect_absent("What would make it easier?")
shot("missing_03_done")

step("the prompt: let me know when there's time")
adb("shell", "input", "keyevent", "BACK")
tap("Leave", timeout=5)
tap("Tasks", timeout=10)
expect("Start with 10 min", timeout=5)
tap("Fix the shelf")
tap("What’s missing?", timeout=5)
expect("When a task won’t get going", exact=False)
tap("The right moment")
expect("When would it fit?")
tap("Yes, let me know")
expect("Vorsatz lets you know when there’s time for “Fix the shelf”.", timeout=5)
shot("missing_04_prompt")

step("a free-time check posts the notification")
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "nudge_check").strip().splitlines()[-1]
assert "checked" in out, out
time.sleep(1)
notes = sh("dumpsys", "notification", "--noredact")
assert "Time for “Fix the shelf”?" in notes, "no free-time notification"
sh("cmd", "statusbar", "expand-notifications"); time.sleep(1)
expect("Plan it now", timeout=5)
shot("missing_05_notification")
sh("cmd", "statusbar", "collapse")
print("missing_flow: OK")
