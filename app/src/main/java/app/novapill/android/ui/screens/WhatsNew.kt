package app.novapill.android.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.BuildConfig
import app.novapill.android.settings.NovaSettings
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.Gap
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NovaCard
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/** What changed in V3, in plain words. Shown once on the dashboard; "Got it" remembers that it was seen. */
internal val WHATS_NEW_V3: List<String> = listOf(
    "Redesigned music cards: cover art behind the controls, large synced lyrics that are easy to read, and a small pill that shows the current line.",
    "Island or Notch: pick the shape in Style & effects. The Notch also switches on by itself in landscape, and you can turn that off.",
    "Blurred cover backgrounds and a glow in the track's colour, both adjustable or off.",
    "A slim volume and brightness bar slides out of the screen edge. Drag it to change the level; choose the side and the height.",
    "Floating Notes (Quick panel, More): a draggable, resizable notes window with search, rename, pin, autosave, paste from the clipboard and share.",
    "Floating Browser (Quick panel, More): search or type an address, back and forward, desktop site, downloads, and your recent sites, in a window you can move and resize.",
    "Your own control sheets in Quick panel, More: Volume (four levels and sound mode), Display (brightness, timeout, dark mode), Internet, Bluetooth and Focus. No Android panels.",
    "Wi-Fi, mobile data, airplane mode, Bluetooth and dark mode switch directly when Shizuku is running and allowed. Without it, the sheet says so and opens Android's own page.",
    "Apps window (Quick panel, More): start your apps in real floating windows, then move them to the left half, right half or large. Needs Shizuku.",
    "Game Boost: live meters for frame rate, CPU, GPU, memory and temperature, a small HUD over your game, and a boost that sets Game Mode and the refresh rate, then puts everything back. Frame rate, CPU and GPU need Shizuku.",
    "Cleaner (Settings): finds app caches, temporary files, logs, old thumbnails and installers with real sizes, then clears only what you switch on. A Clean tile in the Quick panel clears app caches in one tap. Clearing app caches needs Shizuku, and the file search needs All files access.",
    "Updates (Settings): looks at this app's GitHub releases, shows what changed, downloads the file, verifies it and hands it to Android to install. The button is grey when you are up to date, and a banner appears when there is something new. After an update the island starts again by itself if it was on. Preview shows every screen with sample data.",
    "Phone events: the pill also announces a charger being connected, a full battery, a low battery (20, 10 and 5 percent), the sound mode and Do Not Disturb. Switch each one off in Settings, Notifications.",
    "Real weather art for your city: clouds, sun, rain, heavy rain, snow and storms move in the pill.",
    "Karaoke lyrics [Beta] (Settings, Music, Lyrics look): the current line lights up letter by letter, with a soft glow, as it is sung. Switch it on or off in Settings or from the lyrics view. Most lyric files only time whole lines, so the letters follow an estimate.",
    "Opening and closing the pill is much smoother: it grows and shrinks in one soft motion, closes without a bounce, and its content appears only once there is room for it.",
    "Floating Camera (Quick panel): the camera tile opens a window of NOVA PILL's own, with photo and video, a front and back switch, flash, grid, a self-timer and a settings sheet for the picture quality. Photos and videos are saved to the gallery.",
    "Microphone test (Quick panel, More): a floating window with a live level bar, green when it is quiet and then yellow, orange and red as the sound gets louder, so you can see that the microphone works.",
    "Every floating window can fold into a round bubble that shows the window's icon (the minus button). Drag the bubble anywhere. It fades when you leave it alone, lights up when you touch it, and a tap opens the window again. Windows also grow in when they open and shrink away when they close.",
    "Rekam perangkat and Rekam suara (Settings, Screen recorder): two kinds of recording, each on or off. Rekam perangkat records the screen. Rekam suara records the microphone into an audio file, or gives the video your voice when both are on.",
    "Bubbles have weight now. A bubble springs in with a small wobble, leans and squashes as you drag it, flies on when you flick it and settles against the nearest screen edge with a bounce. Drag it onto the round target at the bottom to close its window.",
    "Floating check (Settings, Floating windows, This phone): shows what your phone says about floating windows (Android version, memory, Shizuku, developer switches), a table of which Android versions carry them, and a test that opens a small window and tells whether it floats and moves. The Apps window now says once what a floating app costs in memory.",
    "Bubbles for floating apps: every app that is open in a floating window gets a round bubble at the screen edge with its icon and a red count of its notifications, which goes when the notifications do. Tap to bring the window forward, press and hold to close the app, drag to move the bubbles. Windows keep their shape when you resize them, and the tool windows open larger.",
)

@Composable
internal fun WhatsNewCard() {
    NovaCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
            NText("NEW IN V3 · ${BuildConfig.VERSION_NAME}", style = NovaType.Label, color = NovaColors.Crimson)
            Gap(10)
            for (line in WHATS_NEW_V3) {
                NText(line, Modifier.padding(bottom = 8.dp), NovaType.Body.copy(fontSize = 14.sp, lineHeight = 20.sp))
            }
            Gap(6)
            AppButton(
                "Got it",
                { save { it.copy(whatsNewSeen = NovaSettings.CURRENT_WHATS_NEW) } },
                Modifier.fillMaxWidth(),
                ButtonKind.SECONDARY,
                height = 46.dp,
            )
        }
    }
}
