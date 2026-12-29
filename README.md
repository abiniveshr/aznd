<p align="center">
  <img src="branding/banner.png" alt="aznd" width="640">
</p>

<p align="center">
  <b>aznd (Ascend)</b> · an open-source, all-in-one lifestyle tracker<br>
  by ashr (Abinivesh)
</p>

---

**aznd** tracks training, streaks, nutrition and body composition in one app. It is free with no paywall,
works fully offline, keeps your data yours (export it, or link your own cloud storage later), and uses no
LLM API: anything smart runs on-device.

It runs on **Android** (phones and tablets), **Linux desktop** and **iOS** (sideloaded) from one shared
Kotlin Multiplatform / Compose Multiplatform codebase.

## Progress

<details open>
<summary><b>Done</b>: working in the app today</summary>

| Area | What works |
|---|---|
| **Workouts** | Routines and workout splits, live session logging with previous-session numbers for progressive overload, rest timer, running-workout notification, per-set photos and videos for form checks, post-workout summary, workout history |
| **Exercises** | Exercise browser, custom exercises, per-exercise history and e1RM progress graphs, statistics screens |
| **Streaks** | Streak tracker with day-saving, pictures, milestones and calendar views |
| **Nutrition** | Nutrition screen: calories, macros and micronutrients, meal logging |
| **Body** | Body composition and measurement history |
| **Dashboard** | Modular home dashboard: pages (Overview, Statistics, Lookback), presets, live edit mode with drag-and-drop tiling, graphs, top lifts, streak calendars, Lookback recaps, shortcuts; separate layouts for phone, tablet and desktop |
| **Flex** | Share-card and poster maker: presets, styling, tiling, images, video, decor |
| **Themes** | Theme editor and presets, fill patterns, gradients, decor, colour palette with harmony generator |
| **Data** | Manage data: export and import (JSON), selection filters, date-based saves |
| **Platforms** | Android, Android tablets (landscape), Linux desktop (keyboard shortcuts, mouse), iOS build and sideload guide, signed release builds |

</details>

<details>
<summary><b>In progress</b>: started, not finished</summary>

| Area | State |
|---|---|
| **Exercise Suggestion** | Smart Weight recommendation based on previous recovery statistics and recent recovery factors; not built |
| **3D muscle model** | Rigged model built and implemented, in experimental state |
| **Exercise tutorials** | Framework and placeholder animations |
| **Per-muscle analytics** | Framework in place, analysis to come |
| **iOS parity** | Builds and runs; Flex video export, notifications and photo cropping still missing |
| **Desktop** | Notifications, camera and video playback not implemented yet |

</details>

<details>
<summary><b>Planned</b>: not started</summary>

| Feature | Notes |
|---|---|
| **Food recognition** | On-device: segmentation (YOLO-seg) and classification per food, MiDaS depth with a reference object, a regressor for weight, optional second angle for accuracy; user can correct the result |
| **Food quality score** | Rates meals from the recognised food and its nutrients |
| **Supplement tracker** | Dose, frequency and cycles (e.g. 2 weeks on, 2 off); adds its micronutrients to the daily totals |
| **Run tracker** | GPS runs |
| **Calisthenics progression** | Skill and progression tracking |
| **Sleep tracker** | Manual input |
| **CSV export** | Alongside the existing JSON export |
| **Own-cloud sync** | Link your own storage for backups and sync |
| **Saved meals** | Reuse meals instead of logging them again |
| **Action based recovery and day-score** | Smart progress projection based on recent activities, weak area identification, daily score to provoke accountability |

</details>

## Getting started

The Gradle project is the repo root. Build, run and release steps for every platform are
in [`docs/GUIDE.md`](docs/GUIDE.md).

```sh
./gradlew :androidApp:assembleDebug   # Android debug APK
./gradlew :desktopApp:run             # Linux desktop
```

- iOS: [`docs/IOS_SIDELOAD.md`](docs/IOS_SIDELOAD.md)
- Release signing and verified commits: [`docs/SIGNING.md`](docs/SIGNING.md)
- Test data: [`docs/TEST.md`](docs/TEST.md)

## Repository

```
shared/      all app code (commonMain) plus platform code in androidMain / desktopMain / iosMain
androidApp/  Android app shell
desktopApp/  Linux desktop app shell (window, packaging)
iosApp/      iOS app shell (XcodeGen)
branding/    logo and banner masters (SVG) and the script that renders them
docs/        guides
testdata/    sample data sets and the generator script
```

## Food recognition data sets

- [Nutrition5k](https://github.com/google-research-datasets/Nutrition5k): images and nutrition of western dishes
- [Indian food nutritional values (2025)](https://www.kaggle.com/datasets/batthulavinay/indian-food-nutrition): nutrition, no images
- [Khana](https://arxiv.org/html/2509.06006v1): Indian food images for classification and volume estimation

Nutrition5k covers mostly western fast food, so Indian dishes are classified with Khana's images and their
values looked up in the Indian nutrition set.

<details>
<summary><b>Dev log</b></summary>

**September 2026**
- 16–17: project start, logo and banner, first activity
- 18–19: workout session logging, delete warnings, log menu and UI rework
- 20–21: exercise history and 1RM graph, a race-condition fix when starting a workout, more accessible statistics, streak logger
- 22–27: better image adding, crop screen, first dashboard
- 28–29: theme editing, then a big UI overhaul from raw buttons to real navigation

**October 2026**
- 1–7: navigation, date-based save system, large workout upgrade, per-muscle analytics framework
- 10–15: calorie and body-measurement framework, macros, swipe-based UX experiments, exercise browser and tutorial placeholders, clean-up and renames, body composition history, sliding exercises during a workout
- 16–17: streak system upgrade, data management and selection filters
- 19–23: Flex introduced, dynamic rearrangement, tiling (soft grid fit, rules), theming that extends to Flex
- 24–26: calendar module, separator lines in themes, modular dashboard, streaks and routines
- 31: UI uniformity, dashboard live edit and settings

**November 2026**
- 1: workout splits
- 14–17: tiling improvements, Flex images and presets, standardised scaling and performance, more theming tools
- 18–23: post-workout summary, custom date selector, workout history, Flex styling, workout notification, per-set videos, Flex video, workout UI rework, rest timer, layered cards in themes
- 28–30: Flex grouping, movement pads, algorithm and preview, preset/use split

**December 2026**
- 1–5: custom calendar module, nutrition page and its overhaul
- 8–12: Flex and UI refinement, picker drop-downs, decor, test data script
- 14: migrated to Kotlin Multiplatform (Android, Linux desktop, iOS), release signing, repo clean-up
- 15: dashboard rework (pages, Lookback, phone/tablet/desktop layouts, orientation lock), colour palette generator, `core-app` rename (since flattened: `shared`, `androidApp`, `desktopApp`)

</details>

## License

See [LICENSE](LICENSE). The 3D body model is CC BY-SA 4.0 (Z-Anatomy, BodyParts3D and others); see
[docs/THIRD_PARTY.md](docs/THIRD_PARTY.md).
