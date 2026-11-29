"""Accessibility scan on the emulator (not a pass/fail test): walks the main screens with seeded demo data at a
large system font and display size, and reports for every screen
  - clickable elements without a label (no text, no content description, no labelled child),
  - touch targets smaller than 48 x 48 dp,
and saves a screenshot per screen (a11y_<n>.png in E2E_OUT) to look for clipped or cut-off text.

  SCALE=2.0 DENSITY=1.15 python a11y_scan.py      # font scale and display-size factor (defaults 2.0 / 1.0)
Resets font scale and display size at the end. Emulator only: it wipes Vorsatz data.
"""
import os, re, sys, time
import xml.etree.ElementTree as ET
from ui import adb, tap, expect, texts, shot, SERIAL

if not SERIAL.startswith("emulator-") and os.environ.get("E2E_ALLOW_DEVICE") != "1":
    sys.exit(f"refusing to run on {SERIAL}: this flow wipes Vorsatz data")

PKG = "de.kronhardt.vorsatz"
sh = lambda *a: adb("shell", *a, check=False)
SCALE = os.environ.get("SCALE", "2.0")
DENSITY_FACTOR = float(os.environ.get("DENSITY", "1.0"))

base_density = int(re.search(r"(\d+)", sh("wm", "density").split("Physical density:")[1]).group(1))
density = int(base_density * DENSITY_FACTOR)
px_per_dp = density / 160
findings = []


def scan(name):
    time.sleep(1.2)
    adb("shell", "uiautomator", "dump", "/sdcard/a11y.xml", check=False)
    xml = adb("shell", "cat", "/sdcard/a11y.xml")
    try:
        root = ET.fromstring(xml[xml.index("<?xml"):])
    except Exception as e:
        print(f"[{name}] could not parse dump: {e}"); return
    def label(n):
        if n.get("text") or n.get("content-desc"):
            return True
        return any(c.get("text") or c.get("content-desc") for c in n.iter() if c is not n)
    issues = []
    for n in root.iter("node"):
        if n.get("package") != PKG:
            continue
        clickable = n.get("clickable") == "true" or n.get("long-clickable") == "true" or n.get("checkable") == "true"
        if not clickable:
            continue
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        w, h = (x2 - x1) / px_per_dp, (y2 - y1) / px_per_dp
        what = (n.get("text") or n.get("content-desc") or next((c.get("text") or c.get("content-desc") for c in n.iter() if c.get("text") or c.get("content-desc")), "") or n.get("class"))[:50]
        if not label(n):
            issues.append(f"NO LABEL   {n.get('class')} at {n.get('bounds')}")
        if w < 47.5 or h < 47.5:
            issues.append(f"SMALL      {w:.0f}x{h:.0f} dp  '{what}'")
    p = shot(f"a11y_{len(findings):02d}_{name}")
    findings.append((name, issues))
    print(f"[{name}] {len(issues)} issue(s)  screenshot: {p}")
    for i in issues:
        print("    " + i)


def ensure(label, timeout=10):
    expect(label, timeout=timeout)


# ---------- set up: fresh app, demo data, large font + display size ----------
sh("settings", "put", "secure", "enabled_accessibility_services", "''")
sh("pm", "clear", PKG)
for p in ("READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS"):
    sh("pm", "grant", PKG, f"android.permission.{p}")
sh("run-as", PKG, "sh", "-c", "'mkdir -p files && touch files/e2e_write_local'")
sh("settings", "put", "system", "font_scale", SCALE)
if DENSITY_FACTOR != 1.0:
    sh("wm", "density", str(density))
print(f"font_scale={SCALE}  density={density} (base {base_density})")
sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(2)
print(sh("am", "broadcast", "-n", f"{PKG}/.debug.SeedReceiver", "--es", "preset", "demo").strip().splitlines()[-1])
sh("am", "force-stop", PKG); sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity"); time.sleep(2)

try:
    scan("today")
    tap("Tasks"); scan("tasks")
    tap("New task"); scan("task_tunnel_title")
    tap("Close"); time.sleep(1)
    for label in ("Discard", "Leave", "Verwerfen"):
        if label in texts():
            tap(label); break
    tap("Settings"); scan("settings_home")
    tap("Lock", exact=True); scan("settings_lock"); sh("input", "keyevent", "KEYCODE_BACK")
    tap("Planning", exact=True); scan("settings_planning"); sh("input", "keyevent", "KEYCODE_BACK")
    tap("App", exact=True); scan("settings_app"); sh("input", "keyevent", "KEYCODE_BACK")
    tap("Today"); time.sleep(1)
    if "Set up" in texts():
        tap("Set up"); scan("lock_setup_why")
        tap("Next"); scan("lock_setup_clock")
        sh("input", "keyevent", "KEYCODE_BACK"); sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
        if "Close" in texts(): tap("Close")
    tap("Today"); time.sleep(1)
    tap("Plan now"); scan("session_today")
    tap("Continue"); time.sleep(1)
    if "Add" in texts(): tap("Add", exact=True)
    scan("session_lookahead")
finally:
    sh("settings", "put", "system", "font_scale", "1.0")
    sh("wm", "density", "reset")

print("\n==== summary")
for name, issues in findings:
    print(f"{name:22s} {len(issues):3d} issue(s)")
