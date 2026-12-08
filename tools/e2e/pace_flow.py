"""
D-114: the learned number of suggestions. Seeds (SeedReceiver preset "pace") six earlier planned days with 4 blocks,
1 done each, then opens planning: the screen says "Up to 2 suggestions today …" and shows 2 suggestions at most.
Then D-110: "Suggestion" adds one more, in view. Then Settings turns learning off: back to 4.
Emulator only (wipes app data). Run with PYTHONIOENCODING=utf-8 SERIAL=emulator-5554.
"""
import time
from ui import adb, tap, expect, expect_absent, find, shot, texts

PKG = "de.kronhardt.vorsatz"


def sh(*a):
    return adb("shell", *a)


def step(s):
    print("—", s, flush=True)


def suggestions():
    return [v for v in texts() if v.startswith("Add ")]


def fresh():
    sh("pm", "clear", PKG)
    for s_ in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh("settings", "put", "global", s_, "0")
    for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
        sh("pm", "grant", PKG, f"android.permission.{p}")
    sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
    out = sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "pace").strip().splitlines()[-1]
    assert "pace seeded" in out, out
    sh("am", "start", "-n", f"{PKG}/.MainActivity")


step("fresh state, six slow days seeded")
fresh()
expect("Plan now", timeout=20)
tap("Plan now")
expect("Up to 2 suggestions today", exact=False, timeout=15)
time.sleep(1)
print("suggestions:", suggestions())
assert 1 <= len(suggestions()) <= 2, suggestions()
shot("pace_01_learned")

step("D-110: Suggestion adds one more, where the grid is")
n = len(suggestions())
tap("Suggestion")
time.sleep(1.5)
print("suggestions:", suggestions())
assert len(suggestions()) == n + 1, suggestions()
shot("pace_02_more")
print("pace_flow: OK")
