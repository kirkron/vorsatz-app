# Vorsatz: working notes for Claude Code

Vorsatz is a personal Android app: a self-chosen morning planning commitment (alarm → lock of distracting apps → plan the day → unlock).

## Sources of truth (read before changing behaviour)

| What | Where |
|---|---|
| Behaviour and requirements (`FR-*`), decisions (`D-*`), milestones | [CONCEPT.md](CONCEPT.md) |
| Screens, copy and flow (UX reference) | The app itself (the old HTML prototype is outside the repo, D-81) |
| Colors, logo and brand rules | [brand/STYLEGUIDE.md](brand/STYLEGUIDE.md) |
| Voice and framing (website, READMEs, About, posts) | [brand/VOICE.md](brand/VOICE.md) |

- If code and spec disagree, **ask the user** which is right (with the question tool), then fix the others. Never guess. Record answers as new `D-n` entries in CONCEPT.md §11.
- Reference `FR-`/`D-` IDs in code comments and commit messages.
- Keep [README.md](README.md) (the GitHub front page), [README.de.md](README.de.md), the website ([docs/index.html](docs/index.html), [docs/de/index.html](docs/de/index.html), [docs/llms.txt](docs/llms.txt)) and [CHANGELOG.md](CHANGELOG.md) current; when site.css changes together with the HTML, bump the `?v=` on the stylesheet links (GitHub Pages lets browsers cache CSS for 10 minutes); a new page goes into both [docs/sitemap.xml](docs/sitemap.xml) and the plain-text [docs/sitemap.txt](docs/sitemap.txt) (one URL per line; Search Console fallback); on a release also bump `softwareVersion` in the pages' JSON-LD and `version`/`date-released` in [CITATION.cff](CITATION.cff). For README.md: update its status table and anything else that changed in the same commit that finishes or changes a milestone, build steps or repo layout.
- The ethics properties in CONCEPT.md §5.5 are binding (autogenic goal, disclosure, unconditional exit, deferred weakening, no outcome policing).

## Build and run (Windows)

The JDK is the one bundled with Android Studio, and adb isn't on PATH:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
./gradlew assembleDebug                 # build
./gradlew testDebugUnitTest             # unit tests (from M3 on)
./gradlew assembleRelease               # signed release APK (needs keystore.properties, D-82)
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n de.kronhardt.vorsatz/.MainActivity
```

- `local.properties` (git-ignored) holds `sdk.dir=C:/Users/Kirill/AppData/Local/Android/Sdk`. Use forward slashes.
- End-to-end UI checks: [tools/e2e/](tools/e2e/README.md) (emulator only; they wipe app data).
  - **Keep emulator tests minimal.** Drive through the UI only what the milestone is about; set up everything else by seeding (debug-only `SeedReceiver`, add presets there; calendar data via `adb shell content`). Never type test data through a tunnel unless the tunnel itself is under test.
  - Start the emulator with `-gpu host`. Software rendering (`swiftshader_indirect`) is several times slower.
  - uiautomator suspends accessibility services while it reads the screen, so the block overlay disappears during a dump. While the overlay is up, use the debug log (`VorsatzBlocker`, `VorsatzE2E` button positions) instead; see `m5_flow.py`.
  - Run the e2e scripts with `PYTHONIOENCODING=utf-8` (Windows console).
- Screenshots: `adb shell screencap -p /sdcard/x.png` then `adb pull`. Never pipe binary output through PowerShell `>`. A locked phone gives black screenshots.
- Device: nubia Z60 Ultra (NX721J), Android 15 / API 35, NebulaOS. Emulator AVD: `Pixel_9a` (API 37).

## Toolchain pins and why

- **AGP 9.3.x**: the installed Android Studio 2026.1.2 supports AGP up to 9.3. Upgrade AGP only together with Studio.
- Gradle 9.9.2 (wrapper, with SHA-256 pinned). Kotlin 2.4.21 (AGP 9 has built-in Kotlin, so there is no `kotlin-android` plugin; only the Compose compiler plugin).
- `compileSdk` 37.1 (required by current AndroidX), `targetSdk` 36, `minSdk` 29 (D-21).
- Versions live in [gradle/libs.versions.toml](gradle/libs.versions.toml).

## Code conventions

- Kotlin, Jetpack Compose, Material 3 components (FR-UI-1). Don't build custom components where M3 has one.
- **Colors:** only `MaterialTheme.colorScheme` roles in composables. Orange (tertiary) means "planned/committed" and nothing else. No red or orange to judge the user. The only brand hex values allowed in code are the icon/brand-mark gradient (Lavender → Dusk).
- **Generated files are not edited by hand.** Re-run the generator instead:
  - `ui/theme/Color.kt` ← `node brand/tools/scheme-to-kotlin.cjs` (from `brand/tokens/scheme.json`, which comes from `brand/tools/generate-scheme.cjs`)
  - `res/drawable/ic_launcher_*.xml` ← `python brand/tools/make-android-icons.py` (from `brand/vorsatz-leap-mono.svg`)
  - `brand/readme-card.svg`, `docs/assets/{mark,mark-square,mark-white,social-preview,social-preview-de}.svg` ← `python brand/tools/make-readme-card.py` (from `brand/vorsatz-leap.svg`; the cards show `docs/screenshots/0-today{,-de}.png` (from `tools/e2e/screenshots.py`, the German one with `SHOT_LANG=de`, scaled to 540 px wide) in a phone, so re-run it when a screenshot changes); then the images: `social-preview.jpg` and `social-preview-de.jpg` (rendered to PNG with `--allow-file-access-from-files`, then saved as JPEG quality 85 with Pillow, so link previews stay well under WhatsApp's ~300 KB); `apple-touch-icon.png` 180 px and `icon-192.png` from `mark-square.svg`) with headless Chrome, e.g. `chrome --headless=new --hide-scrollbars --window-size=1280,640 --screenshot=docs/assets/social-preview.png docs/assets/social-preview.svg`
- **Strings:** every user-visible string goes in `res/values/strings.xml` (EN) **and** `res/values-de/strings.xml` (DE). No hard-coded UI text (FR-SET-4).
- **Typography:** Atkinson Hyperlegible Next through `VorsatzTypography` only (FR-UI-3). No wordmark: the app name is never set as a logo (D-46).
- **UI patterns:** tunnels (one question per screen) instead of forms (D-26/27), and Undo snackbars instead of confirmation dialogs (D-30).
- **Permissions:** add only when the milestone that needs them starts. No INTERNET permission (the look-up browser was dropped, D-79).

## Repo layout

```
CONCEPT.md            spec
CLAUDE.md             this file
app/                  Android app (package de.kronhardt.vorsatz)
brand/                logo, style guide, tokens, generators (tools/), explorations/
docs/                 website (GitHub Pages from main:/docs) + README screenshots (tools/e2e/screenshots.py)
licenses/             third-party licenses (font: SIL OFL 1.1)
```

The parent folder (outside this repo) holds the literature and lecture slides. Don't add them to the repo.
