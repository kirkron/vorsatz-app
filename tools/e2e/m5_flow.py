"""M5 end-to-end flow on the emulator (English locale): the lock.

Minimal by design (CLAUDE.md): blocklist and lock are seeded through the debug-only SeedReceiver, the blocker is
switched on with `settings put secure`, and only the lock UI itself is driven:
  1. a blocked app (Chrome) shows the overlay;
  2. [Plan now] → session → "Today stays as it is" → foresight → Done → "Continue to Chrome": no overlay any more
     (M5 exit criterion: a blocked app shows the overlay; completing a session unlocks);
  3. lock again → hold for emergency access → 5 min → Chrome opens; Settings shows the emergency window.
"""
import os, sys, time
from ui import finish_foresight, adb, tap, expect, expect_absent, find, swipe, shot, texts, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data and changes accessibility settings")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("m5_FAIL"))
    except Exception: pass
    _hook(t, v, tb)
sys.excepthook = _on_fail

PKG = "de.kronhardt.vorsatz"
CHROME = "com.android.chrome"
SERVICE = f"{PKG}/{PKG}.lock.BlockerService"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)


def seed(**extras):
    args = ["am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver"]
    for k, v in extras.items():
        args += (["--ez", k, "true" if v else "false"] if isinstance(v, bool) else ["--es", k, v])
    print(sh(*args).strip().splitlines()[-1])


def open_chrome():
    sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1.5)
    sh("logcat", "-c")
    sh("monkey", "-p", CHROME, "-c", "android.intent.category.LAUNCHER", "1")


# uiautomator suspends accessibility services while it reads the screen, which removes the overlay. So while the
# overlay is up, this flow reads the blocker's debug log instead and taps the positions the overlay logs (D-55).
def log():
    return sh("logcat", "-d", "-s", "VorsatzBlocker:D", "VorsatzE2E:D")


def wait_log(text, timeout=15):
    end = time.time() + timeout
    while time.time() < end:
        if text in log():
            return
        time.sleep(0.5)
    raise AssertionError(f"log never showed {text!r}: " + log()[-1500:])


def pos(tag):
    wait_log(f"VorsatzE2E: {tag} ")
    x, y = [l for l in log().splitlines() if f"VorsatzE2E: {tag} " in l][-1].split(f"{tag} ")[1].split()[:2]
    return x, y


step("fresh state, blocker on, Chrome blocked + locked (seeded)")
sh("logcat", "-G", "16M")          # Chrome is chatty; keep the blocker's lines in the ring buffer
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("am", "force-stop", CHROME)
sh("settings", "put", "secure", "enabled_accessibility_services", SERVICE)
sh("settings", "put", "secure", "accessibility_enabled", "1")
seed(block=CHROME, lock=True)
time.sleep(2)

step("1. Chrome shows the block overlay")
open_chrome()
wait_log(f"overlay shown {CHROME}")
pos("plan_now"); pos("emergency_hold")      # postpone only shows before the latest time (14:00); unit-tested
time.sleep(1)
shot("m5_01_overlay")

step("2. Plan now → session → today stays → foresight → Done → Continue to Chrome")
x, y = pos("plan_now")
sh("input", "tap", x, y)
expect("Your day")
tap("Today stays as it is")
tap("Tap again to confirm")
finish_foresight()
expect("Day planned on purpose.")
expect("Continue to Chrome")
shot("m5_02_done")
n = find("Continue to Chrome")
sh("logcat", "-c")
sh("input", "tap", str(n["cx"]), str(n["cy"]))
wait_log(f"evaluate pkg={CHROME} locked=false")
assert "overlay shown" not in log(), "unlocked: Chrome must not be covered"
shot("m5_03_chrome_unlocked")

step("3. lock again → emergency access (hold 3 s) → 5 min")
# from the home screen: locking while Chrome is in front would send it home and show the overlay right away (D-59)
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1)
seed(block=CHROME, lock=True)
open_chrome()
wait_log(f"overlay shown {CHROME}")
x, y = pos("emergency_hold")
sh("input", "swipe", x, y, x, y, "3600")
x, y = pos("emergency_5")
shot("m5_04_emergency")
sh("input", "tap", x, y)
wait_log("overlay hidden")
wait_log(f"evaluate pkg={CHROME} locked=false")         # D-59: emergency access reopens the blocked app

step("Settings: lock state and blocked apps")
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(1.5)
tap("Settings")
expect("Emergency access until", exact=False)          # the Lock row shows the state (D-69)
tap("Lock")
expect("Blocker is on.")                               # information lives in the card
shot("m5_05a_lock_settings")
tap("Blocked apps")
expect("Chrome")
shot("m5_05_blocked_apps")
print("\nM5 flow passed")

step("lock setup tunnel renders every step")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
swipe(540, 1700, 540, 700, 300)
tap("Run lock setup again")
expect("Distracting apps wait until you’ve planned")
tap("Next")
expect("Which app wakes you?")                        # M6 steps
tap("Any clock app")
tap("Next")
expect("On days without an alarm, when should the lock start?")
tap("Next")
expect("Lock at")
tap("Next")
expect("Postpone until at most")
tap("Next")
expect("What should wait until you’ve planned?")
expect("Especially distracting")                       # D-71: all apps, distracting ones first
expect("Chrome")
shot("m5_06_setup_block")
tap("Next")
expect("These always stay available")
tap("Next")
expect("First: allow restricted settings")            # D-88 (Android 13+); the blocker is on, so nothing to do
expect("The blocker is already on, nothing to do here.")
tap("Next")
expect("Turn on the blocker")
expect("Blocker is on")
tap("Next")
for _ in range(3):                         # notifications (API 33+), battery, exit
    t = " ".join(texts())
    if "You can always get out" in t:
        break
    tap("Later") if "Later" in t else tap("Next")
expect("You can always get out")
tap("Finish")
expect("Blocked apps")

step("D-93: a settings row opens only its own steps, and Back leads back to Settings")
tap("Lock on days without an alarm")
expect("On days without an alarm, when should the lock start?")
expect("1 / 3")
sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
expect("Blocked apps")                                 # back on the Lock page, not in the tunnel
tap("Alarm source")
expect("Which app wakes you?")
expect_absent("1 / ")                                  # a single screen: no progress
tap("Done")
expect("Blocked apps")
print("\nM5 flow passed (incl. setup tunnel)")

# leave the emulator as other flows expect it: blocker off, app stopped (m7 waits on the home screen)
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("am", "force-stop", PKG)
