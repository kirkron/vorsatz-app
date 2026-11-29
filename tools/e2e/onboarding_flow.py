"""First run and lock hints (D-87) on the emulator. Minimal and seeded (CLAUDE.md):

  1. fresh install: the welcome screen asks for calendar access; granting it opens the lock setup tunnel (once);
  2. leaving the tunnel: the quick-capture screen follows once (D-91; the tile is added through the system dialog),
     then Today shows "Set up the lock"; "Not now" hides it;
  3. lock set up (seeded) but the blocker (accessibility service) off, as after a reinstall or an import: Today shows
     "Pausing apps is off" with "Turn on", which opens the setup at "allow restricted settings" (D-88), then the blocker.
"""
import os, sys, time
from ui import adb, tap, expect, expect_absent, find, shot, texts, nodes, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("onboarding_FAIL"))
    except Exception: pass
    _hook(t, v, tb)
sys.excepthook = _on_fail

PKG = "de.kronhardt.vorsatz"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)

step("fresh install state, no permissions, blocker off")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("cmd", "statusbar", "remove-tile", f"{PKG}/.capture.NewTaskTileService")   # so the "Add tile?" dialog shows (D-91)
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(2)

step("1. welcome → allow calendar access → the lock setup opens")
tap("Allow calendar access")
time.sleep(1.5)
tap("Allow", timeout=10)                                        # the system permission dialog
expect("Distracting apps wait until you’ve planned", timeout=10)
shot("onboarding_01_setup")
# regression (0.11.1 on the phone): on the first visit, a tapped alarm-app option was saved but not drawn
tap("Next")
expect("Which app wakes you?")
for option in ("Any clock app", "Clock"):
    if option not in texts():
        continue
    tap(option); time.sleep(0.8)
    xml = adb("shell", "uiautomator", "dump", "/sdcard/d.xml", check=False) and adb("shell", "cat", "/sdcard/d.xml")
    import re
    sel = [b for b in re.findall(r'checked="true"[^>]*bounds="\[\d+,(\d+)\]', xml)]
    row = find(option)
    assert any(abs(int(y) - row["y1"]) < 120 for y in sel), f"{option!r} was tapped but isn't shown as selected"
tap("Back")

step("2. leaving the tunnel: quick capture, then Today offers the setup; Not now hides it")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
for _ in range(3):                                              # the tunnel may ask "Leave the setup?"
    if "Catch a thought in seconds." in texts():                # D-91: the quick-capture screen follows the setup
        break
    for label in ("Leave", "Close", "Quit"):
        if label in texts():
            tap(label); time.sleep(1); break
    else:
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
step("2a. quick capture (D-91) follows the lock setup, once")
expect("Catch a thought in seconds.", timeout=10)
expect("Touch and hold the Vorsatz icon on your home screen, then tap “New task”.")
shot("onboarding_02a_capture")
tap("Add tile"); time.sleep(2)                                  # Android 13+: the system's "Add tile?" dialog
shot("onboarding_02b_tile_dialog")
dialog = [n for n in nodes() if n["text"] in ("Add tile", "Add") and n["pkg"] != PKG]
assert dialog, f"no system dialog to add the tile: {texts()}"
adb("shell", "input", "tap", str(dialog[0]["cx"]), str(dialog[0]["cy"])); time.sleep(1.5)
expect("Tile added")
assert "new_task" in sh("dumpsys", "shortcut"), "launcher shortcut 'New task' isn't registered"
tap("Done")
expect("Set up the lock")
expect("Choose which apps wait until you’ve planned, and when. Takes about two minutes.")
shot("onboarding_02_hint")
tap("Not now")
expect_absent("Takes about two minutes.")

step("3. lock set up but blocker off (as after a reinstall / import): Today says so")
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "block", "com.android.chrome").strip().splitlines()[-1])
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1)
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(2)
expect("Pausing apps is off")
shot("onboarding_03_blocker_off")
tap("Turn on")
expect("First: allow restricted settings")                     # D-88: a reinstall resets it, so "Turn on" starts here
expect("Allow restricted settings")                            # the sketch of the ⋮ menu
shot("onboarding_04_restricted")
tap("Next")
expect("Turn on the blocker")

step("4. Settings → Quick capture opens the same screen")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
for _ in range(3):
    if "Settings" in texts(): break
    for label in ("Leave", "Close", "Quit"):
        if label in texts(): tap(label); time.sleep(1); break
    else: sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
tap("Settings"); time.sleep(1)
tap("Quick capture")
expect("Catch a thought in seconds.")
expect("Tile added")                                            # remembered (onTileAdded)
tap("Done")

print("\nOnboarding flow passed")
