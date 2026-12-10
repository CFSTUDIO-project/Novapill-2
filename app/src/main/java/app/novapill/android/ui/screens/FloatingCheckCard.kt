package app.novapill.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.BuildConfig
import app.novapill.android.NovaGraph
import app.novapill.android.core.Assessment
import app.novapill.android.core.CheckRow
import app.novapill.android.core.DeviceFacts
import app.novapill.android.core.FloatingCompat
import app.novapill.android.core.Level
import app.novapill.android.core.ProbeResult
import app.novapill.android.core.Verdict
import app.novapill.android.core.VersionLine
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.Gap
import app.novapill.android.ui.components.Hairline
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.SectionLabel
import app.novapill.android.ui.components.StatusBadge
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The colour of a finding: green is fine, yellow is worth knowing, red is a problem, grey is only information. */
internal fun levelColor(level: Level): Color = when (level) {
    Level.GOOD -> NovaColors.Green
    Level.WARN -> NovaColors.Yellow
    Level.BAD -> NovaColors.Danger
    Level.INFO -> NovaColors.Text3
}

/**
 * Settings, Floating windows: tells whether this phone floats apps. It lists what the phone says about itself, which
 * Android versions carry floating windows, and runs a live test with a small window of NOVA PILL.
 */
@Composable
internal fun FloatingCheckSection(resumeTick: Int) {
    val context = LocalContext.current
    val probe by NovaGraph.floatingCheck.last.collectAsState()
    val running by NovaGraph.floatingCheck.running.collectAsState()
    var facts by remember { mutableStateOf<DeviceFacts?>(null) }
    val scope = NovaGraph.appScope

    // Read off the main thread: some of the readings go through Shizuku. Read again when the app comes back
    // to the front and when a test ends, so what is shown is what the phone says now.
    LaunchedEffect(resumeTick, running) {
        facts = withContext(Dispatchers.Default) { NovaGraph.floatingCheck.facts() }
    }

    SectionLabel("This phone")
    val read = facts
    if (read == null) {
        Note("Reading what this phone says about floating windows.")
        return
    }
    val assessment = FloatingCompat.assess(read, probe)

    VerdictHeader(assessment)
    assessment.rows.forEach { row ->
        Hairline()
        CheckLine(row)
    }
    FloatingCompat.ramWarning(read)?.let { Note(it, NovaColors.Yellow) }

    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        AppButton(
            text = when {
                running -> "Testing"
                probe == ProbeResult.NOT_RUN -> "Test floating windows"
                else -> "Test again"
            },
            onClick = { scope.launch { NovaGraph.floatingCheck.runProbe() } },
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.PRIMARY,
            enabled = !running,
            height = 48.dp,
        )
        Gap(10)
        AppButton(
            text = "Copy report",
            onClick = {
                val text = FloatingCompat.reportText(assessment, BuildConfig.VERSION_NAME)
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Floating check", text))
            },
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.SECONDARY,
            height = 48.dp,
        )
        Gap(10)
        NText(
            "The test opens a small window of NOVA PILL the way a floating app is opened, asks Android to move it and watches whether it follows. It closes by itself.",
            style = NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
        )
    }

    SectionLabel("Android versions")
    FloatingCompat.versionTable(read.sdk).forEachIndexed { index, line ->
        if (index > 0) Hairline()
        VersionRow(line)
    }
    Note("These are estimates from how Android is built. Phone makers change a lot, so the test above has the last word.")
}

@Composable
private fun VerdictHeader(a: Assessment) {
    val (text, color) = when (a.verdict) {
        Verdict.COMPATIBLE -> "Works" to NovaColors.Green
        Verdict.NOT_SURE -> "Not sure" to NovaColors.Yellow
        Verdict.NOT_COMPATIBLE -> "Not working" to NovaColors.Danger
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        StatusBadge(text, color)
        NText(a.headline, Modifier.padding(top = 10.dp), NovaType.BodyStrong)
        NText(a.detail, Modifier.padding(top = 4.dp), NovaType.Body, NovaColors.Text2)
    }
}

@Composable
private fun CheckLine(row: CheckRow) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        NText(row.label, style = NovaType.Caption)
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(levelColor(row.level)))
            NText(row.value, Modifier.padding(start = 8.dp), NovaType.BodyStrong)
        }
        row.note?.let {
            NText(it, Modifier.padding(top = 4.dp), NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp), NovaColors.Text3)
        }
    }
}

@Composable
private fun VersionRow(line: VersionLine) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NText(line.versions, Modifier.weight(1f), NovaType.BodyStrong)
            if (line.current) StatusBadge("This phone", NovaColors.Crimson)
            StatusBadge(line.support.label, levelColor(line.support.level))
        }
        NText(line.note, Modifier.padding(top = 4.dp), NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp), NovaColors.Text3)
    }
}
