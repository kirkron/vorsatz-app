<p align="center">
  <img src="brand/readme-card.svg" width="720" alt="Vorsatz: plan on purpose. Your morning alarm pauses distracting apps until you've planned your day.">
</p>

<p align="center">
  <a href="https://github.com/kirkron/vorsatz-app/releases/latest"><b>Download the APK</b></a> ·
  <a href="https://kirkron.github.io/vorsatz-app/">Website</a> ·
  <a href="README.de.md">Deutsch</a><br>
  Android 10+ · Free and open source · No account, no tracking, no internet access
</p>

---

**Vorsatz is a free, open-source Android app blocker and day planner in one:** when your morning alarm rings, the apps you chose as distracting pause until you've planned your day, and the plan goes straight into your calendar.

## Is Vorsatz for you?

- Does planning your day feel hard, or does it simply never happen?
- Does the morning disappear into feeds before you've decided what matters?
- Do tasks wait until they turn urgent, and do the big ones never quite start?
- Do you *know* what you want to do, but the getting-started part keeps slipping?

**Vorsatz** (German for *intention*) ties a short planning ritual to the moment you wake up. When your alarm first rings, the apps you chose as distracting pause. They come back as soon as you have looked at your day and decided what goes into it. That takes a few minutes, and the rest of the day has a plan made by you.

## How it works

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/1-paused.png" width="200" alt="Chrome is paused until today is planned, with Plan now and emergency access"></td>
    <td align="center" width="25%"><img src="docs/screenshots/2-planning.png" width="200" alt="Planning: the day's calendar with one added block and a suggestion from the task list"></td>
    <td align="center" width="25%"><img src="docs/screenshots/3-look-ahead.png" width="200" alt="Looking ahead: tomorrow, in 1 week and in 2 weeks"></td>
    <td align="center" width="25%"><img src="docs/screenshots/4-done.png" width="200" alt="Day planned on purpose: blocks added to the calendar, continue to Chrome"></td>
  </tr>
  <tr>
    <td align="center"><b>1. Your alarm rings</b><br>The apps you chose pause. Messengers, calls and AI assistants keep working.</td>
    <td align="center"><b>2. Plan your day</b><br>Vorsatz suggests tasks for your free time. Add, drag or skip them.</td>
    <td align="center"><b>3. Look ahead</b><br>Tomorrow and the weeks ahead, so nothing big sneaks up on you.</td>
    <td align="center"><b>4. Done</b><br>The blocks are in your calendar and your apps are back.</td>
  </tr>
</table>

## Features

- **Morning lock at your real alarm.** Works with your normal clock app; no second alarm to set.
- **Plan in minutes.** Suggestions come from your task list, ranked by deadline and age, and placed into actual free time across **all your calendars** (Google, Exchange, local). You choose which calendars count.
- **Your calendar stays the source of truth.** Planned blocks land in the calendar you pick, with your notes, so normal calendar reminders work.
- **Tasks without forms.** One question per screen, quick capture from a tile or the share menu, recurring tasks, tasks that need planning first, and a break-down for the big ones.
- **Plan tomorrow tonight.** An evening reminder lets you plan ahead, so the morning is a quick check.
- **Check-ins.** After a block: done, partly, or not yet. Your estimates adjust to how long things really take.
- **Your data, portable.** Export everything to one file and import it on a new install or phone (Settings → App).
- **Always a way out.** Hold the emergency button for 3 seconds for 5, 15 or 30 minutes, as often as you need.

## Built on purpose

Vorsatz is a **self-chosen commitment device**, not parental control and not another attention trap:

- **You set every rule.** Which apps pause, when, and for how long. Every restriction says why it's there.
- **There's always a way out.** Emergency access works any time. Unblocking an app during a lock takes effect the next day, not in a weak moment.
- **No dark patterns.** No streaks to lose, no guilt, no notifications designed to pull you back in.
- **Private by design.** Everything stays on your phone. No account, no server, no analytics, no ads, and no internet permission at all.

Compared with app blockers such as one sec, Opal or ScreenZen, Vorsatz doesn't unlock after a timer or a delay: it unlocks once you've decided what your day is for. Compared with day planners, the plan happens every morning, because it's tied to your alarm.

The design draws on Counteractive Persuasive Technology, Fogg's behaviour model, Persuasive Systems Design, self-determination theory and implementation intentions. The full rationale is in [CONCEPT.md](CONCEPT.md) and in the app (Settings → App → About).

> Vorsatz is a planning and self-organisation tool. It is not a medical product and does not diagnose or treat anything.

## Install

1. Download `vorsatz-<version>.apk` from the [latest release](https://github.com/kirkron/vorsatz-app/releases/latest) on your Android phone (Android 10 or newer).
2. Open it and allow installing from your browser or file manager when Android asks.
3. **Google Play Protect** may offer to scan Vorsatz, or warn about it, because it comes from outside the Play Store and asks for accessibility access. Scanning is fine: Vorsatz has no internet access and no trackers. If it says the app was blocked or is unsafe, tap "More details" → "Install anyway".
4. Follow the setup in the app: calendar access, the apps to pause, and the accessibility service that does the pausing (it only sees which app is in front, never screen content). On Android 13 and newer, the setup first walks you through "Allow restricted settings", which Android requires for apps from outside an app store.

Vorsatz isn't on Google Play. Updates are published as [releases](https://github.com/kirkron/vorsatz-app/releases); a new APK installs over the old one and keeps your data.

## Status

Built milestone by milestone (details in [CONCEPT.md §9](CONCEPT.md#9-milestones)). **Current release: 0.11.1.**

| Milestone | What | State |
|---|---|---|
| M0–M3 | Skeleton and brand; all device calendars; tasks; suggestion engine (unit-tested) | ✅ done |
| M4 | Planning session: day calendar with suggestions, writing blocks, look-ahead | ✅ done |
| M5 | Lock: pausing distracting apps until the day is planned | ✅ done |
| M6 | Trigger: lock at the real alarm; evening pre-planning | ✅ done, field test running |
| M7 | Check-ins after blocks, "Yesterday" review, estimate calibration | ✅ done |
| v0.9 | Feedback round: task cards, Settings with About and legal pages, editable blocks, look-ahead quiz | ✅ done |
| v0.10 | Calendar selection, formatted legal pages, first public release | ✅ done |
| v0.11 | Smooth dragging in the planning view (auto-scroll, items make room), export / import of all data; 0.11.1: lock setup on first start, "blocker off" hint, restricted-settings step | ✅ done |
| ~~M8~~ | ~~Look-up browser~~: dropped, look-ups go through emergency access (D-79) | — |
| M9 | Two-week self-test and revision | next |

Main test device: nubia Z60 Ultra (Android 15). Other phones should work; NebulaOS-style battery savers may need Vorsatz exempted (the setup shows how).

## Build from source

You need Android Studio (2026.1.x) for its bundled JDK and the Android SDK. On Windows, from Git Bash:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/ (version suffix -debug)
./gradlew testDebugUnitTest      # unit tests (engine, planning, recurrence, lock rules, …)
./gradlew assembleRelease        # signed release APK; needs keystore.properties (not in the repo)
```

`local.properties` (not committed) must point to the SDK, e.g. `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk`. Toolchain versions and the reasons for them are in [CLAUDE.md](CLAUDE.md). A release build can't be installed over a debug build (different signatures): uninstall first, which deletes the app's data.

## Repository layout

| Path | Contents |
|---|---|
| [CONCEPT.md](CONCEPT.md) | The spec: requirements (`FR-*`), decisions (`D-*`), architecture, milestones |
| [app/](app/) | The Android app (Kotlin, Jetpack Compose, Material 3, Room), package `de.kronhardt.vorsatz` |
| [brand/](brand/) | Logo, [style guide](brand/STYLEGUIDE.md), color tokens and the generators for theme colors, icons and the card above |
| [docs/](docs/) | The website ([kirkron.github.io/vorsatz-app](https://kirkron.github.io/vorsatz-app/), GitHub Pages) and the screenshots on this page, made with seeded demo data ([tools/e2e/screenshots.py](tools/e2e/screenshots.py)) |
| [tools/e2e/](tools/e2e/) | End-to-end UI scripts for the emulator (adb + uiautomator) |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
| [CITATION.cff](CITATION.cff) | How to cite Vorsatz (GitHub shows a "Cite this repository" button) |
| [CLAUDE.md](CLAUDE.md) | Working notes for Claude Code, which writes most of the code |
| [licenses/](licenses/) | Third-party licenses |

## Brand

The mark shows a leap (*Satz*) from today across an empty day onto a planned one, in amber, the app's color for "planned". It always stands alone: there's no wordmark (D-46). In the app it animates: open [brand/leap-animation.html](brand/leap-animation.html) for a preview.

| | Name | Hex | Used for |
|---|---|---|---|
| ![](brand/swatches/6A40A5.svg) | Violet | `#6A40A5` | Brand color, seed of the app theme |
| ![](brand/swatches/4F3F68.svg) | Dusk | `#4F3F68` | Dark brand surfaces, splash |
| ![](brand/swatches/FFB547.svg) | Amber | `#FFB547` | "Planned": the planned day, planned blocks |

Full rules (all colors, contrast, where each one goes, taglines) are in [brand/STYLEGUIDE.md](brand/STYLEGUIDE.md).

## License

- **Code** (`app/`, `tools/`, `brand/tools/`, build files): [Apache License 2.0](LICENSE).
- **Concept, docs and brand assets**: [CC BY 4.0](LICENSE-docs.txt). Attribution: "Vorsatz by Kirill Kronhardt".
- Details and third-party components: [NOTICE](NOTICE).

Third-party: [Atkinson Hyperlegible Next](https://www.brailleinstitute.org/freefont/) (Braille Institute, SIL OFL 1.1, [licenses/](licenses/)); Material Symbols, AndroidX, Jetpack Compose, Room, Kotlin (Apache 2.0).

## Contact

Kirill Kronhardt, c/o TU Dortmund University, Emil-Figge-Str. 50, 44227 Dortmund, Germany · kirill.kronhardt@tu-dortmund.de. Impressum and privacy policy are in the app (Settings → App).
