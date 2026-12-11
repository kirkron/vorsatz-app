"""
D-115: the statistics screen "What Vorsatz plans with". Seeds (SeedReceiver preset "insights") six earlier planned days,
calibration answers, a recurring task with adjustments, evening starts and lower-ranked tasks, then:
Settings → Planning → What Vorsatz plans with → the explainer asks first → the five sections; leaving and coming back
asks again (every visit). D-116: the done-per-day grid, folded rule texts, squares for recurring tasks, chips for
lower-ranked tasks (a tap says why).
Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import time
from ui import adb, tap, expect, expect_absent, shot, swipe, texts

PKG = "de.kronhardt.vorsatz"


def sh(*a):
    return adb("shell", *a)


def step(s):
    print("—", s, flush=True)


step("fresh state, seeded data for every section")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "insights").strip().splitlines()[-1]
assert "pace seeded" in out, out
sh("am", "start", "-n", f"{PKG}/.MainActivity")

step("Settings → Planning → What Vorsatz plans with: the explainer first")
expect("Plan now", timeout=20); time.sleep(1)
tap("Settings")
tap("Planning")
tap("What Vorsatz plans with")
expect("Before you look")
expect("Unfinished tasks say nothing about your worth.", exact=False)
expect_absent("How many tasks are suggested", wait=0.5)
tap("Why this page asks first")
expect("Etkin, 2016", exact=False)
shot("insights_00_gate")
tap("I understand: unfinished tasks don’t measure my worth")

step("the sections")
expect("How many tasks are suggested")
expect("tasks per free hour", exact=False)
expect("Tap a day to see its number.")
expect("counts for learning")
expect_absent("A stronger color means more got done", wait=0.3)
tap("How it works")
expect("A stronger color means more got done", exact=False)
shot("insights_01_pace")
tap("Minutes")
expect("of the free time", exact=False)
seen = set(texts())
for i in range(6):
    swipe(540, 1800, 540, 1100, 400); time.sleep(0.8)
    seen |= set(texts())
    shot(f"insights_0{i + 2}")
for want in ("How time estimates are adjusted", "Recurring tasks", "Evening reminder", "Ranked lower in suggestions",
             "Water the plants", "Reset the learned evening time", "Clean the bike"):
    assert any(want in v for v in seen), want
assert not any("in a row" in v for v in seen), "the reason shows only after a tap"
tap("Clean the bike")
expect("Clean the bike: done without a block 2× in a row")
shot("insights_09_chip")

step("every visit asks again")
adb("shell", "input", "keyevent", "BACK"); time.sleep(0.8)
tap("What Vorsatz plans with")
expect("Before you look")
print("insights_flow: OK")
