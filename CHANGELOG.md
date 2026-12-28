# Changelog

All notable changes to Vorsatz. Versions follow [semantic versioning](https://semver.org/) (0.x: still changing quickly). Decision numbers (`D-n`) refer to [CONCEPT.md §11](CONCEPT.md).

## [Unreleased]

## [0.14.1] – 2026-12-28

- A task you add with a deadline today, on a day you've already planned, now asks right away whether to plan it in, instead of waiting on Today. The same for tomorrow, if tomorrow is already planned (D-132).
- “Plan it in” goes straight to the suggestions: it skips the morning “Still fine?” question, since you're already changing the plan (D-132).

## [0.14.0] – 2026-12-28

- Recurring tasks no longer carry an old deadline, and their overdue points stop growing after five days, so one-off tasks with a later deadline get suggested again (D-125). Deadline pressure now counts the free time in your calendar before the deadline, not just the days (D-126).
- Something came up: a task added in the last two days with a deadline today or tomorrow moves up. If the day is already planned, Today shows “‘X’ is due today: Plan it in”, and the same for a pre-planned tomorrow (D-127).
- The day starts with its morning: after midnight “Plan tomorrow” plans the coming morning, not the day after, Today keeps showing the evening’s day, and the button names the day. Starts after midnight count as late for the evening reminder (D-128).
- The look-ahead offers what to do about an appointment: a prep task, a buffer before or after it, or a lighter day before or after it (fewer suggestions that day). Tasks due by a coming day can be planned for today right there (D-129).
- Website: a page on mental load (EN/DE): the invisible work of thinking ahead, why it falls mostly on women, why “just tell me what to do” isn’t sharing, what helps, and what a planning app can and can’t do about it (D-131).
- Today shows everything done today: tasks completed without a block appear at the time you finished them, and a tap on ✓ takes it back. Today updates at once when a task is completed elsewhere (D-130).
- Fixed: the statistics grid and the website say “stronger color = more” instead of “darker”: in dark mode the squares get lighter, not darker.

## [0.13.0] – 2026-12-11

- “What Vorsatz plans with” is shorter and more visual: a grid of what got done per day (a stronger color = more; a tap shows the number; no totals, no streaks), recurring tasks as small squares (on time, late, took longer), lower-ranked tasks as chips (a tap says why), and every rule folded behind “How it works”. Resetting the learned evening time or the calibration now sits next to its data (D-116).
- Settings → Planning → Completed tasks: bring a completed task back or delete it, each with Undo (D-117). “Keep completed tasks and history” deletes what’s older than 30 days, 3 months or a year; the default stays Forever (D-118).
- Settings rows say what a tap does: › opens a page, ↗ opens something outside the app, on/off settings are switches; every row has its own icon (D-119).
- “Not today” only means today: it no longer pushes a task down for good (old counts start at 0). The third “Not today” for a task within two weeks asks once what’s missing, and offers help for each answer: too big → split it, just start for 10 minutes, or get something first; no will → note why it matters or pair it with something nice; never the right moment → Vorsatz lets you know when your calendar is free for it right now, with “Plan it now”. Also in a task’s actions on Tasks (D-122).
- Fixed: taking back a Done on a recurring task left its “last completed” date behind (D-120).
- Website: “What two weeks look like”, the self-test in numbers, with the done-per-day grid (D-121). Milestone M9 is done.

## [0.12.5] – 2026-12-08

- Settings → Planning → “What Vorsatz plans with”: the numbers behind the suggestion count, time estimates, recurring tasks, the evening reminder and the ranking, one chart per rule. Each visit starts with a short explainer: it's there to show how the app works, not to keep score, and unfinished tasks say nothing about your worth (with the research behind that) (D-115).
- Planning learns how many tasks to suggest: after five planned days with answers, the first suggestions follow what you got done per hour of free time (plus one, 2 to 7) and in minutes, so a busy day gets fewer. The planning screen says so; Settings turns it off (D-114).
- Checking off works the same from the notification, Today and Tasks (D-112): Done asks “compared to the plan?”, Partly asks how much is left (the notification offers 15 min, “As much again” or “Other…”), and Not done is now available on Today too, shown neutrally, with Undo. Estimate calibration counts only Done.
- “Suggestion” puts the new card where you’re looking, or scrolls to it (D-110). Planning tomorrow no longer opens at midnight (D-111).
- Fixed: Undo after checking off a task could delete its planned blocks and attachments (D-113).
- Website: a page on keeping resolutions (EN/DE: “Gute Vorsätze umsetzen”): why good intentions fail, five research-based things that help, and how _Vorsatz_ gives a resolution a time and a place (D-109). The German home page names “gute Vorsätze” in its title and first lines.

## [0.12.4] – 2026-12-02

- **Partly done (D-108):** tap a block on Today or a task in Tasks and choose "Partly done". It asks how much is left (chips up to 4 h, or type any amount, or break the task down), and only that is planned from then on. Partly done tasks show a half-filled circle and "Partly done today" until they're done; a "Partly" answer in the check-in notification marks them too.
- **Back while editing a task (D-102):** a question opened from the summary returns to it, and Back on the summary leaves the editor.
- **Due tasks on a full day (D-103):** if 8:00–22:00 has no room, what's due today is suggested in the evening (or early morning) instead of not at all.
- **Evening planning wording (D-104):** the look-ahead says "the day after tomorrow" and "1 week after tomorrow" when you plan tomorrow.
- **Events you only want to know about (D-105):** tap a calendar event and switch on "I can plan during this"; its time then counts as free.
- **Task actions (D-106):** tapping a task opens Edit, Break it down, Done and Delete.
- **Finishing asks one question (D-107):** a checked block asks "compared to the plan?", a task done without a block "How long did it take?". Habits you keep doing without a block are suggested less.

## [0.12.3] – 2026-12-01

- **Obtainium hint (D-101):** "Automatic updates" first explains, with a screenshot, that Obtainium opens with the address filled in and that the small + at the right end of the address field adds _Vorsatz_; the website and READMEs say the same.

## [0.12.2] – 2026-12-01

- **Undo button in planning (D-92):** adding, setting aside, moving or resizing no longer shows a message each time; a permanent Undo button in the bottom bar steps back through the changes. Remaining messages no longer queue up.
- **Settings open only what you tap (D-93):** e.g. "Alarm source" shows just that screen with Done, and Back returns to Settings instead of into the setup.
- **Doesn't fit today (D-94):** every task that's longer than any free time today is listed with its length; tap it to break it down or to plan a shorter block anyway.
- **Any estimate (D-95):** "Other…" lets you type any length, not only the preset chips.
- **Check-ins (D-96):** after Done or Partly, the notification asks "compared to the plan?" Shorter / About right / Longer; the Yesterday card asks the same. Time estimates and recurring tasks learn from it.
- **Check for updates (D-97):** Settings → App opens the website, which tells you whether a newer version is out. "Automatic updates" next to it adds Vorsatz to Obtainium.
- **Move suggestions without dragging (D-99):** tap a suggestion for Earlier / Later, Add and Not today, like an added block.
- Website and READMEs: automatic updates with Obtainium (one-tap "Add to Obtainium" link on the website), and a link to Keep Android Open about Google's planned developer registration for apps outside the Play Store.
- Website: planning-strategy pages, each with how _Vorsatz_ applies it: planning your day from your to-do list, a look-ahead against time blindness, why everything takes longer than planned, recurring tasks you keep putting off, planning tomorrow tonight (D-98, D-100). These and the ADHD page have a slim header and the download at the end. They start with an "In short." summary, use a narrower text column, icons in front of section headings and fold-out sources.
- Website and READMEs: all references checked against Crossref/PubMed; incomplete citations completed, and three statements narrowed to what the cited studies show.

## [0.12.1] – 2026-11-29

- **Quick capture (D-91):** after the first setup, one screen shows how to get a task into Vorsatz from anywhere: the Quick Settings tile (added with one tap on Android 13+), touching and holding the app icon ("New task", new), and sharing. Also under Settings → Quick capture.
- Fix: on Android 10–13, the fallback-time steps of the lock setup could crash (an API from Android 14 was used); on Android 10–12, backup export and import could crash (an API from Android 13).
- Fix: calendar blocks for tasks that need planning were titled "Plan:Task" without a space (Android trims a trailing space in string resources).
- Website and README.de: German screenshots and a German link-preview image on the German pages.

## [0.12.0] – 2026-11-29

- **Accessibility (D-90):**
  - Large system font sizes: the planning screen wraps instead of squeezing, times are no longer cut off, cards get two-line titles, buttons grow with the text.
  - TalkBack: headings to jump between sections; the lock screen announces itself; the emergency button works with a double-tap; moving a block skips past appointments and says the new time; quiz results, step progress and selections are spoken.
  - The block dialog has buttons for earlier, later, shorter and longer, so nothing needs dragging.
  - Fix: with "Remove animations" switched on, a short tap opened emergency access; the hold always takes 3 seconds now.
  - Not yet tested with TalkBack on a device; the changes follow Android's accessibility guidelines.
- Website: dedicated pages for planning with ADHD, autism or executive dysfunction, with the research behind each feature; font sizes respect the browser setting.

- New framing on the website, in the READMEs and in About: *from intention to action*; the website is shorter, with the details folded out (D-89).
- Fix: on the first visit to "Which app wakes you?" in the lock setup, a tapped option was saved but not shown as selected until you went one step on and back.

## [0.11.1] – 2026-11-29

Bug fixes for new installs and reinstalls.

- **First start opens the lock setup.** After you allow calendar access, the lock setup follows right away (it had been hard to find since Settings was reorganised in 0.9). If you leave it, Today offers "Set up the lock" until it's done (D-87).
- **"Pausing apps is off"** now shows on Today whenever the lock is set up but the blocker isn't running, for example after a reinstall or an import, with a button to turn it on (D-87).
- **New setup step on Android 13+: "Allow restricted settings"**, step by step with a picture of the menu, because Android requires it for apps from outside an app store before their accessibility service can be switched on (D-88).
- Install instructions explain Google Play Protect's scan and warning.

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

[Unreleased]: https://github.com/kirkron/vorsatz-app/compare/v0.14.1...HEAD
[0.14.1]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.14.1
[0.14.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.14.0
[0.13.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.13.0
[0.12.5]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.5
[0.12.4]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.4
[0.12.3]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.3
[0.12.2]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.2
[0.12.1]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.1
[0.12.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.12.0
[0.11.1]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.11.1
[0.11.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.11.0
[0.10.0]: https://github.com/kirkron/vorsatz-app/releases/tag/v0.10.0
