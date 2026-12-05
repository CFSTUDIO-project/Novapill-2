package app.novapill.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.novapill.android.NovaGraph
import app.novapill.android.ui.components.Hairline
import app.novapill.android.ui.components.NavRow
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.ScreenScaffold

@Composable
fun SettingsHubScreen(onBack: () -> Unit, onOpen: (SettingsSection) -> Unit) {
    val updateKnown by NovaGraph.updates.known.collectAsState()
    ScreenScaffold(title = "Settings", onBack = onBack) {
        UpdateBanner(onOpen = { onOpen(SettingsSection.UPDATES) })
        SettingsSection.entries.forEachIndexed { index, section ->
            NavRow(
                title = section.title,
                subtitle = section.summary,
                icon = iconFor(section),
                trailing = if (section == SettingsSection.UPDATES && updateKnown != null) "New" else null,
                onClick = { onOpen(section) },
            )
            if (index != SettingsSection.entries.lastIndex) Hairline()
        }
    }
}

private fun iconFor(section: SettingsSection): NovaIcon = when (section) {
    SettingsSection.GENERAL -> NovaIcon.SLIDERS
    SettingsSection.APPEARANCE -> NovaIcon.PILL
    SettingsSection.STYLE -> NovaIcon.SPARKLE
    SettingsSection.EDGE_HUD -> NovaIcon.VOLUME
    SettingsSection.BEHAVIOR -> NovaIcon.TOUCH
    SettingsSection.NOTIFICATIONS -> NovaIcon.BELL
    SettingsSection.MUSIC -> NovaIcon.MUSIC
    SettingsSection.QUICK -> NovaIcon.APPS
    SettingsSection.SCREEN_RECORDER -> NovaIcon.RECORD
    SettingsSection.RECORD -> NovaIcon.DOT
    SettingsSection.FLOATING -> NovaIcon.WINDOW
    SettingsSection.GAME -> NovaIcon.GAMEPAD
    SettingsSection.CLEANER -> NovaIcon.TRASH
    SettingsSection.LANDSCAPE -> NovaIcon.ROTATE
    SettingsSection.UTILITIES -> NovaIcon.TIMER
    SettingsSection.UPDATES -> NovaIcon.DOWNLOAD
    SettingsSection.PRIVACY -> NovaIcon.SHIELD
    SettingsSection.ABOUT -> NovaIcon.INFO
}

/** Routes a settings section to its page. */
@Composable
internal fun SettingsPageScreen(section: SettingsSection, nav: SettingsNav) {
    when (section) {
        SettingsSection.GENERAL -> GeneralPage(nav)
        SettingsSection.APPEARANCE -> AppearancePage(nav)
        SettingsSection.STYLE -> StylePage(nav)
        SettingsSection.EDGE_HUD -> EdgeHudPage(nav)
        SettingsSection.BEHAVIOR -> BehaviorPage(nav)
        SettingsSection.NOTIFICATIONS -> NotificationsPage(nav)
        SettingsSection.MUSIC -> MusicPage(nav)
        SettingsSection.QUICK -> QuickPage(nav)
        SettingsSection.SCREEN_RECORDER -> ScreenRecorderPage(nav)
        SettingsSection.RECORD -> RecordPage(nav)
        SettingsSection.FLOATING -> FloatingPage(nav)
        SettingsSection.GAME -> GamePage(nav)
        SettingsSection.CLEANER -> JunkPage(nav)
        SettingsSection.LANDSCAPE -> LandscapePage(nav)
        SettingsSection.UTILITIES -> UtilitiesPage(nav)
        SettingsSection.UPDATES -> UpdatePage(nav)
        SettingsSection.PRIVACY -> PrivacyPage(nav)
        SettingsSection.ABOUT -> AboutPage(nav)
    }
}
