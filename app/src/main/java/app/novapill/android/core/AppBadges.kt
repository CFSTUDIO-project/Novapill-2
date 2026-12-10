package app.novapill.android.core

/** What the badge count needs to know about one notification. Plain values, so the rules below are unit tested. */
data class BadgeSource(
    val packageName: String,
    val isOngoing: Boolean,
    val isForegroundService: Boolean,
    val isGroupSummary: Boolean,
)

/**
 * The red count on an app's bubble: how many notifications the app has waiting. An ongoing notification (a player,
 * a download, a running service) is not something new, a group summary repeats what is inside its group, and NOVA
 * PILL's own notifications are not another app's, so none of those are counted.
 */
object AppBadges {
    const val MAX_SHOWN = 9

    fun counts(sources: List<BadgeSource>, ownPackage: String): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (s in sources) {
            if (s.packageName == ownPackage || s.isOngoing || s.isForegroundService || s.isGroupSummary) continue
            out[s.packageName] = (out[s.packageName] ?: 0) + 1
        }
        return out
    }

    /** "3", or "9+" past nine. Null for none, so nothing is drawn. */
    fun label(count: Int): String? = when {
        count <= 0 -> null
        count > MAX_SHOWN -> "$MAX_SHOWN+"
        else -> count.toString()
    }
}
