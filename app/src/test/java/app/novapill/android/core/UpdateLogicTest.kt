package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    private fun v(text: String): AppVersion = AppVersion.parse(text)!!

    private val goodUrl = "https://github.com/CFSTUDIO-project/Novapill-2/releases/download/v3.0.1/NOVA-PILL-3.0.1.apk"

    private fun release(
        tag: String,
        draft: Boolean = false,
        pre: Boolean = false,
        assets: List<ReleaseAsset> = listOf(ReleaseAsset("NOVA-PILL-$tag.apk", 25_000_000L, goodUrl, null)),
    ) = ReleaseEntry(tag, "NOVA PILL $tag", "notes", "2026-12-03T10:00:00Z", draft, pre, "https://github.com/CFSTUDIO-project/Novapill-2/releases/tag/$tag", assets)

    // ---- versions -------------------------------------------------------------------------------

    @Test
    fun versionsAreReadFromTagsAndNames() {
        assertEquals("3.0.1", v("v3.0.1").toString())
        assertEquals("3.0.1", v("3.0.1").toString())
        assertEquals("3.1.0-beta.2", v("V3.1.0-beta.2").toString())
        assertEquals("3.0.1", v("3.0.1+45").toString())
        assertEquals("3", v("3").toString())
        assertNull(AppVersion.parse(null))
        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse("latest"))
        assertNull(AppVersion.parse("3..1"))
        assertNull(AppVersion.parse("3.0.1-"))
        assertNull(AppVersion.parse("1.2.3.4.5"))
        assertNull(AppVersion.parse("3.x.1"))
    }

    @Test
    fun versionsSortTheWayPeopleExpect() {
        assertTrue(v("3.0.1") > v("3.0.0"))
        assertTrue(v("3.10.0") > v("3.9.9"))
        assertTrue(v("4.0") > v("3.99.99"))
        assertEquals(v("3.0"), v("3.0.0"))
        assertEquals(v("3.0").hashCode(), v("3.0.0").hashCode())
        // A pre-release comes before the version it leads up to.
        assertTrue(v("3.1.0-beta.2") < v("3.1.0"))
        assertTrue(v("3.1.0-beta.2") < v("3.1.0-beta.10"))
        assertTrue(v("3.1.0-alpha") < v("3.1.0-beta"))
        assertTrue(v("3.1.0-1") < v("3.1.0-beta"))
        assertTrue(v("3.1.0-beta") < v("3.1.0-beta.1"))
        assertTrue(v("3.0.9") < v("3.1.0-beta.1"))
        assertTrue(v("3.1.0-rc").isPreRelease)
        assertFalse(v("3.1.0").isPreRelease)
    }

    // ---- picking the update ---------------------------------------------------------------------

    @Test
    fun theNewestInstallableReleaseIsOffered() {
        val verdict = UpdateRules.evaluate(listOf(release("v3.0.1"), release("v3.0.2"), release("v3.0.0")), v("3.0.0"), false)
        val offer = (verdict as UpdateVerdict.Available).offer
        assertEquals(v("3.0.2"), offer.version)
        assertEquals("v3.0.2", offer.tag)
        assertEquals(25_000_000L, offer.sizeBytes)
    }

    @Test
    fun nothingIsOfferedWhenTheInstalledVersionIsTheNewest() {
        val same = UpdateRules.evaluate(listOf(release("v3.0.0")), v("3.0.0"), false)
        assertEquals(v("3.0.0"), (same as UpdateVerdict.UpToDate).latest)
        val ahead = UpdateRules.evaluate(listOf(release("v3.0.0")), v("3.0.4"), false)
        assertEquals(v("3.0.0"), (ahead as UpdateVerdict.UpToDate).latest)
        val none = UpdateRules.evaluate(emptyList(), v("3.0.0"), false)
        assertNull((none as UpdateVerdict.UpToDate).latest)
    }

    @Test
    fun draftsPreReleasesAndFilesWeCannotTrustAreSkipped() {
        val strange = ReleaseAsset("x.apk", 10L, "https://evil.example/releases/download/x.apk", null)
        val empty = ReleaseAsset("y.apk", 0L, goodUrl, null)
        val zip = ReleaseAsset("z.zip", 10L, goodUrl, null)
        val releases = listOf(
            release("v9.0.0", draft = true),
            release("v8.0.0", pre = true),
            release("v7.0.0-beta.1"),
            release("v6.0.0", assets = listOf(strange)),
            release("v5.0.0", assets = listOf(empty)),
            release("v4.0.0", assets = listOf(zip)),
            release("not-a-version"),
            release("v3.0.1"),
        )
        val offer = (UpdateRules.evaluate(releases, v("3.0.0"), false) as UpdateVerdict.Available).offer
        assertEquals(v("3.0.1"), offer.version)
    }

    @Test
    fun preReleasesCountOnlyWhenAskedFor() {
        val releases = listOf(release("v3.1.0-beta.1", pre = true), release("v3.0.1"))
        assertEquals(v("3.0.1"), (UpdateRules.evaluate(releases, v("3.0.0"), false) as UpdateVerdict.Available).offer.version)
        assertEquals(v("3.1.0-beta.1"), (UpdateRules.evaluate(releases, v("3.0.0"), true) as UpdateVerdict.Available).offer.version)
    }

    @Test
    fun aTestVersionIsAlwaysOfferedTheNextTestVersionAndTheFinalOne() {
        val betas = listOf(release("v3.0.0-beta.1", pre = true), release("v3.0.0-beta.2", pre = true))
        // On beta 1 the switch is off, and beta 2 is still offered.
        val next = UpdateRules.evaluate(betas, v("3.0.0-beta.1"), false) as UpdateVerdict.Available
        assertEquals(v("3.0.0-beta.2"), next.offer.version)
        // Once beta 2 is installed there is nothing newer.
        assertTrue(UpdateRules.evaluate(betas, v("3.0.0-beta.2"), false) is UpdateVerdict.UpToDate)
        // The final release is offered to a test version.
        val final = UpdateRules.evaluate(betas + release("v3.0.0"), v("3.0.0-beta.2"), false) as UpdateVerdict.Available
        assertEquals(v("3.0.0"), final.offer.version)
        // A normal install never sees test versions unless it asks for them.
        assertTrue(UpdateRules.evaluate(betas, v("2.9.0"), false) is UpdateVerdict.UpToDate)
        assertEquals(v("3.0.0-beta.2"), (UpdateRules.evaluate(betas, v("2.9.0"), true) as UpdateVerdict.Available).offer.version)
    }

    @Test
    fun onlyThisRepositorysDownloadsAreTrusted() {
        assertTrue(UpdateSource.isTrustedDownload(goodUrl))
        assertFalse(UpdateSource.isTrustedDownload("http://github.com/CFSTUDIO-project/Novapill-2/releases/download/v1/a.apk"))
        assertFalse(UpdateSource.isTrustedDownload("https://github.com/other/repo/releases/download/v1/a.apk"))
        assertFalse(UpdateSource.isTrustedDownload("https://github.com/CFSTUDIO-project/Novapill-2/releases/download/"))
        assertEquals(UpdateSource.RELEASES_PAGE, UpdateSource.pageOrDefault("https://example.com/x"))
        assertEquals(UpdateSource.RELEASES_PAGE, UpdateSource.pageOrDefault(null))
        assertEquals(
            "https://github.com/CFSTUDIO-project/Novapill-2/releases/tag/v3",
            UpdateSource.pageOrDefault("https://github.com/CFSTUDIO-project/Novapill-2/releases/tag/v3"),
        )
    }

    @Test
    fun anAutomaticCheckRunsAtMostTwiceADay() {
        val hour = 60L * 60L * 1000L
        assertTrue(UpdateRules.isDue(0L, 1_000_000L))
        assertFalse(UpdateRules.isDue(1_000L, 1_000L + 11 * hour))
        assertTrue(UpdateRules.isDue(1_000L, 1_000L + 12 * hour))
        // A clock that moved backwards must not block checks forever.
        assertTrue(UpdateRules.isDue(5_000_000L, 1_000L))
    }

    // ---- GitHub's answer ------------------------------------------------------------------------

    @Test
    fun aReleaseListIsReadWithItsFile() {
        val json = """
            [
              {"tag_name":"v3.0.1","name":"NOVA PILL 3.0.1","body":"## Fixes\n- Smoother close","draft":false,"prerelease":false,
               "published_at":"2026-12-03T10:15:30Z","html_url":"https://github.com/CFSTUDIO-project/Novapill-2/releases/tag/v3.0.1",
               "assets":[{"name":"NOVA-PILL-3.0.1.apk","size":24600000,"browser_download_url":"$goodUrl",
                          "digest":"sha256:${"ab".repeat(32)}"}]},
              {"tag_name":"","name":"broken"},
              "not a release",
              {"tag_name":"v3.0.0","name":null,"body":null,"assets":[{"name":"a.apk"}]}
            ]
        """.trimIndent()
        val list = ReleaseFeed.parse(json)!!
        assertEquals(2, list.size)
        val first = list[0]
        assertEquals("NOVA PILL 3.0.1", first.title)
        assertEquals(24_600_000L, first.assets.single().sizeBytes)
        assertEquals("ab".repeat(32), first.assets.single().sha256)
        assertEquals("2026-12-03T10:15:30Z", first.publishedAt)
        // A missing name falls back to the tag; an asset without a link is dropped.
        assertEquals("v3.0.0", list[1].title)
        assertTrue(list[1].assets.isEmpty())
    }

    @Test
    fun garbageIsNotAReleaseList() {
        assertNull(ReleaseFeed.parse(null))
        assertNull(ReleaseFeed.parse("<html>rate limited</html>"))
        assertNull(ReleaseFeed.parse("""{"message":"Not Found"}"""))
        assertEquals(emptyList<ReleaseEntry>(), ReleaseFeed.parse("[]"))
    }

    @Test
    fun onlyAWellFormedSha256CountsAsAChecksum() {
        assertEquals("a".repeat(64), ReleaseFeed.sha256Of("SHA256:" + "A".repeat(64)))
        assertNull(ReleaseFeed.sha256Of("sha1:abc"))
        assertNull(ReleaseFeed.sha256Of("sha256:" + "a".repeat(63)))
        assertNull(ReleaseFeed.sha256Of("sha256:" + "g".repeat(64)))
        assertNull(ReleaseFeed.sha256Of(null))
    }

    // ---- release notes --------------------------------------------------------------------------

    @Test
    fun notesBecomeHeadingsBulletsAndParagraphs() {
        val blocks = ReleaseNotes.parse(
            """
            ## What's new
            A smoother close
            and a new page.

            - **Updates** page with `Install`
            * Second item
            1. Numbered item
            - [x] Done item
            ---
            ### Fixes ###
            See [the page](https://example.com) ![logo](https://example.com/a.png) now<br>.
            """.trimIndent(),
        )
        assertEquals(NoteBlock.Heading("What's new"), blocks[0])
        val paragraph = blocks[1] as NoteBlock.Paragraph
        assertEquals("A smoother close and a new page.", paragraph.spans.joinToString("") { it.text })
        val first = blocks[2] as NoteBlock.Bullet
        assertEquals(listOf(NoteSpan("Updates", bold = true), NoteSpan(" page with "), NoteSpan("Install", code = true)), first.spans)
        assertEquals("Second item", (blocks[3] as NoteBlock.Bullet).spans.single().text)
        assertEquals("Numbered item", (blocks[4] as NoteBlock.Bullet).spans.single().text)
        assertEquals("Done item", (blocks[5] as NoteBlock.Bullet).spans.single().text)
        assertEquals(NoteBlock.Heading("Fixes"), blocks[6])
        val last = blocks[7] as NoteBlock.Paragraph
        assertEquals("See the page  now.", last.spans.joinToString("") { it.text })
        assertEquals(8, blocks.size)
    }

    @Test
    fun notesStayBoundedAndSurviveOddInput() {
        assertTrue(ReleaseNotes.parse(null).isEmpty())
        assertTrue(ReleaseNotes.parse("   \n\n").isEmpty())
        assertTrue(ReleaseNotes.parse("<!-- hidden -->").isEmpty())
        val many = (1..300).joinToString("\n") { "- item $it" }
        assertEquals(ReleaseNotes.MAX_BLOCKS, ReleaseNotes.parse(many).size)
        val long = ReleaseNotes.parse("- " + "x".repeat(2000)).single() as NoteBlock.Bullet
        assertEquals(ReleaseNotes.MAX_TEXT, long.spans.sumOf { it.text.length })
        // An opening ** with no closing one is plain text, not bold for the rest of the line.
        val open = ReleaseNotes.spans("2 ** 3 is eight")
        assertEquals(1, open.size)
        assertFalse(open.single().bold)
        val fenced = ReleaseNotes.parse("```\nval a = 1\n```\nAfter")
        assertEquals(true, (fenced[0] as NoteBlock.Paragraph).spans.single().code)
        assertEquals("After", (fenced[1] as NoteBlock.Paragraph).spans.single().text)
    }

    @Test
    fun theAppShowsOnlyThePartBetweenItsMarkers() {
        val text = "Welcome, testers!\n\n${ReleaseNotes.APP_START}\n## New\n- First\n- Second\n${ReleaseNotes.APP_END}\n\n## Install\n1. Download"
        val blocks = ReleaseNotes.parse(text)
        assertEquals(listOf("New", "First", "Second"), blocks.map {
            when (it) {
                is NoteBlock.Heading -> it.text
                is NoteBlock.Bullet -> it.spans.joinToString("") { span -> span.text }
                is NoteBlock.Paragraph -> it.spans.joinToString("") { span -> span.text }
            }
        })
        // Only a start marker: everything after it. Only an end marker: everything before it. Neither: everything.
        assertEquals(2, ReleaseNotes.parse("Intro\n${ReleaseNotes.APP_START}\n- A\n- B").size)
        assertEquals(1, ReleaseNotes.parse("- A\n${ReleaseNotes.APP_END}\n- B").size)
        assertEquals(2, ReleaseNotes.parse("- A\n- B").size)
        // An end marker that comes before the start marker is ignored.
        assertEquals(1, ReleaseNotes.parse("${ReleaseNotes.APP_END}\n${ReleaseNotes.APP_START}\n- Only").size)
        // GitHub hides the markers, and so does the app, whichever way they are written around.
        assertTrue(ReleaseNotes.parse("${ReleaseNotes.APP_START}${ReleaseNotes.APP_END}").isEmpty())
    }

    // ---- numbers and words ----------------------------------------------------------------------

    @Test
    fun progressAndSpeedReadWell() {
        assertEquals(0.5f, TransferMath.fraction(50, 100)!!, 0.0001f)
        assertEquals(1f, TransferMath.fraction(120, 100)!!, 0.0001f)
        assertNull(TransferMath.fraction(10, 0))
        assertEquals(100.0, TransferMath.smooth(0.0, 100.0), 0.0001)
        assertEquals(125.0, TransferMath.smooth(100.0, 200.0), 0.0001)
        assertEquals(0, TransferMath.etaSeconds(0, 0.0))
        assertNull(TransferMath.etaSeconds(1000, 10.0))
        assertEquals(5, TransferMath.etaSeconds(5_000_000, 1_000_000.0))
        assertEquals("", TransferMath.speedText(100.0))
        assertEquals("3.1 MB/s", TransferMath.speedText(3_100_000.0))
        assertEquals("almost done", TransferMath.etaText(1))
        assertEquals("12 s left", TransferMath.etaText(12))
        assertEquals("1 min 5 s left", TransferMath.etaText(65))
        assertEquals("over an hour left", TransferMath.etaText(4000))
        assertNull(TransferMath.etaText(null))
        assertEquals("10.3 MB of 24.6 MB", TransferMath.progressText(10_300_000, 24_600_000))
        assertEquals("10.3 MB", TransferMath.progressText(10_300_000, 0))
    }

    @Test
    fun releaseDatesAreShownShort() {
        assertEquals("3 Dec 2026", UpdateDates.release("2026-12-03T10:15:30Z"))
        assertEquals("21 Jan 2027", UpdateDates.release("2027-01-21"))
        assertNull(UpdateDates.release(null))
        assertNull(UpdateDates.release("soon"))
        assertNull(UpdateDates.release("2026-13-03"))
        assertNull(UpdateDates.release("2026/12/03"))
    }

    @Test
    fun theTimeSinceTheLastCheckIsShownInWords() {
        val now = 1_000_000_000_000L
        assertEquals("never", UpdateDates.ago(0L, now))
        assertEquals("just now", UpdateDates.ago(now - 10_000L, now))
        assertEquals("just now", UpdateDates.ago(now + 5_000L, now))
        assertEquals("1 min ago", UpdateDates.ago(now - 60_000L, now))
        assertEquals("5 min ago", UpdateDates.ago(now - 5 * 60_000L, now))
        assertEquals("59 min ago", UpdateDates.ago(now - 3_599_000L, now))
        assertEquals("3 h ago", UpdateDates.ago(now - 3 * 3_600_000L, now))
        assertEquals("2 d ago", UpdateDates.ago(now - 2 * 86_400_000L, now))
    }

    @Test
    fun everyProblemSaysWhatHappenedAndWhatToDo() {
        for (p in UpdateProblem.entries) {
            assertTrue(p.name, p.title.isNotBlank() && !p.title.endsWith("."))
            assertTrue(p.name, p.hint.endsWith("."))
        }
        assertEquals(UpdateProblem.INSTALL_CANCELLED, InstallStatus.problemFor(InstallStatus.ABORTED))
        assertEquals(UpdateProblem.INSTALL_BLOCKED, InstallStatus.problemFor(InstallStatus.BLOCKED))
        assertEquals(UpdateProblem.SIGNATURE, InstallStatus.problemFor(InstallStatus.CONFLICT))
        assertEquals(UpdateProblem.STORAGE, InstallStatus.problemFor(InstallStatus.STORAGE))
        assertEquals(UpdateProblem.INSTALL_FAILED, InstallStatus.problemFor(InstallStatus.FAILURE))
        assertEquals(UpdateProblem.INSTALL_FAILED, InstallStatus.problemFor(99))
        assertNotNull(UpdateProblem.SIGNATURE.hint)
    }
}
