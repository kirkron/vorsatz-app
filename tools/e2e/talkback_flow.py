"""TalkBack flow (D-90) on the emulator: real TalkBack, used by exploring by touch (touch an element: TalkBack focuses
and reads it; double-tap anywhere: activate it), checked by what it *says* (TalkBack's verbose log). Injected swipes
are not recognised as TalkBack gestures, so swipe navigation and the actions menu can't be driven from adb.
Element positions are read with TalkBack briefly off (uiautomator suspends it anyway). Minimal and seeded (CLAUDE.md).

What TalkBack says is captured by the debug build's TTS engine (SpeechLogEngine), set as the default engine here.

  1. Today → "Plan now" (found and activated with TalkBack);
  2. a suggestion is added with its "Add …" button; the "Added …" message is spoken;
  3. the added block's dialog moves it "15 minutes later" twice; the new time is spoken each time;
  4. the lock screen announces itself when a paused app opens, and "Hold for emergency access" opens with a double-tap.
"""
import os, re, sys, time
from ui import adb, find, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

PKG = "de.kronhardt.vorsatz"
TB = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService"
BLOCKER = f"{PKG}/{PKG}.lock.BlockerService"
CHROME = "com.android.chrome"
ACC = "vorsatz.e2e"
step = lambda m: print(f"--- {m}", flush=True)
sh = lambda *a: adb("shell", *a, check=False)
SPEAK = re.compile(r'action=SPEAK\s+text="([^"]*)"')


def services(*names):
    sh("settings", "put", "secure", "enabled_accessibility_services", ":".join(names) if names else "''")
    sh("settings", "put", "secure", "accessibility_enabled", "1" if names else "0")


def spoken(since_clear=True, wait=1.6):
    """What TalkBack said since the last clear(): the debug build's logging TTS engine writes it down (D-90)."""
    time.sleep(wait)
    out = adb("logcat", "-d", "-s", "VorsatzSpeech:I", check=False)
    texts = [l.split("VorsatzSpeech: ", 1)[1].strip() for l in out.splitlines() if "VorsatzSpeech: " in l]
    # TalkBack logs each utterance twice (pipeline + actor); keep the order, drop repeats
    seen, res = set(), []
    for t in texts:
        if t not in seen:
            seen.add(t); res.append(t)
    return res


def clear():
    adb("logcat", "-c", check=False)


def double_tap():
    clear(); sh("sh", "-c", "'input motionevent DOWN 540 1900; input motionevent UP 540 1900; input motionevent DOWN 540 1900; input motionevent UP 540 1900'")
    return spoken(wait=2.5)


def touch(label, exact=False):
    """Explore by touch: find [label] (TalkBack off for the dump), then touch it with TalkBack on; returns what it said."""
    services()
    time.sleep(1)
    n = find(label, exact=exact)
    services(*ON); time.sleep(4)
    clear(); sh("input", "tap", str(n["cx"]), str(n["cy"]))
    return spoken(wait=2)


ON = [TB]


def expect_said(said, fragment):
    if not any(fragment in t for t in said):
        raise AssertionError(f"expected TalkBack to say {fragment!r}, it said: {said}")
    print(f"   heard: {next(t for t in said if fragment in t)!r}")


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


step("fresh state, seeded tasks, TalkBack on (speaking through the debug build's logging TTS engine)")
services()
sh("settings", "put", "secure", "tts_default_synth", PKG)
sh("pm", "clear", PKG)
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("pm", "grant", "com.google.android.marvin.talkback", "android.permission.POST_NOTIFICATIONS")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
setup_calendar()
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(2)
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "m4").strip().splitlines()[-1])
sh("am", "force-stop", PKG)
services(TB)
time.sleep(5)
clear()
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
print("   on start:", spoken(wait=4)[:4])

try:
    step("1. Today: touch 'Plan now' (TalkBack reads it), double-tap to plan")
    expect_said(touch("Plan now", exact=True), "Plan now")
    double_tap()

    step("2. add a suggestion with its labelled button; the result is spoken")
    expect_said(touch("Add E2E_Seminar", exact=True), "Add E2E_Seminar")
    expect_said(double_tap(), "Added")

    step("3. the block's dialog: '15 minutes later' twice, the new time is spoken")
    expect_said(touch("E2E_Seminar, "), "E2E_Seminar")
    double_tap()
    expect_said(touch("15 minutes later", exact=True), "15 minutes later")
    first = double_tap()
    expect_said(first, "E2E_Seminar: now")
    second = double_tap()                                   # focus stays on the button
    expect_said(second, "E2E_Seminar: now")
    assert first != second, "the second move should announce a different time"

    step("4. lock screen: announced on its own; emergency access by double-tap")
    services(); time.sleep(1)
    sh("input", "keyevent", "KEYCODE_BACK"); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    sh("am", "force-stop", CHROME)
    print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "block", CHROME, "--ez", "lock", "true").strip().splitlines()[-1])
    ON[:] = [TB, BLOCKER]
    services(*ON); time.sleep(5)
    sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1.5)
    clear()
    sh("monkey", "-p", CHROME, "-c", "android.intent.category.LAUNCHER", "1")
    said = spoken(wait=6)
    expect_said(said, "paused until today is planned")
    # the overlay can't be read by uiautomator (it suspends the blocker), so it logs its button positions (D-55)
    pos = [l for l in adb("logcat", "-d", "-s", "VorsatzE2E:D", check=False).splitlines() if "VorsatzE2E: emergency_hold " in l]
    x, y = pos[-1].split("emergency_hold ")[1].split()[:2]
    clear(); sh("input", "tap", x, y)
    expect_said(spoken(wait=2), "Hold for emergency access")
    expect_said(double_tap(), "Emergency access")
finally:
    services()

print("\nTalkBack flow passed")
