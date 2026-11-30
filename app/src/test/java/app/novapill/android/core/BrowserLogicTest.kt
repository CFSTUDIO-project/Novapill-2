package app.novapill.android.core

import app.novapill.android.core.BrowserLogic.UrlAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserLogicTest {
    @Test
    fun blankMeansNothingToOpen() {
        assertNull(BrowserLogic.resolve(""))
        assertNull(BrowserLogic.resolve("   "))
    }

    @Test
    fun fullAddressesStayAsTheyAre() {
        assertEquals("https://example.com/a?b=1", BrowserLogic.resolve(" https://example.com/a?b=1 "))
        assertEquals("HTTP://Example.com", BrowserLogic.resolve("HTTP://Example.com"))
    }

    @Test
    fun siteLikeTextGetsHttps() {
        assertEquals("https://example.com", BrowserLogic.resolve("example.com"))
        assertEquals("https://www.example.co.id/path?x=1", BrowserLogic.resolve("www.example.co.id/path?x=1"))
        assertEquals("https://sub.example.org:8443/x", BrowserLogic.resolve("sub.example.org:8443/x"))
    }

    @Test
    fun localhostAndNumbersGetHttp() {
        assertEquals("http://localhost:8080", BrowserLogic.resolve("localhost:8080"))
        assertEquals("http://192.168.1.1/admin", BrowserLogic.resolve("192.168.1.1/admin"))
    }

    @Test
    fun everythingElseIsSearched() {
        assertEquals("https://www.google.com/search?q=cara+masak+nasi", BrowserLogic.resolve("cara masak nasi"))
        assertEquals("https://www.google.com/search?q=3.14", BrowserLogic.resolve("3.14"))
        assertEquals("https://www.google.com/search?q=e.g.", BrowserLogic.resolve("e.g."))
        assertEquals("https://www.google.com/search?q=hello", BrowserLogic.resolve("hello"))
    }

    @Test
    fun searchTextIsEncoded() {
        assertEquals(
            "https://duckduckgo.com/?q=a%26b%3Dc+d",
            BrowserLogic.resolve("a&b=c d", BrowserLogic.Engine.DUCKDUCKGO),
        )
    }

    @Test
    fun enginesWalkInACircle() {
        assertEquals(BrowserLogic.Engine.DUCKDUCKGO, BrowserLogic.Engine.GOOGLE.next())
        assertEquals(BrowserLogic.Engine.BING, BrowserLogic.Engine.DUCKDUCKGO.next())
        assertEquals(BrowserLogic.Engine.GOOGLE, BrowserLogic.Engine.BING.next())
    }

    @Test
    fun dangerousSchemesAreOnlyEverSearchText() {
        val js = BrowserLogic.resolve("javascript:alert(1)")!!
        assertTrue(js.startsWith("https://www.google.com/search?q="))
        val file = BrowserLogic.resolve("file:///sdcard/secret.txt")!!
        assertTrue(file.startsWith("https://www.google.com/search?q="))
    }

    @Test
    fun webLinksLoadInTheWindow() {
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("https://x.com"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("HTTP://x.com"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("about:blank"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("data:text/html,hi"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("blob:https://x.com/1234"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("javascript:void(0)"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("/relative/path"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify(""))
    }

    @Test
    fun filesOfThePhoneAreBlocked() {
        assertEquals(UrlAction.BLOCK, BrowserLogic.classify("file:///sdcard/a.html"))
        assertEquals(UrlAction.BLOCK, BrowserLogic.classify("FILE:///x"))
        assertEquals(UrlAction.BLOCK, BrowserLogic.classify("content://com.app/provider/1"))
    }

    @Test
    fun otherSchemesGoToAndroid() {
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("mailto:a@b.c"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("TEL:+62123"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("sms:+62123"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("geo:0,0?q=pizza"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("intent://scan/#Intent;scheme=zxing;end"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("market://details?id=app.x"))
        assertEquals(UrlAction.HAND_OFF, BrowserLogic.classify("whatsapp://send?text=hi"))
    }

    @Test
    fun aColonInsideAPathIsNotAScheme() {
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("/a:b/c"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify("1abc:def"))
        assertEquals(UrlAction.LOAD, BrowserLogic.classify(":nothing"))
    }

    @Test
    fun secureMeansHttps() {
        assertTrue(BrowserLogic.isSecure("https://x.com"))
        assertTrue(BrowserLogic.isSecure("HTTPS://x.com"))
        assertFalse(BrowserLogic.isSecure("http://x.com"))
        assertFalse(BrowserLogic.isSecure("about:blank"))
    }

    @Test
    fun hostForTheAddressBar() {
        assertEquals("example.com", BrowserLogic.displayHost("https://www.example.com/a/b?c=d"))
        assertEquals("m.youtube.com", BrowserLogic.displayHost("https://m.youtube.com"))
        assertEquals("example.com:8080", BrowserLogic.displayHost("http://example.com:8080#top"))
        assertEquals("about:blank", BrowserLogic.displayHost("about:blank"))
    }

    @Test
    fun userAgents() {
        val webView =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36"
        val mobile = BrowserLogic.mobileUserAgent(webView)
        assertFalse(mobile.contains("; wv"))
        assertFalse(mobile.contains("Version/4.0"))
        assertTrue(mobile.contains("Chrome/131.0.6778.39 Mobile"))
        val desktop = BrowserLogic.desktopUserAgent(webView)
        assertTrue(desktop.contains("X11; Linux x86_64"))
        assertTrue(desktop.contains("Chrome/131.0.6778.39 Safari"))
        assertFalse(desktop.contains("Mobile"))
        assertTrue(BrowserLogic.desktopUserAgent("something else").contains("Chrome/124.0.0.0"))
    }

    @Test
    fun errorsHaveWordsOnlyWhenTheyMatter() {
        assertTrue(BrowserLogic.errorMessage(-2)!!.contains("could not be found"))
        assertEquals(BrowserLogic.errorMessage(-6), BrowserLogic.errorMessage(-8))
        assertTrue(BrowserLogic.errorMessage(-11)!!.contains("not secure"))
        assertNull(BrowserLogic.errorMessage(-1))
        assertNull(BrowserLogic.errorMessage(0))
        assertNull(BrowserLogic.errorMessage(-999))
    }

    @Test
    fun searchResultsPagesShowTheQuery() {
        assertEquals("cara masak nasi", BrowserLogic.searchQuery("https://www.google.com/search?q=cara+masak+nasi&hl=id"))
        assertEquals("a&b", BrowserLogic.searchQuery("https://duckduckgo.com/?q=a%26b"))
        assertEquals("news", BrowserLogic.searchQuery("https://www.bing.com/search?form=x&q=news#top"))
        assertNull(BrowserLogic.searchQuery("https://www.google.com/maps"))
        assertNull(BrowserLogic.searchQuery("https://example.com/?q=hello"))
        assertNull(BrowserLogic.searchQuery("https://www.google.com/search?q="))
        assertNull(BrowserLogic.searchQuery("https://www.google.com/search?q=%E0%A4%A"))
        assertNull(BrowserLogic.searchQuery("not a url"))
    }

    @Test
    fun recentLabels() {
        assertEquals("Search: nasi goreng", BrowserLogic.recentLabel("https://www.google.com/search?q=nasi+goreng"))
        assertEquals("github.com", BrowserLogic.recentLabel("https://github.com/"))
        assertEquals("github.com/anthropics/claude-code", BrowserLogic.recentLabel("https://github.com/anthropics/claude-code?tab=x"))
        val long = BrowserLogic.recentLabel("https://example.com/a-very-long-path-that-keeps-going-and-going")
        assertTrue(long.startsWith("example.com/a-very-long-path-tha"))
        assertTrue(long.endsWith("…"))
        assertEquals("about:blank", BrowserLogic.recentLabel("about:blank"))
    }

    @Test
    fun recentListKeepsTheNewestFirstWithoutRepeats() {
        var list = emptyList<String>()
        list = BrowserLogic.pushRecent(list, "https://a.com")
        list = BrowserLogic.pushRecent(list, "https://b.com")
        list = BrowserLogic.pushRecent(list, "https://a.com/")
        assertEquals(listOf("https://a.com/", "https://b.com"), list)
    }

    @Test
    fun recentListIsCappedAndOnlyTakesWebAddresses() {
        var list = emptyList<String>()
        for (i in 1..12) list = BrowserLogic.pushRecent(list, "https://site$i.com")
        assertEquals(BrowserLogic.MAX_RECENT, list.size)
        assertEquals("https://site12.com", list.first())
        assertEquals("https://site5.com", list.last())
        assertEquals(list, BrowserLogic.pushRecent(list, "about:blank"))
        assertEquals(list, BrowserLogic.pushRecent(list, "javascript:alert(1)"))
        assertEquals(list, BrowserLogic.pushRecent(list, "https://x.com/a\nb"))
    }
}
