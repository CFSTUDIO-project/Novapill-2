package app.novapill.android.shell

import android.content.Context
import android.content.pm.PackageManager
import app.novapill.android.core.ShellResult
import app.novapill.android.perm.ShizukuState
import app.novapill.android.perm.ShizukuStatus
import app.novapill.android.system.ShellLink
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_OUTPUT_CHARS = 262_144

/** What happened when the app asked Shizuku for permission. */
enum class PermissionAsk {
    /** Shizuku shows its own dialog; the answer arrives through [ShizukuShell.state]. */
    ASKED,

    /** The user chose "don't ask again" earlier: the only way back is inside the Shizuku app. */
    DENIED_BEFORE,
    FAILED,
}

/**
 * The one door to the shell that Shizuku opens. Everything here is optional: when Shizuku is missing, stopped or not
 * allowed, [exec] returns an "unavailable" result and the caller falls back to something honest (Android's own page).
 * Commands run on the IO dispatcher with a hard time limit, and a command that hangs is destroyed.
 */
class ShizukuShell(private val context: Context, private val diagnostics: Diagnostics) {
    private val _state = MutableStateFlow(ShizukuState.NOT_INSTALLED)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private var listening = false
    private val onBinder = Shizuku.OnBinderReceivedListener { refresh() }
    private val onDead = Shizuku.OnBinderDeadListener { refresh() }
    private val onPermission = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    fun start() {
        if (!listening) {
            try {
                Shizuku.addBinderReceivedListenerSticky(onBinder)
                Shizuku.addBinderDeadListener(onDead)
                Shizuku.addRequestPermissionResultListener(onPermission)
                listening = true
            } catch (t: Throwable) {
                diagnostics.error("shizuku", t)
            }
        }
        refresh()
    }

    fun stop() {
        if (!listening) return
        try {
            Shizuku.removeBinderReceivedListener(onBinder)
            Shizuku.removeBinderDeadListener(onDead)
            Shizuku.removeRequestPermissionResultListener(onPermission)
        } catch (t: Throwable) {
            diagnostics.error("shizuku", t)
        }
        listening = false
    }

    fun refresh() {
        _state.value = ShizukuStatus.read(context)
    }

    fun link(): ShellLink = when (_state.value) {
        ShizukuState.NOT_INSTALLED -> ShellLink.MISSING
        ShizukuState.NOT_RUNNING -> ShellLink.STOPPED
        ShizukuState.PERMISSION_NEEDED -> ShellLink.NEEDS_PERMISSION
        ShizukuState.READY -> ShellLink.READY
    }

    /** True when a command can run right now. It asks the live connection, not the last remembered state. */
    fun ready(): Boolean {
        val ok = try {
            Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        if (ok != (_state.value == ShizukuState.READY)) refresh()
        return ok
    }

    fun requestPermission(): PermissionAsk = try {
        when {
            Shizuku.isPreV11() -> PermissionAsk.FAILED
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> PermissionAsk.ASKED
            Shizuku.shouldShowRequestPermissionRationale() -> PermissionAsk.DENIED_BEFORE
            else -> {
                Shizuku.requestPermission(REQUEST_CODE)
                PermissionAsk.ASKED
            }
        }
    } catch (t: Throwable) {
        diagnostics.error("shizuku", t)
        PermissionAsk.FAILED
    }

    /** Runs [command] with `sh -c` as the Shizuku user (shell or root). Never throws. */
    suspend fun exec(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult =
        withContext(Dispatchers.IO) { execBlocking(command, timeoutMs) }

    private fun execBlocking(command: String, timeoutMs: Long): ShellResult {
        if (!ready()) return ShellResult.unavailable("Shizuku is not ready")
        val process = try {
            spawn(command)
        } catch (t: Throwable) {
            diagnostics.error("shizuku", t)
            return ShellResult.unavailable("Shizuku could not start the command")
        }
        val out = Drain(process.inputStream, "nova-sh-out")
        val err = Drain(process.errorStream, "nova-sh-err")
        out.start()
        err.start()
        val finished = out.await(timeoutMs)
        if (!finished) destroy(process)
        err.await(if (finished) 1_500L else 300L)
        val exit = if (finished) exitCodeOf(process) else -1
        out.close()
        err.close()
        return ShellResult(exit, out.text().trim(), err.text().trim(), timedOut = !finished)
    }

    private fun spawn(command: String): Process {
        val method = newProcess ?: throw IllegalStateException("Shizuku.newProcess was not found")
        return method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
    }

    private fun destroy(process: Process) {
        try {
            process.destroy()
        } catch (_: Throwable) {
            // the command is abandoned either way
        }
    }

    /** The streams ended, so the process is done; the wait is only there to read its exit code, and it is bounded. */
    private fun exitCodeOf(process: Process): Int {
        val code = AtomicInteger(-1)
        val waiter = Thread({
            try {
                code.set(process.waitFor())
            } catch (_: Throwable) {
                code.set(-1)
            }
        }, "nova-sh-wait")
        waiter.isDaemon = true
        waiter.start()
        waiter.join(1_500L)
        return code.get()
    }

    /** Reads one stream to its end on its own thread, so a full pipe can never stall the command. */
    private class Drain(private val stream: InputStream, name: String) {
        private val buffer = StringBuilder()
        private val thread = Thread({ pump() }, name).also { it.isDaemon = true }

        fun start() = thread.start()

        /** True when the stream ended within [ms]. */
        fun await(ms: Long): Boolean {
            thread.join(ms)
            return !thread.isAlive
        }

        fun text(): String = synchronized(buffer) { buffer.toString() }

        fun close() {
            try {
                stream.close()
            } catch (_: Exception) {
                // already closed
            }
        }

        private fun pump() {
            try {
                val chunk = CharArray(4096)
                val reader = stream.bufferedReader()
                while (true) {
                    val n = reader.read(chunk)
                    if (n < 0) break
                    synchronized(buffer) {
                        if (buffer.length < MAX_OUTPUT_CHARS) buffer.append(chunk, 0, n)
                    }
                }
            } catch (_: Exception) {
                // the stream was closed under us (timeout) or the process died
            }
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 8_000L
        private const val REQUEST_CODE = 7311

        /**
         * Shizuku 13 made `newProcess` private because it wants apps to bind a user service instead. A user service
         * needs its own process and AIDL for a one-line command, so the private method is called by reflection. If a
         * later Shizuku removes it, every command reports "unavailable" and the sheets fall back to Android's pages.
         */
        private val newProcess: Method? by lazy {
            try {
                Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java,
                ).also { it.isAccessible = true }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
