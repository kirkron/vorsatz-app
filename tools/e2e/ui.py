"""Tiny uiautomator-based driver for end-to-end checks on an emulator or device (see tools/e2e/README.md)."""
import os, re, subprocess, sys, tempfile, time
import xml.etree.ElementTree as ET

ADB = os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe")
SERIAL = os.environ.get("SERIAL", "emulator-5554")
OUT = os.environ.get("E2E_OUT", tempfile.gettempdir())   # screenshots never land in the repo


def adb(*args, binary=False, check=True):
    r = subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {args} failed: {r.stderr.decode(errors='replace')}")
    return r.stdout if binary else r.stdout.decode("utf-8", errors="replace")


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml")
    root = ET.fromstring(xml[xml.index("<"):])
    out = []
    for n in root.iter("node"):
        b = re.findall(r"\d+", n.get("bounds", "[0,0][0,0]"))
        x1, y1, x2, y2 = map(int, b)
        out.append({"text": n.get("text", ""), "desc": n.get("content-desc", ""), "cls": n.get("class", ""), "pkg": n.get("package", ""),
                    "clickable": n.get("clickable") == "true", "enabled": n.get("enabled") == "true",
                    "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2, "x1": x1, "y1": y1, "x2": x2, "y2": y2})
    return out


def texts():
    return [n["text"] or n["desc"] for n in nodes() if n["text"] or n["desc"]]


# how long find/tap/expect wait; raise with E2E_TIMEOUT when the emulator is slow (e.g. right after an install)
TIMEOUT = float(os.environ.get("E2E_TIMEOUT", "15"))


def find(label, exact=True, timeout=None):
    timeout = timeout or TIMEOUT
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes():
            for v in (n["text"], n["desc"]):
                if v and ((v == label) if exact else (label in v)):
                    return n
        time.sleep(0.6)
    raise AssertionError(f"not found: {label!r}\nvisible: {texts()}")


def tap(label, exact=True, timeout=None):
    n = find(label, exact, timeout)
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
    time.sleep(0.8)
    return n


def type_text(s):
    adb("shell", "input", "text", s.replace(" ", "%s").replace("’", "'"))
    time.sleep(0.5)


def swipe(x1, y1, x2, y2, ms=300):
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))
    time.sleep(0.8)


def expect(label, exact=False, timeout=None):
    return find(label, exact, timeout)


def expect_absent(label, exact=False, wait=1.5):
    time.sleep(wait)
    for v in texts():
        if (v == label) if exact else (label in v):
            raise AssertionError(f"should be absent: {label!r}")


def shot(name):
    png = adb("exec-out", "screencap", "-p", binary=True)
    p = os.path.join(OUT, f"emu_{name}.png")
    open(p, "wb").write(png)
    return p


def handle_of(title):
    """The drag handle of a suggestion card: right of its [Add] button (it has no TalkBack label on purpose, D-90)."""
    add = find(f"Add {title}")
    dens = int(re.search(r"(\d+)", adb("shell", "wm", "density").split(":")[-1]).group(1))
    w = 36 * dens / 160
    return {"cx": int(add["x2"] + w / 2 + 2 * dens / 160), "cy": add["cy"], "desc": f"handle {title}"}

if __name__ == "__main__":
    print(texts())


def finish_foresight():
    """Look-ahead step: scroll to the end, answer the quiz if there is one (D-72; the answer comes from the debug log,
    D-55), then Done."""
    # D-104: an evening session has its own heading
    for _ in range(20):
        t = texts()
        if "Tomorrow, and the same day further out" in t or "The day after tomorrow, and tomorrow’s weekday further out" in t:
            break
        time.sleep(0.5)
    else:
        raise AssertionError(f"no look-ahead heading\nvisible: {texts()}")
    for _ in range(8):
        swipe(540, 1800, 540, 500, 250)
    if any(t.startswith("Quick check: when is") for t in texts()):
        lines = [l for l in adb("logcat", "-d", "-s", "VorsatzE2E:D").splitlines() if "VorsatzE2E: quiz " in l]
        offset = int(lines[-1].split("VorsatzE2E: quiz ")[1].split()[0])
        label = {1: "Tomorrow", 7: "In 1 week", 14: "In 2 weeks", 28: "In 4 weeks"}[offset]
        # the label also heads its section; the quiz chip is the lowest one on screen
        chip = max((n for n in nodes() if n["text"] == label), key=lambda n: n["cy"])
        adb("shell", "input", "tap", str(chip["cx"]), str(chip["cy"])); time.sleep(0.8)
        expect("Right:", exact=False)
    tap("Done")
