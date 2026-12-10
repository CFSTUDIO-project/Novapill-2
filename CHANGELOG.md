# Changelog

## 3.0.4 (2026-12-10)

Version code 7. A test build: it compiles and its logic is unit-tested on GitHub Actions, but the bubbles have not been tried on a phone yet.

### Added
- Bubbles for floating apps. Each app that is open in a floating window (started from the Apps window or a shortcut, with Shizuku) gets a round bubble at the screen edge, with the icon of the app. When the app has notifications waiting the bubble carries a red count (1 to 9, then 9+) that appears with a spring, bounces when a new one comes in and goes when the notifications go. The count is rebuilt from the list of active notifications each time one is posted or removed, so it always agrees with the shade; ongoing notifications, group summaries and NOVA PILL's own are not counted. A tap brings the window forward, a long press opens a tray (bring forward, close the app), a drag moves the whole column, which settles on the nearest side edge with a small bounce. It can be turned off in Settings, Floating windows.
- When the island service stops, the log says that the floating windows were closed because of it.

### Changed
- Resizing a floating window from its corner keeps its shape: the drag becomes one scale, so a window never turns flat or tall, and it stops at the screen edge or its minimum. A window that no longer fits after the phone turns is scaled down evenly instead of being squeezed on one side.
- The calculator, Apps window, camera and microphone test open larger.

## 3.0.3 (2026-12-10)

Version code 6. A test build: it compiles and its logic is unit-tested on GitHub Actions, but the floating check has not been run on a phone yet.

### Added
- Floating check (Settings, Floating windows, This phone). It reads what the phone says about floating windows: the Android version, the phone and its system (HyperOS or MIUI), memory in all and free, whether Shizuku is ready, whether the system declares freeform support and whether the two developer switches are on. A table says which Android versions carry floating windows (8 to 9 unlikely, 10 experimental, 11 to 12L often, 13 and newer well).
- A live test. It opens a small window of NOVA PILL the way a floating app is opened (through Shizuku, in freeform mode), lets the window say whether Android made it a window of its own, tells Android to move and resize it and watches whether it followed. The verdict is one of: works, floats but cannot be moved, opened full screen, could not start. The report can be copied.
- A memory note. Settings says under the switch for floating apps that each one uses about 300 MB, and the Apps window says it once, with this phone's memory and Android version, before the first floating app opens.

### Changed
- The package of Xiaomi's own floating windows is looked up (and only reported), so the check can say whether the phone has them.

## 3.0.2 (2026-12-10)

Version code 5. A test build: it compiles and its logic is unit-tested on GitHub Actions, but the bubbles have not been run on a phone yet.

### Added
- Bubbles have weight. The face springs in when a window folds, swells past its size and wobbles back. While you drag a bubble its face stretches the way it moves and leans into it, and it wobbles when you let go. A flick carries the bubble on, and it settles against the nearest side edge with a small bounce. A bubble you touch while it is still gliding stops under your finger.
- A round target appears at the bottom of the screen while a bubble is dragged. It pulls the bubble in when it gets close, lights up and gives a tick when it has it, and dropping the bubble there closes the window.
- The physics is plain Kotlin (`SpringSim`, `BubblePhysics`) with unit tests: springs come to rest on their target, a loose one overshoots and a critically damped one does not, a docked bubble always lies inside the screen, and the pull of the target is continuous.

### Changed
- A window folds and opens with springs instead of fixed-time curves, and the content of a window that opens from its bubble settles with a small spring. The window waits two frames to take its new size before it unfolds, so nothing is seen at the old size.
- After a fold the bubble drifts to the nearer side edge, and again after the screen turns.

## 3.0.1 (2026-12-08)

Version code 4. A test build: it compiles and its logic is unit-tested on GitHub Actions, but the camera, the microphone and the bubbles have not been run on a phone yet.

### Added
- Floating camera: the Camera tile opens a window of its own with photo and video, a front and back switch, flash and torch, grid lines, a self-timer, pinch zoom, tap to focus and a settings sheet (photo size, photo quality, video quality, sound, mirrored selfies). Photos and videos are saved to the gallery (DCIM/NOVA-PILL). The camera is released while the window is a bubble, unless a video is recording.
- Microphone test (Quick panel, More): a floating window with a live level bar, green when quiet and then yellow, orange and red as the sound gets louder, and a note when the microphone delivers silence.
- Every floating window can fold into a round bubble with the window's icon. The bubble is dragged anywhere, is half transparent while untouched and lit while touched, and a tap opens the window again. A bubble shows a red mark while a video is recording behind it.
- Rekam perangkat and Rekam suara (Settings, Screen recorder): two recording modes, each on or off. Rekam suara alone records the microphone into an audio file in Recordings/NOVA-PILL; with Rekam perangkat on as well the video has sound.
- Floating windows grow in when they open and shrink away when they close.

### Changed
- The bubble is a window of its own and the big window never changes size or place while it can be seen. Resizing the one window had shown a stale picture for a frame or two as a blink.
- The Record tile and the recorder card say what they record (screen or voice).

## 3.0.0-beta.1 (2026-12-06, pre-release)

The first test build of V3. Version code 3. Settings schema 3; settings saved by 1.0 and 2.0 migrate automatically. Published as a GitHub pre-release; it has been built and unit-tested on GitHub Actions but not yet run on a phone.

### Added
- Updates page: checks this repository's GitHub releases, shows the release notes, downloads the APK with a progress screen, verifies it (size, checksum, package, version code, signing key) and hands it to Android's installer. The button is grey when you are up to date. A test version is always offered newer test versions.
- Music card and lyrics card redesigned, a compact music pill that shows the current line, a glow and border in the track's colour, blurred cover backgrounds (all adjustable or off).
- Karaoke lyrics [Beta]: the current line lights up letter by letter with a soft glow. Exact for lyric files with word timing, an estimate for line timing. On or off in Settings and in the lyrics view.
- Island or Notch shape, and the Notch switches on by itself in landscape.
- Real weather art for the idle pill: clouds, sun, rain, heavy rain, snow, storms.
- Control sheets drawn by NOVA PILL for Volume, Display, Internet, Bluetooth and Focus, and a Shizuku shell engine for the direct switches.
- Floating Notes (SQLite), floating Browser (WebView) and an Apps window with real freeform windows (Shizuku), all on one shared window frame.
- Game Boost: frame rate, CPU, GPU, memory and temperature meters, a game HUD, and a boost that sets Game Mode and the refresh rate and then puts them back.
- Cleaner: app caches and junk files with real sizes, with a confirmation before anything is deleted for good.
- Edge controls: a volume and brightness bar that slides out of the screen edge.
- Phone events in the pill: charger, full battery, low battery (20, 10, 5 percent), sound mode, Do Not Disturb.
- About & Debug shows, shares and clears the crash log.
- Settings: Style & effects, Edge controls, Game Boost, Cleaner and Updates (18 sections in all).
- Release process: the workflow *Publish release* builds the release APK from a tag and publishes it, pre-release when the version has a hyphen; release notes in `docs/release-notes/`; a release page can carry words for people on GitHub around the part the app shows. See `docs/RELEASING.md`.
- CI builds the release APK on every run (`nova-pill-release-apk`) next to the debug APK.

### Changed
- Opening and closing the pill was rebuilt: size, corner and position are animated in layout and draw instead of composition, opening uses a soft spring and closing a critically damped one, the content appears once the pill is large enough, and the window shrinks only after the motion has settled.
- Releases ship the release type (not debuggable) instead of the debug type. It is signed with the same shared key, so either type installs over the other.
- All builds are signed with one shared key kept in the repository (`app/debug.keystore`), so each build installs over the previous one. A build from before 3.0.0-beta.1, signed with a random key, has to be uninstalled once.
- Unit tests grew from 188 to 409 (logic only).

### Fixed
- The floating calculator crash and the compact Tools card.
- The pill jumping sideways when it closed: the overlay window is now a fixed frame and the pill is placed inside it, with a separate touch catcher for the collapsed pill.
- Build: the Updates page no longer uses `AnimatedVisibility` in a `ColumnScope` (the push run for that commit failed and was fixed in the next one).

### Not supported
- Recording device (internal) audio.

## 2.0.0 (2026-11-27)

Version code 2. Settings schema 2; settings saved by 1.0 migrate automatically.

### Fixed
- Flashlight: the tile and the compact pill no longer claim "On" without a confirmed torch state. Cause: a fixed "On" in the compact tools card and a stored boolean instead of the camera service's state.
- Flashlight: no stale state from an earlier run; the torch callback is registered only while the island service runs.
- Build: the GitHub Actions workflow no longer asks the SDK action to install the retired `tools` package (the first run failed there).
- Build: `PreviewModel.volume` and `PreviewModel.toolsPage` clashed on the JVM with the `setVolume` and `setToolsPage` overrides; renamed to `volumeFraction` and `toolsPageIndex` (the second run failed there). The third run is green.

### Added
- Idle panel with real clock, date, weather (Open-Meteo, with loading, offline and stale states) and battery; three idle modes; the pill widens around a camera cutout.
- Quick panel with two pages and twelve tiles, each hideable; tiles report unavailable actions honestly.
- Per-camera torch tracking with pending, busy and "not confirmed" handling; strength slider on Android 13+.
- Notification peek with app name, sender and one-line preview; three privacy levels; de-duplication and removal handling; reply from the peek when the notification offers a reply action.
- Screen recorder on MediaProjection with consent on every start, a foreground service, MP4 output to `Movies/NOVA-PILL` through MediaStore, states Idle, Preparing, Recording, Stopping, Saved, Error, optional microphone, countdown, 720p/1080p, 30/60 fps.
- Freeform launch for app shortcuts through the public `ActivityOptions` API, with a clear message when the device does not support it.
- Internal floating calculator window: drag, resize, close.
- Settings sections *Quick panel*, *Screen recorder*, *Floating windows* and new options in existing sections.
- "V2" badge on the intro screen and a one-time What's new card.
- Unit tests for the torch tracker, recorder state machine, calculator engine, floating geometry, storage formatting, notification text and de-duplication, settings schema 2 and migration (188 in total).

### Not supported
- Recording device (internal) audio.

## 1.0.0

First release: Dynamic-Island-style overlay pill with music (synced lyrics, visualizer), timer, stopwatch, call and notification peeks, landscape layout, app picker and a full settings area. Debug APK built on GitHub Actions.
