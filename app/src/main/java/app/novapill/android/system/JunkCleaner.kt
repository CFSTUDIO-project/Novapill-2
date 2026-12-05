package app.novapill.android.system

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import app.novapill.android.core.AppCache
import app.novapill.android.core.CleanReport
import app.novapill.android.core.JunkFound
import app.novapill.android.core.JunkKind
import app.novapill.android.core.JunkMath
import app.novapill.android.core.JunkRules
import app.novapill.android.core.ShellCommands
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which part of the look is running, for the progress text. */
enum class ScanStep { APPS, FILES }

/** What a look found. [caches] is null when Usage access is off; [filesLooked] is false when All files access is off. */
data class JunkResult(
    val files: List<JunkFound>,
    val caches: List<AppCache>?,
    val filesLooked: Boolean,
    val complete: Boolean,
    val total: Long,
    val free: Long,
) {
    val cacheTotal: Long get() = caches?.let { JunkMath.cacheTotal(it) } ?: 0L
}

sealed interface JunkState {
    data object Idle : JunkState
    data class Scanning(val step: ScanStep, val checked: Int) : JunkState
    data class Ready(val result: JunkResult) : JunkState
    data class Cleaning(val result: JunkResult) : JunkState

    /** [freeNow] is the free space read from Android after the cleaning, or -1 when it could not be read. */
    data class Done(val result: JunkResult, val report: CleanReport, val freeNow: Long) : JunkState
}

/**
 * Looks for junk and clears it. Every number it reports is read from Android: sizes from the storage statistics and
 * the files themselves, "freed" from the free space before and after. Clearing other apps' caches goes through Shizuku
 * (`pm trim-caches`, Android's own cache cleaning); files are deleted one by one and only after the rule that found them
 * has been checked again.
 */
class JunkCleaner(
    private val context: Context,
    private val shell: ShizukuShell,
    private val scanner: JunkScanner,
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
) {
    private val _state = MutableStateFlow<JunkState>(JunkState.Idle)
    val state: StateFlow<JunkState> = _state.asStateFlow()

    private var job: Job? = null
    private var paths: Map<JunkKind, List<String>> = emptyMap()
    private val busy = AtomicBoolean(false)

    /** True while a cleaning is running, from the page or from the Quick panel tile. */
    val cleaning: Boolean get() = busy.get()

    fun scan() {
        if (busy.get() || job?.isActive == true) return
        job = scope.launch {
            _state.value = JunkState.Scanning(ScanStep.APPS, 0)
            val caches = scanner.appCaches()
            _state.value = JunkState.Scanning(ScanStep.FILES, 0)
            val files = if (scanner.filesAccess()) {
                scanner.scanFiles { n -> _state.value = JunkState.Scanning(ScanStep.FILES, n) }
            } else {
                null
            }
            paths = files?.paths ?: emptyMap()
            val size = scanner.storage()
            _state.value = JunkState.Ready(
                JunkResult(
                    files = files?.found ?: emptyList(),
                    caches = caches,
                    filesLooked = files != null,
                    complete = files?.complete ?: true,
                    total = size?.total ?: -1L,
                    free = size?.free ?: -1L,
                ),
            )
        }
    }

    /** Stops a look that is running and goes back to the start. Does nothing during a cleaning. */
    fun cancelScan() {
        if (_state.value !is JunkState.Scanning) return
        job?.cancel()
        _state.value = JunkState.Idle
    }

    /** Forgets the last look. A cleaning that is running is left alone. */
    fun reset() {
        if (busy.get()) return
        job?.cancel()
        paths = emptyMap()
        _state.value = JunkState.Idle
    }

    /** Cleans what was found: the chosen kinds of file and, when [includeCaches] is true, the caches of other apps. */
    fun clean(kinds: Set<JunkKind>, includeCaches: Boolean) {
        val ready = _state.value as? JunkState.Ready ?: return
        if (!busy.compareAndSet(false, true)) return
        _state.value = JunkState.Cleaning(ready.result)
        job = scope.launch {
            try {
                var cacheFreed: Long? = null
                var cacheNote: String? = null
                if (includeCaches) {
                    val outcome = trimCaches(ready.result.cacheTotal)
                    cacheFreed = outcome.freed
                    cacheNote = outcome.note
                }
                val removed = deleteFiles(kinds)
                val report = CleanReport(cacheFreed, cacheNote, removed.deleted, removed.bytes, removed.failed)
                _state.value = JunkState.Done(ready.result, report, scanner.freeBytes())
            } finally {
                busy.set(false)
            }
        }
    }

    /** One tap from the Quick panel: clear the caches of other apps and say what was freed. */
    suspend fun quickCache(): CleanReport {
        if (!busy.compareAndSet(false, true)) return CleanReport.notRun("Already cleaning")
        try {
            val known = scanner.appCaches()?.let { JunkMath.cacheTotal(it) } ?: 0L
            val outcome = trimCaches(known)
            return CleanReport(outcome.freed, outcome.note, 0, 0L, 0)
        } finally {
            busy.set(false)
        }
    }

    private class TrimOutcome(val freed: Long?, val note: String?)

    private suspend fun trimCaches(knownCache: Long): TrimOutcome {
        if (!shell.ready()) return TrimOutcome(null, "Clearing app caches needs Shizuku")
        val before = scanner.freeBytes()
        if (before < 0L) return TrimOutcome(null, "Android did not report the free space")
        val result = shell.exec(ShellCommands.trimCaches(JunkMath.trimTarget(before, knownCache)), TRIM_TIMEOUT_MS)
        // Android updates its storage numbers a moment after the files are gone.
        delay(SETTLE_MS)
        val after = scanner.freeBytes()
        val freed = if (after < 0L) 0L else JunkMath.freed(before, after)
        val note = when {
            result.unavailable || result.timedOut -> result.reason
            freed < JunkMath.MEANINGFUL_BYTES && !result.ok -> result.reason ?: "Android could not clear more"
            else -> null
        }
        return TrimOutcome(freed, note)
    }

    private class RemovedFiles(val deleted: Int, val bytes: Long, val failed: Int)

    private suspend fun deleteFiles(kinds: Set<JunkKind>): RemovedFiles = withContext(Dispatchers.IO) {
        val none = RemovedFiles(0, 0L, 0)
        if (kinds.isEmpty() || !scanner.filesAccess()) return@withContext none
        val root = try {
            Environment.getExternalStorageDirectory().canonicalPath
        } catch (e: IOException) {
            diagnostics.error("cleaner", e)
            return@withContext none
        }
        var deleted = 0
        var bytes = 0L
        var failed = 0
        val touched = ArrayList<String>()
        for (kind in kinds) {
            for (path in paths[kind].orEmpty()) {
                ensureActive()
                val file = File(path)
                // Gone already (an app cleaned it first): nothing to delete and nothing that failed.
                if (!file.exists()) continue
                val canonical = try {
                    file.canonicalPath
                } catch (_: IOException) {
                    failed++
                    continue
                }
                if (!file.isFile || !JunkRules.mayDelete(root, canonical, kind)) {
                    failed++
                    continue
                }
                val size = file.length()
                if (file.delete()) {
                    deleted++
                    bytes += size
                    if (kind.needsConfirm) touched.add(path)
                } else {
                    failed++
                }
            }
        }
        refreshMedia(touched)
        RemovedFiles(deleted, bytes, failed)
    }

    /** Tells Android's media index that these files are gone, so galleries do not keep a broken entry for them. */
    private fun refreshMedia(deleted: List<String>) {
        if (deleted.isEmpty()) return
        try {
            MediaScannerConnection.scanFile(context, deleted.take(MEDIA_REFRESH_LIMIT).toTypedArray(), null, null)
        } catch (e: RuntimeException) {
            diagnostics.error("cleaner", e)
        }
    }

    private companion object {
        const val TRIM_TIMEOUT_MS = 90_000L
        const val SETTLE_MS = 700L
        const val MEDIA_REFRESH_LIMIT = 500
    }
}
