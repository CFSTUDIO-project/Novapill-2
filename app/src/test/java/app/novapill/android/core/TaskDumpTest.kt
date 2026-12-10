package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskDumpTest {
    private val modern = """
        * Task{a1b2c3d #45 type=standard A=10171:com.android.chrome U=0 visible=true visibleRequested=true mode=freeform translucent=false sz=1}
        * Task{e4f5a6b #51 type=standard A=10202:com.whatsapp U=0 visible=false mode=fullscreen translucent=false sz=1}
        * Task{c0ffee0 #52 type=standard A=10171:com.android.chrome U=0 visible=true mode=fullscreen sz=1}
        some other line without a task
    """.trimIndent()

    private val older = "    * TaskRecord{9a8b7c #12 A=com.example.notes U=0 StackId=2 sz=1}"

    @Test
    fun readsModernLines() {
        val tasks = TaskDump.parse(modern)
        assertEquals(3, tasks.size)
        assertEquals(TaskInfo(45, "com.android.chrome", "freeform"), tasks[0])
        assertEquals("fullscreen", tasks[1].windowingMode)
    }

    @Test
    fun readsOlderLinesWithoutMode() {
        val tasks = TaskDump.parse(older)
        assertEquals(1, tasks.size)
        assertEquals(12, tasks[0].id)
        assertEquals("com.example.notes", tasks[0].packageName)
        assertNull(tasks[0].windowingMode)
    }

    @Test
    fun newestTaskWins() {
        val tasks = TaskDump.parse(modern)
        assertEquals(52, TaskDump.newestFor(tasks, "com.android.chrome")?.id)
        assertNull(TaskDump.newestFor(tasks, "com.missing.app"))
    }
}
