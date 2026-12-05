package app.novapill.android.data

import android.content.Context
import app.novapill.android.core.BrowserLogic

/**
 * What the floating browser keeps between openings: the search engine, the desktop-site choice and the last few
 * visited addresses. Tiny values, so plain SharedPreferences. The cookies and the page cache belong to the system
 * WebView and are cleared from the browser's own menu.
 */
class BrowserPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nova_browser", Context.MODE_PRIVATE)

    var engine: BrowserLogic.Engine
        get() = BrowserLogic.Engine.entries.firstOrNull { it.name == prefs.getString(KEY_ENGINE, null) } ?: BrowserLogic.Engine.GOOGLE
        set(value) {
            prefs.edit().putString(KEY_ENGINE, value.name).apply()
        }

    var desktop: Boolean
        get() = prefs.getBoolean(KEY_DESKTOP, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DESKTOP, value).apply()
        }

    /** Newest first. Addresses never contain a line break, so one line per address is safe. */
    var recent: List<String>
        get() = prefs.getString(KEY_RECENT, "").orEmpty().split('\n').filter { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_RECENT, value.joinToString("\n")).apply()
        }

    fun visited(url: String) {
        recent = BrowserLogic.pushRecent(recent, url)
    }

    fun clearRecent() {
        prefs.edit().remove(KEY_RECENT).apply()
    }

    private companion object {
        const val KEY_ENGINE = "engine"
        const val KEY_DESKTOP = "desktop"
        const val KEY_RECENT = "recent"
    }
}
