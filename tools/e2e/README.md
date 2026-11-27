# End-to-end checks (emulator or device)

Scripted UI flows driven through `adb` + `uiautomator`: they find elements by visible text or accessibility label,
so they double as a check that every control is labelled (FR-UI-5). Screenshots go to `%TEMP%` (or `E2E_OUT`).

```bash
# emulator: AVD Pixel_9a, booted; English system language
export MSYS_NO_PATHCONV=1                       # Git Bash: keep /sdcard paths intact
adb install -r app/build/outputs/apk/debug/app-debug.apk
python tools/e2e/m2_flow.py                     # SERIAL=<device> to target another device
```

- `m2_flow.py`: tasks, tunnel, recurrence (exit criterion of M2), Undo, swipes, share target, Quick Settings tile, German strings.
  It runs `pm clear` first, so **never run it against the user's phone with real data**.
- Disable animations on the emulator for stable runs (`settings put global *_animation_scale 0`).
