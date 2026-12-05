package app.novapill.android.core

import app.novapill.android.util.MiniJson
import app.novapill.android.util.asJsonList
import app.novapill.android.util.asJsonMap
import app.novapill.android.util.jsonBool
import app.novapill.android.util.jsonLong
import app.novapill.android.util.jsonString

/** Where updates come from. The app only ever talks to this one repository, over https. */
object UpdateSource {
    const val REPO = "CFSTUDIO-project/Novapill-2"
    const val API_URL = "https://api.github.com/repos/$REPO/releases?per_page=20"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases"
    private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"
    private const val PAGE_PREFIX = "https://github.com/$REPO/"

    /** Only files that GitHub serves for this repository's releases are downloaded. */
    fun isTrustedDownload(url: String): Boolean = url.startsWith(DOWNLOAD_PREFIX) && url.length > DOWNLOAD_PREFIX.length

    /** The page that opens in the browser for "View on GitHub". Anything else falls back to the releases list. */
    fun pageOrDefault(url: String?): String = if (url != null && url.startsWith(PAGE_PREFIX)) url else RELEASES_PAGE
}

/**
 * A version such as 3.0.1 or 3.1.0-beta2. A pre-release sorts before the plain version it leads up to,
 * and 3.0 is the same version as 3.0.0.
 */
class AppVersion private constructor(val numbers: List<Int>, val pre: String?) : Comparable<AppVersion> {
    val isPreRelease: Boolean get() = pre != null

    override fun compareTo(other: AppVersion): Int {
        val count = maxOf(numbers.size, other.numbers.size)
        for (i in 0 until count) {
            val a = numbers.getOrElse(i) { 0 }
            val b = other.numbers.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        val mine = pre
        val theirs = other.pre
        return when {
            mine == null && theirs == null -> 0
            mine == null -> 1
            theirs == null -> -1
            else -> comparePre(mine, theirs)
        }
    }

    override fun equals(other: Any?): Boolean = other is AppVersion && compareTo(other) == 0

    override fun hashCode(): Int = numbers.dropLastWhile { it == 0 }.hashCode() * 31 + (pre?.hashCode() ?: 0)

    override fun toString(): String = numbers.joinToString(".") + (pre?.let { "-$it" } ?: "")

    companion object {
        val ZERO = AppVersion(listOf(0), null)

        /** Reads "v3.0.1", "3.0.1", "3.1.0-beta.2" or "3.0.1+45". Anything else is not a version. */
        fun parse(text: String?): AppVersion? {
            var s = text?.trim() ?: return null
            if (s.isEmpty() || s.length > 40) return null
            if (s[0] == 'v' || s[0] == 'V') s = s.substring(1)
            val plus = s.indexOf('+')
            if (plus >= 0) s = s.substring(0, plus)
            val dash = s.indexOf('-')
            val core = if (dash >= 0) s.substring(0, dash) else s
            var pre: String? = null
            if (dash >= 0) {
                val tail = s.substring(dash + 1)
                if (tail.isEmpty() || !tail.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
                pre = tail
            }
            val parts = core.split('.')
            if (parts.isEmpty() || parts.size > 4) return null
            val numbers = ArrayList<Int>(parts.size)
            for (part in parts) {
                if (part.isEmpty() || part.length > 9 || !part.all { it in '0'..'9' }) return null
                numbers.add(part.toInt())
            }
            return AppVersion(numbers, pre)
        }

        private fun comparePre(a: String, b: String): Int {
            val x = a.split('.')
            val y = b.split('.')
            for (i in 0 until minOf(x.size, y.size)) {
                val p = x[i]
                val q = y[i]
                val pn = p.toIntOrNull()
                val qn = q.toIntOrNull()
                val c = when {
                    pn != null && qn != null -> pn.compareTo(qn)
                    pn != null -> -1
                    qn != null -> 1
                    else -> p.compareTo(q)
                }
                if (c != 0) return c
            }
            return x.size.compareTo(y.size)
        }
    }
}

data class ReleaseAsset(val name: String, val sizeBytes: Long, val url: String, val sha256: String?)

data class ReleaseEntry(
    val tag: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val pageUrl: String,
    val assets: List<ReleaseAsset>,
)

/** One release the app can install, with the file to download. */
data class UpdateOffer(
    val version: AppVersion,
    val tag: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val pageUrl: String,
    val asset: ReleaseAsset,
) {
    val sizeBytes: Long get() = asset.sizeBytes
}

sealed interface UpdateVerdict {
    data class Available(val offer: UpdateOffer) : UpdateVerdict

    /** [latest] is the newest installable release, or null when there is none at all. */
    data class UpToDate(val latest: AppVersion?) : UpdateVerdict
}

object UpdateRules {
    /** A check on opening the app runs at most twice a day. */
    const val AUTO_GAP_MS = 12L * 60L * 60L * 1000L

    fun isDue(lastCheckMs: Long, nowMs: Long, gapMs: Long = AUTO_GAP_MS): Boolean =
        lastCheckMs <= 0L || nowMs < lastCheckMs || nowMs - lastCheckMs >= gapMs

    /**
     * Picks the newest installable release. Drafts, releases without an APK and files that GitHub does not serve for
     * this repository are skipped; pre-releases only count when [includePre] is on or the installed version is
     * itself a pre-release.
     */
    fun evaluate(releases: List<ReleaseEntry>, installed: AppVersion, includePre: Boolean): UpdateVerdict {
        // Someone who installed a test version is always shown the next one, so they are not left behind on it.
        val withPre = includePre || installed.isPreRelease
        var best: UpdateOffer? = null
        var latest: AppVersion? = null
        for (r in releases) {
            if (r.draft) continue
            if (r.prerelease && !withPre) continue
            val version = AppVersion.parse(r.tag) ?: continue
            if (version.isPreRelease && !withPre) continue
            val asset = r.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && it.sizeBytes > 0L && UpdateSource.isTrustedDownload(it.url)
            } ?: continue
            val knownLatest = latest
            if (knownLatest == null || version > knownLatest) latest = version
            val knownBest = best
            if (knownBest == null || version > knownBest.version) {
                best = UpdateOffer(version, r.tag, r.title, r.notes, r.publishedAt, UpdateSource.pageOrDefault(r.pageUrl), asset)
            }
        }
        val offer = best
        return if (offer != null && offer.version > installed) UpdateVerdict.Available(offer) else UpdateVerdict.UpToDate(latest)
    }
}

/** Reads GitHub's "list releases" answer. */
object ReleaseFeed {
    /** Returns null when the text is not a list at all. Entries that are not releases are skipped. */
    fun parse(json: String?): List<ReleaseEntry>? {
        val list = MiniJson.parseOrNull(json).asJsonList() ?: return null
        val out = ArrayList<ReleaseEntry>()
        for (item in list) {
            val m = item.asJsonMap() ?: continue
            val tag = m.jsonString("tag_name")?.trim().orEmpty()
            if (tag.isEmpty()) continue
            val assets = ArrayList<ReleaseAsset>()
            for (a in m["assets"].asJsonList().orEmpty()) {
                val am = a.asJsonMap() ?: continue
                val name = am.jsonString("name") ?: continue
                val url = am.jsonString("browser_download_url") ?: continue
                assets.add(ReleaseAsset(name, am.jsonLong("size") ?: 0L, url, sha256Of(am.jsonString("digest"))))
            }
            out.add(
                ReleaseEntry(
                    tag = tag,
                    title = m.jsonString("name")?.trim().orEmpty().ifEmpty { tag },
                    notes = m.jsonString("body").orEmpty(),
                    publishedAt = m.jsonString("published_at").orEmpty(),
                    draft = m.jsonBool("draft") == true,
                    prerelease = m.jsonBool("prerelease") == true,
                    pageUrl = m.jsonString("html_url").orEmpty(),
                    assets = assets,
                ),
            )
        }
        return out
    }

    /** GitHub lists a file's checksum as "sha256:<64 hex digits>". Anything else means there is none. */
    fun sha256Of(digest: String?): String? {
        val d = digest?.trim()?.lowercase() ?: return null
        if (!d.startsWith("sha256:")) return null
        val hex = d.removePrefix("sha256:")
        return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) hex else null
    }
}

// -------------------------------------------------------------------------------------------------
// Release notes
// -------------------------------------------------------------------------------------------------

data class NoteSpan(val text: String, val bold: Boolean = false, val code: Boolean = false)

sealed interface NoteBlock {
    data class Heading(val text: String) : NoteBlock
    data class Bullet(val spans: List<NoteSpan>) : NoteBlock
    data class Paragraph(val spans: List<NoteSpan>) : NoteBlock
}

/** Turns the markdown of a GitHub release into a few plain blocks the update page can draw. */
object ReleaseNotes {
    const val MAX_BLOCKS = 80
    const val MAX_TEXT = 500

    /**
     * A release page may carry words for people on GitHub (a welcome, how to install, another language) around the
     * part the app shows. Put the app's part between these two lines; GitHub hides them. Without them the whole text
     * is shown.
     */
    const val APP_START = "<!-- app-notes:start -->"
    const val APP_END = "<!-- app-notes:end -->"

    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val RULE = Regex("^(?:-{3,}|\\*{3,}|_{3,})$")
    private val BULLET = Regex("^(?:[-*+]|\\d{1,3}[.)])\\s+(.+)$")
    private val CHECKBOX = Regex("^\\[[ xX]]\\s+")
    private val IMAGE = Regex("!\\[[^\\]]*]\\([^)]*\\)")
    private val LINK = Regex("\\[([^\\]]+)]\\([^)]*\\)")
    private val TAG = Regex("<[^>]{1,80}>")

    /** The part of a release text the app shows: what lies between [APP_START] and [APP_END], or all of it. */
    fun forApp(markdown: String): String {
        val start = markdown.indexOf(APP_START)
        val from = if (start >= 0) start + APP_START.length else 0
        val end = markdown.indexOf(APP_END, from)
        return if (end >= 0) markdown.substring(from, end) else markdown.substring(from)
    }

    fun parse(markdown: String?): List<NoteBlock> {
        if (markdown.isNullOrBlank()) return emptyList()
        val cleaned = forApp(markdown).replace("\r\n", "\n").replace('\r', '\n').replace(COMMENT, "")
        val blocks = ArrayList<NoteBlock>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotEmpty()) {
                blocks.add(NoteBlock.Paragraph(spans(paragraph.toString().trim().take(MAX_TEXT))))
                paragraph.setLength(0)
            }
        }
        var fenced = false
        for (raw in cleaned.split('\n')) {
            if (blocks.size >= MAX_BLOCKS) break
            val line = raw.trim()
            if (line.startsWith("```")) {
                flush()
                fenced = !fenced
                continue
            }
            if (fenced) {
                if (line.isNotEmpty()) blocks.add(NoteBlock.Paragraph(listOf(NoteSpan(line.take(MAX_TEXT), code = true))))
                continue
            }
            if (line.isEmpty() || RULE.matches(line)) {
                flush()
                continue
            }
            if (line.startsWith("#")) {
                flush()
                val title = strip(line.trimStart('#').trim().trimEnd('#').trim())
                if (title.isNotEmpty()) blocks.add(NoteBlock.Heading(title.take(MAX_TEXT)))
                continue
            }
            val bullet = BULLET.find(line)
            if (bullet != null) {
                flush()
                val body = bullet.groupValues[1].replace(CHECKBOX, "").trim()
                if (body.isNotEmpty()) blocks.add(NoteBlock.Bullet(spans(body.take(MAX_TEXT))))
                continue
            }
            if (paragraph.isNotEmpty()) paragraph.append(' ')
            paragraph.append(line)
        }
        flush()
        return blocks.take(MAX_BLOCKS)
    }

    /** Links keep their words, images and HTML tags go, **bold** and `code` become styled spans. */
    fun spans(source: String): List<NoteSpan> {
        val text = strip(source)
        val out = ArrayList<NoteSpan>()
        val current = StringBuilder()
        var bold = false
        fun emit() {
            if (current.isNotEmpty()) {
                out.add(NoteSpan(current.toString(), bold = bold))
                current.setLength(0)
            }
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    emit()
                    out.add(NoteSpan(text.substring(i + 1, end), bold = bold, code = true))
                    i = end + 1
                    continue
                }
            }
            if (c == '*' && i + 1 < text.length && text[i + 1] == '*') {
                val closes = bold || text.indexOf("**", i + 2) > 0
                if (closes) {
                    emit()
                    bold = !bold
                    i += 2
                    continue
                }
            }
            current.append(c)
            i++
        }
        emit()
        return out
    }

    private fun strip(text: String): String =
        text.replace(IMAGE, "")
            .replace(LINK, "$1")
            .replace(TAG, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
}

// -------------------------------------------------------------------------------------------------
// Download numbers, dates and plain-language problems
// -------------------------------------------------------------------------------------------------

object TransferMath {
    fun fraction(done: Long, total: Long): Float? =
        if (total <= 0L) null else (done.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)

    /** Exponential moving average, so the speed on screen does not jump with every chunk. */
    fun smooth(previous: Double, sample: Double, weight: Double = 0.25): Double =
        if (previous <= 0.0) sample.coerceAtLeast(0.0) else previous + (sample - previous) * weight

    fun etaSeconds(remaining: Long, bytesPerSecond: Double): Int? = when {
        remaining <= 0L -> 0
        bytesPerSecond < 1024.0 -> null
        else -> Math.ceil(remaining / bytesPerSecond).coerceAtMost(99.0 * 3600.0).toInt()
    }

    fun speedText(bytesPerSecond: Double): String =
        if (bytesPerSecond < 1024.0) "" else StorageFormat.bytes(bytesPerSecond.toLong()) + "/s"

    fun etaText(seconds: Int?): String? = when {
        seconds == null -> null
        seconds <= 1 -> "almost done"
        seconds < 60 -> "$seconds s left"
        seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s left"
        else -> "over an hour left"
    }

    /** "10.3 MB of 24.6 MB", or just the size done when the total is not known. */
    fun progressText(done: Long, total: Long): String =
        if (total > 0L) "${StorageFormat.bytes(done)} of ${StorageFormat.bytes(total)}" else StorageFormat.bytes(done)
}

object UpdateDates {
    private val MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** "2026-12-03T10:15:30Z" becomes "3 Dec 2026". Anything that does not look like a date gives null. */
    fun release(iso: String?): String? {
        if (iso == null || iso.length < 10) return null
        val year = iso.substring(0, 4).toIntOrNull() ?: return null
        val month = iso.substring(5, 7).toIntOrNull() ?: return null
        val day = iso.substring(8, 10).toIntOrNull() ?: return null
        if (iso[4] != '-' || iso[7] != '-' || month !in 1..12 || day !in 1..31) return null
        return "$day ${MONTHS[month - 1]} $year"
    }

    /** "just now", "5 min ago", "3 h ago", "2 d ago". A time that was never set gives "never". */
    fun ago(thenMs: Long, nowMs: Long): String {
        if (thenMs <= 0L) return "never"
        val seconds = (nowMs - thenMs) / 1000L
        return when {
            seconds < 45L -> "just now"
            seconds < 120L -> "1 min ago"
            seconds < 3_600L -> "${seconds / 60L} min ago"
            seconds < 86_400L -> "${seconds / 3_600L} h ago"
            else -> "${seconds / 86_400L} d ago"
        }
    }
}

/** What went wrong, in words a person can act on. Titles have no full stop; hints are sentences. */
enum class UpdateProblem(val title: String, val hint: String) {
    OFFLINE("No connection", "Check your Wi-Fi or mobile data, then try again."),
    SERVER("GitHub did not answer", "The release server is busy or cannot be reached. Try again in a minute."),
    RATE_LIMITED("Too many checks", "GitHub limits how often an app may ask. Try again in about an hour."),
    STORAGE("Not enough space", "Free some storage, for example with the Cleaner, then try again."),
    NOT_COMPLETE("The download is not complete", "The file is smaller than the release says. Download it again."),
    CHECKSUM("The file is damaged", "Its checksum does not match the one GitHub lists. Download it again."),
    NOT_THIS_APP("This file is not a NOVA PILL update", "The release holds a different app or a broken file. Open the release page to look at it."),
    OLDER_BUILD("This release is older than your app", "Android does not install an older version over a newer one."),
    SIGNATURE(
        "Signed with a different key",
        "Android only updates an app with a file signed by the same key. Uninstall NOVA PILL once, which clears its settings, and install the release from its page. Updates after that install over it.",
    ),
    INSTALL_BLOCKED("Android blocked the install", "Allow NOVA PILL to install apps in Android settings, then try again."),
    INSTALL_CANCELLED("Install cancelled", "Nothing was changed. Try again when you are ready."),
    INSTALL_FAILED("Android could not install the update", "Try again. If it repeats, open the release page and install the file from there."),
}

/** The numbers Android's PackageInstaller reports, kept here so they can be tested without Android. */
object InstallStatus {
    const val PENDING_USER_ACTION = -1
    const val SUCCESS = 0
    const val FAILURE = 1
    const val BLOCKED = 2
    const val ABORTED = 3
    const val INVALID = 4
    const val CONFLICT = 5
    const val STORAGE = 6
    const val INCOMPATIBLE = 7

    fun problemFor(status: Int): UpdateProblem = when (status) {
        BLOCKED -> UpdateProblem.INSTALL_BLOCKED
        ABORTED -> UpdateProblem.INSTALL_CANCELLED
        CONFLICT -> UpdateProblem.SIGNATURE
        STORAGE -> UpdateProblem.STORAGE
        INVALID -> UpdateProblem.NOT_THIS_APP
        INCOMPATIBLE -> UpdateProblem.OLDER_BUILD
        else -> UpdateProblem.INSTALL_FAILED
    }
}
