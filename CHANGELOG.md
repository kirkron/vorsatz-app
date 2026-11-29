# Changelog

All notable changes to Vorsatz. Versions follow [semantic versioning](https://semver.org/) (0.x: still changing quickly). Decision numbers (`D-n`) refer to [CONCEPT.md §11](CONCEPT.md).

## [Unreleased]

## [0.11.0] – 2026-11-29

- **Smoother planning:** dragging in the day view works like a calendar app. Items follow the finger, the day scrolls when you hold an item near the top or bottom edge and glides past fixed appointments, other suggestions move aside smoothly (also for planned blocks, D-84), haptic ticks per 5-minute step, an outline only when the drop would land elsewhere, no "Moved." message (D-85).
- **Export and import** (Settings → App): all tasks, plans, history and settings in one file, e.g. to move from a debug build to a release or to a new phone; calendar links are re-mapped on another phone (D-86).
- Website on GitHub Pages ([kirkron.github.io/vorsatz-app](https://kirkron.github.io/vorsatz-app/)), English and German, with the impressum.
- German README, citation file, this changelog.

## [0.10.0] – 2026-11-28

First public release.

- **Calendars that count:** Settings → Planning → Calendars has a switch per calendar; switched-off calendars are ignored for busy time, Today, planning and the look-ahead (D-78).
- **Legal pages** as formatted documents: headings, bullet lists, an "In short" card, a contact card with a tappable email (D-77).
- **Short planned blocks** (10–15 min) stay readable in the day view (D-83).
- The quiz answer reads "in 2 Wochen" in German.
- About and README describe who Vorsatz is for with questions, and say it is not a medical product (D-80).
- The planned look-up browser is dropped; look-ups go through emergency access, and the app has no internet permission (D-79).
- Release APKs are signed with a release key; debug builds are marked `-debug` (D-82).

## 0.9.0 – 2026-11-28 (not published)

Feedback round.

- Tasks as cards ordered by due date, with tags for "needs planning" and "repeats"; resting recurring tasks marked.
- Settings reorganised into pages with info cards: Lock, Planning, App; About with references, impressum, privacy policy, licenses.
- Planned blocks can be edited from Today and from the planning session.
- The look-ahead includes tomorrow and asks a short quiz.
- The whole day (00:00–24:00) is plannable; "This may be too much" when less than an hour stays free.
- Everyday screens speak of "planning", Settings of "lock".
- Fix: a task's age uses the local time zone (a task added just after midnight counted as a day old).

## 0.7.0 – 2026-11-27 (not published)

Milestones M0–M7.

- M0: Android project, brand theme, font, adaptive and animated icon, English and German.
- M1: reads all device calendars (Google, Exchange, local); Today agenda.
- M2: tasks with one question per screen, recurrence, adaptation, Quick Settings tile, share target with images.
- M3: suggestion engine (free slots, ranking) with unit tests.
- M4: planning session: day calendar with suggestions, writing blocks to the calendar, look-ahead, minimal mode.
- M5: the lock: accessibility-based blocker, overlay, emergency access, blocked-app list, setup.
- M6: trigger at the real alarm, fallback time, catch-up, evening pre-planning, morning re-check.
- M7: check-ins after blocks, "Yesterday" review, breakdown of big tasks, estimate calibration.

[Unreleased]: https://github.com/kirkron/vorsatz-app/compare/v0.11.0...HEAD
[0.11.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.11.0
[0.10.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.10.0
