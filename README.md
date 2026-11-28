<p align="center">
  <img src="brand/vorsatz-leap.svg" width="128" alt="The Vorsatz mark: a leap from today onto a planned day">
</p>
<p align="center"><b>Plan on purpose.</b> · <i>Plane vorsätzlich.</i></p>

---

**Vorsatz** is a personal Android app that ties a short **daily planning ritual** to the **morning alarm**. When the alarm first rings, apps you chose as distracting (social media, short video, games, browsers) are paused. They come back once you have:

1. looked at **today** and either changed it or explicitly confirmed it, with suggestions from your task list fitted into free calendar time, and
2. glanced at the same weekday **1, 2 and 4 weeks ahead**.

Planned blocks go into your primary Google calendar, so the usual calendar reminders work. The app reads every calendar on the phone through Android's calendar provider, including Exchange accounts synced to the device. Nothing leaves the phone: there's no backend, no account and no analytics.

It's a **self-chosen commitment device**, not parental control. You set every rule, every restriction is visible, and there's always a way out (with some friction, never shame). For the design rationale (ICF, Fogg's B = MAP, Persuasive Systems Design, SDT, and the Counteractive Persuasive Technology framing), see [CONCEPT.md](CONCEPT.md) §3–§5.

## Status

Built milestone by milestone (full list in [CONCEPT.md §9](CONCEPT.md#9-milestones)).

| Milestone | What | State |
|---|---|---|
| M0 | Project skeleton, brand theme, font, icon | ✅ done |
| M1 | Reads all device calendars incl. Exchange; Today agenda | ✅ done |
| M2 | Tasks: one-question-per-screen entry, recurrence, quick-capture tile, share target with images | ✅ done |
| M3 | Suggestion engine: free slots, ranking, drag/snap geometry (unit-tested) | ✅ done |
| M4 | Planning session: day calendar with suggestions, writing blocks to the calendar, look-ahead screen | ✅ implemented, phone check pending |
| M5 | Lock: pausing distracting apps until the day is planned | ✅ implemented, phone check pending |
| M6 | Trigger: lock at the real alarm; evening pre-planning | ✅ implemented, 7-day field test pending |
| M7 | Check-ins after blocks, "Yesterday" review, estimate calibration | ✅ implemented, phone check pending |
| v0.9 | Feedback round: task cards by date, Settings hierarchy with About/legal, editable calendar blocks, look-ahead quiz, all apps in the lock setup | ✅ implemented |
| M8 | Look-up browser for research while locked | planned |
| M9 | Two-week self-test and revision | planned |

The current target device is a nubia Z60 Ultra (Android 15). `minSdk` is 29 (Android 10).

## Build

You need Android Studio (2026.1.x) for its bundled JDK and the Android SDK. On Windows, from Git Bash:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
./gradlew assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # unit tests (engine, recurrence, tunnel logic, …)
```

`local.properties` (not committed) must point to the SDK, e.g. `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk`. Toolchain versions and the reasons for them are in [CLAUDE.md](CLAUDE.md).

## Repository layout

| Path | Contents |
|---|---|
| [CONCEPT.md](CONCEPT.md) | The spec: requirements (`FR-*`), decisions (`D-*`), architecture, milestones |
| [app/](app/) | The Android app (Kotlin, Jetpack Compose, Material 3, Room), package `de.kronhardt.vorsatz` |
| [prototype/](prototype/) | HTML click prototype that defines the screens and wording. Open `index.html` in a browser. |
| [brand/](brand/) | Logo, [style guide](brand/STYLEGUIDE.md), color tokens and the generators for theme colors and icons |
| [tools/e2e/](tools/e2e/) | End-to-end UI scripts for the emulator (adb + uiautomator) |
| [CLAUDE.md](CLAUDE.md) | Working notes for Claude Code, which writes most of the code |
| [licenses/](licenses/) | Third-party licenses |

## Brand

The mark (top of this page) shows a leap (*Satz*) from today across an empty day onto a planned one, in amber, the app's color for "planned". It always stands alone: there's no wordmark (D-46). In the app it animates: open [brand/leap-animation.html](brand/leap-animation.html) for a preview.

| | Name | Hex | Used for |
|---|---|---|---|
| ![](brand/swatches/6A40A5.svg) | Violet | `#6A40A5` | Brand color, seed of the app theme |
| ![](brand/swatches/4F3F68.svg) | Dusk | `#4F3F68` | Dark brand surfaces, splash |
| ![](brand/swatches/FFB547.svg) | Amber | `#FFB547` | "Planned": the planned day, planned blocks |

Full rules (all colors, contrast, where each one goes, taglines) are in [brand/STYLEGUIDE.md](brand/STYLEGUIDE.md).

## License

- **Code** (`app/`, `tools/`, `brand/tools/`, build files): [Apache License 2.0](LICENSE).
- **Concept, docs, prototype and brand assets**: [CC BY 4.0](LICENSE-docs.txt). Attribution: "Vorsatz by Kirill Kronhardt".
- Details and third-party components: [NOTICE](NOTICE).

Third-party: [Atkinson Hyperlegible Next](https://www.brailleinstitute.org/freefont/) (Braille Institute, SIL OFL 1.1, [licenses/](licenses/)); Material Symbols, AndroidX, Jetpack Compose, Room, Kotlin (Apache 2.0).

## Contact

Kirill Kronhardt, c/o TU Dortmund University, Emil-Figge-Str. 50, 44227 Dortmund, Germany · kirill.kronhardt@tu-dortmund.de. Impressum and privacy policy are in the app (Settings → App).
