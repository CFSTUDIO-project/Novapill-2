package app.novapill.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.BuildConfig
import app.novapill.android.NovaGraph
import app.novapill.android.core.AppVersion
import app.novapill.android.core.NoteBlock
import app.novapill.android.core.NoteSpan
import app.novapill.android.core.ReleaseAsset
import app.novapill.android.core.ReleaseNotes
import app.novapill.android.core.StorageFormat
import app.novapill.android.core.TransferMath
import app.novapill.android.core.UpdateDates
import app.novapill.android.core.UpdateOffer
import app.novapill.android.core.UpdateProblem
import app.novapill.android.core.UpdateSource
import app.novapill.android.perm.Permissions
import app.novapill.android.system.UpdateStage
import app.novapill.android.system.UpdateState
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.DotGrid
import app.novapill.android.ui.components.GameColors
import app.novapill.android.ui.components.Gap
import app.novapill.android.ui.components.InfoRow
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NavRow
import app.novapill.android.ui.components.NovaCard
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.OrbitLoader
import app.novapill.android.ui.components.ScreenScaffold
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.Sparkles
import app.novapill.android.ui.components.SwitchRow
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.components.rememberCalmMotion
import app.novapill.android.ui.components.softGlow
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

// The Updates page. It follows the Cleaner page: one picture per phase, a transition only when the phase changes (so a
// download's numbers move without replaying it), the shared rows and buttons, and the same plain wording.

private enum class Phase { CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, VERIFYING, READY, INSTALLING, FAILED }

private fun phaseOf(state: UpdateState): Phase = when (state) {
    UpdateState.Idle, UpdateState.Checking -> Phase.CHECKING
    is UpdateState.UpToDate -> Phase.UP_TO_DATE
    is UpdateState.Available -> Phase.AVAILABLE
    is UpdateState.Downloading -> Phase.DOWNLOADING
    is UpdateState.Verifying -> Phase.VERIFYING
    is UpdateState.Ready -> Phase.READY
    is UpdateState.Installing -> Phase.INSTALLING
    is UpdateState.Failed -> Phase.FAILED
}

private enum class ButtonTone { GREY, CRIMSON }

private class Actions(
    val check: () -> Unit,
    val download: () -> Unit,
    val cancel: () -> Unit,
    val install: () -> Unit,
    val reopen: () -> Unit,
    val retry: () -> Unit,
)

private class PrimaryAction(
    val visible: Boolean,
    val text: String,
    val tone: ButtonTone,
    val enabled: Boolean,
    val icon: NovaIcon?,
    val onClick: () -> Unit,
)

private class SecondaryAction(val visible: Boolean, val text: String, val onClick: () -> Unit)

/** Problems that need the person to do something other than wait. They get a red mark; the rest get a yellow one. */
private val HardProblems = setOf(
    UpdateProblem.CHECKSUM,
    UpdateProblem.NOT_COMPLETE,
    UpdateProblem.NOT_THIS_APP,
    UpdateProblem.SIGNATURE,
    UpdateProblem.OLDER_BUILD,
    UpdateProblem.INSTALL_FAILED,
)

private const val COLLAPSED_NOTE_BLOCKS = 12

// -------------------------------------------------------------------------------------------------
// The page
// -------------------------------------------------------------------------------------------------

@Composable
internal fun UpdatePage(nav: SettingsNav) {
    val context = LocalContext.current
    val engine = NovaGraph.updates
    val live by engine.state.collectAsState()
    val settings = rememberSettings()
    val scope = rememberCoroutineScope()
    val preview = remember { PreviewDriver(scope, engine.installed) }
    var note by remember { mutableStateOf<String?>(null) }

    val state: UpdateState = if (preview.active) preview.state else live
    val phase = phaseOf(state)
    val includePre = settings.includePreReleases
    val installsAllowed = remember(nav.resumeTick, phase) { Permissions.canInstallApps(context) }
    val allowed = preview.active || installsAllowed
    val lastChecked = remember(phase, preview.active) { engine.lastCheckMs() }

    // Opening the page looks for an update unless a recent answer is already there.
    LaunchedEffect(Unit) { engine.onPageOpened(includePre) }

    // Back from Android's "install unknown apps" page with the permission given: carry on without another tap.
    LaunchedEffect(nav.resumeTick) {
        val s = engine.state.value
        val waiting = s is UpdateState.Ready || (s is UpdateState.Failed && s.problem == UpdateProblem.INSTALL_BLOCKED)
        if (waiting && Permissions.canInstallApps(context)) engine.install()
    }

    // Switching pre-releases on or off changes the answer, so look again.
    var seenPre by remember { mutableStateOf(includePre) }
    LaunchedEffect(includePre) {
        if (includePre != seenPre) {
            seenPre = includePre
            engine.check(includePre)
        }
    }

    // A message belongs to the screen it was shown on.
    LaunchedEffect(phase) { note = null }

    val act = if (preview.active) {
        Actions(
            check = { preview.check() },
            download = { preview.download() },
            cancel = { preview.cancel() },
            install = { preview.install() },
            reopen = {},
            retry = { preview.retry() },
        )
    } else {
        Actions(
            check = { engine.check(includePre) },
            download = { engine.download() },
            cancel = { engine.cancel() },
            install = { engine.install() },
            reopen = { engine.reopenPrompt() },
            retry = { engine.retry(includePre) },
        )
    }

    val openPage: (String?) -> Unit = { url ->
        IntentLauncher.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(UpdateSource.pageOrDefault(url))))
    }
    val openInstallSettings: () -> Unit = {
        if (preview.active) {
            note = "Preview: this opens Android's page where you allow NOVA PILL to install apps."
        } else if (!IntentLauncher.start(context, Permissions.installAppsIntent(context))) {
            note = "Android did not open the page. Find NOVA PILL under Install unknown apps in Settings."
        }
    }
    val openAppInfo: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        if (!IntentLauncher.start(context, intent)) note = "Android did not open the page. Find NOVA PILL under Apps in Settings."
    }

    val primary = primaryFor(state, allowed, act, openInstallSettings, openPage)
    val secondary = secondaryFor(state, act, openPage, openAppInfo)
    val shownNote = note

    ScreenScaffold(title = "Updates", onBack = nav.back) {
        Collapsible(preview.active) { PreviewBar(preview) }

        val sparkly = phase == Phase.UP_TO_DATE || phase == Phase.AVAILABLE || phase == Phase.READY
        val sparkTint by animateColorAsState(
            targetValue = if (phase == Phase.AVAILABLE) NovaColors.Crimson else GameColors.Good,
            animationSpec = tween(500),
            label = "update-spark",
        )
        // A plain alpha instead of AnimatedVisibility: inside this Box the Column's AnimatedVisibility would be picked.
        val sparkAlpha by animateFloatAsState(
            targetValue = if (sparkly) 1f else 0f,
            animationSpec = tween(if (sparkly) 700 else 300),
            label = "update-spark-alpha",
        )
        Box(Modifier.fillMaxWidth()) {
            DotGrid(Modifier.matchParentSize(), focusX = 0.5f, focusY = 0.4f)
            if (sparkAlpha > 0.01f) {
                Sparkles(
                    Modifier.matchParentSize().graphicsLayer { alpha = sparkAlpha },
                    color = sparkTint,
                    count = 6,
                    seed = 11,
                )
            }
            AnimatedContent(
                targetState = state,
                modifier = Modifier.fillMaxWidth(),
                contentKey = { phaseOf(it) },
                transitionSpec = {
                    (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 18 }) togetherWith fadeOut(tween(120))
                },
                label = "update-hero",
            ) { current ->
                Hero(current, engine.installed, allowed)
            }
        }

        ActionArea(primary, secondary, shine = phase == Phase.AVAILABLE)
        if (shownNote != null) Note(shownNote, NovaColors.Yellow)

        // What changed in this release stays on screen while there is something to decide, and while a failure is fixed.
        val notesOffer: UpdateOffer? = when (state) {
            is UpdateState.Available -> state.offer
            is UpdateState.Ready -> state.offer
            is UpdateState.Failed -> state.offer
            else -> null
        }
        AnimatedContent(
            targetState = notesOffer,
            modifier = Modifier.fillMaxWidth(),
            contentKey = { it?.tag },
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(120)) },
            label = "update-notes",
        ) { offer ->
            if (offer != null) NotesCard(offer) else Spacer(Modifier.height(0.dp))
        }

        SectionLabel("Automatic checks")
        SwitchRow(
            title = "Check when the app opens",
            checked = settings.autoCheckUpdates,
            onChange = { on -> save { it.copy(autoCheckUpdates = on) } },
            subtitle = "At most twice a day. Only github.com is contacted; it sees your IP address and the app and Android versions.",
        )
        SwitchRow(
            title = "Include pre-releases",
            checked = includePre,
            onChange = { on -> save { it.copy(includePreReleases = on) } },
            subtitle = "Also offer test versions. They can be less stable.",
        )
        if (AppVersion.parse(BuildConfig.VERSION_NAME)?.isPreRelease == true) {
            Note("You are using a test version, so newer test versions are always offered, whatever this switch says.")
        }

        SectionLabel("This app")
        InfoRow("Installed version", "${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        InfoRow("Updates come from", "github.com/${UpdateSource.REPO}", mono = true)
        InfoRow("Last checked", if (lastChecked <= 0L) "Not yet" else UpdateDates.ago(lastChecked, System.currentTimeMillis()))
        Note("Android asks you to confirm every install. Your settings stay when an update installs.")

        if (!preview.active) {
            SectionLabel("Preview")
            NavRow(
                title = "Preview the update screens",
                subtitle = "See every screen with sample data. Nothing is downloaded or installed.",
                onClick = { preview.start() },
            )
        }
        Gap(24)
    }
}

private fun primaryFor(
    state: UpdateState,
    allowed: Boolean,
    act: Actions,
    openInstallSettings: () -> Unit,
    openPage: (String?) -> Unit,
): PrimaryAction = when (state) {
    UpdateState.Idle, UpdateState.Checking -> PrimaryAction(true, "Checking…", ButtonTone.GREY, false, null) {}
    is UpdateState.UpToDate -> PrimaryAction(true, "No update available", ButtonTone.GREY, false, NovaIcon.CHECK) {}
    is UpdateState.Available -> PrimaryAction(true, "Install update", ButtonTone.CRIMSON, true, NovaIcon.DOWNLOAD, act.download)
    is UpdateState.Downloading -> PrimaryAction(false, "Downloading…", ButtonTone.GREY, false, null) {}
    is UpdateState.Verifying -> PrimaryAction(false, "Verifying…", ButtonTone.GREY, false, null) {}
    is UpdateState.Installing -> PrimaryAction(false, "Installing…", ButtonTone.GREY, false, null) {}
    is UpdateState.Ready -> if (allowed) {
        PrimaryAction(true, "Install now", ButtonTone.CRIMSON, true, NovaIcon.DOWNLOAD, act.install)
    } else {
        PrimaryAction(true, "Allow installs", ButtonTone.CRIMSON, true, NovaIcon.SHIELD, openInstallSettings)
    }
    is UpdateState.Failed -> when (state.problem) {
        UpdateProblem.INSTALL_BLOCKED ->
            PrimaryAction(true, "Allow installs", ButtonTone.CRIMSON, true, NovaIcon.SHIELD, openInstallSettings)
        UpdateProblem.SIGNATURE, UpdateProblem.NOT_THIS_APP, UpdateProblem.OLDER_BUILD ->
            PrimaryAction(true, "Open the release page", ButtonTone.CRIMSON, true, null) { openPage(state.offer?.pageUrl) }
        else -> PrimaryAction(true, "Try again", ButtonTone.CRIMSON, true, NovaIcon.RESET, act.retry)
    }
}

private fun secondaryFor(
    state: UpdateState,
    act: Actions,
    openPage: (String?) -> Unit,
    openAppInfo: () -> Unit,
): SecondaryAction = when (state) {
    UpdateState.Idle, UpdateState.Checking -> SecondaryAction(false, "Check again") {}
    is UpdateState.UpToDate -> SecondaryAction(true, "Check again", act.check)
    is UpdateState.Available -> SecondaryAction(true, "View on GitHub") { openPage(state.offer.pageUrl) }
    is UpdateState.Downloading -> SecondaryAction(true, "Cancel", act.cancel)
    is UpdateState.Verifying -> SecondaryAction(true, "Cancel", act.cancel)
    is UpdateState.Installing ->
        if (state.waitingForYou) SecondaryAction(true, "Show the Android prompt", act.reopen) else SecondaryAction(false, "Show the Android prompt") {}
    is UpdateState.Ready -> SecondaryAction(false, "View on GitHub") {}
    is UpdateState.Failed ->
        if (state.problem == UpdateProblem.SIGNATURE) {
            SecondaryAction(true, "Open app info", openAppInfo)
        } else {
            SecondaryAction(true, "View on GitHub") { openPage(state.offer?.pageUrl) }
        }
}

// -------------------------------------------------------------------------------------------------
// Buttons
// -------------------------------------------------------------------------------------------------

/**
 * The one main button of the page. It is grey and cannot be pressed while there is nothing to install, and turns
 * crimson when there is, so the state is readable before anything is tapped.
 */
@Composable
private fun ActionArea(primary: PrimaryAction, secondary: SecondaryAction, shine: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        AnimatedVisibility(
            visible = primary.visible,
            enter = fadeIn(tween(240)) + expandVertically(tween(280)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(220)),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                StateButton(primary.text, primary.tone, primary.enabled, primary.icon, shine, primary.onClick)
            }
        }
        AnimatedVisibility(
            visible = secondary.visible,
            enter = fadeIn(tween(240)) + expandVertically(tween(280)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(220)),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                AnimatedContent(
                    targetState = secondary.text,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    label = "update-secondary",
                ) { text ->
                    AppButton(text, secondary.onClick, Modifier.fillMaxWidth(), ButtonKind.GHOST, height = 46.dp)
                }
            }
        }
    }
}

@Composable
private fun StateButton(
    text: String,
    tone: ButtonTone,
    enabled: Boolean,
    icon: NovaIcon?,
    shine: Boolean,
    onClick: () -> Unit,
) {
    val calm = rememberCalmMotion()
    val background by animateColorAsState(
        targetValue = if (tone == ButtonTone.CRIMSON) NovaColors.Crimson else NovaColors.Surface3,
        animationSpec = tween(380),
        label = "update-button-bg",
    )
    val foreground by animateColorAsState(
        targetValue = if (tone == ButtonTone.CRIMSON) Color.White else NovaColors.Text4,
        animationSpec = tween(380),
        label = "update-button-fg",
    )
    // A band of light crosses the button now and then while there is an update to install. It stops for good otherwise.
    val showShine = shine && enabled && !calm
    val sweep: State<Float>? = if (showShine) {
        rememberInfiniteTransition(label = "update-shine").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing)),
            label = "update-shine-position",
        )
    } else {
        null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(enabled = enabled, label = text, onClick = onClick)
            .height(54.dp)
            .clip(CircleShape)
            .background(background)
            .drawWithContent {
                drawContent()
                val progress = ((sweep?.value ?: 0f) * 1.7f).coerceAtMost(1f)
                if (progress > 0.001f && progress < 0.999f) {
                    val width = this.size.width
                    val x = -0.3f * width + progress * 1.6f * width
                    drawRect(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                            startX = x - 0.18f * width,
                            endX = x + 0.18f * width,
                        ),
                    )
                }
            }
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            NovaIconView(icon, foreground, size = 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        NText(text, style = NovaType.Button, color = foreground, maxLines = 1)
    }
}

// -------------------------------------------------------------------------------------------------
// One picture per phase
// -------------------------------------------------------------------------------------------------

@Composable
private fun Hero(state: UpdateState, installed: AppVersion, allowed: Boolean) {
    when (state) {
        UpdateState.Idle, UpdateState.Checking -> CheckingHero()
        is UpdateState.UpToDate -> UpToDateHero(installed, state.latest, state.checkedAt)
        is UpdateState.Available -> AvailableHero(installed, state.offer)
        is UpdateState.Downloading -> DownloadHero(state)
        is UpdateState.Verifying -> WaitHero(
            icon = NovaIcon.SHIELD,
            title = "Verifying the file",
            subtitle = "Making sure it is complete and made for NOVA PILL.",
            step = 1,
        )
        is UpdateState.Ready -> ReadyHero(allowed)
        is UpdateState.Installing -> WaitHero(
            icon = NovaIcon.PILL,
            title = "Installing",
            subtitle = if (state.waitingForYou) "Confirm in the Android dialog to finish." else "Handing the update to Android.",
            step = 2,
        )
        is UpdateState.Failed -> FailedHero(state)
    }
}

@Composable
private fun TitleBlock(title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        NText(title, style = NovaType.Headline, align = TextAlign.Center)
        if (subtitle != null) {
            Gap(8)
            NText(subtitle, style = NovaType.Body, color = NovaColors.Text3, align = TextAlign.Center)
        }
    }
}

@Composable
private fun CheckingHero() {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OrbitLoader(diameter = 132.dp)
        Gap(18)
        TitleBlock("Looking for updates", "Asking GitHub for the newest release.")
    }
}

@Composable
private fun UpToDateHero(installed: AppVersion, latest: String?, checkedAt: Long) {
    val newer = latest?.let { AppVersion.parse(it) }?.let { installed > it } == true
    val checked = remember(checkedAt) { UpdateDates.ago(checkedAt, System.currentTimeMillis()) }
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        DrawnBadge(NovaIcon.CHECK, GameColors.Good)
        Gap(18)
        TitleBlock(
            title = "NOVA PILL is up to date",
            subtitle = when {
                latest == null -> "No release has been published yet. A newer one will show up here."
                newer -> "This build, $installed, is newer than the latest release, $latest."
                else -> "You have the newest release, $installed."
            },
        )
        Gap(8)
        NText("Checked $checked", style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
    }
}

@Composable
private fun AvailableHero(installed: AppVersion, offer: UpdateOffer) {
    val pop = remember(offer.tag) { Animatable(0f) }
    LaunchedEffect(offer.tag) { pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 220f)) }
    val release = offer.title.takeIf { it.isNotBlank() && !it.equals(offer.tag, ignoreCase = true) }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VersionPill("Installed", installed.toString(), highlight = false)
            Spacer(Modifier.width(10.dp))
            NovaIconView(NovaIcon.CHEVRON_RIGHT, NovaColors.Text4, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            VersionPill(
                caption = "New",
                version = offer.version.toString(),
                highlight = true,
                modifier = Modifier.graphicsLayer {
                    val level = pop.value
                    scaleX = 0.8f + 0.2f * level
                    scaleY = 0.8f + 0.2f * level
                    alpha = level.coerceIn(0f, 1f)
                },
            )
        }
        Gap(20)
        TitleBlock(
            title = if (offer.version.isPreRelease) "A test version is available" else "A new version is available",
            subtitle = release ?: "Version ${offer.version} is ready to download.",
        )
        Gap(14)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoChip(StorageFormat.bytes(offer.sizeBytes), NovaIcon.DOWNLOAD)
            val date = UpdateDates.release(offer.publishedAt)
            if (date != null) InfoChip(date)
            if (offer.version.isPreRelease) {
                InfoChip("Pre-release", tint = NovaColors.Yellow, fill = NovaColors.Yellow.copy(alpha = 0.14f))
            }
        }
        Gap(8)
    }
}

@Composable
private fun VersionPill(caption: String, version: String, highlight: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (highlight) NovaColors.Crimson.copy(alpha = 0.14f) else NovaColors.Surface3)
            .border(1.dp, if (highlight) NovaColors.Crimson.copy(alpha = 0.55f) else NovaColors.Hairline, shape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NText(caption, style = NovaType.Caption, color = if (highlight) NovaColors.Crimson else NovaColors.Text3)
        NText(
            version,
            style = NovaType.NumberBig.copy(fontSize = 24.sp, lineHeight = 28.sp),
            color = if (highlight) Color.White else NovaColors.Text2,
            maxLines = 1,
        )
    }
}

@Composable
private fun InfoChip(
    text: String,
    icon: NovaIcon? = null,
    tint: Color = NovaColors.Text2,
    fill: Color = NovaColors.Surface3,
) {
    Row(
        Modifier.clip(CircleShape).background(fill).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            NovaIconView(icon, tint, size = 14.dp)
            Spacer(Modifier.width(6.dp))
        }
        NText(text, style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 16.sp), color = tint, maxLines = 1)
    }
}

@Composable
private fun DownloadHero(state: UpdateState.Downloading) {
    val fraction = TransferMath.fraction(state.done, state.total)
    val remaining = state.total - state.done
    val speed = TransferMath.speedText(state.bytesPerSecond)
    val eta = TransferMath.etaText(TransferMath.etaSeconds(remaining, state.bytesPerSecond))
    val rate = listOfNotNull(speed.takeIf { it.isNotEmpty() }, eta).joinToString(", ")
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        UpdateRing(fraction = fraction, ringSize = 184.dp) { shown ->
            if (fraction != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    NText(
                        "${Math.round(shown * 100f)}",
                        style = NovaType.NumberBig.copy(fontSize = 44.sp, lineHeight = 46.sp),
                        maxLines = 1,
                    )
                    NText(
                        "%",
                        Modifier.padding(start = 2.dp, bottom = 7.dp),
                        NovaType.NumberMid.copy(fontSize = 18.sp, lineHeight = 20.sp),
                        color = NovaColors.Text3,
                    )
                }
            } else {
                NovaIconView(NovaIcon.DOWNLOAD, NovaColors.Crimson, size = 40.dp)
            }
        }
        Gap(4)
        NText("Downloading ${state.offer.version}", style = NovaType.Title)
        Gap(6)
        NText(TransferMath.progressText(state.done, state.total), style = NovaType.NumberMid, maxLines = 1)
        if (rate.isNotEmpty()) {
            NText(rate, Modifier.padding(top = 2.dp), NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp), maxLines = 1)
        }
        Gap(22)
        Stepper(0)
        Gap(8)
    }
}

@Composable
private fun WaitHero(icon: NovaIcon, title: String, subtitle: String, step: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        UpdateRing(fraction = null, ringSize = 176.dp) { _ ->
            NovaIconView(icon, NovaColors.Crimson, size = 40.dp)
        }
        Gap(6)
        TitleBlock(title, subtitle)
        Gap(22)
        Stepper(step)
        Gap(8)
    }
}

@Composable
private fun ReadyHero(allowed: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        DrawnBadge(NovaIcon.CHECK, GameColors.Good)
        Gap(18)
        TitleBlock(
            title = "Ready to install",
            subtitle = if (allowed) {
                "The file is downloaded and verified. Android asks you to confirm before it replaces NOVA PILL."
            } else {
                "The file is downloaded and verified. Android needs your permission, once, before NOVA PILL can install it."
            },
        )
    }
}

@Composable
private fun FailedHero(failed: UpdateState.Failed) {
    val hard = failed.problem in HardProblems
    val tint = if (hard) NovaColors.Danger else NovaColors.Yellow
    val detail = failed.detail
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        DrawnBadge(if (hard) NovaIcon.CLOSE else NovaIcon.INFO, tint)
        Gap(18)
        TitleBlock(failed.problem.title, failed.problem.hint)
        if (!detail.isNullOrBlank()) {
            Gap(8)
            NText(detail, Modifier.padding(horizontal = 28.dp), NovaType.Mono, color = NovaColors.Text4, align = TextAlign.Center)
        }
    }
}

/** A ring that draws itself, then its mark pops in. Used where a phase ends with a clear verdict. */
@Composable
private fun DrawnBadge(icon: NovaIcon, tint: Color, size: Dp = 104.dp) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(760, easing = FastOutSlowInEasing)) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.045f
            val corner = Offset(stroke, stroke)
            val box = Size(this.size.width - stroke * 2f, this.size.height - stroke * 2f)
            drawCircle(tint.copy(alpha = 0.12f * progress.value), radius = this.size.minDimension / 2f)
            drawArc(tint, -90f, 360f * progress.value, false, corner, box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Box(
            Modifier.graphicsLayer {
                val pop = ((progress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                scaleX = 0.6f + 0.4f * pop
                scaleY = 0.6f + 0.4f * pop
                alpha = pop
            },
        ) {
            NovaIconView(icon, tint, size = size * 0.42f)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// The loading screen: a ring that fills as the file arrives, and the three steps it goes through
// -------------------------------------------------------------------------------------------------

/**
 * A ring for waiting. With a [fraction] it fills from the top and ends in a bright head; without one a short arc
 * circles. [content] draws in the middle and receives the fraction as it is shown, after easing.
 */
@Composable
private fun UpdateRing(
    fraction: Float?,
    ringSize: Dp,
    content: @Composable ColumnScope.(Float) -> Unit,
) {
    val calm = rememberCalmMotion()
    val spin = rememberInfiniteTransition(label = "update-ring")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "update-ring-angle",
    )
    val shown by animateFloatAsState(fraction ?: 0f, tween(260, easing = LinearEasing), label = "update-ring-fraction")
    // The light behind the ring grows with the download.
    Box(
        Modifier
            .size(ringSize + 48.dp)
            .softGlow(NovaColors.Crimson, alpha = 0.07f + 0.12f * shown, anchorX = 0.5f, anchorY = 0.5f, reach = 0.5f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(ringSize)) {
            val stroke = this.size.minDimension * 0.07f
            val pad = stroke * 1.4f
            val corner = Offset(pad, pad)
            val span = Size(this.size.width - pad * 2f, this.size.height - pad * 2f)
            drawArc(GameColors.Track, 0f, 360f, false, corner, span, style = Stroke(stroke))
            if (fraction != null) {
                val sweep = 360f * shown.coerceIn(0f, 1f)
                if (sweep > 0.4f) {
                    val stop = (sweep / 360f).coerceIn(0.02f, 1f)
                    rotate(-90f, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                0f to NovaColors.CrimsonDeep,
                                stop to NovaColors.Crimson,
                                1f to NovaColors.Crimson,
                                center = center,
                            ),
                            startAngle = 0f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = corner,
                            size = span,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                    val radius = span.width / 2f
                    val theta = Math.toRadians((sweep - 90f).toDouble())
                    val head = Offset(center.x + radius * cos(theta).toFloat(), center.y + radius * sin(theta).toFloat())
                    drawCircle(NovaColors.Crimson.copy(alpha = 0.28f), radius = stroke * 1.25f, center = head)
                    drawCircle(Color.White, radius = stroke * 0.32f, center = head)
                }
            } else {
                val start = if (calm) 0f else angle
                drawArc(NovaColors.Crimson.copy(alpha = 0.22f), start, 100f, false, corner, span, style = Stroke(stroke * 2f, cap = StrokeCap.Round))
                drawArc(NovaColors.Crimson, start, 100f, false, corner, span, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content(shown) }
    }
}

/** Download, Verify, Install. These really are in order, so they are numbered by position, not by label. */
@Composable
private fun Stepper(active: Int) {
    val labels = listOf("Download", "Verify", "Install")
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { index, label ->
            StepNode(label, done = index < active, current = index == active)
            if (index != labels.lastIndex) {
                val lit by animateColorAsState(
                    targetValue = if (index < active) NovaColors.Crimson else NovaColors.Hairline,
                    animationSpec = tween(400),
                    label = "step-line",
                )
                Box(Modifier.weight(1f).padding(top = 10.dp).height(2.dp).background(lit))
            }
        }
    }
}

@Composable
private fun StepNode(label: String, done: Boolean, current: Boolean) {
    val fill by animateColorAsState(if (done) NovaColors.Crimson else Color.Transparent, tween(300), label = "step-fill")
    val edge by animateColorAsState(if (done || current) NovaColors.Crimson else NovaColors.Text4, tween(300), label = "step-edge")
    Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(fill)
                .border(1.6.dp, edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                NovaIconView(NovaIcon.CHECK, Color.White, size = 12.dp)
            } else if (current) {
                PulseDot()
            }
        }
        Gap(6)
        NText(
            label,
            style = NovaType.Caption.copy(fontSize = 12.sp),
            color = if (done || current) NovaColors.Text1 else NovaColors.Text3,
            maxLines = 1,
        )
    }
}

@Composable
private fun PulseDot() {
    val calm = rememberCalmMotion()
    val transition = rememberInfiniteTransition(label = "step-pulse")
    val level by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "step-pulse-level",
    )
    Box(
        Modifier
            .size(8.dp)
            .graphicsLayer { alpha = if (calm) 1f else level }
            .clip(CircleShape)
            .background(NovaColors.Crimson),
    )
}

// -------------------------------------------------------------------------------------------------
// What changed
// -------------------------------------------------------------------------------------------------

@Composable
private fun NotesCard(offer: UpdateOffer) {
    val blocks = remember(offer.tag, offer.notes) { ReleaseNotes.parse(offer.notes) }
    var expanded by rememberSaveable(offer.tag) { mutableStateOf(false) }
    val long = blocks.size > COLLAPSED_NOTE_BLOCKS
    val shown = if (expanded || !long) blocks else blocks.take(COLLAPSED_NOTE_BLOCKS)
    NovaCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Column(Modifier.animateContentSize(spring(dampingRatio = 0.9f, stiffness = 380f)).padding(18.dp)) {
            NText("What's new in ${offer.version}", style = NovaType.Title)
            Gap(10)
            if (shown.isEmpty()) {
                NText("This release has no notes. Its page on GitHub may say more.", style = NovaType.Body, color = NovaColors.Text3)
            } else {
                for (block in shown) NoteBlockView(block)
            }
            if (long) {
                Gap(6)
                AppButton(
                    text = if (expanded) "Show less" else "Show all ${blocks.size} lines",
                    onClick = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth(),
                    kind = ButtonKind.GHOST,
                    height = 42.dp,
                )
            }
        }
    }
}

@Composable
private fun NoteBlockView(block: NoteBlock) {
    when (block) {
        is NoteBlock.Heading -> NText(block.text, Modifier.padding(top = 10.dp, bottom = 4.dp), NovaType.BodyStrong)
        is NoteBlock.Bullet -> Row(Modifier.padding(vertical = 3.dp)) {
            Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(NovaColors.Crimson))
            Spacer(Modifier.width(12.dp))
            RichText(block.spans, Modifier.weight(1f))
        }
        is NoteBlock.Paragraph -> RichText(block.spans, Modifier.padding(vertical = 3.dp))
    }
}

/** Release notes keep bold and code. Everything else is plain text. */
@Composable
private fun RichText(spans: List<NoteSpan>, modifier: Modifier = Modifier) {
    val text = remember(spans) {
        buildAnnotatedString {
            for (span in spans) {
                val style = when {
                    span.code -> SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, background = Color(0x24FFFFFF), color = NovaColors.Text1)
                    span.bold -> SpanStyle(fontWeight = FontWeight.SemiBold, color = NovaColors.Text1)
                    else -> SpanStyle()
                }
                withStyle(style) { append(span.text) }
            }
        }
    }
    BasicText(text, modifier, style = NovaType.Body)
}

// -------------------------------------------------------------------------------------------------
// Dashboard and Settings banner
// -------------------------------------------------------------------------------------------------

/** A card that shows only while the last check found a newer version. Tapping it opens the Updates page. */
@Composable
internal fun UpdateBanner(onOpen: () -> Unit) {
    val known by NovaGraph.updates.known.collectAsState()
    AnimatedContent(
        targetState = known,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            (fadeIn(tween(300)) + slideInVertically(tween(300)) { -it / 6 }) togetherWith fadeOut(tween(140))
        },
        label = "update-banner",
    ) { version ->
        if (version != null) BannerRow(version, onOpen) else Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun BannerRow(version: String, onOpen: () -> Unit) {
    val calm = rememberCalmMotion()
    val halo = rememberInfiniteTransition(label = "banner-halo")
    val wave by halo.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing)),
        label = "banner-wave",
    )
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .pressable(label = "Update available. NOVA PILL $version", pressedScale = 0.985f, onClick = onOpen)
            .clip(shape)
            .background(NovaColors.Crimson.copy(alpha = 0.12f))
            .border(1.dp, NovaColors.Crimson.copy(alpha = 0.45f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                if (!calm) {
                    drawCircle(
                        NovaColors.Crimson.copy(alpha = 0.35f * (1f - wave)),
                        radius = this.size.minDimension / 2f * (1f + 0.45f * wave),
                    )
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(NovaColors.Crimson), contentAlignment = Alignment.Center) {
                NovaIconView(NovaIcon.DOWNLOAD, Color.White, size = 20.dp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            NText("Update available", style = NovaType.BodyStrong)
            NText(
                "NOVA PILL $version is ready to download",
                Modifier.padding(top = 2.dp),
                NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp),
            )
        }
        Spacer(Modifier.width(8.dp))
        NovaIconView(NovaIcon.CHEVRON_RIGHT, NovaColors.Text3, size = 18.dp)
    }
}

// -------------------------------------------------------------------------------------------------
// Preview with sample data
// -------------------------------------------------------------------------------------------------

private const val SAMPLE_NOTES = """## What's new
- **A new feature** with a short line about what it does.
- A second change, written the way a release lists it.

## Fixes
- A fix looks like this, with `code` in its own style."""

private val SampleOffer = UpdateOffer(
    version = AppVersion.parse("3.1.0") ?: AppVersion.ZERO,
    tag = "v3.1.0",
    title = "Sample release",
    notes = SAMPLE_NOTES,
    publishedAt = "2026-12-04T09:00:00Z",
    pageUrl = UpdateSource.RELEASES_PAGE,
    asset = ReleaseAsset("NOVA-PILL-3.1.0.apk", 24_600_000L, "${UpdateSource.RELEASES_PAGE}/download/v3.1.0/NOVA-PILL-3.1.0.apk", null),
)

private enum class PreviewStep(val label: String) {
    CHECKING("Checking"),
    UP_TO_DATE("Up to date"),
    AVAILABLE("New version"),
    DOWNLOADING("Downloading"),
    VERIFYING("Verifying"),
    READY("Ready"),
    INSTALLING("Installing"),
    OFFLINE("No connection"),
    OTHER_KEY("Other key"),
}

/**
 * Plays the update screens with a made-up release, so the whole flow can be seen before a real update exists.
 * It never touches the network, the installer or the real state.
 */
private class PreviewDriver(private val scope: CoroutineScope, private val installed: AppVersion) {
    var active by mutableStateOf(false)
        private set

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    private var job: Job? = null

    fun start() {
        active = true
        show(PreviewStep.AVAILABLE)
    }

    fun exit() {
        job?.cancel()
        job = null
        active = false
    }

    fun isShowing(step: PreviewStep): Boolean {
        val s = state
        return when (step) {
            PreviewStep.CHECKING -> s is UpdateState.Checking
            PreviewStep.UP_TO_DATE -> s is UpdateState.UpToDate
            PreviewStep.AVAILABLE -> s is UpdateState.Available
            PreviewStep.DOWNLOADING -> s is UpdateState.Downloading
            PreviewStep.VERIFYING -> s is UpdateState.Verifying
            PreviewStep.READY -> s is UpdateState.Ready
            PreviewStep.INSTALLING -> s is UpdateState.Installing
            PreviewStep.OFFLINE -> s is UpdateState.Failed && s.problem == UpdateProblem.OFFLINE
            PreviewStep.OTHER_KEY -> s is UpdateState.Failed && s.problem == UpdateProblem.SIGNATURE
        }
    }

    fun show(step: PreviewStep) {
        job?.cancel()
        val now = System.currentTimeMillis()
        when (step) {
            PreviewStep.CHECKING -> state = UpdateState.Checking
            PreviewStep.UP_TO_DATE -> state = UpdateState.UpToDate(installed.toString(), now)
            PreviewStep.AVAILABLE -> state = UpdateState.Available(SampleOffer, now)
            PreviewStep.DOWNLOADING -> download(loop = true)
            PreviewStep.VERIFYING -> state = UpdateState.Verifying(SampleOffer)
            PreviewStep.READY -> state = UpdateState.Ready(SampleOffer)
            PreviewStep.INSTALLING -> state = UpdateState.Installing(SampleOffer, waitingForYou = true)
            PreviewStep.OFFLINE -> state = UpdateState.Failed(UpdateProblem.OFFLINE, SampleOffer, UpdateStage.DOWNLOAD, null)
            PreviewStep.OTHER_KEY -> state = UpdateState.Failed(UpdateProblem.SIGNATURE, SampleOffer, UpdateStage.DOWNLOAD, null)
        }
    }

    fun download(loop: Boolean = false) {
        job?.cancel()
        job = scope.launch {
            val total = SampleOffer.sizeBytes
            val chunk = total / 80L
            val speed = chunk / 0.08
            do {
                var done = 0L
                state = UpdateState.Downloading(SampleOffer, 0L, total, 0.0)
                while (done < total) {
                    delay(80L)
                    done = minOf(total, done + chunk)
                    state = UpdateState.Downloading(SampleOffer, done, total, speed)
                }
                if (loop) delay(900L)
            } while (loop)
            state = UpdateState.Verifying(SampleOffer)
            delay(1400L)
            state = UpdateState.Installing(SampleOffer, waitingForYou = true)
        }
    }

    fun check() {
        job?.cancel()
        job = scope.launch {
            state = UpdateState.Checking
            delay(1200L)
            state = UpdateState.UpToDate(installed.toString(), System.currentTimeMillis())
        }
    }

    fun cancel() {
        job?.cancel()
        state = UpdateState.Available(SampleOffer, System.currentTimeMillis())
    }

    fun install() {
        job?.cancel()
        state = UpdateState.Installing(SampleOffer, waitingForYou = true)
    }

    fun retry() {
        job?.cancel()
        state = UpdateState.Available(SampleOffer, System.currentTimeMillis())
    }
}

@Composable
private fun PreviewBar(preview: PreviewDriver) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(shape)
            .background(NovaColors.Yellow.copy(alpha = 0.10f))
            .border(1.dp, NovaColors.Yellow.copy(alpha = 0.35f), shape)
            .padding(14.dp),
    ) {
        NText(
            "Preview with sample data. Nothing is downloaded or installed.",
            style = NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = NovaColors.Yellow,
        )
        Gap(10)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (step in PreviewStep.entries) {
                PreviewChip(step.label, preview.isShowing(step)) { preview.show(step) }
            }
        }
        Gap(12)
        AppButton("Leave preview", { preview.exit() }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, height = 44.dp)
    }
}

@Composable
private fun PreviewChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) NovaColors.Yellow else Color(0x24FFFFFF), tween(200), label = "preview-chip")
    Box(
        Modifier
            .pressable(label = text, pressedScale = 0.96f, onClick = onClick)
            .clip(CircleShape)
            .background(fill)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        NText(
            text,
            style = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 16.sp),
            color = if (selected) Color.Black else NovaColors.Text2,
            maxLines = 1,
        )
    }
}
