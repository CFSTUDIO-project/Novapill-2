# Manual test checklist (3.0.0)

Run these on a real phone with the APK from the release page (the release type). Tick what passes; write down what does not (see the template at the bottom). The unit tests cover the logic only, so everything below is still open until you run it. Sections 1 to 14 are new or changed in V3; sections 15 to 20 repeat what 1.0 and 2.0 already did, because V3 touched the code around them.

Device: ____________ Android version: ____ Build (About & Debug): ____ Date: ____

## 0. Install and first run
- [ ] Any older NOVA PILL is uninstalled first (builds before 3.0.0-beta.1 used a different signing key). The APK installs.
- [ ] The intro screen shows the **V3** badge; the What's new card appears once and stays dismissed.
- [ ] The wizard asks for overlay permission, notification access and (Android 13+) post-notifications, one at a time.
- [ ] The pill appears at the top as soon as the overlay permission is granted.
- [ ] About & Debug shows the right version (3.0.0-beta.1, build 3).

## 1. Opening and closing the pill (the smoothness work)
- [ ] Tap the pill to open each card (quick panel, music, lyrics, timer): it grows in one soft motion, and the content appears once the pill is big enough, not before.
- [ ] Close it every way the app allows (tapping the pill or outside it, swiping): it shrinks without a bounce and **never jumps sideways or flickers** at the end.
- [ ] Open and close it twenty times quickly, and switch between cards while it is moving: no glitch, no stuck frame, no ghost of the old card.
- [ ] A notification peek and a phone-event peek arrive and leave smoothly.
- [ ] Rotate to landscape and repeat. The pill keeps its landscape position.
- [ ] *Reduce motion* on (Android setting or the app's): transitions are short and have no overshoot.
- [ ] No dropped frames you can see on a busy screen (a game, a scrolling feed behind the pill). Note the phone model if it stutters.

## 2. Island, Notch, effects
- [ ] *Style & effects*: Island and Notch look different and switch at once; the Notch has its curved ears at the top edge.
- [ ] A camera cutout: the pill widens around it and nothing is hidden behind it.
- [ ] Landscape: the Notch switches on by itself (and can be turned off).
- [ ] Blur strength, colour glow and weather motion change what the settings say, and each turns off.
- [ ] While music plays, the pill's border and glow follow the track's colour.

## 3. Music, lyrics, karaoke [Beta]
- [ ] Play something: the music card shows the cover behind the controls, title, artist, a seek bar that follows, and working transport buttons.
- [ ] The collapsed pill is compact and shows the current lyric line when there is one.
- [ ] The lyrics button opens the lyrics card: large lines, the current one bold, the others fading with distance; the timing buttons move it by 50 ms.
- [ ] The label says **Word sync**, **Line sync** or **Unsynced lyrics** correctly for an imported `.lrc` with word timing, one with line timing and plain text. Unsynced text never scrolls by itself.
- [ ] LRCLIB on: lyrics are found for a well-known song; with the network off the card says so.
- [ ] **Karaoke on:** the current line lights up letter by letter with a soft glow while it is sung ("L", "Lo", "Lov", "Love"), the colour runs in smoothly and the glow is not cut off at the edges.
- [ ] A file with word timing: the fill follows the words closely. A line-timed file: the fill follows an estimate, finishes before the next line starts and never runs backwards.
- [ ] Pause: the fill stops. Seek: it jumps to the right place. A song change: it resets.
- [ ] **Karaoke off** (Settings, Music, Lyrics look, and the switch in the lyrics view): the normal highlight returns. The label says [Beta].
- [ ] *Reduce motion* on: karaoke stays off.

## 4. Weather art
- [ ] The idle pill shows weather art that matches the weather in your city (clouds, sun, rain, heavy rain, snow, storm) and it moves; with *Weather motion* off it stays still.
- [ ] Airplane mode: an offline or stale state, no invented data.

## 5. Phone events
- [ ] Connect the charger: the pill announces it. Disconnect: it does not announce again by itself.
- [ ] Battery reaches 100 percent while charging: "full" is announced once.
- [ ] Low battery at 20, 10 and 5 percent is announced once each (use a phone you can drain, or note that it is not tested).
- [ ] Change the sound mode (ring, vibrate, silent): announced. Turn Do Not Disturb on and off: announced.
- [ ] Each event has its own switch in *Settings, Notifications*, and a switched-off event never shows.

## 6. Control sheets
- [ ] Volume: four levels move and match the system; the sound mode switches.
- [ ] Display: brightness, screen timeout and dark mode change what they say (brightness needs *Modify system settings*; the sheet asks).
- [ ] Internet: Wi-Fi, mobile data and airplane mode show the right state. Without Shizuku the sheet says so and opens Android's page; with Shizuku they switch directly.
- [ ] Bluetooth: on and off, and the paired devices list.
- [ ] Focus: the modes switch (it asks for Do Not Disturb access, or Shizuku does it).
- [ ] Closing a sheet returns to the idle pill.

## 7. Floating windows: Notes, Browser, Apps, calculator
- [ ] Notes: create, type, autosave, search, rename, pin, paste from the clipboard, share. The notes are still there after a restart.
- [ ] Browser: search or type an address, back and forward, desktop site, a download, recent sites.
- [ ] Apps: lists your apps. With Shizuku on a freeform-capable device a started app opens in a real floating window; snap to the left half, right half and large. Without them it says so.
- [ ] Calculator: 12 × 8 = 96, 0.1 + 0.2 shows 0.3; it no longer crashes when opened, closed and opened again.
- [ ] Every floating window: drag by the bar, resize from the corner, close with X, stays on screen, survives rotation, and several can be open together.

## 8. Game Boost
- [ ] Meters for frame rate, CPU, GPU, memory and temperature show real values with Shizuku running, and say "unavailable" without it, never a made-up number.
- [ ] The game HUD floats over a game and can be moved and closed.
- [ ] Boost on: Game Mode and refresh rate change; boost off (or the game closes): every value is back where it was.
- [ ] With *Usage access* granted, opening a game starts the boost by itself when that is switched on.

## 9. Cleaner
- [ ] The scan finds app caches, temporary files, logs, old thumbnails and installers with sizes that look right.
- [ ] Switching a category off leaves it alone; Clean removes only what is switched on, and asks before anything is deleted permanently.
- [ ] The Quick panel's Clean tile clears app caches in one tap and says how much it freed.
- [ ] Without *All files access* the shared-storage search is off and nothing is read; the rest still works.

## 10. Edge controls
- [ ] The slim bar slides out of the chosen edge; dragging changes the volume or the brightness; the side and the height settings take effect.
- [ ] Brightness changes only with *Modify system settings* granted; without it the bar says so.
- [ ] It does not get in the way of the system back gesture.

## 11. Updates
- [ ] *Settings, Updates, Check now* with nothing newer: "NOVA PILL is up to date" and a **grey** button.
- [ ] Publish a newer release (for example beta.2 with a higher version code) and check again: the page shows the release notes, size and date, and an **Install now** button.
- [ ] Install: a loading screen with progress, then verification, then Android's own install dialog. Your settings are still there afterwards.
- [ ] The Updates page shows only the part of the notes between the app markers, not the welcome or the translation.
- [ ] Offline: "No connection" with a way to try again. Cancel at Android's dialog: "Install cancelled" and nothing changed.
- [ ] On a test version, newer test versions are offered even with *Include pre-releases* off.
- [ ] A build signed with a different key: the page says "Signed with a different key" and explains the one-time uninstall.

## 12. Crash log and diagnostics
- [ ] About & Debug: *Export diagnostics* shares versions and permission states (no message text, no lyrics, no notes).
- [ ] After a crash, the crash log shows the newest entries, *Share crash log* sends all of it, *Clear crash log* empties it. With no crash it says so.

## 13. Settings
- [ ] All 18 sections open: General, Appearance, Style & effects, Edge controls, Behavior, Notifications, Music, Quick panel, Screen recorder, Record indicator, Floating windows, Game Boost, Cleaner, Landscape, Utilities, Updates, Privacy & Permissions, About & Debug.
- [ ] Every option changes behavior immediately and survives an app restart and a reboot.
- [ ] Reset in General restores defaults without crashing.
- [ ] Settings saved by 1.0 or 2.0 (if you have such a phone) survive the update to V3.

## 14. Privacy and network
- [ ] *Privacy & Permissions* lists granted and missing permissions correctly, including Usage access, All files access and Install unknown apps.
- [ ] With the network off, nothing crashes; weather, lyrics, Updates and the Browser fail visibly.
- [ ] Nothing about message text appears in `adb logcat` from the app.
- [ ] The Cleaner deletes nothing you did not switch on and confirm.

## 15. Flashlight (the 1.0 bug)
- [ ] Fresh start, flashlight untouched: the tile says **Off**; the compact pill never says "On".
- [ ] Press the tile: "Turning on", then **On** only after the torch is really lit. Press again: "Turning off", then **Off**.
- [ ] Turn the torch on and off from the system quick settings: the tile follows within a moment.
- [ ] Use the flash in the camera app: the tile shows "In use" or the right state, never a stale one.
- [ ] Android 13+ with a multi-level flash: the strength slider appears and changes brightness. A device without a flash says "No flash".

## 16. Idle panel and quick panel
- [ ] Idle mode *Clock*, *Clock and battery*, *Full* each show what the setting says; the clock follows the system time and the 12/24-hour setting; battery matches the system.
- [ ] Temperature unit: Auto, Celsius, Fahrenheit. Location denied: weather shows an unavailable state; the rest works.
- [ ] Quick panel: two pages (Quick, More), swipe or tabs switch pages, page dots follow, and the header shows clock, date, weather and battery.
- [ ] Each tile does what it says: Flashlight, Stopwatch, Record, Alarms, Calendar, Phone, Camera, Settings.
- [ ] Hide a tile in *Settings, Quick panel*: it disappears; hide all tiles of a page: the page says so.

## 17. Notifications and calls
- [ ] A message from a chat app: the pill shows app name, sender and a one-line preview (Full level); Summary level: app and sender only; App-name-only level: no sender, no text.
- [ ] A secret notification, or any notification while the phone is locked: app name only.
- [ ] The same notification re-posted several times: one peek. Dismiss it in the shade: the peek goes away.
- [ ] The Reply button appears only for notifications that have a reply action; sending works; a failure shows a message.
- [ ] An incoming call peek shows Answer and Decline. A muted app never peeks.

## 18. Screen recorder
- [ ] Start from the Record tile: the system consent dialog appears every time. Deny it: "You did not allow screen capture" and nothing keeps running.
- [ ] Allow: optional countdown (0, 3, 5 s), then "Recording the screen" and a running timer; the system shows its own recording indicator (Android 14+).
- [ ] Stop: "Saving the video", then "Video saved"; **Open video** plays the file from `Movies/NOVA-PILL`, in the right orientation and length.
- [ ] Microphone on: your voice is in the recording. Microphone denied: recording continues without sound and the pill says so. Device audio is **not** recorded (not supported).
- [ ] Rotate, leave the app, lock and unlock during recording: it continues. Stop right after start: no corrupt file is left behind.
- [ ] Hide-pill-while-recording works; 720p and 1080p, 30 and 60 fps give files of the right size and rate.
- [ ] Android 8 or 9 (if you have one): the file lands in the app's Movies folder and the pill says so.

## 19. Regression from 1.0
- [ ] Music: the visualizer moves; timer and stopwatch start, pause and finish; a finished timer takes priority over everything.
- [ ] Card priority holds: timer finished, media, timer, record, stopwatch, tools.
- [ ] Landscape position and size; hiding rules (fullscreen apps, per-app); start after reboot (if enabled).

## 20. Battery and heat
- [ ] After an hour of normal use with the pill running, the phone is not warm and the battery use of NOVA PILL in Android's battery page is reasonable. Note the figure.

## Bug report template

```
What I did:
What I expected:
What happened instead:
Device and Android version:
App version (About & Debug):
Crash log (About & Debug, Share crash log), if it crashed:
Screenshot or screen recording (crop personal data):
```
