package app.novapill.android.system

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import app.novapill.android.core.AppCache
import app.novapill.android.core.JunkFound
import app.novapill.android.core.JunkKind
import app.novapill.android.core.JunkRules
import app.novapill.android.perm.Permissions
import app.novapill.android.util.AppInfoCache
import app.novapill.android.util.Diagnostics
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.EnumMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The size of the phone's storage right now, read from Android. */
class StorageSize(val total: Long, val free: Long)

/**
 * What one look at shared storage found. [paths] stays inside the cleaner: it is the list a delete walks through.
 * [complete] is false when the look stopped early (time or size limit), so the numbers are a floor, not the whole.
 */
class FileScan(
    val found: List<JunkFound>,
    val paths: Map<JunkKind, List<String>>,
    val checked: Int,
    val complete: Boolean,
)

/**
 * Reads the phone and never changes it: how much cache each app holds (Android's own numbers) and which files in shared
 * storage are junk by [JunkRules]. Needs Usage access for the first and All files access for the second.
 */
class JunkScanner(
    private val context: Context,
    private val appInfo: AppInfoCache,
    private val diagnostics: Diagnostics,
) {
    fun storage(): StorageSize? = try {
        val fs = StatFs(Environment.getDataDirectory().path)
        StorageSize(fs.totalBytes, fs.availableBytes)
    } catch (e: IllegalArgumentException) {
        diagnostics.error("cleaner", e)
        null
    }

    fun freeBytes(): Long = storage()?.free ?: -1L

    fun usageAccess(): Boolean = Permissions.usageAccess(context)

    fun filesAccess(): Boolean = Permissions.allFilesAccess()

    /** The cache of each app that has a launcher icon, from Android's storage statistics. Null when Usage access is off. */
    suspend fun appCaches(): List<AppCache>? = withContext(Dispatchers.IO) {
        if (!usageAccess()) return@withContext null
        val stats = context.getSystemService(StorageStatsManager::class.java) ?: return@withContext null
        val user = Process.myUserHandle()
        val out = ArrayList<AppCache>()
        for (app in appInfo.listLaunchable()) {
            ensureActive()
            val bytes = try {
                stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, app.packageName, user).cacheBytes
            } catch (_: PackageManager.NameNotFoundException) {
                continue
            } catch (_: IOException) {
                continue
            } catch (e: SecurityException) {
                // Usage access was switched off while the look was running.
                diagnostics.error("cleaner", e)
                return@withContext null
            }
            if (bytes > 0L) out.add(AppCache(app.packageName, app.label, bytes))
        }
        out
    }

    /**
     * Walks shared storage once, without entering Android/ or following links, and counts what [JunkRules] calls junk.
     * [onProgress] gets the number of entries looked at so far, from a background thread.
     */
    suspend fun scanFiles(onProgress: (Int) -> Unit): FileScan = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory()
        val counts = EnumMap<JunkKind, Int>(JunkKind::class.java)
        val sizes = EnumMap<JunkKind, Long>(JunkKind::class.java)
        val paths = EnumMap<JunkKind, ArrayList<String>>(JunkKind::class.java)
        val pending = ArrayDeque<Walk>()
        pending.addLast(Walk(root, 0, false))
        var checked = 0
        var reported = 0
        var complete = true
        val deadline = SystemClock.elapsedRealtime() + BUDGET_MS
        while (pending.isNotEmpty()) {
            ensureActive()
            if (checked >= MAX_ENTRIES || SystemClock.elapsedRealtime() > deadline) {
                complete = false
                break
            }
            val walk = pending.removeLast()
            val children = try {
                walk.dir.listFiles()
            } catch (_: SecurityException) {
                null
            } ?: continue
            for (child in children) {
                checked++
                if (child.isDirectory) {
                    if (JunkRules.skipDirectory(child.name, walk.depth) || isLink(child)) continue
                    pending.addLast(Walk(child, walk.depth + 1, walk.thumbnails || JunkRules.isThumbnailDir(child.name)))
                    continue
                }
                val kind = JunkRules.classify(child.name, walk.thumbnails) ?: continue
                val list = paths.getOrPut(kind) { ArrayList() }
                if (list.size >= MAX_PER_KIND) {
                    complete = false
                    continue
                }
                list.add(child.path)
                counts[kind] = (counts[kind] ?: 0) + 1
                sizes[kind] = (sizes[kind] ?: 0L) + child.length()
            }
            if (checked - reported >= REPORT_EVERY) {
                reported = checked
                onProgress(checked)
            }
        }
        onProgress(checked)
        val found = JunkKind.entries.mapNotNull { kind ->
            val count = counts[kind] ?: 0
            if (count == 0) null else JunkFound(kind, count, sizes[kind] ?: 0L)
        }
        FileScan(found, paths, checked, complete)
    }

    /** A link is never followed: it could lead out of shared storage. When Android will not say, it counts as a link. */
    private fun isLink(file: File): Boolean = try {
        Files.isSymbolicLink(file.toPath())
    } catch (_: Exception) {
        true
    }

    private class Walk(val dir: File, val depth: Int, val thumbnails: Boolean)

    private companion object {
        const val BUDGET_MS = 45_000L
        const val MAX_ENTRIES = 600_000
        const val MAX_PER_KIND = 50_000
        const val REPORT_EVERY = 500
    }
}
