# End-to-end checks (emulator or device)

Scripted UI flows driven through `adb` + `uiautomator`: they find elements by visible text or accessibility label,
so they double as a check that every control is labelled (FR-UI-5). Screenshots go to `%TEMP%` (or `E2E_OUT`).

```bash
# emulator: AVD Pixel_9a on the hardware GPU (software rendering, e.g. -gpu swiftshader_indirect, is several times slower)
"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd Pixel_9a -no-snapshot-save -no-boot-anim -gpu host &
export MSYS_NO_PATHCONV=1                       # Git Bash: keep /sdcard paths intact
adb install -r app/build/outputs/apk/debug/app-debug.apk
cd tools/e2e && python m2_flow.py               # SERIAL=<device> to target another device
```

- `m2_flow.py`: tasks, tunnel, recurrence (exit criterion of M2), Undo, swipes, share target, Quick Settings tile, German strings.
- `m4_flow.py`: planning session. Seeds three tasks (SeedReceiver) and a local test calendar with two events; the
  debug-only flag file `files/e2e_write_local` lets that local calendar stand in for the Google one (the emulator
  has no Google account, and the provider deletes fake "com.google" calendars, D-55). Covers set aside / Undo / Bring back,
  dragging a card, Add, the WRITE_CALENDAR request, the write confirmation, foresight, the end note, "Today stays
  as it is", a prep task and minimal mode, and checks the written event in the provider (title, `[Vorsatz]`
  marker, time zone, 15-min reminder): the M4 exit criterion.
- `m5_flow.py`: the lock. Seeds "block Chrome + lock" through the SeedReceiver, turns the blocker on with
  `settings put secure`, checks the overlay, Plan now → session → "Continue to Chrome" (M5 exit criterion),
  emergency access, Settings and the setup tunnel. uiautomator suspends accessibility services, so while the overlay
  is up the script reads the debug log and taps the button positions the overlay logs.
- `m6_flow.py`: the trigger. Seeds a fallback time two minutes ahead and checks the lock engages on time (and sends
  Chrome home, D-59), a catch-up after a missed trigger (blocker switched off so the app really stays stopped),
  evening pre-planning via the reminder's intent, and the morning re-check. Takes about 5 minutes (it waits for real time).
- `m7_flow.py`: check-ins. Seeds a task with a block ending ~70 s from now and yesterday's "Plan: …" block
  (preset m7), waits for the silent check-in, answers "Done" from the notification (M7 exit criterion), checks the
  Today check button (take back, re-complete) and the Yesterday card → breakdown → subtask.
- All run `pm clear` first, so **never run them against the user's phone with real data** (they refuse unless
  `E2E_ALLOW_DEVICE=1`).
- Run them from `tools/e2e` with plain `python` (not `python -I`), so `ui.py` is importable.
- Animations are switched off by `m4_flow.py` … `m7_flow.py`; for `m2_flow.py` do it yourself (`settings put global *_animation_scale 0`).
- `screenshots.py`: not a test. Seeds realistic demo data (preset `demo`, a "Personal" calendar, Chrome blocked and
  locked) and walks the morning flow: paused app → planning → look-ahead → done (the four README screenshots), plus
  Today, Tasks, About and the legal pages, to `E2E_OUT`. Resize the README ones to 360 px wide into `docs/screenshots/`.
  It switches the blocker off and removes its calendar at the end, so the e2e flows find the state they expect.
- `partly_flow.py`: partly done (D-108). Seeds a block today (preset m7); Today block dialog → Not done (D-112, shown neutrally, Undo), then Partly → typed 3 h left; Tasks shows the marker and "3 h left", Undo restores, Done clears.
- `pace_flow.py`: learned number of suggestions (D-114). Seeds six slow planned days (preset pace); planning says "Up to 2 suggestions today …"; "Suggestion" adds one in view (D-110).
- `insights_flow.py`: statistics screen (D-115, D-116: grid, folded rule texts, chips with a reason on tap). Seeds data for every section (preset insights); Settings → Planning → What Vorsatz plans with → explainer and affirmation first, then the sections; coming back asks again.
- `done_flow.py`: Settings → Planning (D-117–D-119). The learning switch; Completed tasks: bring back and delete, each with Undo; keeping 30 days deletes a task completed 40 days ago.
- `missing_flow.py`: D-122. A task set aside twice (preset missing), the third “Not today” asks “What’s missing?” → too big → just start for 10 minutes; on Tasks, the task's actions → the right moment → let me know; a forced free-time check (preset nudge_check) posts “Time for …?”.
- `drag_flow.py`: the planning grid's drag (D-84/85): an added block held at the bottom edge auto-scrolls and lands
  much later; a suggestion dragged by its handle moves, without a snackbar. Quick (about a minute); feel itself
  (smoothness, haptics) needs a real phone.
- `backup_flow.py`: export / import (D-86) through the system file picker: seeded tasks and planned blocks (presets
  m4 + m7) are exported to Downloads, the app is wiped, the file is imported, the app restarts with the tasks back and
  the blocks still linked to the same calendar events (database read on the host via `run-as cat` + Python sqlite3).
- `onboarding_flow.py`: first run and lock hints (D-87/88): granting calendar access on the welcome screen opens the
  lock setup; leaving it, Today offers "Set up the lock" ("Not now" hides it); with the lock set up but the blocker
  off, Today shows "Pausing apps is off", and "Turn on" opens "allow restricted settings" before the blocker step.
- `a11y_scan.py`: not a pass/fail test. Walks the main screens with demo data at a large system font
  (`SCALE=2.0`, optionally `DENSITY=1.15` for display size) and reports clickable elements without a label and touch
  targets under 48 dp, with a screenshot per screen to check for clipped text. Resets the font scale afterwards.
- `talkback_flow.py` (**experimental, not passing yet**): real TalkBack on the emulator, used by exploring by touch
  and double-tap, checked by what it says. What TalkBack says is captured by the debug build's text-to-speech engine
  (`SpeechLogEngine`, set as the default engine), which logs every sentence (`VorsatzSpeech`) instead of speaking it;
  this already shows e.g. "Today. Heading". Open problems: injected swipes aren't TalkBack gestures (no swipe
  navigation, no actions menu), TalkBack's own verbose log resets whenever it restarts, and reading element positions
  needs TalkBack off, after which it re-orients and the next touch lands on the screen title.
