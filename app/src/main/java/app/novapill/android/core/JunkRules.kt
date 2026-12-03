package app.novapill.android.core

import java.util.Locale

/**
 * What the cleaner looks for in shared storage. App caches are a separate source with their own row, because Android
 * clears those and not NOVA PILL. [onByDefault] is false for the kinds that can hold something the person may want.
 */
enum class JunkKind(val title: String, val about: String, val onByDefault: Boolean) {
    TEMP("Temporary files", "Left behind by apps, ending in .tmp or .temp.", true),
    LOG("Log files", "Text logs that apps left in your storage.", true),
    THUMBNAILS("Old thumbnails", "Picture previews that Android makes again when needed.", true),
    INSTALLERS("Installer files", "Setup files for apps, saved in your folders.", false),
    TRASH("Recently deleted", "Photos and videos deleted in the last 30 days.", false),
    ;

    /** True when cleaning it cannot be undone and the file may be something the person kept on purpose. */
    val needsConfirm: Boolean get() = this == INSTALLERS || this == TRASH
}

/** How many files of one [JunkKind] the scan found, and how much space they hold. */
data class JunkFound(val kind: JunkKind, val count: Int, val bytes: Long)

/** The cache one app holds, as Android reports it. */
data class AppCache(val packageName: String, val label: String, val bytes: Long)

/**
 * The rules that decide what counts as junk. Pure text rules, so the same rule that finds a file is the one that is
 * checked again right before it is deleted. Nothing here touches the disk.
 */
object JunkRules {
    const val THUMBNAIL_DIR = ".thumbnails"
    private const val TRASH_PREFIX = ".trashed-"
    private const val THUMBDATA_PREFIX = ".thumbdata"
    private const val PROTECTED_TOP = "Android"

    fun isThumbnailDir(name: String): Boolean = name.equals(THUMBNAIL_DIR, ignoreCase = true)

    /** Folders the walk never enters. [depth] 0 is the top of shared storage: Android/data and Android/obb belong to the apps. */
    fun skipDirectory(name: String, depth: Int): Boolean = depth == 0 && name.equals(PROTECTED_TOP, ignoreCase = true)

    /** The kind of junk a file is, or null when it is not junk. [inThumbnailDir] is true inside a `.thumbnails` folder. */
    fun classify(name: String, inThumbnailDir: Boolean): JunkKind? {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.startsWith(TRASH_PREFIX)) return JunkKind.TRASH
        if (inThumbnailDir) return JunkKind.THUMBNAILS
        if (lower.startsWith(THUMBDATA_PREFIX)) return JunkKind.THUMBNAILS
        val dot = lower.lastIndexOf('.')
        if (dot <= 0 || dot == lower.length - 1) return null
        return when (lower.substring(dot + 1)) {
            "tmp", "temp" -> JunkKind.TEMP
            "log" -> JunkKind.LOG
            "apk" -> JunkKind.INSTALLERS
            else -> null
        }
    }

    /** The same answer as [classify], worked out from a full path alone. Used right before a file is deleted. */
    fun kindOfPath(path: String): JunkKind? {
        val cut = path.lastIndexOf('/')
        if (cut < 0) return null
        val name = path.substring(cut + 1)
        if (name.isEmpty()) return null
        val inThumbnails = path.substring(0, cut).split('/').any { isThumbnailDir(it) }
        return classify(name, inThumbnails)
    }

    /**
     * True only for a file strictly below the top of shared storage and outside Android/. Both paths must already be
     * canonical, so a link that points elsewhere cannot get a file outside storage deleted.
     */
    fun isInsideRoot(root: String, path: String): Boolean {
        val base = root.trimEnd('/')
        if (base.isEmpty() || !path.startsWith("$base/")) return false
        val relative = path.substring(base.length + 1)
        if (relative.isEmpty()) return false
        return !relative.substringBefore('/').equals(PROTECTED_TOP, ignoreCase = true)
    }

    /** One last check before a delete: inside storage, and still the kind it was found as. */
    fun mayDelete(root: String, path: String, expected: JunkKind): Boolean =
        isInsideRoot(root, path) && kindOfPath(path) == expected
}

/** What one cleaning did, in numbers the person can check against the free space shown before and after. */
data class CleanReport(
    /** Bytes of free space gained by clearing app caches. Null when that part did not run. */
    val cacheFreed: Long?,
    /** Why the cache part did not run or did not finish, in a short sentence. Null when it did. */
    val cacheNote: String?,
    val filesDeleted: Int,
    val filesBytes: Long,
    val filesFailed: Int,
) {
    val totalBytes: Long get() = (cacheFreed ?: 0L) + filesBytes

    /** One short line for the island and the result screen. */
    fun headline(): String = when {
        totalBytes >= JunkMath.MEANINGFUL_BYTES -> "Freed " + StorageFormat.bytes(totalBytes)
        cacheNote != null && filesDeleted == 0 -> cacheNote
        filesDeleted > 0 -> "Removed $filesDeleted ${if (filesDeleted == 1) "file" else "files"}"
        else -> "Nothing to free"
    }

    /** What was done, one fact per line. */
    fun lines(): List<String> {
        val out = ArrayList<String>()
        val cache = cacheFreed
        if (cache != null && cache >= JunkMath.MEANINGFUL_BYTES) out.add("App caches: " + StorageFormat.bytes(cache))
        if (filesDeleted > 0) {
            out.add("$filesDeleted ${if (filesDeleted == 1) "file" else "files"}: " + StorageFormat.bytes(filesBytes))
        }
        if (filesFailed > 0) out.add("$filesFailed ${if (filesFailed == 1) "file" else "files"} could not be removed")
        val note = cacheNote
        if (note != null) out.add(note)
        return out
    }

    companion object {
        fun notRun(reason: String): CleanReport = CleanReport(null, reason, 0, 0L, 0)
    }
}

/** Sums and sizes for the cleaner screen. */
object JunkMath {
    /** Under this a change in free space is noise, not something that was freed. */
    const val MEANINGFUL_BYTES = 1_000_000L

    /** Caches under this size are hidden from the list: they are not worth a row. */
    const val MIN_LISTED_CACHE = 100_000L

    private const val MB = 1_000_000L
    private const val GB = 1_000_000_000L

    fun cacheTotal(caches: List<AppCache>): Long = caches.sumOf { it.bytes }

    fun topCaches(caches: List<AppCache>, limit: Int): List<AppCache> =
        caches.filter { it.bytes >= MIN_LISTED_CACHE }.sortedByDescending { it.bytes }.take(limit.coerceAtLeast(0))

    fun selectedBytes(found: List<JunkFound>, chosen: Set<JunkKind>): Long = found.filter { it.kind in chosen }.sumOf { it.bytes }

    fun selectedCount(found: List<JunkFound>, chosen: Set<JunkKind>): Int = found.filter { it.kind in chosen }.sumOf { it.count }

    /** One line per chosen kind that cannot be undone, with its count and size, for the question before they are deleted. */
    fun confirmLines(found: List<JunkFound>, chosen: Set<JunkKind>): List<String> =
        found.filter { it.kind in chosen && it.kind.needsConfirm && it.count > 0 }
            .map { "${it.kind.title}: ${it.count}, ${StorageFormat.bytes(it.bytes)}" }

    /** Free space gained between two readings. Never negative: more files written in the meantime is not "freed". */
    fun freed(freeBefore: Long, freeAfter: Long): Long = (freeAfter - freeBefore).coerceAtLeast(0L)

    /**
     * The free space to ask Android for when trimming caches. It is higher than the caches found, because Android stops
     * as soon as it reaches the target and some caches (system apps, apps that are not listed) are not counted.
     */
    fun trimTarget(freeNow: Long, knownCache: Long): Long = freeNow + maxOf(knownCache + 512L * MB, 2L * GB)

    /** Share of the storage that is used, 0..1, or null when a size is unknown. */
    fun usedFraction(total: Long, free: Long): Float? {
        if (total <= 0L || free < 0L) return null
        return ((total - free).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}
