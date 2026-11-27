"""M6 end-to-end flow on the emulator (English locale): the trigger. Minimal and seeded (CLAUDE.md).

  1. fallback lock: fallback time = now + 2 min (seeded) → the lock engages at that time without any UI;
     a blocked app (Chrome) is sent home and covered (D-59)
  2. catch-up (FR-TRG-7): force-stop the app across the lock time (which cancels its alarm) → the next app start locks
  3. evening pre-planning (FR-PLN-10) via the reminder's link: plan tomorrow → "Tomorrow is planned"
  4. morning re-check (FR-TRG-5): today marked as pre-planned → Plan now → "Still fine" → foresight → unlocked
The alarm path itself (alarm in the morning window) is covered by TriggerPlannerTest; the 7-day exit criterion is
a field test on the phone.
"""
import os, re, sys, time
from ui import adb, tap, expect, find, swipe, shot, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

_hook = sys.excepthook
def _on_fail(t, v, tb):
    try: print("failure screenshot:", shot("m6_FAIL"))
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
    out = sh(*args).strip().splitlines()[-1]
    print(out)
    return out


def log():
    return sh("logcat", "-d", "-s", "VorsatzBlocker:D", "VorsatzTrigger:D", "VorsatzE2E:D")


def wait_log(text, timeout=20):
    end = time.time() + timeout
    while time.time() < end:
        if text in log():
            return
        time.sleep(1)
    raise AssertionError(f"log never showed {text!r}: " + log()[-1500:])


def in_minutes(n):
    h, m = map(int, sh("date", "+%H:%M").strip().split(":"))
    t = (h * 60 + m + n) % (24 * 60)
    return f"{t // 60:02d}:{t % 60:02d}"


def finish_foresight():
    expect("Same day, further out")
    for _ in range(6):
        swipe(540, 1800, 540, 500, 250)
    tap("Done")


step("fresh state, blocker on, Chrome blocked (seeded), no lock yet")
sh("pm", "clear", PKG)
for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("settings", "put", "global", s_, "0")
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("settings", "put", "secure", "enabled_accessibility_services", SERVICE)
sh("settings", "put", "secure", "accessibility_enabled", "1")
seed(block=CHROME)

step("1. fallback lock at now + 2 min")
sh("logcat", "-c")
at = in_minutes(2)
out = seed(fallback=at)
assert "FALLBACK" in out, out
assert "TRIGGER" in sh("dumpsys", "alarm").upper() and PKG in sh("dumpsys", "alarm"), "our exact alarm should be scheduled"
print("waiting for", at)
wait_log("fired Trigger", timeout=200)
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1); sh("logcat", "-c")
sh("monkey", "-p", CHROME, "-c", "android.intent.category.LAUNCHER", "1")
wait_log(f"overlay shown {CHROME}")
time.sleep(1)
top = sh("dumpsys", "activity", "activities").split("topResumedActivity")[1][:300]
assert CHROME not in top, f"D-59: Chrome must be sent to the background, top was {top}"
shot("m6_01_fallback_lock_overlay")

step("2. catch-up after a missed trigger")
# unlock by completing today's session, then reset the day markers through a fresh install state
sh("pm", "clear", PKG)
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("settings", "put", "secure", "enabled_accessibility_services", SERVICE)
seed(block=CHROME)
at = in_minutes(1)
seed(fallback=at)
# the blocker service would restart the app (and re-plan the alarm) right after a force-stop, so it goes off first
sh("settings", "put", "secure", "enabled_accessibility_services", "")
time.sleep(1)
sh("am", "force-stop", PKG)          # cancels the alarm, like a killed app or a phone that was off
print("waiting past", at)
time.sleep(75)
sh("logcat", "-c")
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
sh("settings", "put", "secure", "enabled_accessibility_services", SERVICE)
wait_log("caughtUp=true")
expect("Apps are paused")
shot("m6_02_caught_up")

step("3. evening pre-planning via the reminder link")
# same flags as the notification: NEW_TASK | CLEAR_TOP | SINGLE_TOP
sh("am", "start", "-W", "-f", "0x34000000", "-n", f"{PKG}/.MainActivity", "--ez", f"{PKG}.PLAN", "true", "--ez", f"{PKG}.TOMORROW", "true")
expect("Plan tomorrow")
tap("Tomorrow stays as it is")
tap("Tap again to confirm")
finish_foresight()
expect("Tomorrow is planned")
expect("The morning will be a quick check.", exact=False)
shot("m6_03_evening_done")
tap("Close")
expect("Apps are paused")          # planning tomorrow doesn't unlock today

step("4. morning re-check of a pre-planned day unlocks")
seed(preplanned_today=True)
tap("Plan now")
expect("You planned today last night")
shot("m6_04_recheck")
tap("Still fine")
finish_foresight()
expect("Day planned on purpose.")
tap("Close")
expect("Day planned")
print("\nM6 flow passed")
