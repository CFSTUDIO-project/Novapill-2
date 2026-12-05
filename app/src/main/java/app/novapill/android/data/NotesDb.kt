package app.novapill.android.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.novapill.android.core.Note
import java.util.concurrent.Executors

/**
 * The notes of the floating Notes window, in a small SQLite database inside the app's private storage. Writes go
 * through one background thread in the order they were asked for, so a quick series of edits never lands out of
 * order. Reading is a plain call meant to run off the main thread.
 */
class NotesDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "notes.db", null, VERSION) {
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "nova-notes-writer").apply { isDaemon = true }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "pinned INTEGER NOT NULL DEFAULT 0, " +
                "created INTEGER NOT NULL, " +
                "updated INTEGER NOT NULL)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the only schema so far.
    }

    /** Runs [block] on the writer thread, after every write asked for before it. */
    fun later(block: () -> Unit) {
        writer.execute {
            try {
                block()
            } catch (_: RuntimeException) {
                // A failed write must not kill the writer thread; the next write still goes through.
            }
        }
    }

    /** Waits until every queued write is done. Used when the window closes, so nothing is lost. */
    fun flush() {
        try {
            writer.submit {}.get()
        } catch (_: Exception) {
            // interrupted: the queued writes still run
        }
    }

    fun all(): List<Note> {
        val out = ArrayList<Note>()
        readableDatabase.rawQuery("SELECT id, title, body, pinned, created, updated FROM notes", null).use { c ->
            while (c.moveToNext()) {
                out.add(Note(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) != 0, c.getLong(4), c.getLong(5)))
            }
        }
        return out
    }

    fun insert(title: String, body: String, now: Long): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("body", body)
            put("pinned", 0)
            put("created", now)
            put("updated", now)
        }
        return writableDatabase.insertOrThrow("notes", null, values)
    }

    fun update(id: Long, title: String, body: String, now: Long) {
        val values = ContentValues().apply {
            put("title", title)
            put("body", body)
            put("updated", now)
        }
        writableDatabase.update("notes", values, "id = ?", arrayOf(id.toString()))
    }

    fun setPinned(id: Long, pinned: Boolean) {
        val values = ContentValues().apply { put("pinned", if (pinned) 1 else 0) }
        writableDatabase.update("notes", values, "id = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
    }

    private companion object {
        const val VERSION = 1
    }
}
