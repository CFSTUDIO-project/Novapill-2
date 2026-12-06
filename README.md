<p align="center">
  <img src="docs/images/hero.png" alt="NOVA PILL: a black pill with a crimson accent at the top of a phone screen (design illustration)" width="100%">
</p>

<h1 align="center">NOVA PILL — Live Island</h1>

<p align="center">
A Dynamic-Island-style pill for Android. It sits at the top of the screen and shows music with synced lyrics, timers, calls, notifications and phone events, and it opens a panel of tools: flashlight, screen recorder, floating notes and browser, Game Boost and a cleaner. Native Kotlin and Jetpack Compose.
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-E5173F?style=flat-square&labelColor=000000">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-E5173F?style=flat-square&labelColor=000000">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose-E5173F?style=flat-square&labelColor=000000">
  <a href="https://github.com/CFSTUDIO-project/Novapill-2/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/CFSTUDIO-project/Novapill-2?include_prereleases&style=flat-square&labelColor=000000&color=E5173F&label=release"></a>
  <a href="https://github.com/CFSTUDIO-project/Novapill-2/actions/workflows/android-build.yml"><img alt="Build status on GitHub Actions" src="https://img.shields.io/github/actions/workflow/status/CFSTUDIO-project/Novapill-2/android-build.yml?style=flat-square&labelColor=000000&label=build"></a>
  <img alt="Device test pending" src="https://img.shields.io/badge/device%20test-pending-555555?style=flat-square&labelColor=000000">
</p>

> **Version 3.0.0, in testing.** The first pre-release, **3.0.0-beta.1**, can be downloaded from [Releases](https://github.com/CFSTUDIO-project/Novapill-2/releases). The whole project builds on GitHub Actions and the unit tests pass, but nobody has run it on a real phone yet, so every feature that needs a device is marked as pending. The [Status](#status) table says exactly what is verified and what is not. Indonesian version: [README.id.md](README.id.md).

## Contents

- [Download and install](#download-and-install)
- [What's new in 3.0.0](#whats-new-in-300)
- [Feature tour](#feature-tour)
- [How it works](#how-it-works)
- [Motion: how opening and closing stay smooth](#motion-how-opening-and-closing-stay-smooth)
- [Card priority](#card-priority)
- [Settings map](#settings-map)
- [Permissions](#permissions)
- [Shizuku](#shizuku)
- [Build on GitHub](#build-on-github)
- [Releases and updates](#releases-and-updates)
- [Testing](#testing)
- [Status](#status)
- [Known limits](#known-limits)
- [Privacy](#privacy)
- [Project layout](#project-layout)
- [Roadmap](#roadmap)
- [License](#license) and [Credits](#credits)

## Download and install

1. Open [Releases](https://github.com/CFSTUDIO-project/Novapill-2/releases) and pick the newest one. A release marked **Pre-release** is a test version. To try a build that is not released yet, open the newest green run of **Android build** in the Actions tab and download the artifact `nova-pill-release-apk` (a zip that holds the APK).
2. Download `NOVA-PILL-<version>.apk` from **Assets** on your phone. It needs Android 8.0 or newer.
3. If an older NOVA PILL is installed, uninstall it first. Earlier test builds were signed with a different key, and Android never installs an app over one signed with another key. Your settings go with it. Builds from 3.0.0-beta.1 on all use the same key and install over each other.
4. Open the file and allow installs from your browser or file manager if Android asks.
5. Open the app and follow the setup. Grant *Display over other apps* first; the pill appears as soon as it is granted. Then *Notification access* for notification and music peeks.
6. Some phones stop background apps aggressively. If the pill disappears, exclude NOVA PILL from battery optimization.

Once it is installed, *Settings, Updates* finds newer releases of this repository, shows what changed and installs them ([details](#updates)).

## What's new in 3.0.0

- **Updates from inside the app.** Check, read what changed, download, verify and install, with a loading screen and a grey button when you are up to date.
- **Music and lyrics redesigned**, with a compact pill that shows the current line, a glow in the track's colour, blurred cover backgrounds and **karaoke lyrics [Beta]**.
- **Opening and closing the pill is much smoother**, and the sideways jump on close is gone.
- **Island or Notch shape**, and the Notch also switches on by itself in landscape.
- **Your own control sheets** for Volume, Display, Internet, Bluetooth and Focus.
- **Floating Notes, Browser and Apps windows**, and a floating calculator that no longer crashes.
- **Game Boost** with real frame rate, CPU, GPU, memory and temperature, a game HUD and a boost that is put back afterwards.
- **Cleaner** for app caches and junk files, with real sizes and a confirmation before anything is deleted for good.
- **Edge controls:** a volume and brightness bar that slides out of the screen edge.
- **Phone events:** charger, full and low battery, sound mode and Do Not Disturb announced in the pill.
- **Real weather art** for your city, a crash log you can read and share, and many small fixes.

Versions: 3.0.0, version code 3, settings schema 3. Settings saved by 1.0 and 2.0 migrate automatically.

## Feature tour

### The pill: Island or Notch

Pick the shape in *Settings, Style & effects*. The Island is the rounded pill. The Notch is a flatter shape that sits against the top edge and flares into it with small curved ears, like a camera notch. In landscape the Notch can switch on by itself. The blurred cover background, the colour glow and the weather motion can each be adjusted or turned off. The border colour follows the colour of the track that is playing.

### Music, lyrics and karaoke

The music card shows the cover behind the controls, the title and artist, a seek bar and the transport buttons. Tap the lyrics button for the lyrics card: large synced lines, the current one bold and the others fading with distance, with a small control bar to nudge the timing by 50 ms steps. The collapsed pill shows the current line.

Lyrics come from an imported `.lrc` file or from LRCLIB when you switch it on. A file with word timing shows **Word sync**, a file with line timing shows **Line sync**, and plain text shows **Unsynced lyrics** and never scrolls by itself. Nothing is invented.

**Karaoke fill [Beta].** The current line lights up letter by letter as it is sung ("L", "Lo", "Lov", "Love"), with a soft glow and a feathered front edge, so the colour runs in instead of switching on one letter at a time. It can be switched on or off in *Settings, Music, Lyrics look* and from the lyrics view. It is marked Beta because most lyric files only time whole lines: with those, the letters follow an estimate based on the line's length and the time to the next line. A file with word timing is followed exactly. It stays off while *Reduce motion* is on.

### Idle: clock, weather, battery

<p align="center"><img src="docs/images/idle_modes.png" alt="The three idle modes of the pill (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration, not a screenshot. The three idle modes.</sub></p>

The idle pill shows the clock only, clock and battery, or the full row of time, weather and battery percentage (the default). On a phone with a camera cutout the pill widens around the cutout instead of covering it. Weather comes from Open-Meteo, with explicit loading, offline and stale states, and the weather glyph for your city is drawn as a vector that moves: clouds, sun, rain, heavy rain, snow and storms.

### Notifications and phone events

<p align="center"><img src="docs/images/notification_peek.png" alt="Anatomy of a notification peek and its privacy levels (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration, not a screenshot. The sample text is placeholder text.</sub></p>

When a notification arrives the pill peeks with the app name, the sender (or conversation title) and a one-line preview. Three privacy levels decide how much is shown: app name only; app name plus sender or title; and additionally a one-line preview capped at 120 characters. Notifications that are marked secret, or that arrive while the device is locked, always show the app name only. Repeated posts of the same notification are collapsed, and the peek goes away when the notification is removed. A **Reply** button appears only when the notification carries a reply action.

**Phone events** use the same peek: a charger being connected, a full battery, a low battery at 20, 10 and 5 percent, the sound mode changing and Do Not Disturb turning on or off. Each one has its own switch in *Settings, Notifications*.

Message text is held in memory while the peek is on screen. It is not written to disk, not logged and not uploaded.

### Quick panel and control sheets

Tap the pill to open the quick panel: two pages of tiles, each of which can be hidden. *Quick*: Flashlight, Stopwatch, Record, Alarms, Calendar and Phone. *More*: Internet, Bluetooth, Focus, Volume, Display, Camera, Calculator, Notes, Browser, Apps, Game, Clean, Settings and the manual record timer.

Volume, Display, Internet, Bluetooth and Focus open **control sheets drawn by NOVA PILL**, not Android's panels: four volume levels and the sound mode; brightness, screen timeout and dark mode; Wi-Fi, mobile data and airplane mode; Bluetooth; and Focus, which covers Do Not Disturb. Wi-Fi, mobile data, airplane mode, Bluetooth and dark mode switch directly when [Shizuku](#shizuku) is running and allowed. Without it, the sheet says so and opens Android's own page. A tile that cannot work on this phone says so instead of pretending.

### Floating windows: Notes, Browser, Apps, calculator

All floating windows share one frame: drag by the bar, resize from the corner, close with the X.

- **Notes.** Stored in a local database. Search, rename, pin, autosave, paste from the clipboard and share.
- **Browser.** A WebView window: search or type an address, back and forward, desktop site, downloads and recent sites.
- **Apps.** Lists your apps and starts them in **real floating windows** (Android's freeform mode, through [Shizuku](#shizuku)), then snaps them to the left half, the right half or large. Without Shizuku it says so.
- **Calculator.** Drawn by NOVA PILL itself, so it works wherever overlays are allowed.

### Game Boost

<sub>Settings, Game Boost. Quick panel, Game.</sub>

Live meters for **frame rate, CPU, GPU, memory and temperature**, and a small HUD that floats over the game. Frame rate, CPU and GPU are read with [Shizuku](#shizuku); without it those meters say that they are unavailable instead of showing a made-up number. The **boost** sets Game Mode and the refresh rate and puts every value back when it ends. It can start by itself when a game opens (this needs *Usage access*).

### Cleaner

<sub>Settings, Cleaner. Quick panel, Clean.</sub>

Finds app caches, temporary files, logs, old thumbnails and installers and shows each one with its real size. It clears only what you switch on, and it asks before anything is deleted permanently. Clearing the caches of other apps needs [Shizuku](#shizuku); the search for files in shared storage needs *All files access*. The Quick panel's Clean tile clears app caches in one tap.

### Edge controls

<sub>Settings, Edge controls.</sub>

A slim bar slides out of the screen edge. Drag it to change the volume or the brightness. Choose the side and the height. Changing brightness needs the *Modify system settings* permission, which you grant by hand in Android.

### Updates

<sub>Settings, Updates.</sub>

The page asks this repository's GitHub releases (and only this repository) for a newer version. If there is one, it shows the release notes, the size and the date, and an **Install now** button. It downloads the APK with a progress screen, checks its size, its SHA-256 checksum where GitHub lists one, its package name, that its version code is not older than the installed one and that it is signed with the same key as the installed app, and then hands it to Android's own installer. Android still asks you to confirm every install, and your settings stay. The button is grey when you are up to date. A check on opening the app runs at most twice a day and can be switched off. A test version of the app is always offered newer test versions; other installs can opt in with *Include pre-releases*.

### Flashlight

<p align="center"><img src="docs/images/flashlight_states.png" alt="Flashlight tile states: off, pending, on, busy, no flash (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration, not a screenshot. How a press becomes a confirmed state.</sub></p>

Torch state is tracked per camera that has a flash unit, in five states: *no flash, unknown, off, on, busy*. A press sends a request and marks it *pending*; the tile says On or Off only when the camera service reports it. If nothing is reported within 1.8 seconds, the tile shows a "not confirmed" notice. If another app is using the camera, the refusal is shown as such. The torch callback is registered only while the island service runs, so the panel never shows stale state from a previous run. On Android 13 and newer a strength slider appears when the hardware supports levels. (This replaced the 1.0 behaviour, where the compact pill printed a fixed "On".)

### Screen recorder

<p align="center"><img src="docs/images/recorder_flow.png" alt="Recorder states from idle to saved (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration, not a screenshot. Recorder states.</sub></p>

The recorder uses Android's MediaProjection. Android asks for screen-capture consent every time, and so does the app. After consent a foreground service owns the recording, so it keeps running when you leave the app.

- **States:** Idle, Preparing, Recording, Stopping, Saved, Error. The timer on the pill runs only while the recorder reports that it is really recording.
- **Options** (*Settings, Screen recorder*): 720p or 1080p, 30 or 60 fps, microphone on or off, countdown of 0, 3 or 5 seconds, and hiding the pill while recording.
- **Output:** an MP4 in `Movies/NOVA-PILL`, written through MediaStore. On Android 10 and newer the file stays marked pending until the recording stops cleanly, and empty or failed files are removed. On Android 8 and 9 the file goes to the app's Movies folder and the pill says so.
- **Internal (device) audio is not supported.** Only the microphone can be recorded.

### Carried over from 1.0 and 2.0

Timer and stopwatch; call peeks with Answer and Decline; notification peeks with per-app filters; a landscape layout with its own position and size; an app picker; appearance, motion and behavior settings; the audio visualizer.

## How it works

<p align="center"><img src="docs/images/architecture.png" alt="Architecture: sources, coordinator, UI (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration. Data flows left to right; user actions flow back.</sub></p>

The code is split so that everything testable without a phone is tested without a phone.

- **`core/`** is plain Kotlin with no Android imports: the island state machine, timer math, the torch tracker, the recorder state machine, the calculator engine, floating-window geometry, the peek queue and timer, shell command building and result reading, frame rate, CPU, GPU and Wi-Fi parsing, junk rules, notes and browser logic, phone-event rules, update rules and release-note parsing. This is the part the unit tests cover.
- **`settings/` and `data/`** hold one immutable `NovaSettings` object, written with a versioned codec (schema 3; schemas 1 and 2 migrate on read) and stored with DataStore. Notes live in a small SQLite database.
- **Sources** are media sessions, the notification listener, timer and stopwatch, the camera torch callback, the recorder service, battery, weather, phone events and the game monitor. Each reports plain state into the coordinator.
- **`IslandCoordinator`** owns the single source of truth. It applies the state machine, builds an immutable `IslandUi` and the window size, and exposes `IslandActions` for everything the user can do.
- **`overlay/ui/`** is Compose UI that only renders `IslandUi` and calls `IslandActions`. It draws into a `TYPE_APPLICATION_OVERLAY` window. The window size comes from `IslandLayout`, the same function the UI uses to lay itself out, so window and content cannot drift apart.
- **`system/` and `shell/`** hold the parts that talk to Android: the control sheets, the freeform engine, Game Boost, the cleaner, phone events and the update engine. Anything that needs elevated access goes through [Shizuku](#shizuku) and says so when it is missing.

## Motion: how opening and closing stay smooth

The overlay window is a fixed frame that only grows or shrinks around the pill; the pill itself is drawn inside it. That is what removed the sideways jump on close.

- The pill's width, height, corner radius and centre are four animated values that are read while the pill is laid out and drawn, never while it is composed. A running animation does not recompose the panel at all.
- Opening uses a soft spring. Closing uses a critically damped one, so it settles without a bounce.
- The content appears as the pill becomes large enough to hold it (`IslandMotion.reveal`), instead of popping in before the container has opened. Content that is going away fades out while the new content fades in, in about 170 ms.
- The window shrinks only after the motion has settled, a delay taken from the same constants as the spring.
- With *Reduce motion* on, the same transitions are shorter and carry no overshoot.

The constants and the spring maths are in `IslandMotion`. Its unit tests simulate the springs numerically: the opening spring has settled before the window may shrink and overshoots only a hair, and the closing spring never passes its final size. What the motion feels like on a real screen is still to be confirmed on a device.

## Card priority

<p align="center"><img src="docs/images/card_priority.png" alt="Card priority ladder (design illustration)" width="100%"></p>
<p align="center"><sub>Design illustration.</sub></p>

When several things want the pill at once, one card wins, in this order: **timer finished, media, timer, record, stopwatch, tools**. Notifications, calls and phone events are peeks: they take the pill for a few seconds and then the active card comes back.

## Settings map

| Section | What it controls |
|---|---|
| General | Start-up and reset |
| Appearance | Size, position, shape, motion feel |
| Style & effects | Island or Notch, blur, colour glow, weather |
| Edge controls | Volume and brightness bar on the screen edge |
| Behavior | Gestures, idle, hiding |
| Notifications | Peeks, filters, privacy, phone events |
| Music | Player, lyrics, karaoke, visualizer |
| Quick panel | Idle pill, flashlight, tiles |
| Screen recorder | Quality, sound, countdown |
| Record indicator | Android's signal and manual timer |
| Floating windows | Calculator and app windows |
| Game Boost | Real frame rate, meters, auto boost |
| Cleaner | Find junk files and app caches, then clear them |
| Landscape | Position and size when rotated |
| Utilities | Clock, timer, weather, shortcuts |
| Updates | Check for a new version, read what changed, install it |
| Privacy & Permissions | What is read, what is stored |
| About & Debug | Versions, state, diagnostics, crash log |

## Permissions

| Permission or access | Used for | If denied |
|---|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | Drawing the pill, the floating windows, the game HUD and the edge bar | The pill cannot be shown |
| Notification access (listener) | Notification and media peeks | No notification or music peeks; the rest works |
| Post notifications (Android 13+) | The foreground-service, timer and recording notifications | The service notification is hidden by the system |
| Foreground service (`specialUse`, `mediaProjection`, `microphone`) | Keeping the island alive; recording the screen; recording sound | Recording cannot start without its service type |
| Record audio | Microphone in recordings, asked when you start a recording with sound on | The recording is made without sound |
| Approximate location | Local weather (optional) | Weather shows an unavailable state |
| Internet and network state, Wi-Fi state | Weather, lyrics lookup, Updates, the Browser window, the Internet sheet | Those features show an offline state |
| Bluetooth connect (Android 12+) | The Bluetooth sheet | The sheet shows less |
| Receive boot completed | Restoring the island after a restart | You start it manually |
| Detect screen recording (Android 15+) | Android's own recording signal for the record indicator | The manual timer still works |
| Do Not Disturb access (you grant it by hand) | Switching Focus and the Silent sound mode in the sheets | The sheet asks for it, or [Shizuku](#shizuku) can switch it instead |
| Modify system settings (`WRITE_SETTINGS`, you grant it by hand) | The edge brightness bar and the Display sheet | Brightness cannot be changed from the app |
| Usage access (`PACKAGE_USAGE_STATS`, by hand) | Hiding the pill in chosen apps, starting Game Boost when a game opens, the size of each app's cache | Those three things do not work |
| All files access (`MANAGE_EXTERNAL_STORAGE`, by hand) | Only the Cleaner's search for temporary files, logs and installers in shared storage | That search is off; nothing is read |
| Install unknown apps (`REQUEST_INSTALL_PACKAGES`) | Only Updates, to hand a downloaded release to Android's installer | You can still open the release page and install the file yourself |

The system's screen-capture consent is separate and is asked each time you record. Android confirms every install of an update in its own dialog.

## Shizuku

[Shizuku](https://shizuku.rikka.app/) is a separate app that lets another app run a few system commands with your permission. NOVA PILL never needs it to start, and nothing breaks without it: each feature that needs it says so and opens Android's own page instead. With Shizuku running and allowed, you get:

- the frame rate, CPU and GPU meters of Game Boost;
- direct switches for Wi-Fi, mobile data, airplane mode, Bluetooth and dark mode in the control sheets;
- real floating app windows in the Apps window;
- clearing the caches of other apps in the Cleaner.

The commands run on your phone only, and only when you press something.

## Build on GitHub

1. Push this project to a repository. Open the **Actions** tab and the workflow **Android build**.
2. It sets up JDK 17, the Android SDK and Gradle, builds the debug APK (`:app:assembleDebug`) and the release APK (`:app:assembleRelease`), runs the unit tests (`:app:testDebugUnitTest`) and Android Lint, and uploads the APKs as the artifacts **`nova-pill-debug-apk`** and **`nova-pill-release-apk`**, plus the test and lint reports.
3. Both APKs are signed with one shared key kept in the repository (`app/debug.keystore`), so every build installs over the previous one. The key is public and proves nothing about who built the file; no secret is needed or stored. The release type is not debuggable, which is noticeably smoother for animations; nothing is shrunk or renamed.

Last verified on GitHub Actions: commit `d487f11` (2026-12-06), both Android build runs green: the debug APK and the release APK were built, the unit tests passed and Android Lint finished. The release workflow ran for the first time on the tag `v3.0.0-beta.1` (run 47587284759): it ran the unit tests, built the release APK and attached `NOVA-PILL-3.0.0-beta.1.apk` and the notes to the pre-release. Later commits change only documentation. Nobody has installed that APK on a phone yet.

Local build: install JDK 17 and the Android SDK (API 36), open the project folder in Android Studio or run `./gradlew :app:assembleDebug`. The APK ends up in `app/build/outputs/apk/debug/`.

## Releases and updates

A release is published by pushing a tag such as `v3.0.0-beta.1`. The workflow **Publish release** checks that the tag matches `versionName`, runs the unit tests, builds the release APK, names it `NOVA-PILL-<version>.apk` and creates the GitHub release with the notes from `docs/release-notes/<version>.md`. A version with a hyphen (for example `3.0.0-beta.1`) is published as a **pre-release**. The app's *Updates* page reads these releases. If a tag cannot be pushed from where you work, create the release on the Releases page instead; the workflow then adds the APK and fills in what you left empty. The step-by-step guide, including the rule for `versionCode`, is in [`docs/RELEASING.md`](docs/RELEASING.md).

## Testing

- **Ran locally:** 409 unit tests on the Android-free logic, compiled with `kotlinc` and run with JUnit. They cover the settings codec and its migrations, the island state machine, layout and motion math (including a numeric spring simulation), the torch tracker, the recorder state machine, the calculator engine, floating-window geometry, notification text, filter and de-duplication, the lyrics parser, sync, karaoke fill and track matcher, timer math, the JSON helper, weather codes, the settings routes, shell commands and their results, frame rate, CPU, GPU and Wi-Fi parsing, the cleaner's rules, notes and browser logic, game meters, phone events and the update rules with release-note parsing.
- **Verified on GitHub Actions:** the Gradle build compiles the whole Android layer, produces the APK and runs the same unit tests plus `PeekTimerTest`, which needs `kotlinx-coroutines-test`. Android Lint also runs and its report is uploaded.
- **Not tested yet:** everything that needs the Android runtime: overlay windows, animations on a real screen, camera torch, MediaProjection, MediaStore, the notification listener, Shizuku, the installer, DataStore, SQLite, the WebView and the Compose UI as a whole. A green build proves that the code compiles and packages, not that it behaves correctly on a phone.
- **Your part:** [`docs/MANUAL_TEST_CHECKLIST.md`](docs/MANUAL_TEST_CHECKLIST.md) lists what to try on a device. [`docs/V3_REPORT.md`](docs/V3_REPORT.md) (Indonesian) is the full report of what changed and what each feature's status is.

## Status

Labels used: **DONE & VERIFIED**, **IMPLEMENTED, DEVICE TEST PENDING**, **PARTIALLY IMPLEMENTED**, **NOT SUPPORTED**, **NOT IMPLEMENTED**. Nothing about on-device behaviour is called verified because it compiles or looks right; "verified" means a test or a CI run actually executed and passed.

| Area | Status | Unit-tested logic |
|---|---|---|
| Gradle build of the whole app plus unit tests on GitHub Actions | DONE & VERIFIED (commit `d487f11`) | the whole suite |
| Island state machine and card priority | DONE & VERIFIED (logic only) | yes |
| Settings codec and migrations 1 and 2 to 3 | DONE & VERIFIED (logic only) | yes |
| Open and close motion (springs, reveal, window shrink) | IMPLEMENTED, DEVICE TEST PENDING | spring maths: yes |
| Music card, lyrics card, compact music pill | IMPLEMENTED, DEVICE TEST PENDING | parser, sync: yes |
| Karaoke lyrics [Beta] | IMPLEMENTED, DEVICE TEST PENDING (estimate for line-timed files) | fill rule: yes |
| Island and Notch shapes, landscape notch, blur, colour glow | IMPLEMENTED, DEVICE TEST PENDING | layout: yes |
| Weather art and idle panel | IMPLEMENTED, DEVICE TEST PENDING | weather codes: yes |
| Notification peek, reply from the peek | IMPLEMENTED, DEVICE TEST PENDING (reply only where the notification offers it) | text, filter, de-dup: yes |
| Phone events | IMPLEMENTED, DEVICE TEST PENDING | rules: yes |
| Control sheets (Volume, Display, Internet, Bluetooth, Focus) | IMPLEMENTED, DEVICE TEST PENDING (direct switches need Shizuku) | commands, parsing: yes |
| Floating Notes and Browser | IMPLEMENTED, DEVICE TEST PENDING | logic: yes |
| Apps window, real freeform windows | IMPLEMENTED, DEVICE TEST PENDING (needs Shizuku and a device that supports freeform) | geometry, parsing: yes |
| Game Boost (meters, HUD, boost) | IMPLEMENTED, DEVICE TEST PENDING (frame rate, CPU, GPU need Shizuku) | parsing, meters: yes |
| Cleaner | IMPLEMENTED, DEVICE TEST PENDING | rules: yes |
| Edge controls | IMPLEMENTED, DEVICE TEST PENDING | no |
| Updates: check, download, verify, install | IMPLEMENTED, DEVICE TEST PENDING | rules, notes: yes |
| Release workflow (tag, build, publish) | DONE & VERIFIED (run 47587284759 published the 3.0.0-beta.1 pre-release) | no |
| Flashlight follows the real torch state | IMPLEMENTED, DEVICE TEST PENDING | tracker: yes |
| Screen recorder (video to `Movies/NOVA-PILL`, microphone) | IMPLEMENTED, DEVICE TEST PENDING | state machine: yes |
| Recorder internal (device) audio | NOT SUPPORTED | none |
| Internal floating calculator | IMPLEMENTED, DEVICE TEST PENDING | engine, geometry: yes |
| Settings screens, 18 sections, crash log | IMPLEMENTED, DEVICE TEST PENDING | routes: yes |
| Features carried over from 1.0 and 2.0 | IMPLEMENTED, DEVICE TEST PENDING (re-test after 3.0) | parsers, timers: yes |

## Known limits

- The overlay cannot draw above some system screens (for example the lock screen on many devices, secure dialogs, permission prompts).
- Screen capture of protected content (apps that block screenshots, DRM video) comes out black. That is Android's rule, not a bug.
- No device audio in recordings. Capturing it needs a separate, per-app opt-in mechanism that is not implemented.
- Karaoke fill is an estimate for lyric files that only time whole lines. That is why it is marked Beta.
- Frame rate, CPU and GPU meters, direct network and Bluetooth switches, real floating app windows and clearing other apps' caches need Shizuku.
- Freeform windows also depend on the device. Where unavailable, apps open normally.
- Reply from the peek works only when the other app provides a reply action.
- Weather needs internet and, for local weather, approximate location.
- Android 8 and 9: recordings are saved to the app's Movies folder, not the shared gallery folder.
- Some manufacturers restrict overlays and background services beyond what Android requires. Battery optimization settings may need changing.
- Builds are signed with a shared public key. They install over each other, but the key does not prove who built a file, and a build signed with another key cannot be installed over them.

## Privacy

- No account, no analytics, no ads. A crash log is kept on the phone only; it is shared only if you press *Share crash log*.
- Notification content is read from the system only to show a peek. It stays in memory, is not saved, not logged and not sent anywhere.
- Network requests: weather (approximate coordinates, to Open-Meteo), lyrics (track title, artist and duration, to LRCLIB, only if you switch it on), update checks and downloads (to GitHub, which sees your IP address and the app and Android versions; can be switched off), and the sites you open in the Browser window. Nothing else leaves the device.
- Notes and the Browser's recent sites are stored on the device. The Cleaner reads file names and sizes on the device only and shows them to you; it deletes only what you confirm.
- Screen recordings are saved on the device only. The app never uploads them.
- *Settings, Privacy & Permissions* shows what is read and what is stored.

## Project layout

```
app/src/main/java/app/novapill/android/
  core/        pure logic: state machine, timers, torch tracker, recorder machine, calculator, geometry,
               shell commands and parsing, junk rules, notes and browser logic, phone events, update rules
  settings/    NovaSettings model and codec (schema 3, migration from 1 and 2)
  data/        DataStore repository, notes database, browser preferences
  overlay/     island window, coordinator, layout, motion, floating windows, edge bar
  overlay/ui/  Compose UI: root, panels, quick panel, media, lyrics, karaoke, floating windows
  media/       media session monitor
  lyrics/      LRC parser, sync, karaoke fill, track matcher, LRCLIB repository
  notif/       listener hub, text policy, de-dup, filter, quick reply
  record/      MediaProjection recorder service, consent screen, hub
  service/     foreground service, boot receiver, channels, timer receiver, notification listener
  shell/       Shizuku set-up and shell
  system/      control sheets, freeform engine, Game Boost, cleaner, phone events, update engine
  perm/        permission helpers
  util/        flashlight, weather, battery, volume, clock tools, crash log, JSON helper, system apps
  ui/          app screens (intro, wizard, dashboard, settings), theme, components
app/src/test/  unit tests for the logic above
docs/          manual test checklist, V2 and V3 reports, release notes, releasing guide, images
.github/workflows/android-build.yml, release.yml
```

## Roadmap

Ideas, not promises: recording device audio; per-app notification rules; word-level karaoke from more lyric sources; real device screenshots in this README once the app has been run on a phone (see `docs/images/screenshots/`).

## License

No license has been chosen yet. Until the owner adds a `LICENSE` file, all rights are reserved.

## Credits

[Open-Meteo](https://open-meteo.com/) for weather data, [LRCLIB](https://lrclib.net/) for synced lyrics, [Shizuku](https://shizuku.rikka.app/) for optional integration, plus Kotlin, AndroidX, Jetpack Compose, OkHttp and kotlinx.coroutines.
