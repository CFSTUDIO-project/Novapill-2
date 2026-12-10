package app.novapill.android.core

/** One bubble of the dock: an app that has a floating window, and the task of that window. */
data class DockItem(val packageName: String, val taskId: Int)

/**
 * Keeps the list of bubbles steady while the list of floating windows is read again and again.
 *
 * - A bubble keeps its place: new apps join at the end, so the bubbles never jump about under a finger.
 * - A reading that misses an app (a slow or empty answer from the system) does not remove its bubble at once; it goes
 *   when it has been missing [patience] readings in a row, so the dock does not flicker.
 * - When an app is back with a newer window, the bubble keeps its place and points at the newest window.
 */
class DockTracker(private val patience: Int = 2) {
    private var items: List<DockItem> = emptyList()
    private val misses = HashMap<String, Int>()

    fun update(fresh: List<DockItem>): List<DockItem> {
        val byPackage = fresh.associateBy { it.packageName }
        val next = ArrayList<DockItem>()
        for (old in items) {
            val now = byPackage[old.packageName]
            if (now != null) {
                misses.remove(old.packageName)
                next += now
            } else {
                val missed = (misses[old.packageName] ?: 0) + 1
                if (missed < patience) {
                    misses[old.packageName] = missed
                    next += old
                } else {
                    misses.remove(old.packageName)
                }
            }
        }
        for (item in fresh) {
            if (next.none { it.packageName == item.packageName }) next += item
        }
        items = next
        return next
    }

    /** An app was closed from its bubble: the bubble goes at once instead of waiting for the next readings. */
    fun forget(packageName: String): List<DockItem> {
        items = items.filter { it.packageName != packageName }
        misses.remove(packageName)
        return items
    }

    fun reset() {
        items = emptyList()
        misses.clear()
    }
}
