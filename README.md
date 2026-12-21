# Перерва

<img src="docs/screens/icon.png" width="96" align="right">

An Android app with a home-screen widget that shows how long is left until the next school bell. It can import your timetable from **nz.ua (Нові знання)** — one PDF covers the whole year, because the same week repeats — or let you type it in by hand.

<p>
  <img src="docs/screens/setup1Welcome.png" width="200">
  <img src="docs/screens/setup2Source.png" width="200">
  <img src="docs/screens/homeNow.png" width="200">
  <img src="docs/screens/setup6Widget.png" width="200">
</p>

## Download

- **APK:** [**pererva-2.3.0.apk**](https://github.com/overwrite249-art/pererva/releases/download/v2.3.0/pererva.apk), from [Releases → v2.3.0](https://github.com/overwrite249-art/pererva/releases/tag/v2.3.0). Release build (R8-minified), signed with the new project key (see [Signing](#signing)).
- Every push to `main` builds a release-signed APK through GitHub Actions (**Actions → Build APK → Artifacts**). Tags `v*` attach it to a GitHub Release.

> **2.x is signed with a new key.** Uninstall 1.x first (later 2.x versions install over it, and the app updates itself from now on) (your timetable is kept only inside the app, so re-import the nz.ua PDF after installing).

Requires **Android 6.0+ (API 23)** and targets Android 15 (API 35). Android 14 is supported.

> If Android blocks the install: Settings → Apps → *your browser/file manager* → "Install unknown apps" → allow.

## What's new in 2.3.0

- Calmer app design (by the sub-agent fable, PR #5): plain text tags instead of pills, a bottom tab bar with a sliding yellow marker, today's schedule as one rail (solid in a lesson, dashed on a break, the passed part yellow, a moving "now" dot), menu rows instead of icon cards, segmented setup progress, three corner radii, tabular figures for times. The widget is unchanged.

## What's new in 2.2.0

- **Fixes «Не вдається завантажити віджет»** (seen on a Motorola, Android 14) from 2.1. The owls no longer use bitmap frames: each design's owl is one image in a `<rotate>` drawable around a pivot far to its left, and the widget's indeterminate `ProgressBar` sweeps its level back and forth like a stock spinner, so a tiny rotation becomes a smooth float. The wavy titles are vector frames now (`tools/gen_title_frames.py` turns Kelly Slab glyphs into paths).
- **All owls levitate**, no more jumping: they float up 12 px and back, a little quicker as the bell gets closer. Floor shadows stay on the floor (they're baked into `wbg_*`).
- **Self-update.** The app checks the latest GitHub Release on start; if it's newer, a card offers «Оновити»: it downloads the APK and installs it through `PackageInstaller` (Android asks once to allow installs from Перерва). The menu shows the version.
- **⋯ → «Анімації віджета»** switches the widget to the plain, motionless layout, in case a launcher can't show the animated one.
- `RemoteViewsApplyTest` inflates, applies and draws every widget design under Robolectric.

## What's new in 2.1.0

- **The owl moves.** Each widget design has its own animated owl (in 2.2 they all levitate). The owls were cut out of the Figma art (`tools/gen_owl_frames.py` also makes the owl-less backgrounds `wbg_*`), and each design has its own layout so the launcher only loads one owl's frames.
- **Animated text.** «Перерва», «До уроків» and «Немає уроків» wave letter by letter (`tools/gen_title_frames.py`). The line under the lesson name flips every 3.5 s between «наступний: …» and «ще N уроків · до 14:40» (when school ends) (on breaks: the next lesson's room), with a slide-up `ViewFlipper`.
- The in-app widget preview plays the same owl animation.

## What's new in 2.0.0

- **Dark theme everywhere.** The app is dark by default, with one accent colour: the bell yellow from the widget art (buttons, the "now" marker, the lesson progress bar).
- **Animated widget.** A bell next to the timer rings, and how often it rings tells you how close the bell is: a lazy nudge every 4 s with more than 30 minutes left, every 2.5 s at 20–30, every 1.2 s at 10–20, and non-stop with sound waves in the last 10 minutes. On breaks sparkles twinkle around the cool owl; after school, stars trail the flying owl. The animations are `animation-list` drawables played by indeterminate `ProgressBar`s, so the launcher runs them by itself: no app code, no wake-ups, no extra battery.
- **New signing key** and CI that signs releases with it (repo secrets `PERERVA_KEYSTORE_BASE64` / `PERERVA_KEYSTORE_PASSWORD`).

## What's in 1.1.0

**1.1.0:**
- The widget now fits whatever size the launcher gives it (no more clipped edges) and can be resized. All text is drawn by the app, so the Kelly Slab titles show on every launcher. Long lesson names wrap onto two lines.
- New adaptive launcher icon (countdown ring around a bell), with a themed/monochrome version for Android 13+.
- The PDF tutorial now says «Відкрий розклад і нажми для друку на сайті» ("open the timetable and press print on the website").
- The release APK is signed with a dedicated project key, the same certificate as 1.0.x, so it updates over them.

<p><img src="docs/screens/widget_lesson.png" width="300"> <img src="docs/screens/widget_nolessons.png" width="300"></p>


**1.0.1:** the nz.ua timetable is treated as the timetable for the whole year — it repeats every week. Week dates and one-off «(заміна)» marks are no longer imported (and are cleared from timetables imported with 1.0.0).

### First-run setup (animated)
1. **Welcome.** Two widget cards float in and bob. The title letters drop in one at a time on springs.
2. **«Заповни розклад або скачай з Нових знань»** (fill in the timetable, or download it from nz.ua):
   - **Скачати з Нових знань** (download from nz.ua): pick the timetable PDF exported from nz.ua (any week works; the timetable repeats every week). A scanning animation plays while the PDF is read. Then you get a preview with animated counters (lessons / days / bells) and the whole week, cards appearing one after another.
   - **Заповнити вручну** (fill in by hand): enter lessons day by day.
   - «Як отримати PDF?» (how do I get the PDF?) expands step-by-step instructions and a button that opens nz.ua.
3. **Lessons** (manual path only): day chips, one row per bell, and a bottom sheet with subject suggestions. You can copy a whole day from another day.
4. **«Заповни розклад дзвінків»** (fill in the bell times). This step appears **only if you didn't import from nz.ua**, because the PDF already contains the bells. It is pre-filled with the bell times from the nz.ua PDF (8:15–9:00 … 15:35–16:20). Tap any time to change it, or use «Заповнити автоматично» (fill automatically): first bell, lesson length, break length, and the long break.
5. **Widget:** a live preview of your widget and a one-tap **«Додати віджет»** (add widget) button, which pins it to the home screen on Android 8+.

The background is plain dark paper, and the bars in the top corner show which step you are on. Steps slide and scale between each other, and buttons have a springy press.

### Home screen
- **Зараз (Now):** the countdown card, then today's timeline. The day is one rail, solid along a lesson and dotted along a break. The part already behind you is yellow and a dot marks «now», moving down as the lesson or the break runs out. Past lessons are faded. After school it shows the next school day.
- **Уроки (Lessons):** edit lessons for any weekday.
- **Дзвінки (Bells):** edit the bell times. Breaks between bells are labelled, and overlapping bells are highlighted in red.
- The **⋯ menu** has: re-import from nz.ua, add the widget, a timer demo, and run setup again.
- You can **share or open a PDF** into the app from any file manager or browser. It imports straight away and asks before replacing your timetable.

### The countdown animation gets more intense near the bell
![intensity](docs/screens/countdown_intensity.png)

The intensity `I` runs from 0 to 1. It is quiet for most of the lesson, builds slowly over the last 20 minutes, then rises steeply over the last 2 minutes (`intensityFor()` in `CountdownHero.kt`).

| As `I` grows | What happens |
|---|---|
| always | odometer digits roll on every second; the ring breathes; the comet head glows |
| ↑ | breathing speeds up from about 0.2 Hz to about 2.8 Hz; each second the digits "kick" harder |
| > 0 | orbiting sparks appear (up to 64), and they get faster and wilder |
| ↑↑ | the ring stops being a circle: it wobbles, then thrashes |
| > 0.55 | a shockwave pulses out of the ring every second |
| > 0.7 | the digits start to wobble |
| > 0.78 | the whole card shakes, quadratically more |
| > 0.9 | white flash every second, the sparks burst outwards, the label becomes «ну ж бо, дзвонику!» ("come on, bell!") |
| last 5 s | haptic tick each second |
| 0 | full-screen confetti |

The card colour follows the widget's design: crimson when more than 30 minutes are left, then blue, teal, and yellow when less than 10 minutes are left. Breaks are sunny yellow.
**To see it without waiting for a real lesson**, long-press the timer or choose ⋯ → «Демо таймера». This plays the last 75 seconds of a lesson.

### Widget
This is the Android widget from `school-widgets.zip` (the Figma "Phone widget" designs). It reads the timetable you set up in the app. The art is shown with `fitCenter`, and all text is drawn by `WidgetRenderer` into an alpha-only bitmap at the same 703:395 ratio, so the widget scales to any size and keeps its fonts. The live seconds are a `Chronometer` placed over the art.
- It has 6 designs: Перерва (break), Немає уроків (no lessons), and lesson >30 / 20–30 / 10–20 / <10 min.
- The seconds tick live through Android's `Chronometer` (API 24+), so it uses no extra battery. On Android 6 it shows minutes and refreshes once a minute.
- It redraws exactly at bell times and at 30, 20 and 10 minutes before the end. It uses exact wake-up alarms (`USE_EXACT_ALARM` on 13+), and also refreshes after reboot, time changes and app updates. If the app is battery-optimised (which lets Android / OEM battery savers delay those alarms), the home screen shows a one-tap **«Дозволити»** card to lift the restriction.
- The timer sits right on top of the owl's head (each design knows where its owl is), anchored by its centre, so it stays centred over the owl whatever its width (`9:59`, `24:59`, `1:05:30`).
- Tap it to open the app.

## How the nz.ua import works

nz.ua exports the week as a grid: «Урок | 30 понеділок | 1 вівторок | …» (lesson | Monday 30 | Tuesday 1 | …). Each cell holds *subject / (заміна, i.e. substitution) / teacher, sometimes wrapped / room[id]*.

1. `PdfImporter` uses **PdfBox-Android** to pull every word with its position, plus the table's horizontal borders.
2. `NzTimetableParser` is pure Kotlin and unit-tested:
   - It finds the weekday header and builds column ranges from it.
   - It reads lesson numbers and bell times (`1. / 08:15 / 09:00`) from the left column.
   - It assigns text to rows using the table borders. If a PDF has no borders, it falls back to gap clustering.
   - It parses each cell. The trailing lines with 3 words or fewer are the teacher (surname, first name, patronymic). The `…[n]` line is the room. Smaller-font lines such as «(заміна)» are week-specific, so they are skipped.
   - It handles split groups in one cell, and words that the PDF engine splits at kerning gaps.
3. The title line gives the class («9 клас»). The dates in the header are ignored: the grid is applied to every week of the year.

Teachers are shown the way Ukrainian schools address them: first name and patronymic («Тістечок Надія Богданівна» becomes «Надія Богданівна»).

## Project layout

```
app/src/main/java/ua/pererva/
├── MainActivity.kt               edge-to-edge Compose host; receives shared/opened PDFs
├── data/
│   ├── Model.kt                  Lesson, Bell, Timetable (+ JSON); default bells
│   ├── TimetableStore.kt         SharedPreferences + StateFlow; refreshes the widget on save
│   └── ScheduleEngine.kt         "what's happening now": InLesson / Break / DayOver / Empty
├── parser/
│   ├── NzTimetableParser.kt      nz.ua grid → Timetable (pure Kotlin)
│   └── PdfImporter.kt            PdfBox-Android: words + table borders
├── widget/
│   ├── SchoolWidgetProvider.kt   RemoteViews, Chronometer, exact alarms, pinning
│   └── WidgetState.kt            picks one of the 6 designs
└── ui/
    ├── PerervaApp.kt             setup ↔ home, import sheet
    ├── setup/SetupFlow.kt        the first-run flow
    ├── home/HomeScreen.kt        tabs, timeline, menu, confetti
    ├── countdown/CountdownHero.kt  the animated countdown (Canvas, per-frame clock)
    ├── editors/                  LessonsEditor, BellsEditor (+ time picker, generator)
    ├── importer/                 import state machine, scanning animation, preview
    ├── components/               buttons, tags, step bars, odometer digits, confetti, widget preview
    └── theme/Theme.kt            paper/ink palette + widget gradients; corner radii; Kelly Slab + Inter
```

Stack: Kotlin 2.0, Jetpack Compose (BOM 2024.12), Material 3 (used only for sheets, dialogs and the time picker; all other UI is custom), PdfBox-Android, and core-library desugaring for `java.time` on API 23–25.

## Building

```bash
./gradlew assembleRelease        # → app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug
```
You need JDK 17+ and the Android SDK (platform 35). You can also open the folder in Android Studio.

## Signing

From 2.0.0, release APKs are signed with **pererva-release-2.p12** (PKCS12, alias `pererva`, RSA 4096, `CN=Pererva, O=overwrite249-art, C=UA`, certificate SHA-256 `DE:63:F1:7D:9C:E9:8C:A7:51:1C:95:C5:EA:EB:36:B8:39:7D:91:41:F5:9E:4D:B4:43:5E:58:8E:DA:D6:3D:FE`, valid until 2057). The keystore and its password are **not in this repo**: GitHub Actions gets them from the repo secrets `PERERVA_KEYSTORE_BASE64` and `PERERVA_KEYSTORE_PASSWORD`. Keep an offline copy: without it you can't publish updates that install over 2.x.

To sign locally, create `keystore.properties` next to `settings.gradle.kts` (it's git-ignored):
```properties
storeFile=/path/to/pererva-release-2.p12
storePassword=…
keyAlias=pererva
keyPassword=…        # same as storePassword (PKCS12)
```
Then run `./gradlew assembleRelease`. Without the file, release builds fall back to the debug key.

> 1.x was signed with older keys, so 2.0.0 can't install over it: uninstall 1.x first.

## Tests

```bash
./gradlew testDebugUnitTest --tests '*NzTimetableParserTest*' # parser tests on a real nz.ua layout
./gradlew recordPaparazziDebug                              # re-render the screenshots in docs/screens
NZ_PDF=/path/to/your.pdf ./gradlew testDebugUnitTest --tests '*PdfImporterLocalTest*' -i
```
- `NzTimetableParserTest` runs on word positions taken from a real nz.ua export (`app/src/test/resources/nz_sample_words.tsv`; teacher surnames are anonymised). It checks every lesson, teacher, room, substitution and all 9 bells, both with and without table borders.
- `PdfImporterLocalTest` runs the real PdfBox-Android extraction under Robolectric on your own PDF. It passed on the original timetable: 35 lessons, 9 bells, all names correct.
- `ScreenshotTest` uses Paparazzi to render every screen. The images in `docs/screens` come from it.

## Current state and known limitations

- ✅ Setup flow, nz.ua PDF import, manual lessons and bells, home screen with the animated countdown, widget, PDF share/open intent, demo mode.
- ⚠️ **Not run on a physical phone or emulator yet.** It was built, unit-tested, Robolectric-tested and screenshot-tested in CI-like conditions. Please report anything odd on your device.
- The nz.ua import reads the **PDF** export. There is no nz.ua login or API, and nz.ua has no public one. One import lasts the whole year. If the school changes the timetable, import the new PDF (⋯ → «Імпортувати з nz.ua»).
- APKs built by CI are signed with the release key when the repo secrets are set (forks get the debug key).
- The widget timer shows `mm:ss` (Chronometer). The «25хв 0с» text style is only used on Android 6.

## Ideas for next versions
- Notification "5 minutes to the bell" (optional).
- Separate odd and even weeks (чисельник / знаменник), and multiple classes.

## Credits
- Widget art: from the Figma file in `school-widgets.zip`. The mascot style is inspired by Duolingo's Duo.
- Fonts: **Kelly Slab** © Denis Masharov and **Inter** © The Inter Project Authors, both under the SIL Open Font License 1.1 (`licenses/OFL.txt`).
- **PdfBox-Android** (Apache 2.0).
