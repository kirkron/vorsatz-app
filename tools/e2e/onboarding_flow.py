"""First run and lock hints (D-87) on the emulator. Minimal and seeded (CLAUDE.md):

  1. fresh install: the welcome screen asks for calendar access; granting it opens the lock setup tunnel (once);
  2. leaving the tunnel: Today shows "Set up the lock"; "Not now" hides it;
  3. lock set up (seeded) but the blocker (accessibility service) off, as after a reinstall or an import: Today shows
     "Pausing apps is off" with "Turn on", which opens the setup at "allow restricted settings" (D-88), then the blocker.
"""
import os, sys, time
from ui import adb, tap, expect, expect_absent, find, shot, texts, SERIAL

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

step("2. leaving the tunnel: Today offers the setup; Not now hides it")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
if "Set up the lock" not in texts() and "Today" not in texts():
    sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
for _ in range(3):                                              # the tunnel may ask "Leave the setup?"
    if "Takes about two minutes." in " ".join(texts()):
        break
    for label in ("Leave", "Close", "Quit"):
        if label in texts():
            tap(label); time.sleep(1); break
    else:
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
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

print("\nOnboarding flow passed")
