# Vorsatz: Concept & Specification

> **Status:** v0.11 (2026-11-29; releases 0.10.0 on 2026-11-28, 0.11.0, 0.11.1 and 0.12.0 on 2026-11-29). Since v0.7: D-50 to D-90 (§11); the look-up browser is dropped (D-79). Includes the decisions from prototype v0.1 feedback (D-30 to D-39) and v0.2 feedback (D-40, D-41), the name (D-42), the CPT positioning (§5.5, D-43), the logo, color theme and brand rules (D-44 to D-46, D-49, brand/STYLEGUIDE.md), and blocked-app management (D-47, D-48). Prototype v0.3 implements everything up to D-39, plus the brand theme and D-47/D-48. D-40 is only partly implemented (events, not suggestion cards), and D-41 exists only in this spec. **App: M0–M3 complete; M4 (planning session), M5 (lock), M6 (trigger) and M7 (check-ins) implemented, pending phone checks;** v0.9 feedback round done (D-67…D-76); v0.10 round done (D-77…D-83); next is M9 (two-week self-test).
> **Owner:** Kirill, who is both the designer and the only user. All goals are self-set.
> **Name:** Vorsatz (German for "intention"; see `D-42`). Repo: `vorsatz-app`. Formerly the working name "AlarmPlanner".
> **Target device:** nubia Z60 Ultra, Android 15 (nubia NebulaOS 1.0.9, model NX721J, API 35; verified at M0). Other phones may follow later.

## 0. How to read this document

This document has two readers: a human reading it top to bottom, and Claude Code using it as the spec.

- **IDs.** Functional requirements are `FR-<area>-<n>`, decisions are `D-<n>`, risks are `R-<n>`. Code comments, commits and tests SHOULD reference them.
- **Keywords.** MUST, SHOULD and MAY follow RFC 2119.
- **Source of truth.** If code and this document disagree, this document wins until it is amended. Amend it in the same change that alters behavior.
- **New questions.** If implementation raises a question this document doesn't answer, Claude Code MUST ask the user (question tool), not guess. It then records the answer in §11 and updates the affected section.
- **UX reference.** The app itself. The HTML click prototype that defined screens, copy and flow up to v0.9 now lives outside the repo (D-81); earlier references to "the prototype" refer to it. This document defines behavior. If the two disagree, ask the user which is right and fix the other.
- **Defaults.** Numbers marked *(default, editable)* are starting values exposed in settings, not fixed behavior.
- **Theory vocabulary** follows the lecture *Verhaltensbeeinflussende Technologien im Kontext Inklusion und Teilhabe* (DTT, 2026-11-24): ICF, then B = MAP (Fogg), then PSD (Oinas-Kukkonen & Harjumaa), then an SDT and ethics check.

---

## 1. Summary

Vorsatz is a personal Android app for people with executive-function or impulse-control difficulties. It ties a **daily planning ritual** to the **morning alarm**.

When the alarm in the user's normal clock app first rings, chosen distracting apps (social media and short video, games, browsers) are **blocked**. They unlock once the user has:

1. reviewed **today** and either changed it or explicitly confirmed it, with suggestions from a personal **task list** placed into free calendar slots, and
2. glanced at the days **+7, +14 and +28** ahead.

Planned blocks go into the user's **primary Google calendar**, and Google Calendar delivers the reminders as usual. After each planned block, a silent check-in asks how it went. During the day the app is a fast capture tool for tasks, which can have optional deadlines, time estimates, recurrence, a "needs planning" flag and a "first tiny step".

While locked, LLM apps (Gemini, Claude, etc.) stay usable, and anything else that needs looking up can be done through **emergency access** (D-79), so planning never stalls for lack of information. The day can also be planned **the evening before**; the morning then only needs a quick re-check.

**Persuasion stance:** this is a **self-chosen commitment device** (a Ulysses contract), not parental control. The user defines every rule. Every restriction is transparent, and every restriction has an exit that adds friction but carries no shame.

---

## 2. Feasibility on this PC (checked 2026-11-27)

| Item | Found | Verdict |
|---|---|---|
| Android Studio | Installed (`C:\Program Files\Android\Android Studio`, build 261.x) | OK |
| JDK | Studio-bundled JBR, OpenJDK 21.0.10 (not on PATH, no `JAVA_HOME`) | OK. Command-line Gradle builds need `JAVA_HOME` set to `C:\Program Files\Android\Android Studio\jbr` |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk`: platforms 36.1 and 37.1, build-tools 36.0.0 | OK |
| adb | platform-tools 37.0.0 (not on PATH) | OK. Call it as `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` |
| Emulator | AVD `Pixel_9a`, image android-37.0 google_apis_playstore x86_64 | OK for UI and logic tests. A second AVD with an Android 15 (API 35) image is recommended to match the phone. |
| Hardware | Ryzen 7 7840HS, 15 GB RAM, virtualization enabled | OK; Studio plus the emulator will be tight on RAM |
| Phone | nubia Z60 Ultra, not connected yet | Needs Developer options → USB debugging (or wireless debugging) |
| git | Installed. The project folder is **not** a repo yet. | Run `git init` in M0 |

**Conclusion:** Claude Code can scaffold, write, build (`gradlew assembleDebug`), unit-test, install (`adb install`) and inspect the app (`adb logcat`, `adb exec-out screencap -p`). It cannot use the phone physically. Real-world validation (sleepy mornings) is done by the user.

**Distribution:** personal use only, installed via adb or Android Studio. Google's developer-verification scheme for sideloaded apps (rolling out 2026 to 2027) is reported to exempt adb installs and to offer a free hobbyist tier. Re-check this if APKs are ever shared (`R-9`). Play Store policies don't apply. Android runtime restrictions do (§8.3).

---

## 3. Problem analysis

### 3.1 ICF framing (codes checked against DIMDI 2005)

| ICF component | Code | Relevance |
|---|---|---|
| Body function | **b1641** Organising and planning | Turning "things to do" into a day plan |
| Body function | **b1642** Time management | Assigning times to activities and estimating durations |
| Body function | **b1304** Impulse control | Opening social media instead of planning |
| Body function | **b140** Attention | Getting pulled away mid-planning |
| Activity | **d2301** Planning the daily routine | Target activity of the morning session |
| Activity | **d2302** Completing the daily routine | What the plan should enable; supported via prompts and check-ins |
| Activity | **d220** Undertaking multiple tasks | Juggling tasks and deadlines across days |
| Environment, barrier | **e1150** General products for personal use | Attention-optimised apps on the same device, available the moment the alarm goes off |
| Environment, facilitator | **e1151** Assistive products for personal use | Vorsatz itself |

The barrier is environmental: the device that wakes you is also the one most engineered to capture you. The blocker is a **Counteractive Persuasive Technology** (Kronhardt & Gerken, 2026): it counters exploitative design. The planner compensates for b1641 and b1642. Self-monitoring and estimate calibration aim at **rehabilitation** of b1642.

### 3.2 Target behaviors

| ID | Behavior | When | Support level |
|---|---|---|---|
| **B1** | Plan today (review, then change or confirm) | After waking (or the evening before), before distracting apps | **Enforced** (lock) |
| **B2** | Foresight glance at +7 / +14 / +28 | Same session as B1 | **Enforced** (part of the tunnel) |
| **B3** | Capture a task when it comes to mind | Any time | **Facilitated** |
| **B4** | Do the planned block | During the day | **Prompted** (Calendar notification plus first tiny step), **monitored** (check-in) |
| **B5** | Keep the task list current | During B1, and at check-ins | **Facilitated** |

---

## 4. User flow

```
 evening (optional)                         morning
 ──────────────────                         ───────
 "Plan tomorrow" session ──► marks          alarm rings in the clock app
 tomorrow as PRE-PLANNED                    (or fallback time on alarm-free days)
                                                       │
                                                       ▼
                                                state = LOCKED
                                                       │
                       user opens a blocked app ──► block overlay: [Plan now] [Emergency] (+ [Postpone] on alarm-free days)
                                                       │
                     ┌─────────────────────────────────┴──────────────────────────────┐
                     ▼ normal                                                          ▼ pre-planned
      1. Yesterday card (check-in leftovers)                       1. Today summary: one-tap "Still fine" or edit
      2. Today: timeline, free slots, suggestions                  2. Foresight (one screen)
         done when ≥1 change OR "Today stays as it is"             3. Done
      3. Foresight +7/+14/+28 (one screen, scroll to end)
      4. Done (neutral note)
                     └─────────────────────────────────┬──────────────────────────────┘
                                                       ▼
                                      state = UNLOCKED until the next day's trigger
                                                       │
     day: Calendar notifications for blocks · quick capture (tile/widget/share) · silent check-in after each block
```

---

## 5. Persuasion analysis

### 5.1 B = MAP per target behavior (Fogg, 2009)

**B1: plan today (the critical moment)**

| Factor | Assessment | Design response |
|---|---|---|
| **Motivation** | Low right after waking. The competing pleasure of feeds and games is high and immediate. | **Pleasure/pain:** the lock withholds the immediate pleasure, and unlocking is the immediate reward (negative reinforcement). **Hope/fear:** "no surprises today" and missed deadlines, made concrete by the deadline tasks shown in the session. |
| **Ability** | **Brain cycles** are the weakest link just after waking. Planning from scratch is also **non-routine**, and **time** matters because long sessions invite skipping. | **Facilitate:** precomputed free slots, a few ranked suggestions (4, then learned, `D-114`), one-tap accept, prefilled durations, and "Today stays as it is" as a conscious one-tap path. Target ≤ 5 min. **Evening pre-planning** moves the hard thinking to a time with more capacity. The **minimal mode** lowers the ability needed on bad days. Allowlisted LLM apps and the look-up browser remove "I need to look something up" as a blocker. |
| **Prompt** | The alarm is a reliable time anchor (habit stacking). | The alarm acts as a **signal**. The **first unlock** opens the planner directly (`FR-TRG-8`), a **facilitator** that removes even the one tap. The block overlay is a second facilitator for when the impulse hits. The evening reminder is a **spark** (hope: "the morning is one tap"), timed to when the user actually plans (`FR-PLN-13`). |

**B2: foresight.** Ability is high (passive viewing), so a **signal** suffices: it's a step in the tunnel. Motivation is hope and fear about upcoming obligations. Against tap-through, all three days are shown on one screen and "Done" activates once the user has scrolled to the end.

**B3: capture.** Ability is the bottleneck, but its weakest link is **brain cycles** (a form with many fields at once), not time. **Facilitators:** entry points everywhere (Quick Settings tile, widget, share target) and a **tunnel with one question per screen**, answered by one tap on prefilled chips. Each step costs a few seconds of almost no thought. The trade-off of taking more steps than a title-only save is accepted, in exchange for complete data (estimates and deadlines) that the morning suggestions depend on. The prompt is internal (the thought itself), so the app lowers the cost but doesn't trigger it.

**B4: do the block.** The Google Calendar notification is a **signal**. *(The first-tiny-step field was dropped in v0.9 because it stayed empty in practice, `D-67`; the notes in the event description take its place.)* If motivation is low at that moment, the **first tiny step** in the event title acts as a **spark/facilitator** hybrid: it turns "Clean dog bowls" into "start: fill the sink", which shrinks the perceived effort of starting. The check-in afterwards closes the loop (self-monitoring). The app does **not** block apps during blocks (out of scope for v1).

**B5: maintain the list.** Folded into B1 (stale tasks get one-tap defer or delete) and the check-ins (Done completes the task; a planning block leads to subtasks).

### 5.2 PSD principles (Oinas-Kukkonen & Harjumaa, 2009)

| Category | Principle | Implementation |
|---|---|---|
| Primary task | **Reduction** | Slot computation and ranked suggestions. "Needs planning" tasks get a 30-min breakdown block. The first tiny step reduces start cost. |
| Primary task | **Tunneling** | Fixed session sequence (yesterday → today → foresight → done). Task entry, task breakdown and onboarding are one-question-per-screen tunnels, never forms. |
| Primary task | **Tailoring** | Estimates, learned calibration factor, editable day window, recurring tasks that adapt block length, lead time and interval to how they actually go (`FR-TSK-9`), and an evening reminder that adapts to when you actually plan (`FR-PLN-13`) |
| Primary task | **Personalization** | Blocklist, allowlist, domain blocklist, times, friction: all user-defined |
| Primary task | **Self-monitoring** | Silent check-ins after blocks, "Yesterday" card, estimate-vs-actual ratio |
| Primary task | **Simulation** | Accepted suggestions appear as ghost blocks in the timeline before writing, with remaining free time shown |
| Dialogue | **Reminders** | Alarm, and Google Calendar notifications for blocks |
| Dialogue | **Suggestion** | Task-to-slot suggestions at the moment of planning (kairos) |
| Dialogue | **Rewards** | Unlocking (functional, not points) |
| Dialogue | **Praise** | One neutral end-of-session note ("Day planned · 2 blocks added"). No streaks, no scores. |
| Credibility | **Trustworthiness, Verifiability** | Shows exactly what will be written before writing. App-created events are marked. The lock reason is always visible. Network access is used only by the look-up browser (`D-4`). |
| Social support | n/a | Deliberately out of scope for v1 (`D-13`) |

### 5.3 SDT check (Ryan & Deci, 2000)

- **Autonomy.** Rules are set in advance, when reflective (precommitment). **Weakening** rule changes made while locked take effect the next day (`D-6`). Emergency access is unlimited. The app suggests; the user decides on every block.
- **Competence.** Check-ins and calibration build estimation skill (rehabilitation, not only compensation). The neutral note acknowledges without grading.
- **Relatedness.** Not addressed in v1. This is a conscious choice (`D-13`).
- **OIT.** The lock starts as external regulation. The aim is identified regulation ("I plan because my days go better"). Minimal mode, evening pre-planning, postponing on alarm-free days, and the absence of streaks keep the lock from feeling purely controlling, which would push toward introjection or reactance.

### 5.4 Ethics and dark-pattern self-check (Gray et al., 2024; Spiel et al., 2022)

- **Whose goal?** The user's own. The user defines "distracting" and what a good day looks like. No neuronormative target is built in.
- **Disclosed?** Yes. The overlay always says why ("Blocked until today is planned, which you set up on <date>").
- **Deviation possible?** Yes: unlimited emergency access, minimal mode, postponing on alarm-free days, and disabling or uninstalling the app.
- **Forbidden in this app:** confirmshaming, guilt copy, streak-loss threats, fake urgency, nagging or repeated notifications, and colors or words that frame a day as a failure.

### 5.5 Positioning as Counteractive Persuasive Technology (Kronhardt & Gerken, 2026)

This section runs the CPT design process's four questions (§5.2 of the paper) on the app.

| CPT component | This app |
|---|---|
| **Digital Exploitation Phenomenon** | Engagement-optimised feeds and games (infinite scroll, variable rewards, autoplay). They sit on the same device that wakes the user, so they are within reach in the first seconds of the day. |
| **Exploited psychological mechanism** | System-1 automaticity: habitual checking right after waking, when reflective resources (b1304 impulse control, b164 executive functions) are at their lowest. This creates a **Knowledge–Behavior Gap**: "I know I want to plan my day" versus "I'm 40 minutes into a feed". |
| **Intervention mode** | Mainly **Scaffolding**, real-time compensatory support at the moment of vulnerability: the lock at first ring, the auto-open on unlock, and the overlay when a feed app is opened. There is a smaller **Capacity-Building** part: estimate calibration, recurring-task adaptation and the Yesterday card, which build time-management competence (b1642) outside the vulnerable moment. |
| **Counteractive persuasive strategy** | Precommitment (a Ulysses contract set while reflective), friction at the impulse, and tunneling into the self-chosen alternative (planning). It is supported by implementation intentions: time-bound blocks act as *Vorsätze* (Gollwitzer; Sheeran & Webb, 2016). |

**The hybrid status, stated openly.** The paper's ethical criterion says a CPT "must not mandate a specific behavioral outcome" and should solely restore autonomy. The morning lock goes further: it requires a specific behavior (planning) before the feeds unlock. So the app is a **hybrid**, made of:

1. a **CPT component**: the blocker counteracts SDE (the feed pull) and buys back the cognitive resources the exploiting environment captures, and
2. a **classic, self-directed persuasion component**: the planning gate and tunnel push toward a target behavior.

The second component stays defensible, and away from soft paternalism, only because of these properties. Each of them is a **binding constraint** on the design, not a nice-to-have:

- **Autogenic goal:** the user, not the designer, sets the target behavior and every rule.
- **Disclosure:** the reason for each block is always shown.
- **Unconditional exit:** emergency access is unlimited, with no shaming. Minimal mode is accepted as a full session.
- **Precommitment symmetry:** weakening rules during a lock is deferred, not forbidden (`D-6`). The reflective self decides; the in-the-moment self is only slowed down.
- **No outcome policing:** the app never judges *what* was planned. Confirming "today stays as it is" is a valid result.

If a later feature would weaken any of these properties, it MUST be discussed with the user before it is implemented. For the same reason, gamification, streaks and outcome scoring stay excluded.

---

## 6. Functional requirements

### 6.1 Trigger (FR-TRG)

- **FR-TRG-1** **Source:** the user's existing clock app (`D-8`). The app reads `AlarmManager.getNextAlarmClock()` on app start, on boot, and on every `AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED` broadcast. When the next alarm falls inside the **morning window** (04:00–12:00, *default, editable*), the app schedules its own exact alarm at that time, which sets the state to `LOCKED`. The lock therefore engages at the **first ring**, and snoozing doesn't open a window.
- **FR-TRG-2** Source filtering: if `AlarmClockInfo.getShowIntent()?.creatorPackage` is available, accept only alarms from the clock package chosen in onboarding. Otherwise accept any alarm in the morning window.
- **FR-TRG-3** **Every day locks** (`D-9`). If there is no alarm in the morning window, the app locks at the **fallback time** (10:00, *default*). The fallback times are set **during onboarding** (`FR-SET-1`) as one of: the same time every day, weekdays vs. weekend, or each day separately.
- **FR-TRG-4** **Alarm-free days are easier:** a lock caused by the fallback time shows **[Postpone]** on the overlay. It pushes the lock back by 30 or 60 min, can be repeated, and is available until a **latest time** (14:00, *default, editable*). After that, the lock behaves normally. Postpones are logged neutrally.
- **FR-TRG-5** **Pre-planned days:** if tomorrow was planned in an evening session (`FR-PLN-10`), the lock still engages, but the session runs in **re-check mode** (§4).
- **FR-TRG-6** Triggers MUST survive reboot (`BOOT_COMPLETED`; direct-boot support is not needed because `FR-TRG-7` catches up after unlock), app updates (`MY_PACKAGE_REPLACED`), time and timezone changes (`TIME_SET`, `TIMEZONE_CHANGED`), and DST transitions.
- **FR-TRG-7** A missed trigger (e.g. phone off at alarm time) MUST be caught up: on boot or app start, if today's trigger time has passed and today's session isn't complete, lock immediately.
- **FR-TRG-8** **Auto-open on first unlock** (`D-35`). After an alarm-triggered lock, the **first unlock** of the phone opens the planning session directly. Snoozing on the lock screen doesn't trigger it. Implementation: `Intent.ACTION_USER_PRESENT`, registered at runtime by the always-running accessibility service. Manifest registration doesn't receive it on API 26+. The activity start is covered by the accessibility background-start exemption. The behaviour without a secure lock screen MUST be verified on the nubia in M6.

### 6.2 Lock / blocker (FR-LCK)

- **FR-LCK-1** States: `UNLOCKED`, `LOCKED(reason: ALARM|FALLBACK)`, `POSTPONED(until)`, `TEMP_UNLOCKED(until)`. State is persisted (SharedPreferences, `D-56`) and survives process death and reboot. A lock belongs to one day: it ends at midnight, and the next day's trigger locks again (M6).
- **FR-LCK-2** While locked, opening a blocklisted package MUST show the full-screen block overlay within about 300 ms. The overlay shows the reason, **[Plan now]** and **[Emergency access]**, plus **[Postpone]** when `FR-TRG-4` applies, and a text button **Go to home screen** (`D-58`).
- **FR-LCK-3** **Blocklist** (`D-10`). Onboarding proposes candidates as a checklist grouped by category, all ticked; the user unticks what they need in the morning (`D-57`, as in the prototype):
  - social media and short video (`ApplicationInfo.category` SOCIAL and VIDEO, plus a seeded package list: Instagram, TikTok, Reddit, X, YouTube, Facebook, Snapchat, …),
  - games (`CATEGORY_GAME`),
  - browsers (every app that resolves an `http(s)` `ACTION_VIEW` intent).

  The categories are **only suggestions**. The blocklist itself is fully user-managed (`D-47`):
  - **Blocked apps screen** (Settings → Blocked apps): lists every blocked app with its origin ("Social & video", "Added by you", …) and a **remove** button.
    - Removing outside a lock is immediate, with an **Undo** snackbar.
    - Removing **during a lock** is deferred to the next day (`D-6`). The row then shows "Unblocked from tomorrow" with **[Keep blocked]** to cancel.
  - **Add apps:** a picker of **all installed launcher apps** (`<queries>` for `MAIN`/`LAUNCHER`), searchable by name, with multi-select and **[Block n apps]**.
    - Category matches are labelled "Suggested · <category>".
    - Apps on the fixed allowlist (`FR-LCK-4`) appear but are disabled ("Always allowed").
    - Adding is a strengthening change, so it applies **immediately**, even during a lock, with **Undo**.
  - **Newly installed apps** that match a suggestion category (the same rules as above: SOCIAL/VIDEO category, `CATEGORY_GAME`, browser intent, or the seeded package list) are **blocked automatically** (`D-48`), immediately, even during a lock.
    - One notification tells the user: "<App> was added to blocked apps · matches <category>", with **[Undo] [OK]**.
    - Undo is immediate even during a lock. It only reverts Vorsatz's own automatic action, and without the feature the app wouldn't have been blocked, so it opens no loophole.
    - Apps that don't match are never added automatically.
    - **Detection:** `ACTION_PACKAGE_ADDED` registered at runtime by the running accessibility service (manifest registration doesn't receive it on API 26+), plus a reconciliation scan of installed apps at every session start to catch anything missed. Updates of already-installed apps (`EXTRA_REPLACING`) are ignored.
  - An empty blocklist is allowed. The screen then says plainly that the lock won't restrict anything.
- **FR-LCK-4** **Never blocked:**
  - **Fixed:** Vorsatz, dialer, the default SMS app, Google Calendar, the clock app, Settings, the keyboard (IME), system UI, the launcher.
  - **Default allowlist, user-editable:** LLM apps (Gemini, Claude, ChatGPT, Perplexity, Copilot, as installed), messengers and email (not blocked by default), maps, authenticators, banking.
- **FR-LCK-5** **Emergency access:** always available and unlimited (`D-11`). Hold for 3 s, then choose 5, 15 or 30 min (*default, editable*). The confirmation copy is neutral. Each use is logged for the Yesterday card.
- **FR-LCK-6** Unlock happens when the session for the locked day completes (`FR-PLN-6`). Planning tomorrow in the evening doesn't release today's lock.
- **FR-LCK-7** If the accessibility service was disabled, the app detects it on next start and says so once, neutrally ("Blocking was off since 07:12."). It never nags.
- **FR-LCK-8** v1 is friction-based, not tamper-proof (`D-7`): no device admin, and Settings is not blocked.

### 6.3 Look-up browser (FR-WEB): dropped (D-79)

> Not built. Look-ups while locked go through emergency access; the app has no `INTERNET` permission. The requirements below are kept for the record.


- **FR-WEB-1** An in-app `WebView` browser, usable at all times and especially while locked. It opens to a search page (default: a configurable search URL).
- **FR-WEB-2** **Domain blocklist** (`D-12`): top-level navigations to listed domains and their subdomains are refused with a neutral page. The list is seeded with social, short-video and feed domains (instagram.com, tiktok.com, reddit.com, x.com, twitter.com, youtube.com, facebook.com, …) and is user-editable. Edits that weaken the list follow `D-6`.
- **FR-WEB-3** Enforcement is in `WebViewClient.shouldOverrideUrlLoading` and the initial `loadUrl`, both checking the host. Redirects are checked the same way. Iframes are not filtered (accepted gap, `R-4`).
- **FR-WEB-4** No history sync, no accounts, no downloads, no external app launches (`intent:` URLs are blocked) while locked. Cookies are cleared on exit (*default, editable*).
- **FR-WEB-5** This is the **only** component that uses the network (`D-4`).

### 6.4 Planning session (FR-PLN)

- **FR-PLN-1** The session is a **tunnel** with a progress indicator. Steps can't be skipped, but every step can be finished quickly.
- **FR-PLN-2** **Yesterday card** (normal mode only, if there is data): blocks planned vs. done, and every block of yesterday with its outcome as selectable chips (Done / Partly / Not done). Unanswered ones are open, and **any answer can be changed**. Neutral language, no colors that signal failure.
- **FR-PLN-3** **Today view: a classic day calendar** (`D-32`):
  - an hour grid over the **whole day** (00:00–24:00, `D-74`; suggestions stay within the day window 08:00–22:00, *default, editable*) showing today's instances from **all visible device calendars**, including Exchange (§7), at true scale,
  - **overlapping entries side by side** (`D-40`), as Google Calendar does:
    - this applies to any calendar, including **several entries in the same calendar** at the same time,
    - entries that overlap in time form a cluster, and each one gets a column of equal width within its cluster; the layout is recomputed per cluster, so a non-overlapping entry keeps full width,
    - added blocks and events marked "free" take part in the layout too, so nothing is hidden behind something else,
    - existing calendar entries are **read-only** here: they're never moved or resized by Vorsatz, only free time is planned. A narrow entry with a truncated title shows its full title and time on tap, with "Edit in Calendar";
  - a current-time line, and time before "now" dimmed,
  - a "Free · 1 h 20 min" label in larger gaps,
  - all-day events as chips above the grid,
  - quick actions as chips above the grid: another suggestion, set aside (n), open Calendar, minimal mode.

  Events marked free, events the user declined, and all-day events do not occupy time. The grid opens scrolled to "now".
- **FR-PLN-4** **Suggestions** (today only, `D-14`): up to 4 to start, then learned from what got done (`D-114`; Settings turns learning off) from the engine (§8.5), shown as cards in the grid (`D-31`):
  - **Buttons:** **[Add]** (filled icon button "+", the nudged default) and **[Not today]** (icon button "×"), both labelled for TalkBack (`D-65`). There is no "other time" button; moving is done by dragging.
  - **Size:** a card is at least as tall as its controls need (64 dp). Its **real length** is a darker band at the top of the card. The engine spaces suggestions so cards never overlap.
  - **Drag:** a **drag handle (⠿) at the bottom right** of every card, placed for one-handed use. Dragging moves the suggestion in 5-min steps. On drop it snaps to the **nearest free position** (respecting the buffer); if nothing fits it springs back with a short message.
  - **Other suggestions make room** (`D-41`): when a dragged suggestion overlaps another suggestion (by its on-screen footprint), the other one moves away. It goes to the dragged card's original position if it fits there (a swap); otherwise it goes to its own nearest free position.
    - The displaced cards move **live while dragging** (animated preview) and settle on drop.
    - Only suggestions yield. Calendar events and added blocks never move; the dragged suggestion snaps around them.
    - If a displaced suggestion has nowhere to go, the drop is refused and everything springs back. A suggestion never disappears as a side effect.
    - Undo reverts the whole move, including the displaced suggestions.
  - **Added blocks** are drawn at true scale in the grid (simulation). They are dragged directly, **resized by dragging their bottom edge** (5-min steps, minimum 10 min, stopping before the next appointment), and tapped for "Remove from plan". All of this happens before anything is written.
  - **Not today** sets the suggestion aside, with an **Undo** snackbar. The **"Set aside (n)"** chip lists those suggestions with **[Bring back]**, which re-places them in free time. Nothing disappears without a way back (`D-30`). A "Not today" only means today: it doesn't lower the task's rank. The third one for the same task within 14 days asks once **"What's missing?"** (`D-122`).
- **FR-PLN-5** The user MAY add free-form events, MAY open Google Calendar (allowlisted) and return, and MAY use LLM apps or the look-up browser.
- **FR-PLN-6** **The today step completes** when either:
  - (a) today's instances differ from the snapshot taken at session start, whether the change came from this app or from Google Calendar (diff on instance `EVENT_ID`, `BEGIN`, `END`, `TITLE`), **or**
  - (b) the user explicitly confirms **"Today stays as it is"**. This needs one deliberate action (a slide control) and is never preselected.
- **FR-PLN-7** **Foresight:** **one screen** with four sections for tomorrow, today+7, +14 and +28 (`D-15`, `D-72`). It ends with a **quiz**: one random event from these days (only titles that occur on exactly one of them) and the question "When is …?" (Tomorrow / In 1, 2, 4 weeks). A wrong answer brings a different event; Done unlocks after a right answer (or, with no event to ask about, after scrolling to the end). Each section shows that day's events plus open, unscheduled tasks whose deadline falls on or before that day and after the previous section's day, so every task appears once (`D-53`). No confirmation is needed. **[Done]** activates once the user has scrolled to the end. Completing foresight completes the session and releases the lock. From here the user can:
  - add a **prep task** to an event: the ⊕ button on the event opens the task tunnel prefilled with title "Prepare: <event>", deadline = that day, and time = the event start. The task is linked to the event (`prepForEventId`) and competes in normal suggestions through its deadline;
  - add **"Task for this day"**: the task tunnel with that day prefilled as the deadline.

  The same actions are available in the day view (`FR-PLN-14`).
- **FR-PLN-8** The session targets ≤ 5 min. Duration is recorded (self-monitoring), not scored. The block overlay states the **user's own median duration over the last 14 sessions** ("Usually takes you about 4 min"). With fewer than 3 sessions it says "Takes a few minutes" and makes no numeric claim.
- **FR-PLN-9** **Minimal mode**, available from the first step: the today step becomes "pick at most one thing that must happen today", followed by foresight. It counts as a complete session. No penalty, no shame copy.
- **FR-PLN-10** **Evening pre-planning** (`D-16`): any session started after 17:00 (*default, editable*) offers "Plan tomorrow". After midnight, "tomorrow" is the coming morning until that day has begun (`D-128`). This runs the today step for tomorrow and foresight relative to tomorrow, and marks tomorrow `PRE_PLANNED`. The next morning's session is a **re-check**: a summary of the planned day with a one-tap **"Still fine"** (or edits, which count as a change), followed by the foresight screen.
- **FR-PLN-11** A voluntary session can be started at any time (e.g. re-planning at noon). It never locks.
- **FR-PLN-12** End-of-session note: "Tag vorsätzlich geplant." / "Day planned on purpose." (`D-50`), then one neutral line ("2 blocks added"), then the user is returned to where they came from (the blocked app's intent if one was intercepted, otherwise the home screen).
- **FR-PLN-13** **Evening reminder** (a spark for B1, `D-36`): one notification "Plan tomorrow now?" with **[Plan tomorrow] [In 30 min] [Dismiss]**. "In 30 min" re-asks once.
  - **Time:** the median start time of the user's **actual evening planning sessions over the last 7 evenings**, however they were started, clamped to 17:00–23:00. It stays at 20:00 until there are 3 data points. The current value is shown in Settings and can be reset.
  - It is not sent if tomorrow is already pre-planned. Normal importance (not silent), never repeated beyond the one re-ask.
- **FR-PLN-14** **Today tab** (`D-37`), kept minimal:
  - the lock or plan status card,
  - **Next up**: only the next event or block, with a "Whole day · n more" link to a day view,
  - **Looking ahead**: three rows linking to the day views for +1, +2 and +4 weeks, each with its event count,
  - in the evening, the "Plan tomorrow" card.

  The **day view** is an agenda of one day with ⊕ prep-task buttons (future days) and a "Task" button that prefills the day as the deadline.

  On the Today tab, tapping a calendar entry opens it in the calendar app; tapping a block Vorsatz wrote opens its task, and the block's check button completes it (the same as answering its check-in "Done", with Undo). The calendar overview lives in Settings (`D-66`).

### 6.5 Tasks (FR-TSK)

- **FR-TSK-1** Fields:
  - title (required),
  - notes,
  - estimate (optional, minutes),
  - deadline (optional date, optional time),
  - **needs planning** (bool),
  - recurrence (optional),
  - ~~first tiny step~~ (dropped in v0.9, `D-67`; existing ones were moved into the notes),
  - parent task (optional, set for subtasks created from a breakdown),
  - prep-for event (optional, set when created from an event, `FR-PLN-7`).
- **FR-TSK-2** **Recurrence**, both kinds (`D-17`):
  - **Fixed schedule:** a subset of iCal RRULE. The tunnel offers daily, weekdays, weekly on a day, every 2 weeks on a day, and monthly on day N; day 29–31 is clamped to the last day of short months. Completing late moves to the **first scheduled date after the completion**, so missed dates are skipped, not stacked (`D-51`).
  - **After completion:** "N days after last done". The next due date is computed from the actual completion date, so missed repetitions never pile up. Example: dog bowls every 3 days. A newly created task is **due on its creation day** (`D-51`).
- **FR-TSK-3** **Needs planning** means the task is too big or vague to schedule. Suggestions offer it as a **30-min block "Plan: <task>"** whose purpose is to **break the task down** (`D-18`). Its check-in "Done" opens a breakdown **tunnel**: for each subtask, a short task tunnel (title → estimate → first tiny step, with deadline and recurrence inherited from or capped by the parent), followed by "Another subtask?" Yes or No. Saving clears the flag on the parent. The parent completes automatically when all its subtasks are done.
- **FR-TSK-4** **Entry points:** Quick Settings tile (icon: the mono mark with a "+"), home-screen widget, launcher shortcut, share target, and "New task" inside the app. Onboarding and Settings → Quick capture show them (`D-91`); the widget isn't built yet. **All entry points open the same task tunnel** (`FR-TSK-7`). Sharing (`D-52`):
  - **Text:** the shared text wins. Its first line (without links) becomes the title; long or multi-line text and links go to the notes. `EXTRA_SUBJECT` becomes the title only when the text is empty or only links; otherwise it goes to the notes, because some apps put the share-sheet title ("Teilen über") there. The text is read with `getCharSequenceExtra`, since many apps send formatted text that `getStringExtra` returns as null.
  - **Images** (single or multiple, `image/*`) are copied into app-private storage right away and attached to the task. They appear as thumbnails in the notes step and the summary; tap opens them in a viewer via FileProvider, and they can be removed in the tunnel. Unreferenced files are cleaned up at app start.
- **FR-TSK-7** **Task tunnel** (`D-26`). There is no form. Each screen asks **one** question, and every step must be answered or explicitly skipped (one tap: "No deadline", "Not sure", "No"). There is no early save. Order, with branching:
  1. **Title**: text field, keyboard opens immediately, voice input available via the IME.
  2. **Needs planning?** Yes or No.
  3. **Estimate**, only if step 2 is No: chips for 5, 15, 30, 45, 60, 90 and 120 min, plus "Not sure".
  4. **Deadline?** Chips for none, today, tomorrow, this week and next week, plus a date picker. An optional time follows only if a date was chosen.
  5. **Repeats?** No, on a fixed schedule (one sub-screen: daily, weekdays, every N weeks, monthly on day N), or N days after last done (one sub-screen: N).
  6. ~~First tiny step?~~ Dropped (`D-67`).
  7. **Notes?** Text, or skip (`D-38`).
  8. **Summary**: all answers listed, each tappable to jump back to its step. **[Save]**.

  Rules:
  - one primary action per screen, large touch targets, and a progress indicator ("3 / 7"),
  - back navigation keeps answers, and swipe gestures work as described in `FR-UI-8`,
  - a typical capture is the title plus one tap per remaining step,
  - prefilled values (from a share, prep task or day) are shown preselected, and the user still passes through each step,
  - editing an existing task opens the summary screen, jumps into individual steps, and has **Delete** in the top app bar.
- **FR-TSK-8** **Completing and deleting** (`D-30`):
  - in the task list, a round **check button** on each row completes the task,
  - **swipe right** completes it and **swipe left** deletes it, each with a colored reveal (primary container for complete, error container for delete),
  - every one of these actions shows a snackbar with **Undo**,
  - completing a recurring task rolls its due date over (and feeds `FR-TSK-9`),
  - deleting a parent also deletes its subtasks (and Undo restores all of them).
- **FR-TSK-9** **Adaptive recurring tasks** (`D-34`). Every completion of a recurring task records: days late (completion date − due date), planned minutes, and actual minutes (from the check-in, where known). After **at least 3 occurrences since the last adaptation**, the app adapts the task **automatically**, with a snackbar that says what changed and why, plus **Undo**. The change is also noted on the task's summary screen.

  | Signal | Change | Limit |
  |---|---|---|
  | Actual > planned + 10 % in ≥ 2 of the last 3 occurrences | Estimate × 1.25, rounded up to 5 min | 2 × baseline estimate |
  | Done ≥ 1 day late in ≥ 3 of the last 4 occurrences | **Lead time** +1 day: suggested that many days before it's due | interval − 1 (fixed schedules: 6 days) |
  | Still late with lead time at its limit | **Interval** +1 day ("after completion" tasks only) | 2 × baseline interval |
  | On time in the last 4 occurrences | Lead time −1 day | 0 |

  Rules:
  - estimate and interval are never reduced automatically,
  - after any adaptation, counting restarts (no adaptation on every completion),
  - a manual edit of the estimate or interval becomes the new baseline and restarts counting,
  - copy is neutral and explains the reason ("because it took longer 2 of the last 3 times").

  Rationale: lateness is read as "needs more resources", not as failure (§5.4).
- **FR-TSK-5** Capture is **never blocked**, even when locked.
- **FR-TSK-6** Tasks without an estimate MAY be suggested with a 30-min default, labelled "no estimate".

### 6.6 Self-monitoring (FR-MON)

- **FR-MON-1** When an app-created block ends, post **one silent notification** (low-importance channel, no sound or vibration): "How did <task> go?" with the actions **Done / Partly / Not done**. After Done or Partly, the same notification asks "compared to the plan?" **Shorter / About right / Longer** (`D-96`). It auto-expires after 12 h. Unanswered ones show up in the next Yesterday card.
- **FR-MON-2** **Done** completes the task (recurrence rolls over; for planning blocks, see `FR-TSK-3`). **Partly** or **Not done** returns the task to the pool with a "carried over" marker. A Partly answer may optionally record actual minutes.
- **FR-MON-3** Calibration: after ≥ 10 Done or Partly answers with actual minutes (or with the block length as a proxy), show the median ratio of actual to estimated time ("your 30 min tends to be 40 min"). Offer to apply it to suggestions, never apply it silently. (This is the global factor. Per-task adaptation of recurring tasks is automatic, with notice and Undo: `FR-TSK-9`.)
- **FR-MON-4** All monitoring data stays on the device. No export in v1.

### 6.7 Settings, onboarding, language (FR-SET)

- **FR-SET-1** Onboarding is a **tunnel** (`D-27`). It is one small decision or one system permission per screen, with a plain-language "why" and a progress indicator. It is resumable if interrupted, and each system-settings detour returns to the same step and checks whether it succeeded. Every later settings change that has more than one field also uses a mini-tunnel instead of a form. Onboarding covers each permission (§8.3), including:
  - the restricted-settings unlock for the accessibility service,
  - choosing the clock app,
  - the alarm-free lock times in three steps: the mode (same every day / weekdays vs. weekend / each day), the time(s), and the latest postpone time,
  - choosing the Google account whose primary calendar receives blocks,
  - the battery-optimisation and autostart exceptions on nubia NebulaOS.
- **FR-SET-2** Every value marked *(default, editable)* in this document is a setting.
- **FR-SET-3** `D-6`: changes that **weaken** the commitment, made while locked, take effect the next day. These are: removing an app from the blocklist, adding to the allowlist, removing a domain from the web blocklist, a later fallback or latest time, a longer emergency duration, and disabling the lock. Strengthening changes apply immediately.
- **FR-SET-4** UI in **German and English** (`D-19`): all strings in `values/strings.xml` (EN) and `values-de/strings.xml` (DE), following the system language. No hard-coded user-visible strings.

### 6.8 Visual and interaction design (FR-UI)

- **FR-UI-1** Follow **Material Design 3** (https://m3.material.io/) throughout (`D-28`). Use the `androidx.compose.material3` components. Don't build a custom component when an M3 component covers the need. Where the guidelines and this document conflict, ask the user.
- **FR-UI-2** **Color** (`D-45`): M3 color roles only, with no hard-coded colors in composables.
  - **Default is the brand theme:** generated with material-color-utilities in the Fidelity style from Violet #6A40A5, with tertiary roles from a Fidelity scheme of Amber #FFB547. Generated by `brand/tools/generate-scheme.cjs` into `brand/tokens/scheme.json`. `Color.kt` is copied from that output and never hand-edited.
  - **Dynamic color** (Material You, API 31+) is an opt-in setting.
  - Light and dark themes follow the system setting.
  - Role meanings are fixed in **[brand/STYLEGUIDE.md](brand/STYLEGUIDE.md)**. Most importantly, tertiary (orange) means "planned or committed" and nothing else.
- **FR-UI-3** **Typography and shape:** the M3 type scale and shape scale via `MaterialTheme`. The typeface is **Atkinson Hyperlegible Next** for every role (`D-29`), set in `MaterialTheme.typography` and not per composable. It is bundled as a variable font in `res/font` (SIL OFL 1.1, license file included) rather than using downloadable fonts, so it works offline and without Play Services. Keep the M3 sizes and line heights, and check that weights 400/500 read as intended. Tunnel questions use `headlineSmall` or `headlineMedium`, one per screen.
- **FR-UI-4** **Component mapping:**
  - each tunnel step is a full-screen pane with a top app bar (back, step title), a `LinearProgressIndicator` for progress, the question, and its answer controls,
  - choices use filter or suggestion chips, or segmented buttons,
  - the primary action is a filled `Button` at the bottom, with skip as a text or tonal button,
  - dates use the M3 `DatePicker` and times the `TimePicker`,
  - the "Today stays as it is" confirmation is a deliberate control: a slider or a two-step button, never a pre-selected checkbox,
  - check-ins are standard notifications with actions,
  - the block overlay is an M3 surface with the same color roles.
- **FR-UI-5** **Accessibility:** touch targets ≥ 48 dp, M3 contrast for the color roles, content descriptions on every icon-only control, support for font scaling up to 200 % without clipping, and no information conveyed by color alone (this also serves §5.4: no red "failure" states).
- **FR-UI-6** **Motion:** M3 motion (shared-axis X transition between tunnel steps). Respect the system "remove animations" setting.
- **FR-UI-8** **Swipe navigation in tunnels** (onboarding, task tunnel): swipe right goes back (always). Swipe left goes forward only if the current step is already answered (or passes its own check). Otherwise the app shows a short "Answer or skip this step first" message. The threshold is ≥ 70 dp of horizontal travel, at least twice the vertical. Text fields keep their normal touch behaviour.
- **FR-UI-9** **Undo instead of confirmation dialogs** (`D-30`): every action that removes, completes, sets aside, answers or adapts something shows an M3 snackbar with **Undo** (about 6 s). Discarding a half-entered task and leaving the planning session still use a dialog, because they can't be undone.
- **FR-UI-7** **Window sizes:** phone portrait first. The app must remain usable in landscape and on the foldable or tablet layouts that M3 window-size classes describe, but these aren't optimised in v1.
- **FR-UI-10** **App icon and brand** (`D-44`), source files in `brand/`:
  - **Mark:** "leap across days". Three day cells (today, an empty day, the planned day in amber) and a tapered leap (*Satz*) from today onto the planned day. The leap is 3.88 → 7.5 wide, has round ends, and sits an equal 3.5 above both days (design units; the final mark is scaled to 86 %). Margins to the 72 dp visible area are ≥ 14.7 dp left and right, 15.2 top and 18.2 bottom, so the mark sits slightly above centre. Keep these margins when converting to a vector drawable.
  - **Colors:** Violet #6A40A5, Dusk #4F3F68, Amber #FFB547, plus Lavender #C49AFF (top of the gradient), Night #2A2140, Ember #E07A10 and Ember Text #B35900. Where each one goes, and the contrast rules, are in [brand/STYLEGUIDE.md](brand/STYLEGUIDE.md). The splash background is Dusk.
  - **Adaptive icon:**
    - foreground = `brand/vorsatz-leap-mono.svg` geometry in white plus the amber day,
    - background = the gradient,
    - monochrome layer (themed icons, Android 13+) = `vorsatz-leap-mono.svg`.

    The mark stays inside the 66 dp safe zone. Convert to Android vector drawables at M0.
  - **No wordmark** (`D-46`): the mark always stands alone. The name is never set as a logo or lockup. The launcher label and in-text mentions are ordinary system or UI text.

---

## 7. Calendar integration and Exchange

### 7.1 Findings

The user's Exchange account was added via **Android Settings → Accounts**. It therefore syncs **to the device** through Exchange ActiveSync and is **not** stored in the Google account. The Google Calendar app only displays it.

| Path | Sees Google calendars | Sees the Exchange calendar |
|---|---|---|
| Google Calendar REST API (OAuth, server-side) | Yes | **No** |
| Android `CalendarContract` provider (on-device) | Yes | **Yes** |

### 7.2 Decision `D-1`: `CalendarContract` only

There is no Google Cloud project, no OAuth and no tokens. The REST API would miss Exchange, and in OAuth "Testing" mode (external user type) its refresh tokens expire after 7 days, which would force a weekly re-login. That's fatal for a morning ritual. M1 MUST verify on the phone that the Exchange calendar appears in the provider. If it doesn't, stop and ask the user.

### 7.3 Technical notes

- Permissions: `READ_CALENDAR` and `WRITE_CALENDAR` (runtime).
- **Read via `Instances`**, never `Events`, because only `Instances` expands recurring events. Use `Instances.CONTENT_URI` with begin/end millis, joined with `Calendars.VISIBLE = 1`. Non-blocking for slot finding: `AVAILABILITY = AVAILABILITY_FREE`, `SELF_ATTENDEE_STATUS = ATTENDEE_STATUS_DECLINED`, and `ALL_DAY = 1`.
- **Write target: the primary Google calendar** (`D-20`), meaning `ACCOUNT_TYPE = "com.google"` with `IS_PRIMARY = 1`. Fall back to `OWNER_ACCOUNT = ACCOUNT_NAME` if `IS_PRIMARY` is null. If there are several Google accounts, the user picks one in onboarding. Check `CALENDAR_ACCESS_LEVEL ≥ CAL_ACCESS_CONTRIBUTOR`.
- **Event format** (because blocks share the primary calendar with personal events, they must be recognisable):
  - **Title:** `<task title>` (`Plan: <task title>` for planning blocks; the first step was dropped, `D-67`). The title is what Google Calendar notifications show.
  - **Description:** the first line is the marker `[Vorsatz]`, followed by notes.
  - `EVENT_TIMEZONE`: the device zone.
  - **Reminder:** one `Reminders` row, `METHOD_ALERT`, **15 min before** (*default, editable*; `D-39`), so notification behavior doesn't depend on calendar defaults.
- **Linking:** `ExtendedProperties` is writable only by sync adapters. Keep a local mapping (`Events._ID` ↔ `PlannedBlock`) and use the description marker as a secondary key.
- **Reconciliation:** at each session start and before each check-in, verify that mapped events still exist and haven't moved. Deleted events become "unscheduled" and their check-ins are cancelled. Moved events update the stored start and end.
- Writes go through Google's sync adapter and reach the server within seconds to minutes; offline writes are queued by the system.

---

## 8. Technical architecture

### 8.1 Stack (`D-2`)

| Concern | Choice |
|---|---|
| Language/UI | Kotlin, Jetpack Compose, `androidx.compose.material3` (Material Design 3, §6.8) |
| Persistence | Room (tasks, blocks, sessions, logs), DataStore (settings, lock state) |
| Scheduling | `AlarmManager` exact alarms (trigger, fallback, postpone, temp unlock, check-ins), WorkManager (housekeeping) |
| Blocking | `AccessibilityService` plus a `TYPE_ACCESSIBILITY_OVERLAY` window |
| Calendar | `CalendarContract` (§7) |
| Look-up browser | `WebView` (§6.3) |
| Capture | `TileService`, Glance app widget, share-target activity, static shortcuts |
| DI | Constructor injection, with a manual container. Add Hilt only if complexity requires it. |
| SDK | `minSdk 29` (`D-21`). `compileSdk` and `targetSdk` use the newest stable platform installed at scaffold time. The phone is Android 15 (API 35). |
| Tests | JUnit for the engine, recurrence and state machine (pure Kotlin). Robolectric for the provider layer where feasible. A manual on-device checklist per milestone. |

### 8.2 Packages

```
app/
  trigger/   AlarmObserver, FallbackScheduler, PostponeHandler, TriggerReceiver, BootReceiver
  lock/      LockStateRepository, LockStateMachine, BlockerAccessibilityService, BlockOverlay, EmergencyAccess
  web/       LookupBrowserActivity, DomainBlocklist
  planning/  SessionViewModel, YesterdayStep, TodayStep, ForesightStep, MinimalMode, EveningMode, SnapshotDiff
  calendar/  CalendarRepository, InstanceQuery, EventWriter, Reconciler
  engine/    SlotFinder, SuggestionRanker      ← pure Kotlin, no Android imports, fully unit-tested
  tasks/     TaskRepository, Recurrence, Breakdown, QuickCaptureTile, CaptureWidget, ShareReceiverActivity
  monitor/   CheckInScheduler, CheckInReceiver, Calibration
  settings/  SettingsRepository, Onboarding
  data/      Room DB, DAOs, entities
```

### 8.3 Permissions and platform restrictions

| Permission or setting | Purpose | Notes |
|---|---|---|
| Accessibility service (user-enabled) | Foreground-app detection and the block overlay | On Android 15, a sideloaded app's toggle can be greyed out as a **"Restricted setting"**. To fix it, try to enable it once, then go to App info → ⋮ → *Allow restricted settings*, then enable it. Onboarding MUST guide through this. |
| `READ_CALENDAR`, `WRITE_CALENDAR` | §7 | Runtime |
| `USE_EXACT_ALARM` | Exact trigger, fallback, postpone, check-ins | Auto-granted on API 33+. For API 29–32 use `SCHEDULE_EXACT_ALARM` (granted by default there). |
| `POST_NOTIFICATIONS` | Check-ins | Runtime on 13+ |
| `RECEIVE_BOOT_COMPLETED` | Re-arm triggers | |
| `INTERNET` | **Not requested** (the look-up browser was dropped, `D-79`) | `D-4`, `D-79` |
| `<queries>` for launcher and `http(s)` VIEW intents | Building the blocklist | No `QUERY_ALL_PACKAGES` |
| Battery: unrestricted, plus autostart allowed | Keep the accessibility service and alarms alive on nubia NebulaOS | Exact menu names on NebulaOS MUST be verified on the device during M5 and written into onboarding |

### 8.4 Blocking mechanism

1. `BlockerAccessibilityService` listens to `TYPE_WINDOW_STATE_CHANGED`, and to `TYPE_WINDOWS_CHANGED` for split-screen. The event `packageName` is the candidate foreground app.
2. If the state is `LOCKED` and the package is blocklisted (and not on the fixed allowlist), it sends the app to the background (Home), takes audio focus, and adds a full-screen `TYPE_ACCESSIBILITY_OVERLAY` view over the home screen (`D-59`). No `SYSTEM_ALERT_WINDOW` is needed. Emergency access and postponing reopen the app.
3. Overlay buttons start Vorsatz activities. This is permitted because a system-bound AccessibilityService is a background-activity-launch exemption, and the start is user-initiated.
4. The overlay is removed when the foreground package is no longer blocked or the state changes.
5. **Accepted gaps** (`R-4`): picture-in-picture, in-app browsers inside allowed apps, iframes in the look-up browser, and a brief flash of the blocked app before the overlay appears.

### 8.5 Engine: slots and suggestions (pure Kotlin)

**Input:**
- today's instances,
- the window `[max(now, dayStart), dayEnd]`,
- buffer `b` (5 min, *default, editable*),
- minimum slot `m` (15 min, *default, editable*),
- the task pool, with recent rejections,
- the calibration factor (if accepted).

**Steps:**

1. **Busy:** blocking instances (§7.3), each expanded by `b`, then merged.
2. **Free:** the complement inside the window, keeping only gaps of at least `m`.
3. **Candidates**, each with a duration `d` (estimate × calibration factor, rounded up to 5 min, or the 30-min default):
   - due or overdue recurring tasks,
   - deadline tasks,
   - `Plan: <task>` for needs-planning tasks (`d` = 30),
   - other open tasks.

   Excluded:
   - tasks that already have a block on that day (found with the prototype: without this, a re-plan suggests the same task twice),
   - parent tasks with open subtasks (their subtasks are candidates instead).
4. **Score:**

   `score = w1·deadlinePressure + w2·recurrenceOverdue + w3·age + w4·recentlyAdded − w5·unplannedStreak`

   Rejections ("Not today") are not part of the score (`D-122`); `unplannedStreak` counts completions without a block (`D-107`).

   - `deadlinePressure` rises as `(remaining estimated work) / (free minutes in the calendar before the deadline)` grows (`D-126`); days the calendar wasn't read for count as 600 free minutes. Only one-off tasks have a deadline: a recurring task's timing is its due date (`D-125`).
   - `recurrenceOverdue` stops growing 5 days after the due date (`D-125`).
   - `recentlyAdded`: a task added within the last 48 h with a deadline today or tomorrow gets up to +60, fading over the 48 h (`D-127`).
   - "Plan it in" from Today puts its task first (`D-127`).
   - Weights are constants in one file. No ML.
5. **Placement:** greedy. Take candidates in score order and place each in the earliest free slot where it fits. A suggestion reserves at least the minutes its card needs on screen (64 dp at the grid scale, about 40 min), so cards never overlap (`D-31`). The written block keeps its real length. Recurring tasks become candidates `leadDays` before they're due (`FR-TSK-9`) and score lower until the due date. Stop at N. Candidates with a deadline in the next 3 days that don't fit are listed as "doesn't fit today", and so is every candidate longer than the longest free time of the day (`D-94`).
6. **Never auto-write** (`D-3`). The output is a proposal list.

All time math uses `java.time` with `ZoneId.systemDefault()`. Tests MUST cover:
- DST days in Europe/Berlin (last Sunday of March and of October),
- sessions run after midnight,
- evening sessions planning tomorrow,
- all-day events,
- overlapping events,
- events spanning midnight,
- an empty calendar,
- a fully booked day,
- drag and drop: a drop onto busy time snaps to the nearest free start, or springs back when nothing fits; a drop onto another suggestion swaps or displaces it (`D-41`), and is refused if the displaced one can't be placed,
- side-by-side layout (`D-40`): two and three overlapping entries from the same calendar, chained overlaps (A overlaps B, B overlaps C, A doesn't overlap C), and an entry that touches but doesn't overlap (end = start) keeping full width,
- recurring adaptation (`FR-TSK-9`): each rule fires at its threshold, respects its limit, restarts counting after a change, and treats a manual edit as the new baseline.

### 8.6 Data model (Room, sketch)

```
Task(id, title, notes?, estimateMin?, deadlineDate?, deadlineTime?, needsPlanning, firstStep?,
     parentId?, prepForEventId?, recurrenceKind: NONE|FIXED|AFTER_COMPLETION, rrule?, intervalDays?,
     leadDays = 0, baselineEstimateMin?, baselineIntervalDays?, adaptedAtOccurrence = 0, adaptNote?,   // FR-TSK-9
     status: OPEN|DONE|ARCHIVED, createdAt, lastCompletedAt?, nextDueDate?, carriedOverCount)
Occurrence(id, taskId, dueDate, completedAt, daysLate, plannedMin?, actualMin?)                     // FR-TSK-9 history
PlannedBlock(id, taskId, kind: FULL|PLANNING_30, calendarId, eventId, start, end,
             outcome: DONE|PARTIAL|NOT_DONE|NONE, actualMin?, outcomeAt?)
PlanningSession(id, forDate, startedAt, completedAt?, durationSec?, mode: NORMAL|MINIMAL|EVENING|RECHECK|VOLUNTARY,
                todayResult: CHANGED|CONFIRMED_UNCHANGED, foresightCompletedAt?)                    // FR-PLN-8, -13
LockEvent(id, at, type: LOCK|UNLOCK|POSTPONE|EMERGENCY|SERVICE_DISABLED_DETECTED, detail?)
Suggestion log(id, sessionId, taskId, action: ACCEPTED|REJECTED|MOVED)   // for "What's missing?" (D-122) and the statistics
BlockRule(packageName, label, source: SUGGESTED|USER), WebBlockRule(domain, source)
```

### 8.7 Risks

| ID | Risk | Mitigation |
|---|---|---|
| R-1 | Trigger missed (NebulaOS kills, alarm changed late at night) | Re-read the next alarm on every broadcast and app start; catch up per `FR-TRG-7`; fallback time; battery and autostart exemptions |
| R-2 | Clock app doesn't use `setAlarmClock` (so `getNextAlarmClock` misses it) | Verify in M6 with the real clock app. If invisible, ask the user (alternative: the app's own alarm) |
| R-3 | Accessibility unavailable (restricted settings, Advanced Protection, OS change) | Guided unlock. Fallback blocker via `UsageStatsManager` polling plus an overlay, which is less reliable |
| R-4 | Blocking gaps (PiP, in-app browsers, iframes) | Accepted; the goal is friction, not a prison |
| R-5 | User circumvents the app | Allowed (autonomy); made visible, not impossible |
| R-6 | Reactance leads to abandoning the app | Minimal mode, postpone, evening pre-planning, emergency access, no shame, ≤ 5 min target |
| R-7 | Exchange not visible in `CalendarContract` | Checked in M1; stop and ask if it fails |
| R-8 | Orphaned or moved events in the primary calendar | Reconciler (§7.3), description marker |
| R-9 | Sideloading policy changes | adb installs reported exempt; re-check before sharing APKs |
| R-10 | The look-up browser becomes a distraction itself | Domain blocklist plus `D-6`. Revisit after the two-week self-test. |

---

## 9. Milestones

| M | Content | Exit criterion |
|---|---|---|
| M0 ✅ | `git init`, Gradle/Compose scaffold, DE+EN string setup, `CLAUDE.md` pointing to this document | `gradlew assembleDebug` succeeds; the app installs on the nubia. **Done 2026-11-27:** builds; installs and launches on the NX721J (Android 15), showing the brand theme, Atkinson font, DE strings and the adaptive icon. Toolchain pins are in `CLAUDE.md`. |
| M1 ✅ | Calendar read: calendar list with account types, today timeline | **Exchange events visible in the app on the phone.** **Done 2026-11-27:** the user confirmed that all events (Google + Exchange via `com.google.android.gm.exchange`) appear. `DayWindow` has 14 unit tests. |
| M2 | Tasks: CRUD, both recurrence kinds, first step, quick-capture tile and share target | Dog-bowl task re-due 3 days after completion. **Status 2026-11-27:** implemented, with 55 unit tests and an end-to-end run on the emulator (`tools/e2e/m2_flow.py`), which passes incl. the exit criterion, share target, QS tile and German strings. Recurring-task adaptation (FR-TSK-9) is included; its estimate rule waits for check-in data (M7). Confirmed on the nubia by the user (2026-11-27), including the share and tile fixes (D-52). ✅ |
| M3 | Engine: slot finder and ranker, with unit tests | All §8.5 test cases green. **Status 2026-11-27:** ✅ `engine/Engine.kt` (window, busy, free slots, candidates, scoring, greedy placement, "doesn't fit today") and `engine/Layout.kt` (drag snapping D-32, suggestions make room D-41, side-by-side lanes D-40); 32 engine/layout tests green (DST both directions, after-midnight sessions, evening planning, all-day/free/declined, merging, spanning midnight, fully booked, calibration, rejections, prototype parity). UI wiring comes with M4. |
| M4 | Session tunnel: today, snapshot diff, foresight screen, event writer, reconciler, minimal mode, end note | A full session writes a correctly formatted block to the primary calendar. **Status 2026-11-27:** implemented (`planning/`, `calendar/EventWriter.kt`, DB v3 with planned blocks, sessions and the suggestion log). 18 new unit tests (event format, snapshot diff, reconciler, today-step rules; 103 in total). `tools/e2e/m4_flow.py` passes on the emulator, incl. the exit criterion checked in the provider (title with first step, `[Vorsatz]` marker, device time zone, length, 15-min alert reminder), set aside/Undo/Bring back, drag, "Today stays as it is", prep task and minimal mode. The emulator has no Google account, so it writes to a local calendar through a debug-only hook (`D-55`). **Pending:** a session on the nubia writing to the real Google calendar. Yesterday card waits for check-ins (M7); evening mode and re-check come with M6. |
| M5 | Lock: accessibility blocker, overlay, emergency access, state machine, NebulaOS battery onboarding | A blocked app shows the overlay; completing a session unlocks. **Status 2026-11-27:** implemented (`lock/`: state machine, blocker service with Compose overlay, blocklist with deferred removal and auto-block of new installs, Settings tab, Blocked apps / Add apps, lock setup tunnel incl. restricted-settings help, notifications and battery; DB v4). 8 new unit tests (111 in total). `tools/e2e/m5_flow.py` passes on the emulator incl. the exit criterion (Chrome blocked → Plan now → session → "Continue to Chrome" without overlay) and emergency access. Without the trigger (M6), a lock is engaged by the debug-only "Test: lock now" in Settings. **Pending on the nubia:** the restricted-settings path, the exact NebulaOS battery/auto-start menu names (§8.3), and a real lock. Not yet built: split-screen detection via `TYPE_WINDOWS_CHANGED` (§8.4), the look-up browser and assistant chips on the overlay (M8). |
| M6 | Trigger: alarm observer, fallback, postpone, boot and catch-up; evening pre-planning and re-check | Lock engages at the real alarm time for 7 consecutive days. **Status 2026-11-27:** implemented (`trigger/`: rules in `TriggerPlanner` with 11 unit tests incl. DST, snooze, planned-in-advance and catch-up; exact alarm via `USE_EXACT_ALARM`; re-planning on next-alarm change, boot, update, time and zone change; auto-open on the first unlock after an alarm lock; evening card and reminder with learned time; morning re-check; alarm steps in the lock setup; "Next lock" on the Today tab and in Settings). `tools/e2e/m6_flow.py` passes on the emulator: fallback lock on time, catch-up after a missed trigger, evening pre-planning, re-check. **Pending:** the 7-day field test on the nubia (watch "Next lock"), and auto-open on the first unlock (FR-TRG-8, needs a real lock screen). |
| M7 | Check-ins, Yesterday card, breakdown flow, calibration | A check-in after a block updates the task correctly. **Status 2026-11-27:** implemented (`monitor/`: rules in `CheckInRules` with 5 unit tests, i.e. changeable answers and calibration median/offer, 127 in total; silent check-in at the block's end after reconciling with the calendar, re-armed after boot; Yesterday card with changeable answers and optional "took about"; breakdown tunnel; calibration offer on Today; DB v5). `tools/e2e/m7_flow.py` passes on the emulator incl. the exit criterion (notification "Done" completes the task), the Today check button with take-back, and Yesterday card → breakdown → subtask. **Pending:** a real day on the nubia. Also in this round: D-63…D-66. |
| M8 | ~~Look-up browser with domain blocklist~~ | **Dropped** (D-79): look-ups go through emergency access |
| M9 | Two-week self-test, then a revision of this document | Written retrospective in §11. **Status 2026-12-11:** ✅ done (27 Nov – 10 Dec 2026; retrospective below §11, summary on the website, D-121) |

---

## 10. Out of scope for v1

- Blocking during planned blocks (focus mode).
- Social support or accountability partner.
- Own alarm clock (option A).
- Tamper-proofing (device admin, blocking Settings).
- Cloud sync or backup of tasks, multi-device use, and Google Tasks integration.
- Research logging or export.

---

## 11. Decisions log

| ID | Decision | Rationale / source |
|---|---|---|
| D-1 | Calendar via `CalendarContract` only | The Exchange account is device-synced; avoids OAuth and 7-day token expiry |
| D-2 | Kotlin, Compose, Room, AccessibilityService | Standard; no backend |
| D-3 | Never write events without per-item acceptance | Trustworthiness, autonomy |
| D-4 | `INTERNET` permission used only by the look-up browser; no analytics, no backend | Privacy; revised from "no INTERNET" because of the user's browser request |
| D-5 | Deterministic, rule-based suggestion engine | Explainable, testable |
| D-6 | Weakening rule changes made while locked apply the next day | Preserves the commitment while keeping autonomy |
| D-7 | Friction-based lock, not tamper-proof | User choice (2026-11-27) |
| D-8 | Trigger = the user's existing clock app; lock at first ring | User choice |
| D-9 | Lock every day; alarm-free days lock at the fallback time | User choice |
| D-10 | Blocklist: social and short video, games, browsers. Messengers and email are not blocked. | User choice |
| D-11 | Emergency access unlimited | User choice |
| D-12 | Look-up browser with a domain **blocklist** | User choice |
| D-13 | No social support in v1 | User choice |
| D-14 | Suggestions fill today only | User choice |
| D-15 | Foresight is one screen, completed by scrolling to the end | User choice |
| D-16 | Evening pre-planning allowed; the morning re-check is one tap plus foresight | User choice |
| D-17 | Both recurrence kinds | User choice |
| D-18 | The "needs planning" 30-min block is for breaking the task down into subtasks | User choice |
| D-19 | UI in German and English | User choice |
| D-20 | Blocks are written to the primary Google calendar, marked in the description | User choice |
| D-21 | minSdk 29; target device nubia Z60 Ultra on Android 15 | User answer |
| D-22 | Alarm-free days: [Postpone] by 30/60 min until a latest time | User choice |
| D-23 | Silent check-in notification after each block | User choice |
| D-24 | "First tiny step" field, shown in the event title; neutral end-of-session note | User choice |
| D-25 | Purpose: personal daily use only | User answer |
| D-26 | Task entry is always the full one-question-per-screen tunnel (every step answered or explicitly skipped, no early save), from every entry point | User choice: tunnels instead of forms |
| D-27 | Onboarding and multi-field settings are tunnels, not forms | User choice: tunnels instead of forms |
| D-28 | Material Design 3 (m3.material.io) via Compose Material 3; dynamic color with a baseline fallback | User choice |
| D-29 | Typeface: Atkinson Hyperlegible Next (SIL OFL), bundled | User choice; designed for legibility |
| D-30 | Nothing disappears without a way back: Undo snackbars, set-aside list, changeable answers | Prototype v0.1 feedback; error prevention |
| D-31 | Suggestion cards: [Add] (nudged) + [Not today], min. height with a real-duration band, drag handle bottom right | User choice (v0.1 feedback) |
| D-32 | Planning screen is a true-scale day calendar with drag to move and snap to nearest free time | User choice (v0.1 feedback) |
| D-33 | Added blocks resizable by dragging the bottom edge | User choice |
| D-34 | Recurring tasks adapt estimate, lead time and interval automatically, with notice and Undo | User choice |
| D-35 | First unlock after an alarm opens the planner | User choice |
| D-36 | Evening reminder time learned from actual evening session start times (median of 7) | User choice |
| D-37 | Today tab shows only the next item plus links to the day and foresight days | User choice (v0.1 feedback) |
| D-38 | Optional "Notes" step in the task tunnel | User choice (v0.1 feedback) |
| D-39 | Calendar reminders 15 min before a block | User choice (v0.1 feedback) |
| D-40 | Overlapping calendar entries are shown side by side in equal columns per overlap cluster, also within one calendar; existing entries are read-only | User request |
| D-41 | Dragging a suggestion onto another makes the other one move (swap, else nearest free), live while dragging; events and added blocks never move | Prototype v0.2 feedback |
| D-42 | Name **Vorsatz**, repo `vorsatz-app`. Package id: `de.kronhardt.vorsatz` unless the user picks another at M0 | User choice. *Vorsätze* are implementation intentions (Gollwitzer), and the morning plan is a set of them. No conflicting app found (Google Play, App Store and GitHub web search, 2026-11-27). |
| D-43 | The app is positioned as a CPT/persuasion hybrid; the five properties in §5.5 are binding | Kronhardt & Gerken (2026) criterion applied honestly |
| D-44 | Logo: "leap across days", variant L5 (slim taper), at 86 %; Violet #6A40A5 (the color rejected for KonCheck), Dusk #4F3F68 and Amber #FFB547 | User choice after the logo iterations in `brand/logo-leap.html` |
| D-45 | In-app color: brand theme (seeds Violet + Amber) by default, dynamic color opt-in; orange (tertiary) means "planned" only | User choice |
| D-46 | No wordmark; the mark stands alone | User: the name set in type doesn't look appealing |
| D-47 | Blocked apps are fully user-managed: remove (deferred during a lock) and add from a searchable picker of all installed apps; categories are suggestions only | User request |
| D-48 | New installs that match a suggestion category are blocked automatically, with a notification and immediate Undo | User choice |
| D-49 | Brand scheme uses the Fidelity style (Violet) with Amber as a custom tertiary; generated values committed in `brand/tokens/scheme.json` | Tonal Spot desaturated the brand violet; Fidelity keeps `primaryContainer` = Violet and `tertiaryContainer` = Amber |
| D-50 | Tagline "Plane vorsätzlich." / "Plan on purpose."; welcome "Mit Vorsatz in den Tag." / "Into the day, on purpose."; end of session "Tag vorsätzlich geplant." / "Day planned on purpose." Text only, never a lockup (D-46) | User choice; recorded in brand/STYLEGUIDE.md §4 |
| D-51 | Recurrence details: a new "N days after done" task is due on its creation day; a fixed-schedule task completed late skips the missed dates | Decided during M2 implementation, consistent with "nothing piles up" (D-17); change if it feels wrong in use |
| D-52 | Sharing: text wins over subject; images become task attachments (own table, DB v2 by auto-migration), links stay in notes | User feedback on M2 ("Teilen über" instead of the text; images not accepted) |
| D-53 | Foresight "Due by then" lists each task once: in the first section whose day is on or after its deadline | Found in the M4 emulator run: the literal reading repeated the same task in all three sections. Change back if the repetition was intended. |
| D-54 | Session snackbars sit above the step's bottom bar (never over Continue/Done) and have a dismiss (×) button; the suggestion card's drag handle is vertically centred and drawn in the `outline` color | User feedback during M4 |
| D-55 | Debug builds contain test hooks for `tools/e2e` only: a seed receiver (guarded by the DUMP permission, so only adb can call it; seeds tasks, blocked apps and a lock), a flag file that lets a local calendar stand in for the Google one, log lines with the block overlay's button positions, and a "Test: lock now" row in Settings. Release builds contain none of them. | Emulators have no Google account; typing test tasks through the tunnel made every run slow (user request); uiautomator suspends accessibility services, so the overlay can't be read with it |
| D-56 | Lock state lives in SharedPreferences, not DataStore | The blocker reads it synchronously on every app switch; DataStore is asynchronous |
| D-57 | The blocklist step of the lock setup is a pre-ticked checklist grouped by category (prototype), not one question per app | The prototype was reviewed this way; one screen per app would be long with many apps. Change if one-by-one was meant. |
| D-58 | The block overlay also offers a plain "Go to home screen" | Leaving without planning or using emergency access should be easy and neutral (§5.5 unconditional exit); otherwise only Back into the blocked app remains |
| D-59 | A blocked app is sent to the background (Home) before the overlay appears, and audio focus is taken; the overlay then sits on the home screen. Emergency access and postponing reopen the app | User test on M5: TikTok ads kept playing behind the overlay |
| D-60 | Settings → "Reset Vorsatz" deletes all tasks, plans, sessions, blocked apps and settings (with a confirmation dialog, since it can't be undone). Not available during a running lock (it would be an instant unlock, D-6). Calendar events already written stay. | User request after picking the wrong calendar |
| D-61 | Every main tab uses the same M3 large top app bar (collapsing on scroll); Today's date moved into the content | User feedback: headings looked different per tab; a large, low title moves content towards the thumb (one-handed use) |
| D-63 | The mark animates (1 s): today pops, the leap sweeps along its arc (a rotating clip, so the reveal edge follows the leap's angle), the empty day pops as it passes, the planned day pops out with an overshoot just before the leap lands. Used for the Android 12+ splash and in-app (end of session, About). Generated with the icons (`brand/tools/make-android-icons.py`); browser preview `brand/leap-animation.html` | User request: brand flair; timing tuned with the user |
| D-64 | Brand identity in the working UI: only the plan status card on Today becomes a brand surface (Violet → Dusk gradient, 12 % white leap watermark, white content); STYLEGUIDE §3.2 rule 4 amended | User choice among four flair options (hero card chosen; leap motion, day-cell motif and display typography not chosen) |
| D-65 | Suggestion cards use icon buttons (filled "+" for Add, "×" for Not today) so the title, time and reason stay readable; amends D-31 | User feedback: card text was unreadable next to the text buttons |
| D-66 | Today entries are tappable (calendar entry → calendar app, Vorsatz block → its task) and blocks are completable there; the calendar overview moved from Today's app bar to Settings; tab titles use the M3 Expressive large flexible top app bar (Display Small) | User feedback after M6 |
| D-67 | The first-tiny-step field is dropped from the task tunnel, the breakdown and the event title; existing first steps were moved into the notes (DB v6). Notes keep going into the event description below `[Vorsatz]` | User feedback: the field stayed empty in practice |
| D-68 | Task list: cards in the planning-card style (title; length · due; tags), ordered with undated tasks first (in practice the "soon" ones), then by date under the headings Today (incl. overdue), Tomorrow, This week, Later. Needs planning and the repeat rule are tags, not groups; a recurring task that is done until its next due date shows "Done · next …" | User feedback on the M7 build |
| D-69 | Settings is a hierarchy (Lock, Planning, App, hidden Developer options); each page starts with a small brand info card holding everything informative, followed only by changeable rows with a chevron. Developer options appear after tapping the version 5 times (debug builds) | User feedback: settings cluttered; information and settings looked the same |
| D-70 | About Vorsatz with the concept, references (Kronhardt & Gerken 2026, Fogg, PSD, SDT, Gollwitzer, …) and the developer; Impressum (c/o TU Dortmund, Emil-Figge-Str. 50, z. H. Kirill Kronhardt, kirill.kronhardt@tu-dortmund.de) and privacy policy; licenses page. License: code Apache-2.0, concept/docs/prototype/brand CC BY 4.0 (LICENSE, LICENSE-docs.txt, NOTICE) | User request and choice (CC BY alone isn't meant for code) |
| D-71 | Lock setup lists all installed apps: "Especially distracting" (social & video, games, browsers; pre-ticked) on top, everything else under "Other"; classification extended (more known packages, Android's game flag); re-running the setup starts from the current blocklist and unticking removes (deferred during a lock) | User feedback: the setup missed apps and classified poorly |
| D-72 | Foresight includes tomorrow and ends with the "When is …?" quiz; a wrong answer asks about a different event | User request: scrolling alone was too little friction; answer to the follow-up question |
| D-73 | Blocks already in the calendar are editable: in the planning grid (move, resize, remove; written on Continue together with new blocks, listed in the confirmation) and on Today (tap: start time, length, open task, remove with Undo). Edits made in Google Calendar keep being followed (§7.3) | User request; user choice "both places" |
| D-74 | The planning grid covers the whole day (00:00–24:00; from now on today): blocks can be moved and resized anywhere, e.g. for night tasks or night owls. Suggestions still go into the day window (08–22, editable later). Continue asks once ("This may be too much") when less than 60 min of the day window stays free; the plan is kept if the user says so | User request |
| D-75 | Wording: everyday screens speak of planning ("Nächste Planung" / "Next planning session", paused apps), Settings keeps "Sperre" / "Lock" | Feedback from a test user: "Nächste Sperre" would make her delete the app; user decision |
| D-76 | Fix: a task's age (suggestion score) uses its creation day in the user's time zone, not UTC (a task added at 00:30 in Berlin counted as a day old) | Found in a code review; regression test in EngineTest |
| D-77 | Impressum and privacy policy are formatted documents: headings, bullets, the "In short" part as an info card, the address as a contact card with a tappable email, notes for disclaimers, a "Stand" footer; the English impressum marks the German text as binding. A small line markup in the string resources (`lock/LegalMarkup.kt`, unit-tested); explicit `\n` because aapt collapses raw newlines | User feedback: the pages read as one unformatted block, which is not legally required |
| D-78 | Settings → Planning → Calendars has a switch per calendar: switched-off calendars are ignored everywhere (busy time, Today, planning, look-ahead). Default: all on. Writing blocks is unaffected | User request |
| D-79 | The look-up browser (M8, FR-WEB) is dropped. Anything that needs looking up while locked goes through emergency access; the app requests no `INTERNET` permission | User decision before the first release; simpler, and the privacy policy can say "no internet access" |
| D-80 | Framing: About and README address the audience with questions ("Does planning your day feel hard? …") and say Vorsatz is a planning tool, not a medical product, that diagnoses or treats nothing. No diagnoses or conditions are named as the intended purpose | Helps people with executive-function difficulties without a medical intended purpose (EU MDR) |
| D-81 | The HTML click prototype and its feedback files move out of the repo (to the parent folder); the app is the UX reference from v0.10 on | It was outdated after v0.9 |
| D-82 | Releases: release APKs are signed with a release key kept outside the repo (`keystore.properties`, git-ignored); debug builds carry the suffix `-debug` (e.g. `0.10.0-debug`). A release build cannot be installed over a debug build without uninstalling (different signatures) | First public release 0.10.0 |
| D-83 | Short planned blocks (10–15 min) are drawn at least 20 dp high with a small single-line title, like calendar apps do | The title of a 10-min block was clipped |
| D-84 | Moving an added block pushes suggestions aside (swap to the block's old place first, else their nearest free spot), like dragging a suggestion does (D-41); before, a block could not be dropped onto a suggestion | User feedback: others should move around the item being moved, like Google Calendar |
| D-85 | Dragging in the day grid feels like a calendar app: the item follows the finger without recomposing the grid; the grid auto-scrolls near the top/bottom edge (faster closer to the edge) and, while the item sits on a fixed calendar event, glides on slowly in the drag direction to carry it across ("the space moves"); others move on springs; drops settle from the finger; a landing outline shows only when the drop would snap elsewhere; haptic ticks per 5-minute slot; suggestions also drag after a long press anywhere on the card; no "Moved." snackbar | User feedback on v0.10 (asked: "Grid scrolls past it" for fixed events) |
| D-86 | Settings → App → Export / Import data (ships in release builds; the developer page stays debug-only): one zip with the database, the preference files, attachments and the device's calendar list. Import is refused during a lock (D-6), checks the file first (not a backup / made by a newer version), replaces everything, keeps runtime state (running lock, today's trigger markers) and restarts. Calendar and event ids are local to a phone: on the same phone they stay valid; on another phone calendars are mapped by account + name, each block's event is re-found by marker, title and start or unlinked, and calendar settings follow the mapping (unmapped ids are dropped, never pointed at another calendar) | User request: migrate from the debug build to releases; also new phones |
| D-87 | First run: granting calendar access on the welcome screen opens the lock setup tunnel once (it had no entry point visible on a fresh install since the v0.9 Settings restructure moved "Set up the lock" one level down). Today shows a neutral, dismissable card "Set up the lock" while the lock isn't set up, and "Pausing apps is off · Turn on" whenever it is set up but the blocker isn't running (also after a reinstall or import, not only after it was switched off while running); a dismissed blocker card returns only after the blocker was on again | Bug report after the 0.11.0 migration: no setup tunnel on a fresh install, no hint that the blocker was off |
| D-88 | Android 13+: a separate tunnel step "First: allow restricted settings" before "Turn on the blocker", for apps installed outside an app store: try once in Accessibility (Android answers "Restricted setting", which unlocks the menu entry), App info → ⋮ → "Allow restricted settings", come back; with a sketch of the menu. "Turn on" (Today, Settings) starts there, since a reinstall resets it. Install instructions (README, website) explain Google Play Protect's scan / warning | User request |
| D-89 | Framing (website, READMEs, About, posts): *from intention to action* for people for whom planning and getting started is hard; the design is universal and actively welcomes people with ADHD, autism or executive dysfunction (named as welcome, never as purpose; no medical claims). Planning and pausing are equal halves; "see what's coming" is the answer to time blindness; low load, no shame, big tasks get small. Research in its own section; English first, German written natively; no block/lock words in headlines. The website is a short funnel (hero, "Sound familiar?", how it works, three cards, call to action, fold-out details). Rules in [brand/VOICE.md](brand/VOICE.md) | User interview (three rounds + foresight) |
| D-90 | Accessibility basics throughout (FR-UI-5): headings on screen and section titles; the lock screen announces itself (pane title, live heading) and TalkBack's own windows don't close it; the emergency hold is one TalkBack node (double-tap opens it) and always takes 3 s for touch, independent of the animation scale; TalkBack/Switch Access moves skip past appointments and announce the new time; the block dialog has earlier/later/shorter/longer buttons (no drag needed); quiz results, step progress ("Step 1 of 3") and selections are spoken, selections also shown by a check mark; layouts and time columns grow with the system font size (planning header wraps, day-grid gutter scales, two-line cards); decorative logos are silent. Website: font sizes in rem, language markers. TalkBack itself not yet tested on a device | User request: "do at least the basics"; audit with a static review, a large-font scan (tools/e2e/a11y_scan.py) and Lighthouse |
| D-91 | Quick capture is a headline feature: after the first-run lock setup (also when it was closed early), one screen shows the three ways in — the Quick Settings tile (added with the system's one-tap dialog on Android 13+, a how-to before that; whether it is added is remembered from `onTileAdded`), the launcher shortcut "New task" (touch and hold the app icon) and sharing — and it stays reachable from Settings → Quick capture. The website and READMEs feature it as a "What you get" card. The home-screen widget (FR-TSK-4) stays open | User (2026-11-29): quick access to adding tasks is important and belongs in onboarding; options chosen with the question tool |
| D-92 | The today step has a permanent **Undo** button in the bottom bar (an undo stack, latest change first; its content description names the change) instead of a snackbar per add, set-aside, move or resize. Only refusals ("no room there") still show a short message, and a new message replaces the old one instead of queuing. Moves for TalkBack/Switch Access still announce the new time | User (2026-12-01): the Undo snackbars took long to disappear and queued up |
| D-93 | A lock-setup step opened from a Settings row shows only the steps of that setting (alarm source: 1; fallback times: 3; blocker: restricted settings + accessibility; battery: 1), ends with Done, and Back from its first step returns to Settings. "Set up again" and the first run still show the whole tunnel | User (2026-12-01): from Settings, changing one thing meant going through the rest of the form, and Back led into the form |
| D-94 | "Doesn't fit today" lists every task longer than the longest free time of the day (not only near deadlines), with its length, as chips; tapping one offers **Break it down** (the breakdown tunnel; afterwards its first step is suggested) or a **shorter block** as long as the longest free time allows | User (2026-12-01): a 2-hour task silently didn't appear |
| D-95 | Estimates can be any length (5 min – 12 h) via "Other…" in the task tunnel, besides the chips and "Not sure" | User (2026-12-01) |
| D-96 | Check-ins get a second question, "compared to the plan?" **Shorter / About right / Longer**, in the notification (after Done/Partly) and on the Yesterday card (replacing the minute chips). Stored as approximate actual minutes: ¾, 1 and 1½ times the block, so calibration (FR-MON-3) and recurring adaptation (FR-TSK-9) learn without exact times; a later answer also updates the task's latest occurrence (before, a Yesterday time after Done never reached FR-TSK-9) | User (2026-12-01); two-step flow chosen with the question tool |
| D-97 | Update check without INTERNET permission: Settings → App → "Check for updates" opens the website with `?v=<version>`; the page compares it with its `softwareVersion` (JSON-LD) and says "update available" (with the download) or "up to date" | User (2026-12-01) |
| D-98 | The website explains the learning parts in its own pages ("how it works": suggestions, time estimates, recurring tasks, evening reminder; EN and DE), generated by `tools/site/make-explainers.py` from the actual rules | User (2026-12-01) |
| D-99 | A suggestion can be moved without dragging before it's added: tapping it opens the same buttons as an added block (Earlier / Later, plus Add and Not today); TalkBack's actions on the card already did this. Settings → App also offers "Automatic updates" (adds Vorsatz to Obtainium, or opens its website) | User (2026-12-01): people who can't drag could only move a suggestion after adding it |
| D-100 | The "how it works" pages lead with the strategy people search for (title, H1 and a general part with the research: time blocking, look-ahead against time blindness, the planning fallacy, recurring tasks, evening planning), then "How Vorsatz does it" with the exact rules; a fifth page covers the look-ahead. Content pages (these and `/adhd/`) get a slim brand bar instead of the hero; the download comes at the end. Readability after W3C COGA: an "In short." summary first, a text column of about 65–70 characters, short chunks, icons as anchors in front of section headings, sources folded out under their section. All citations were checked against Crossref/PubMed; claims that went beyond a source were narrowed | User (2026-12-01): findable for people looking for planning strategies; the hero CTA felt too "jumbotrony" on content pages |
| D-101 | "Automatic updates" first shows a short explanation, with a screenshot of Obtainium's add screen: Obtainium's add link only fills in the address, and adding takes the small + at the right end of the address field. Website and READMEs say the same | User (2026-12-01): the link opened Obtainium, but adding seemed to do nothing until they found the + |
| D-102 | Back in the task editor follows where one came from: a question opened from the summary returns to the summary (a schedule without its rule returns to "Does it repeat?" first), and Back on an edited task's summary leaves the editor instead of walking into the questions. A new task's summary still steps back to the last question | User (2026-12-02): like D-93, Back led into the form when editing a task |
| D-103 | A due task (recurring and due, or a deadline within 3 days) that finds no room in the day window (08–22) is suggested in the rest of the day, the evening first, then the early morning; after the window it is still suggested then. Only if it fits nowhere it is listed under "Doesn't fit today" | User (2026-12-02): with a full day the shower didn't show up (outside 08–22), only later |
| D-104 | Planning tomorrow in the evening, relative dates count from the real today: the look-ahead reads "The day after tomorrow" and "1 week after tomorrow" (header "The day after tomorrow, and tomorrow's weekday further out"), and "why" lines and due dates say "tomorrow" for tomorrow | User (2026-12-02): in the evening, "tomorrow" in the look-ahead meant the day after tomorrow |
| D-105 | A calendar event can give its time to the plan: tapping it (planning grid or Today) offers "I can plan during this" (off by default). Stored per event id (a recurring event's whole series) in the settings; the event is then drawn outlined with "you can plan here" and doesn't count as busy. After an import onto another phone the list is dropped (event ids differ) | User (2026-12-02): events one only wants to know about (multitasking possible); "can't plan there" stays the default; per-series toggle chosen with the question tool |
| D-106 | Tapping a task in the Tasks tab opens its actions in a bottom sheet: Edit, Break it down (one-off tasks), Done, Delete. Swipes and the check button stay | User (2026-12-02): breaking down wasn't reachable from the task list |
| D-107 | Finishing a task asks one skippable question: a block checked on Today, or a task done from the list that has an unanswered block today (counts as the block's "Done"): "compared to the plan?" Shorter / About right / Longer (D-96). Done from the list without a block: "How long did it take?" (5 min – 2 h) for recurring tasks (latest occurrence, FR-TSK-9) and one-off tasks with an estimate (calibration samples, FR-MON-3). Completions without a block count in a row per task (`unplannedStreak`, DB v7, reset by a completed block) and lower its score by 10 each, at most 30: habits that happen anyway yield to other tasks | User (2026-12-02): finishing on Today or in Tasks didn't ask for timing or teach the planning; option chosen with the question tool |
| D-108 | Partly done: a full block on Today (its dialog; the check circle stays one-tap Done) or a task from the list (actions sheet; with an unanswered block today it is that block's "Partly") can be marked partly done. Marks the task (`partlyDoneOn`, DB v8; the check-in's "Partly" marks it too) with a half-filled circle and "Partly done <day>" until completed. Then one skippable question "How much is left?": 15 min – 4 h chips, "Other…" for any typed amount, and "Much more? Break it down" for one-off tasks. The answer (`leftMin`) is planned instead of the estimate (engine duration, deadline pressure, block estimate snapshot) until completion clears both | User (2026-12-02): partly done tasks need an indication on Today and in Tasks and a way to check them off partly; options chosen with the question tool, free amounts because "a task can turn out to be MUCH more than anticipated" |
| D-109 | Website: “Keeping your resolutions” / “Gute Vorsätze umsetzen” (how-it-works/keeping-resolutions/, de/so-funktionierts/gute-vorsaetze/), built like the other strategy pages (D-98, D-100): why intentions fade (intention–behaviour gap), five things that help (action not avoidance, time and place, small steps, expect misses, fresh starts on any landmark), then what Vorsatz does, stating that it is no habit tracker and not yet studied. Sources checked on Crossref. The German home page uses “gute Vorsätze” in title, description and pitch | User (2026-12-07): the site didn’t rank for “Vorsätze app”; asked for a page on keeping intentions, why they fail and how Vorsatz may help |
| D-110 | “Suggestion” (and “Bring back”) places the new card in the part of the grid on screen if a free gap there fits it; otherwise where the engine puts it, and the grid scrolls to it | User (2026-12-08): a manually added suggestion should land in the visible frame, or the grid should scroll to it |
| D-111 | The planning grid opens at the current time only when now is inside the shown day; otherwise (tomorrow) at the start of the day window | User (2026-12-08): the tomorrow screen sometimes started at 00:00 |
| D-112 | One check-off model everywhere (notification, Today, Tasks): Done → “compared to the plan?”; Partly → “How much is left?” (notification: [15 min] [As much again] [Other… → app]); Not done → back to the list, shown neutrally (“not done”), with Undo. The Today block dialog offers all three, with the current answer selected and changeable. Estimate calibration counts Done only (Partly says nothing about the estimate) | User (2026-12-08): make checking off consistent for done, partly done and not done; chose follow-up buttons and all three answers in the dialog |
| D-113 | Tasks are restored with an in-place upsert, not insert-or-replace: REPLACE deletes the row first, and the foreign-key cascade took the task’s blocks, occurrences and attachments with it on every Undo | Bug found while testing D-112 (present in released versions) |
| D-114 | The number of suggestions a session starts with is learned (on by default, stated on the planning screen, off in Settings): from the last 14 planned days with at least half the blocks answered (from 5 such days on), the median done per hour of free time (Done 1, Partly ½; unanswered blocks assumed to go like the answered ones) times today’s free hours, plus one, between 2 and 7; and a minutes budget of the median done share of free time × today’s free time × 1.25 (at least 60 min; the first suggestion always comes, shorter ones may follow). Blocks already planned for the day count against both. “Suggestion” is never limited. Four stays the default: a diary study found about four planned tasks a day of which only part got done (Claessens et al. 2010), app data show about half of to-dos completed, timed ones twice as often, and long ones abandoned more (Halder et al. 2026) | User (2026-12-08): asked why four, and to make the count learn from what got done, over which time and at which length; chose automatic with an explanation, count plus minutes, scaled by free time |
| D-115 | Statistics screen “What Vorsatz plans with” (Settings → Planning): shows only the inputs and results of existing rules, each with the rule in words: suggestion count (one dot per used day, free hours vs done, Tasks / Minutes switch, the learned line, today marked; D-114), estimate ratios as a histogram (taken ÷ estimate, 1× marked; FR-MON-3), recurring tasks as the last 4 times (on time / late / took longer) with the resulting changes (FR-TSK-9), evening planning starts on a time axis with the reminder marked (FR-PLN-13), and tasks ranked lower with why (§8.5). No streaks, trends, totals or goals. Every visit starts with an explainer (curiosity, not self-monitoring; unfinished tasks say nothing about your worth; close it if it makes you feel worse) and an affirmation button; “Why this page asks first” gives the research: Etkin 2016 (measuring lowers enjoyment), Crocker & Wolfe 2001 / Crocker & Park 2004 (contingent self-worth), Wohl, Pychyl & Bennett 2010, Breines & Chen 2012, Sirois 2014, Neff 2003 (self-compassion), and, against it, Harkin et al. 2016 (monitoring progress helps goals; the screen sets none). Sources checked on Crossref. Keeps §5.5 (no outcome policing): it explains the app, it doesn’t judge the user | User (2026-12-08): asked for a statistics screen guarded by such an explainer, argued with papers; chose Settings → Planning, the affirmation on every visit, and one chart per rule (free time vs done, ratio histogram, per-task strip, time dots + list) |
| D-116 | The statistics screen gets shorter and more visual (amends D-115; still no streaks, trends, totals or goals): (1) above the suggestion-count chart, a GitHub-style grid of what got done per day (weeks as columns, as many as fit, up to 26; Done = 1, Partly = ½, a task ticked off without a block = 1; shades relative to the shown days; empty days stay plain and are never marked as missed; a dot marks the days the suggestion count learns from; a day’s number only on tap; follows the Tasks / Minutes switch); (2) recurring tasks as one line each with a square per recent time (up to 8; full = on time, pale = late, a dot = took longer), changes only where there are some; (3) lower-ranked tasks as chips shaded by how far down they are, a tap says why; (4) each rule text folded behind “How it works”; (5) “Reset the learned evening time” and “Reset the calibration” move from Settings → Planning to their sections here | User (2026-12-11): the lower-ranked and recurring sections were long text lists; asked for a GitHub-style grid of completed tasks. The grid shows what the suggestion count learns from (D-114), so it explains the app; the safeguards keep it from becoming a streak (§5.5) |
| D-117 | Settings → Planning → Completed tasks: completed one-off tasks, newest first, each with Bring back and Delete (both with Undo, D-30). Deleting forgets everything about the task: its planned blocks, times and suggestion log go too (Undo restores them). Recurring tasks don’t appear (they’re never done for good) | User (2026-12-11): wanted to see completed tasks and get them back or delete them; chose a Settings page and “delete everything” |
| D-118 | Settings → Planning → Keep completed tasks and history: Forever (default), 30 days, 3 months, 1 year. Older completed one-off tasks are deleted with everything about them, and so is older planning history (planned blocks, planning sessions, suggestion and lock logs, and the occurrences of recurring tasks, keeping their adaptation count aligned). Runs at every app start and when the setting changes | User (2026-12-11): chose Forever as the default and “everything older” as the scope |
| D-119 | Settings rows say what a tap does: a chevron only when a page opens, ↗ when something opens outside the app (update check, Obtainium), nothing for an action (export, import, reset, developer actions); on/off settings are switches (learning the suggestion count); every row has its own icon (About: info, statistics: chart, updates: badge, Impressum: document, privacy: shield); “What Vorsatz plans with” is the last row of Planning | User (2026-12-11): the learning setting looked like a page; asked to check Settings for such inconsistencies |
| D-120 | Taking back a check-in’s Done on a recurring task also restores its previous “last completed” date (not only the due date and the occurrence); deleting a task keeps its blocks for Undo | Found in the M9 data: a recurring task changed from Done to Partly kept a completion date although it had never been done |
| D-125 | **Recurring tasks have no deadline of their own.** The date given for a recurring task is its next due date; a deadline it kept from creation is removed (DB v11). A recurring task's overdue points stop growing 5 days after the due date (at most +50) | The M9/December data: eight recurring tasks kept their creation deadline and got “overdue deadline” points every day, on top of uncapped overdue points, so one-off tasks with a later deadline (preparation, presents) were never suggested |
| D-126 | **Deadline pressure counts free time, not days.** Pressure = 20 + 300 × work ÷ free minutes in the day window from the planned day up to the day before the deadline (capped at 90). The session reads the calendar 21 days ahead; days without data count as 600 free minutes, which gives the old work ÷ days ÷ 2 rule | A task due Friday is urgent when Wednesday and Thursday are full, not because Friday is three days away |
| D-127 | **Something came up.** A task added within 48 h with a deadline today or tomorrow gets up to +60, fading over the 48 h. If today is already planned, Today shows “‘X’ is due today” with “Plan it in” (and “Not now”, for that task and day); if tomorrow is already pre-planned, “… is due tomorrow” with “Add to tomorrow”. Both open the session with that task suggested first | The user’s observation: tasks added for today or tomorrow often didn’t make it into the suggestions, because the day was planned or the slots went to other tasks |
| D-128 | **The day starts with its morning.** After midnight the date has changed, but the day hasn’t begun: until 04:00 (or that day’s lock, if earlier) Vorsatz still treats it as the day before, unless the new date’s lock already fired or it was already planned. So “Plan tomorrow” at 00:25 plans the coming morning as evening pre-planning (the lock still comes and the morning is a re-check), Today keeps showing the day before, and after midnight the evening card names the day (“Plan Wednesday”). The evening reminder counts starts after midnight as late (00:25 sorts after 23:30). Opening a session again within 30 minutes picks up the open one instead of starting a second | The December data: two after-midnight evening sessions planned the wrong day and skipped two morning locks; duplicate re-check sessions; the learned evening time came out an hour early |
| D-129 | **The look-ahead offers what to do.** Next to each appointment: a prep task (as before), a **buffer** before or after it (15 min to 2 h, written to the calendar as “Buffer: …”, with Undo) or a **lighter day** before or after it (that day’s session starts with half the usual number of suggestions, at least one, and says why). Tasks due by a coming day get **“Today”** (in the evening: “Tomorrow”): a block in the first free time of the day being planned | The user: the look-ahead only showed that something will happen; an appointment may need more than travel time, sometimes a day of less work |
| D-130 | **Today shows everything done today.** A task completed without a block (from Tasks or elsewhere) appears at its completion time, struck through; its ✓ takes the completion back, with Undo. Works from the data already stored, so earlier completions of the day show after the update. Today follows changes to tasks, blocks and sessions at once (it only followed calendar changes before, so a block completed from Tasks looked open) | The user: completing a task in Tasks didn’t always update Today, and Today didn’t show what was done without a plan |
| D-131 | Website page on **mental load** (EN `/how-it-works/mental-load/`, DE `/de/so-funktionierts/mental-load/`), with a feminist framing: what it is (Daminger 2019; Dean, Churchill & Ruppanner 2022); why it falls mostly on women and sticks there (Reich-Stiebert et al. 2023; Weeks, Kowalewska & Ruppanner 2025; Daminger 2020; Ahn, Haines & Mason 2017; Haupt & Gelbgiser 2024; Ciciolla & Luthar 2019; no ADHD claim: the one study on partners of people with ADHD is qualitative and doesn’t compare); “helping isn’t sharing” (Coltrane 1989, manager–helper); what helps; and an honest section “Could Vorsatz help?”: it maps onto the four steps of cognitive labour for your own part, but no study shows that a planning app takes load off a partner, it can’t move responsibility without an agreement, and it mustn’t become new work for the partner (Rode & Poole 2018). Short personal note from the developer (no names). Main search term “mental load”; German uses “die Mental Load” (it’s about Denkarbeit) | The developer’s motivation (planning further ahead for the people close to them); the user asked for a clearer feminist framing and for the evidence on whether Vorsatz could help |
| D-132 | **Plan it in, asked at once.** Saving a task (new or edited, outside a session) whose deadline is today on an already planned day, or tomorrow on a pre-planned tomorrow, and that has no block that day, asks right away in a dialog: “‘X’ is due today” with “Plan it in” / “Not now” (the same choices as the D-127 card on Today, which stays as a fallback). “Plan it in” skips the morning re-check (“Still fine?”, FR-PLN-10): changing the plan already answers it; the session opens with the task suggested first. | |
| D-122 | “Not today” no longer lowers a task’s rank; existing counts start at 0 (DB v10). The third “Not today” for a task within 14 days asks once “What’s missing?” (not again for that task for 14 days; also in the task’s actions on Tasks), with the three factors of the Fogg Behavior Model and a way out: **ability** (“too big or too complicated”): split into steps (the breakdown tunnel), just start for 10 minutes (suggestions plan 10 min until the task is done or the estimate changes), or get something first (a 15-min preparation task, due today); **motivation** (“the will, or a reason”): note why it matters, or pair it with something nice (both shown on the suggestion and the task); **prompt** (“the right moment”): Vorsatz checks every half hour within the day window and, when the calendar is free now for long enough, posts one notification “Time for …?” with “Plan it now” (writes a block from now on, with its check-in) and “Not now”, at most once a day per task and never during a lock; “Nothing – just not today” changes nothing. Every help has Undo; “Remove the helps” takes them all back | M9 data: a task set aside 17 times had sunk out of reach, although it was self-chosen. User (2026-12-11): rejected fading or penalty variants; asked for a research-based approach focused on the Fogg Behavior Model. Procrastination on a self-chosen task is mostly about the task and the moment, not the goal (Steel 2007; Sirois & Pychyl 2013); Fogg (2009): a behaviour needs enough motivation, ability and a prompt at the same moment, and simplicity depends on the scarcest resource; proximal sub-goals help (Bandura & Schunk 1981); a concrete plan or prompt helps start (Gollwitzer & Sheeran 2006) and quiets the unfinished goal (Masicampo & Baumeister 2011); pairing with something enjoyable raised follow-through (Milkman, Minson & Volpp 2014); letting go of a goal is legitimate (Wrosch et al. 2003), so delete stays one tap away. Asking only after a pattern, and only once, avoids the annoyance of badly timed triggers (Fogg 2009; Kaptein et al. 2015) and keeps §5.5: no outcome policing |
| D-62 | The calendar for blocks can be changed any time (Settings → Write blocks to, and "Other calendar" in the write confirmation); the chooser shows calendar name and account | User test on M5: a wrong pick had no way back (sync error) |

### M9 retrospective (2026-12-11, D-121)

Two weeks of daily use by the developer (27 November – 10 December 2026, from a backup of 11 December):

- **The commitment held.** The lock came on all 14 mornings (alarm on weekdays, the fallback on the weekend), and each time it opened through a finished plan. From the alarm to the finished plan took 15 minutes (median; 2 to 98). Planning moved to the evening before after the first day; the morning session became a 1–2 minute re-check.
- **Plans meet reality.** 68 blocks: 37 done, 8 partly, 15 not done, 8 never answered. Suggestions: 71 added, 112 set aside with “Not today”, 5 brought back.
- **What it changed:** the suggestion count learns from what gets done (D-114); the statistics screen (D-115, D-116); one check-off everywhere (D-112); completed tasks and a keep-for limit (D-117, D-118).
- **What the data showed was wrong:** taking back a Done kept a recurring task’s completion date (D-120); free time was only recorded from 0.12.5 on, so learning starts late; and the “Not today” penalty never fades and outlives completions of recurring tasks: a task set aside 17 times had sunk out of reach. Rejection is treated as a vote, when for a self-chosen task it usually means something is in the way (D-122).

## 12. References

- Bandura, A., & Schunk, D. H. (1981). Cultivating competence, self-efficacy, and intrinsic interest through proximal self-motivation. *JPSP, 41*(3), 586–598. https://doi.org/10.1037/0022-3514.41.3.586
- DIMDI (Hrsg.) (2005). *ICF – Internationale Klassifikation der Funktionsfähigkeit, Behinderung und Gesundheit*. WHO.
- Fogg, B. J. (2009). A behavior model for persuasive design. *Persuasive '09*. https://doi.org/10.1145/1541948.1541999
- Gollwitzer, P. M., & Sheeran, P. (2006). Implementation intentions and goal achievement: A meta-analysis of effects and processes. *Advances in Experimental Social Psychology, 38*, 69–119. https://doi.org/10.1016/S0065-2601(06)38002-1
- Gray, C. M., Santos, C. T., Bielova, N., & Mildner, T. (2024). An ontology of dark patterns knowledge. *CHI '24*. https://doi.org/10.1145/3613904.3642436
- Kaptein, M., Markopoulos, P., de Ruyter, B., & Aarts, E. (2015). Personalizing persuasive technologies: Explicit and implicit personalization using persuasion profiles. *IJHCS, 77*, 38–51. https://doi.org/10.1016/j.ijhcs.2015.01.004
- Kronhardt, K., & Gerken, J. (2026). Systemic Digital Exploitation and Counteractive Persuasive Technologies: intermediate-level concept synthesis from an annotated portfolio. *Front. Artif. Intell., 9*, 1952265. https://doi.org/10.3389/frai.2026.1952265
- Gollwitzer, P. M. (1999). Implementation intentions: Strong effects of simple plans. *American Psychologist, 54*(7), 493–503.
- Masicampo, E. J., & Baumeister, R. F. (2011). Consider it done! Plan making can eliminate the cognitive effects of unfulfilled goals. *JPSP, 101*(4), 667–683. https://doi.org/10.1037/a0024192
- Milkman, K. L., Minson, J. A., & Volpp, K. G. M. (2014). Holding the Hunger Games hostage at the gym: An evaluation of temptation bundling. *Management Science, 60*(2), 283–299. https://doi.org/10.1287/mnsc.2013.1784
- Oinas-Kukkonen, H., & Harjumaa, M. (2009). Persuasive Systems Design. *CAIS, 24*, 485–500. https://doi.org/10.17705/1CAIS.02428
- Ryan, R. M., & Deci, E. L. (2000). Self-determination theory. *American Psychologist, 55*(1), 68–78.
- Sheeran, P. (2002). Intention–behavior relations. *Eur. Rev. Soc. Psychol., 12*(1); Sheeran, P., & Webb, T. L. (2016). The intention–behavior gap. *SPPC, 10*(9), 503–518. (Time-slotted plans as implementation intentions.)
- Sirois, F., & Pychyl, T. (2013). Procrastination and the priority of short-term mood regulation. *Social and Personality Psychology Compass, 7*(2), 115–127. https://doi.org/10.1111/spc3.12011
- Spiel, K., Hornecker, E., Williams, R. M., & Good, J. (2022). ADHD and Technology Research – Investigated by Neurodivergent Readers. *CHI '22*. https://doi.org/10.1145/3491102.3517592
- Steel, P. (2007). The nature of procrastination: A meta-analytic and theoretical review of quintessential self-regulatory failure. *Psychological Bulletin, 133*(1), 65–94. https://doi.org/10.1037/0033-2909.133.1.65
- Thaler, R. H., & Sunstein, C. R. (2008). *Nudge*.
- Wrosch, C., Scheier, M. F., Miller, G. E., Schulz, R., & Carver, C. S. (2003). Adaptive self-regulation of unattainable goals. *PSPB, 29*(12), 1494–1508. https://doi.org/10.1177/0146167203256921
- Android developer docs: CalendarContract, AccessibilityService, background activity starts, exact alarms, WebView.
