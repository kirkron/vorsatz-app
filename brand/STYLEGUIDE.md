# Vorsatz · Brand & Color Style Guide

> Status: v1 (2026-11-27). Applies to the app, its icon, and all material about it. Spec references: `FR-UI-2`, `FR-UI-10`, `D-44` to `D-46` in [../CONCEPT.md](../CONCEPT.md).
> Every contrast value below is a WCAG 2.x ratio computed from the hex values given here.

## 1. The mark

- **Logo:** "leap across days", variant L5 ([logo-leap.html](logo-leap.html)). It shows three day cells (today, an empty day, the planned day in orange) and a leap that rises thin from today and lands wide on the planned day.
- **No wordmark.** The mark always stands alone. "Vorsatz" never appears set as a logo, never in a lockup next to or under the mark, and never in a custom font. Android's launcher label under the icon is system text and is fine. In body copy, the name is ordinary text in the UI font.
- **Never:** rotate, flip, recolor outside §2, add effects (shadows, glows, outlines), stretch, or put the mark on a busy photo. The flip study ([explorations/logo-flip.html](explorations/logo-flip.html)) showed that flipped versions read as a smiley.
- **Clear space:** at least the width of one day cell around the mark. In the launcher icon, the margins are fixed (`FR-UI-10`): ≥ 14.7 dp left and right, 15.2 top and 18.2 bottom inside the 72 dp visible area.

### Source files

| File | Use |
|---|---|
| `vorsatz-leap.svg` | Launcher icon (gradient tile, white mark, Amber day). Source for the adaptive icon layers. |
| `vorsatz-leap-white.svg` | The mark on white: documents, slides, store-style images |
| `vorsatz-leap-mono.svg` | Single-color mark: Android 13+ themed icon layer, notification small icon, any one-color reproduction |
| `explorations/` | Rejected concepts, kept as design history. Don't use them. |

## 2. Palette

The palette has three brand colors plus their working variants.

| Name | Hex | Role |
|---|---|---|
| **Violet** ("normal violet") | `#6A40A5` | The brand color. Seed for the app's color scheme (M3 *primary*). The mark on white. |
| **Dusk** ("dark violet") | `#4F3F68` | Dark brand surface: bottom of the icon gradient, splash background, dark brand areas. |
| **Amber** (contrast orange) | `#FFB547` | Accent on dark or violet backgrounds. The planned day in the mark. Seed for M3 *tertiary*. |
| Lavender | `#C49AFF` | Top of the icon gradient only. Not a UI color. |
| Night | `#2A2140` | Deepest brand background (dark marketing surfaces, dark mark backdrop). |
| Ember | `#E07A10` | Amber's stand-in on **white or light** backgrounds, for shapes only. |
| Ember Text | `#B35900` | Orange **text** on light backgrounds, only where M3 roles don't cover it. |

**Icon gradient:** vertical, Lavender `#C49AFF` (top) → Dusk `#4F3F68` (bottom). It is used only for the launcher icon and brand illustrations, never as a UI background.

### Contrast reference (WCAG)

| Foreground on background | Ratio | Allowed for |
|---|---|---|
| White on Dusk | 9.36 | Anything, including body text |
| White on Violet | 7.27 | Anything, including body text |
| Violet on White | 7.27 | Anything, including body text |
| Amber on Night | 8.60 | Anything |
| Amber on Dusk | 5.33 | Text and shapes |
| Dusk on Amber | 5.33 | Text on an Amber chip or badge |
| Dusk on Lavender | 4.20 | Large text (≥ 18 sp, or 14 sp bold) and shapes |
| Amber on Violet | 4.14 | Large text and shapes. Not body text. |
| Violet on Lavender | 3.26 | Shapes only |
| White on the gradient at the arc's height | 3.20 | The icon mark only (large graphic) |
| Ember on White | 3.02 | Shapes and icons only (≥ 3:1). **Never text.** |
| White on Lavender | 2.23 | ❌ Nothing. This is why no text sits on the gradient's top. |
| Ember Text `#B35900` on White | 4.83 | Small orange text on light backgrounds |

## 3. Where each color goes

### 3.1 Outside the app's UI

| Surface | Colors |
|---|---|
| Launcher icon (adaptive) | Background layer: the gradient. Foreground: white mark plus Amber day. Monochrome layer: `vorsatz-leap-mono.svg`, tinted by the system. |
| Splash screen (Android 12+ SplashScreen API) | `windowSplashScreenBackground` = **Dusk** (the API takes one color, not a gradient). The icon is the adaptive foreground. |
| Notification small icon | Mono mark, white silhouette (the system tints it). The notification accent color (`setColor`) is **Violet**. |
| Home-screen widget and Quick Settings tile | Follow the app theme (§3.2). The tile icon is the mono mark. |
| Documents, slides, the lecture | The mark on white (`vorsatz-leap-white.svg`), with Violet for headings and accents. Use Ember instead of Amber on white. |

### 3.2 Inside the app (M3 color roles)

**Default: the brand theme** (`D-45`).
- The M3 color scheme is **generated** with Google's material-color-utilities by [tools/generate-scheme.cjs](tools/generate-scheme.cjs). The output is [tokens/scheme.json](tokens/scheme.json), light and dark.
- **Method:** the *Fidelity* style seeded with **Violet `#6A40A5`** for all roles. The tertiary roles come from a second Fidelity scheme seeded with **Amber `#FFB547`** (Material's "custom color" approach). *Tonal Spot* was rejected because it desaturates the seed: primary came out as a greyish `#6B538C`.
- **Result:**
  - `primaryContainer` **is Violet** `#6A40A5`, in light and dark,
  - `tertiaryContainer` **is Amber** `#FFB547`, in light and dark,
  - dark `secondaryContainer` is `#4F3F67`, practically Dusk,
  - every role pair (`onX` on `X`) measures ≥ 4.5:1.
- The app's `Color.kt` (and the former prototype's CSS tokens) are **copied from `scheme.json`**. Never hand-pick or hand-edit tonal values. If the brand colors change, re-run the script.
- Composables use `MaterialTheme.colorScheme` roles only, never hex values.
- **Dynamic color** (Material You from the wallpaper) is an **opt-in** setting. When it's on, the role meanings below still apply to whatever the system generates.

Roles carry **meaning**. Keep it consistent:

| Meaning | M3 role (brand theme) | Examples |
|---|---|---|
| **Action, navigation, the app's voice** | `primary`, `onPrimary`, `primaryContainer`, `secondaryContainer` | Filled buttons ("Add", "Continue", "Plan now"), progress indicators, the selected nav item, selected chips, the lock overlay badge |
| **Your plan: what you've committed to** (orange) | `tertiary`, `tertiaryContainer`, `onTertiaryContainer` | Added blocks in the day grid, the planned day, the "doesn't fit" and "due by then" notes, the evening "Plan tomorrow" card, prep-task markers |
| **Neutral structure** | `surface*`, `onSurface`, `onSurfaceVariant`, `outline*` | Backgrounds, cards, lists, the hour grid, dividers, free-time labels |
| **Existing calendar events** | The calendar's own color (`CALENDAR_COLOR` / `EVENT_COLOR`), shown as a tinted fill with text in `onSurface` or white, whichever passes 4.5:1 | Google and Exchange events in the day view and the agenda, so they match Google Calendar |
| **Real errors only** | `error`, `errorContainer` | A missing permission, the delete reveal on swipe |

Rules:

1. **Orange means "planned".** Use it only for things the user has committed to. Never for warnings, errors, promotions or decoration.
2. **No red failure states** (§5.4 of the spec). `error` is for system problems and destructive actions, never for "you didn't do it". Not-done items stay neutral.
3. **One filled primary button per screen** (M3). Secondary actions are tonal, outlined or text buttons. "Not today" is a text button, "Add" is filled.
4. **Gradient and brand surfaces stay outside the working UI.** In the app they appear on the onboarding welcome screen, the end-of-session screen (the animated mark, D-63), About, and one place in the working UI: the **plan status card at the top of Today** (D-64), a Violet → Dusk gradient with a large leap watermark at 12 % white and white content. Planning, tasks and settings otherwise use plain M3 surfaces.
5. **Contrast:** text ≥ 4.5:1 and non-text UI ≥ 3:1 (`FR-UI-5`). The generated M3 roles meet this when used as pairs (`onX` on `X`). Don't mix roles from different pairs.

### 3.3 Typography (for completeness)

Atkinson Hyperlegible Next for all UI text, on the M3 type scale (`FR-UI-3`). It is **not** used to set the brand name as a logo (see §1).

## 4. Voice and taglines (`D-50`)

| Use | Deutsch | English |
|---|---|---|
| **Tagline** (store text, lecture, about screen) | **Plane vorsätzlich.** | **Plan on purpose.** |
| Welcome and first-run screen headline | Mit Vorsatz in den Tag. | Into the day, on purpose. |
| End of a planning session | Tag vorsätzlich geplant. | Day planned on purpose. |

- The pun on *vorsätzlich* (deliberately, with a wink at the legal meaning) and *on purpose* (deliberately, and for your own purposes) is the brand's one joke. Use it only in these three places, so it stays fresh.
- The taglines are **text, not a logo**. They are set in the UI font at normal text styles, never as a lockup with the mark (§1).
- Tone everywhere else: calm, short, second person, no exclamation marks, no judging (spec §5.4).

## 5. Checklist for new screens or assets

- [ ] Only `MaterialTheme.colorScheme` roles in code, with no hex values.
- [ ] Orange (tertiary) appears only on planned or committed items.
- [ ] No red or orange used to judge the user.
- [ ] All text pairs ≥ 4.5:1 and icons or shapes ≥ 3:1. Checked in light **and** dark.
- [ ] The mark is used unaltered, without a wordmark, with clear space.
- [ ] Brand gradient only in the icon, splash (Dusk) and onboarding or end screens.
