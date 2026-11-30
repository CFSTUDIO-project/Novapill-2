package app.novapill.android.core

import java.net.URLDecoder
import java.net.URLEncoder

/** The small, pure rules behind the floating browser: what a typed text means, what a link may do, how errors read. */
object BrowserLogic {
    const val MAX_RECENT = 8

    enum class Engine(val label: String, private val template: String) {
        GOOGLE("Google", "https://www.google.com/search?q=%s"),
        DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
        BING("Bing", "https://www.bing.com/search?q=%s"),
        ;

        fun searchUrl(query: String): String = template.replace("%s", URLEncoder.encode(query.trim(), "UTF-8"))

        /** The engine after this one, so a single button can walk through all of them. */
        fun next(): Engine = entries[(ordinal + 1) % entries.size]
    }

    /** What the browser does with a link it is about to open. */
    enum class UrlAction { LOAD, HAND_OFF, BLOCK }

    data class QuickLink(val label: String, val url: String)

    val QUICK_LINKS: List<QuickLink> = listOf(
        QuickLink("Google", "https://www.google.com"),
        QuickLink("YouTube", "https://m.youtube.com"),
        QuickLink("Wikipedia", "https://en.m.wikipedia.org"),
        QuickLink("GitHub", "https://github.com"),
        QuickLink("Maps", "https://www.google.com/maps"),
        QuickLink("Translate", "https://translate.google.com"),
    )

    private val DOMAIN = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}(:\\d{1,5})?([/?#].*)?$")
    private val IPV4 = Regex("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d{1,5})?([/?#].*)?$")
    private val LOCALHOST = Regex("^localhost(:\\d{1,5})?([/?#].*)?$", RegexOption.IGNORE_CASE)
    private val SEARCH_HOSTS = listOf("google.com", "bing.com", "duckduckgo.com")

    /**
     * Turns what was typed into the address to open. A full http(s) address stays as it is, something that looks
     * like a site gets "https://" (or "http://" for localhost and numbers), everything else is searched.
     * `javascript:`, `file:` and the like are never opened from the address bar: they end up as a search text.
     * Blank gives null.
     */
    fun resolve(input: String, engine: Engine = Engine.GOOGLE): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (isWebUrl(text)) return text
        if (text.none { it.isWhitespace() }) {
            if (LOCALHOST.matches(text) || IPV4.matches(text)) return "http://$text"
            if (DOMAIN.matches(text)) return "https://$text"
        }
        return engine.searchUrl(text)
    }

    fun isWebUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    fun isSecure(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    /**
     * What to do with a link the page asked for. Web pages (and the inline kinds a page may use itself) load in the
     * window, files of this phone are blocked, and every other scheme (mail, phone, maps, app links) goes to Android.
     */
    fun classify(url: String): UrlAction = when (schemeOf(url)) {
        "", "http", "https", "about", "data", "blob", "javascript" -> UrlAction.LOAD
        "file", "content", "filesystem" -> UrlAction.BLOCK
        else -> UrlAction.HAND_OFF
    }

    private fun schemeOf(url: String): String {
        val colon = url.indexOf(':')
        if (colon <= 0) return ""
        val scheme = url.substring(0, colon)
        val valid = scheme.first().isLetter() && scheme.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }
        return if (valid) scheme.lowercase() else ""
    }

    /** "example.com" out of "https://www.example.com/a/b?c=d"; anything that is not a web address stays as it is. */
    fun displayHost(url: String): String {
        if (!isWebUrl(url)) return url
        return url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")
    }

    /** What a page's own WebView user agent looks like once the "wv" marker (which some sites refuse) is removed. */
    fun mobileUserAgent(webViewUserAgent: String): String =
        webViewUserAgent.replace("; wv", "").replace("Version/4.0 ", "")

    /** A desktop Chrome user agent that reuses the Chrome version of the installed WebView. */
    fun desktopUserAgent(webViewUserAgent: String): String {
        val version = Regex("Chrome/([0-9.]+)").find(webViewUserAgent)?.groupValues?.get(1) ?: "124.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }

    /**
     * A sentence for a page that could not be opened, from WebViewClient's error code. Codes that are not worth a
     * message (an aborted load, something the page handles itself) give null so no error is shown for them.
     */
    fun errorMessage(code: Int): String? = when (code) {
        -2 -> "The address could not be found. Check the spelling and your connection."
        -6, -7, -8 -> "The site did not answer. Check your connection and try again."
        -9 -> "This page keeps sending you in circles."
        -11 -> "The connection is not secure, so the page was blocked."
        -12 -> "That address is not valid."
        -15 -> "Too many requests. Try again in a moment."
        -16 -> "The page was blocked as unsafe."
        -3, -4, -5 -> "The site wants a sign-in that this window cannot show."
        else -> null
    }

    /** The text that was searched for, when [url] is a results page of one of the three engines. */
    fun searchQuery(url: String): String? {
        if (!isWebUrl(url)) return null
        val host = displayHost(url).substringBefore(':')
        if (SEARCH_HOSTS.none { host == it || host.endsWith(".$it") }) return null
        val raw = url.substringAfter('?', "").substringBefore('#')
            .split('&')
            .firstOrNull { it.startsWith("q=") }
            ?.removePrefix("q=")
            ?: return null
        return try {
            URLDecoder.decode(raw, "UTF-8").trim().takeIf { it.isNotEmpty() }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** A short line for a visited address: what was searched for, or the site and the start of its path. */
    fun recentLabel(url: String): String {
        searchQuery(url)?.let { return "Search: $it" }
        val host = displayHost(url)
        if (!isWebUrl(url)) return host
        val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?').substringBefore('#').trimEnd('/')
        if (path.isEmpty()) return host
        return if (path.length > PATH_MAX) "$host/${path.take(PATH_MAX)}…" else "$host/$path"
    }

    /** Puts [url] first in the list of visited addresses, once, and keeps at most [max]. Anything but a web address is ignored. */
    fun pushRecent(list: List<String>, url: String, max: Int = MAX_RECENT): List<String> {
        if (!isWebUrl(url) || url.any { it == '\n' || it == '\r' }) return list
        val key = url.trimEnd('/')
        return (listOf(url) + list.filterNot { it.trimEnd('/') == key }).take(max)
    }

    private const val PATH_MAX = 22
}
