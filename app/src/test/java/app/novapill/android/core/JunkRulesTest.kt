package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JunkRulesTest {
    @Test
    fun filesAreSortedIntoTheirKind() {
        assertEquals(JunkKind.TEMP, JunkRules.classify("upload.tmp", false))
        assertEquals(JunkKind.TEMP, JunkRules.classify("UPLOAD.TEMP", false))
        assertEquals(JunkKind.LOG, JunkRules.classify("crash.log", false))
        assertEquals(JunkKind.INSTALLERS, JunkRules.classify("Telegram.APK", false))
        assertEquals(JunkKind.THUMBNAILS, JunkRules.classify(".thumbdata3--1967290299", false))
        assertEquals(JunkKind.THUMBNAILS, JunkRules.classify("1234.jpg", true))
        assertEquals(JunkKind.TRASH, JunkRules.classify(".trashed-1735000000-IMG_0001.jpg", false))
    }

    @Test
    fun yourOwnFilesAreNeverJunk() {
        assertNull(JunkRules.classify("holiday.jpg", false))
        assertNull(JunkRules.classify("notes.txt", false))
        assertNull(JunkRules.classify("report.pdf", false))
        assertNull(JunkRules.classify("song.mp3", false))
        // A name that only looks close.
        assertNull(JunkRules.classify("tmp", false))
        assertNull(JunkRules.classify("archive.tmpl", false))
        assertNull(JunkRules.classify("blog.logo", false))
        assertNull(JunkRules.classify("file.", false))
        assertNull(JunkRules.classify(".log", false))
        // A download that is still arriving or a file an app is still writing is not touched.
        assertNull(JunkRules.classify(".pending-1735000000-video.mp4", false))
        assertNull(JunkRules.classify("movie.crdownload", false))
        assertNull(JunkRules.classify(".nomedia", false))
    }

    @Test
    fun theTrashPrefixWinsOverTheExtension() {
        assertEquals(JunkKind.TRASH, JunkRules.classify(".trashed-1735000000-setup.apk", false))
        assertEquals(JunkKind.TRASH, JunkRules.classify(".trashed-1735000000-x.tmp", true))
    }

    @Test
    fun theAndroidFolderAtTheTopIsNeverEntered() {
        assertTrue(JunkRules.skipDirectory("Android", 0))
        assertTrue(JunkRules.skipDirectory("android", 0))
        assertFalse(JunkRules.skipDirectory("Android", 1))
        assertFalse(JunkRules.skipDirectory("Download", 0))
    }

    @Test
    fun aPathIsClassifiedTheSameWayAsTheWalkDid() {
        assertEquals(JunkKind.THUMBNAILS, JunkRules.kindOfPath("/storage/emulated/0/DCIM/.thumbnails/1234.jpg"))
        assertEquals(JunkKind.THUMBNAILS, JunkRules.kindOfPath("/storage/emulated/0/Pictures/.Thumbnails/a/b.dat"))
        assertEquals(JunkKind.TEMP, JunkRules.kindOfPath("/storage/emulated/0/Download/x.tmp"))
        assertNull(JunkRules.kindOfPath("/storage/emulated/0/DCIM/Camera/IMG_1.jpg"))
        assertNull(JunkRules.kindOfPath("nofolder.tmp"))
        assertNull(JunkRules.kindOfPath("/storage/emulated/0/Download/"))
    }

    @Test
    fun onlyFilesInsideSharedStorageMayBeDeleted() {
        val root = "/storage/emulated/0"
        assertTrue(JunkRules.isInsideRoot(root, "/storage/emulated/0/Download/x.tmp"))
        assertTrue(JunkRules.isInsideRoot("/storage/emulated/0/", "/storage/emulated/0/x.tmp"))
        assertFalse(JunkRules.isInsideRoot(root, root))
        assertFalse(JunkRules.isInsideRoot(root, "$root/"))
        // A sibling folder that only starts with the same letters.
        assertFalse(JunkRules.isInsideRoot(root, "/storage/emulated/01/x.tmp"))
        assertFalse(JunkRules.isInsideRoot(root, "/data/data/app/x.tmp"))
        assertFalse(JunkRules.isInsideRoot("", "/x.tmp"))
        // Android/ belongs to the apps, even when a file there looks like junk.
        assertFalse(JunkRules.isInsideRoot(root, "$root/Android/data/com.app/cache/x.tmp"))
        assertFalse(JunkRules.isInsideRoot(root, "$root/android/obb/x.tmp"))
        assertTrue(JunkRules.isInsideRoot(root, "$root/Download/Android/x.tmp"))
    }

    @Test
    fun aFileIsDeletedOnlyWhenItIsStillWhatItWasFoundAs() {
        val root = "/storage/emulated/0"
        assertTrue(JunkRules.mayDelete(root, "$root/Download/x.tmp", JunkKind.TEMP))
        // It was found as a temp file but the path now says otherwise (renamed or replaced).
        assertFalse(JunkRules.mayDelete(root, "$root/Download/x.jpg", JunkKind.TEMP))
        assertFalse(JunkRules.mayDelete(root, "$root/Download/x.tmp", JunkKind.LOG))
        assertFalse(JunkRules.mayDelete(root, "$root/Android/data/a/x.tmp", JunkKind.TEMP))
    }

    @Test
    fun onlyKindsThatMayHoldYourThingsAskForConfirmation() {
        assertTrue(JunkKind.INSTALLERS.needsConfirm)
        assertTrue(JunkKind.TRASH.needsConfirm)
        assertFalse(JunkKind.TEMP.needsConfirm)
        assertFalse(JunkKind.LOG.needsConfirm)
        assertFalse(JunkKind.THUMBNAILS.needsConfirm)
        // The kinds that need confirmation are also the ones that start switched off.
        for (kind in JunkKind.entries) assertEquals(kind.needsConfirm, !kind.onByDefault)
    }

    @Test
    fun cachesAreRankedAndSmallOnesHidden() {
        val caches = listOf(
            AppCache("a", "A", 50_000L),
            AppCache("b", "B", 900_000_000L),
            AppCache("c", "C", 120_000L),
            AppCache("d", "D", 40_000_000L),
        )
        assertEquals(940_170_000L, JunkMath.cacheTotal(caches))
        assertEquals(listOf("b", "d"), JunkMath.topCaches(caches, 2).map { it.packageName })
        assertEquals(listOf("b", "d", "c"), JunkMath.topCaches(caches, 10).map { it.packageName })
        assertTrue(JunkMath.topCaches(caches, 0).isEmpty())
        assertTrue(JunkMath.topCaches(emptyList(), 5).isEmpty())
    }

    @Test
    fun selectionSumsOnlyWhatIsChosen() {
        val found = listOf(
            JunkFound(JunkKind.TEMP, 3, 3_000L),
            JunkFound(JunkKind.LOG, 2, 5_000L),
            JunkFound(JunkKind.TRASH, 7, 700_000L),
        )
        val chosen = setOf(JunkKind.TEMP, JunkKind.TRASH)
        assertEquals(703_000L, JunkMath.selectedBytes(found, chosen))
        assertEquals(10, JunkMath.selectedCount(found, chosen))
        assertEquals(0L, JunkMath.selectedBytes(found, emptySet()))
        assertEquals(0, JunkMath.selectedCount(emptyList(), chosen))
    }

    @Test
    fun theQuestionBeforeDeletingNamesOnlyWhatCannotBeUndone() {
        val found = listOf(
            JunkFound(JunkKind.TEMP, 3, 3_000L),
            JunkFound(JunkKind.INSTALLERS, 12, 640_000_000L),
            JunkFound(JunkKind.TRASH, 38, 1_200_000_000L),
        )
        assertEquals(
            listOf("Installer files: 12, 640 MB", "Recently deleted: 38, 1.2 GB"),
            JunkMath.confirmLines(found, JunkKind.entries.toSet()),
        )
        assertEquals(listOf("Installer files: 12, 640 MB"), JunkMath.confirmLines(found, setOf(JunkKind.TEMP, JunkKind.INSTALLERS)))
        assertTrue(JunkMath.confirmLines(found, setOf(JunkKind.TEMP)).isEmpty())
        assertTrue(JunkMath.confirmLines(emptyList(), JunkKind.entries.toSet()).isEmpty())
    }

    @Test
    fun freedSpaceIsNeverNegative() {
        assertEquals(500L, JunkMath.freed(1_000L, 1_500L))
        assertEquals(0L, JunkMath.freed(1_500L, 1_000L))
        assertEquals(0L, JunkMath.freed(1_000L, 1_000L))
    }

    @Test
    fun theTrimTargetAsksForMoreThanTheCachesFound() {
        val free = 10_000_000_000L
        // Nothing known: ask for 2 GB more than is free.
        assertEquals(free + 2_000_000_000L, JunkMath.trimTarget(free, 0L))
        // Many caches known: the known size plus a margin.
        assertEquals(free + 3_000_000_000L + 512_000_000L, JunkMath.trimTarget(free, 3_000_000_000L))
        assertTrue(JunkMath.trimTarget(free, 1L) > free)
    }

    @Test
    fun usedFractionNeedsRealSizes() {
        assertEquals(0.75f, JunkMath.usedFraction(100L, 25L)!!, 0.0001f)
        assertNull(JunkMath.usedFraction(0L, 0L))
        assertNull(JunkMath.usedFraction(100L, -1L))
        assertEquals(1f, JunkMath.usedFraction(100L, 0L)!!, 0.0001f)
        assertEquals(0f, JunkMath.usedFraction(100L, 500L)!!, 0.0001f)
    }

    @Test
    fun theReportSaysWhatHappenedAndNothingMore() {
        val full = CleanReport(cacheFreed = 1_200_000_000L, cacheNote = null, filesDeleted = 12, filesBytes = 210_000_000L, filesFailed = 0)
        assertEquals("Freed 1.4 GB", full.headline())
        assertEquals(listOf("App caches: 1.2 GB", "12 files: 210 MB"), full.lines())

        val none = CleanReport(cacheFreed = 0L, cacheNote = null, filesDeleted = 0, filesBytes = 0L, filesFailed = 0)
        assertEquals("Nothing to free", none.headline())
        assertTrue(none.lines().isEmpty())

        val blocked = CleanReport.notRun("Cleaner needs Shizuku")
        assertEquals("Cleaner needs Shizuku", blocked.headline())
        assertEquals(listOf("Cleaner needs Shizuku"), blocked.lines())
        assertEquals(0L, blocked.totalBytes)

        val tiny = CleanReport(cacheFreed = 400_000L, cacheNote = null, filesDeleted = 1, filesBytes = 2_000L, filesFailed = 2)
        assertEquals("Removed 1 file", tiny.headline())
        assertEquals(listOf("1 file: 2.0 KB", "2 files could not be removed"), tiny.lines())
    }
}
