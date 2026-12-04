package app.novapill.android.system

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.SystemClock
import app.novapill.android.BuildConfig
import app.novapill.android.core.AppVersion
import app.novapill.android.core.InstallStatus
import app.novapill.android.core.ReleaseEntry
import app.novapill.android.core.ReleaseFeed
import app.novapill.android.core.TransferMath
import app.novapill.android.core.UpdateOffer
import app.novapill.android.core.UpdateProblem
import app.novapill.android.core.UpdateRules
import app.novapill.android.core.UpdateSource
import app.novapill.android.core.UpdateVerdict
import app.novapill.android.perm.Permissions
import app.novapill.android.settings.NovaSettings
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Where a failure happened, so "Try again" starts from the right step. */
enum class UpdateStage { CHECK, DOWNLOAD, INSTALL }

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val latest: String?, val checkedAt: Long) : UpdateState
    data class Available(val offer: UpdateOffer, val checkedAt: Long) : UpdateState
    data class Downloading(val offer: UpdateOffer, val done: Long, val total: Long, val bytesPerSecond: Double) : UpdateState
    data class Verifying(val offer: UpdateOffer) : UpdateState

    /** Downloaded and checked. Waiting for the person to start the install. */
    data class Ready(val offer: UpdateOffer) : UpdateState

    /** Handed to Android's installer. [waitingForYou] is true while Android's own dialog is on screen. */
    data class Installing(val offer: UpdateOffer, val waitingForYou: Boolean) : UpdateState
    data class Failed(val problem: UpdateProblem, val offer: UpdateOffer?, val stage: UpdateStage, val detail: String?) : UpdateState
}

/**
 * Looks for a newer NOVA PILL on this repository's GitHub releases, downloads it, checks it, and hands it to Android's
 * installer. It talks to github.com only, only when the person opens the app (at most twice a day) or taps a button,
 * and it never installs anything without Android's own confirmation.
 */
class UpdateEngine(
    private val context: Context,
    private val http: OkHttpClient,
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
) {
    /** The version that is running now. */
    val installed: AppVersion = AppVersion.parse(BuildConfig.VERSION_NAME) ?: AppVersion.ZERO

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _known = MutableStateFlow(readKnown())

    /** The newer version the last check found, as long as it is newer than the one running. Survives restarts. */
    val known: StateFlow<String?> = _known.asStateFlow()

    private var job: Job? = null

    @Volatile
    private var call: Call? = null

    @Volatile
    private var prompt: Intent? = null

    private val userAgent = "NovaPill/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE})"

    /** The shared client, except that it never follows a redirect from https to plain http. */
    private val secure: OkHttpClient by lazy { http.newBuilder().followSslRedirects(false).build() }

    private class UpdateFailure(val problem: UpdateProblem, val detail: String? = null) : Exception(detail)

    fun lastCheckMs(): Long = prefs.getLong(KEY_CHECKED, 0L)

    private fun readKnown(): String? {
        val found = prefs.getString(KEY_FOUND, null) ?: return null
        val version = AppVersion.parse(found) ?: return null
        return if (version > installed) found else null
    }

    private fun store(found: String?, at: Long) {
        val editor = prefs.edit().putLong(KEY_CHECKED, at)
        if (found != null) editor.putString(KEY_FOUND, found) else editor.remove(KEY_FOUND)
        editor.apply()
        _known.value = readKnown()
    }

    private fun busy(): Boolean {
        val s = _state.value
        return s is UpdateState.Checking || s is UpdateState.Downloading || s is UpdateState.Verifying || s is UpdateState.Installing
    }

    // ---------------------------------------------------------------------------------------------
    // Looking
    // ---------------------------------------------------------------------------------------------

    /** On opening the app: looks only if the person allows it and the last look is old enough. */
    fun autoCheckIfDue(settings: NovaSettings) {
        if (!settings.autoCheckUpdates) return
        if (!UpdateRules.isDue(lastCheckMs(), System.currentTimeMillis())) return
        check(settings.includePreReleases)
    }

    /** On opening the Updates page: look if there is nothing recent to show. */
    fun onPageOpened(includePre: Boolean) {
        val now = System.currentTimeMillis()
        when (val s = _state.value) {
            is UpdateState.Idle -> check(includePre)
            is UpdateState.Failed -> if (s.stage == UpdateStage.CHECK) check(includePre)
            is UpdateState.UpToDate -> if (now - s.checkedAt > STALE_MS) check(includePre)
            is UpdateState.Available -> if (now - s.checkedAt > STALE_MS) check(includePre)
            else -> Unit
        }
    }

    fun check(includePre: Boolean) {
        if (busy()) return
        _state.value = UpdateState.Checking
        job?.cancel()
        job = scope.launch {
            val started = SystemClock.elapsedRealtime()
            try {
                val releases = withContext(Dispatchers.IO) { fetchReleases() }
                // The checking screen stays up long enough to be seen. A flash would read as a glitch.
                val wait = MIN_CHECK_MS - (SystemClock.elapsedRealtime() - started)
                if (wait > 0L) delay(wait)
                val now = System.currentTimeMillis()
                when (val verdict = UpdateRules.evaluate(releases, installed, includePre)) {
                    is UpdateVerdict.Available -> {
                        store(verdict.offer.version.toString(), now)
                        _state.value = UpdateState.Available(verdict.offer, now)
                    }
                    is UpdateVerdict.UpToDate -> {
                        store(null, now)
                        clearDownloads()
                        _state.value = UpdateState.UpToDate(verdict.latest?.toString(), now)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                fail(e, null, UpdateStage.CHECK)
            }
        }
    }

    private fun fetchReleases(): List<ReleaseEntry> {
        val request = Request.Builder()
            .url(UpdateSource.API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", userAgent)
            .build()
        secure.newCall(request).execute().use { response ->
            val code = response.code
            if (code == 403 || code == 429) {
                val limited = code == 429 || response.header("x-ratelimit-remaining") == "0"
                throw UpdateFailure(if (limited) UpdateProblem.RATE_LIMITED else UpdateProblem.SERVER, "HTTP $code")
            }
            if (!response.isSuccessful) throw UpdateFailure(UpdateProblem.SERVER, "HTTP $code")
            val text = response.peekBody(MAX_FEED_BYTES).string()
            return ReleaseFeed.parse(text) ?: throw UpdateFailure(UpdateProblem.SERVER, "unreadable answer")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Downloading
    // ---------------------------------------------------------------------------------------------

    fun download() {
        if (busy()) return
        val offer = when (val s = _state.value) {
            is UpdateState.Available -> s.offer
            is UpdateState.Failed -> s.offer ?: return
            else -> return
        }
        startDownload(offer)
    }

    private fun startDownload(offer: UpdateOffer) {
        job?.cancel()
        _state.value = UpdateState.Downloading(offer, 0L, offer.sizeBytes, 0.0)
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { fetchApk(offer) }
                ensureActive()
                _state.value = UpdateState.Verifying(offer)
                val started = SystemClock.elapsedRealtime()
                withContext(Dispatchers.IO) { verify(offer, file) }
                val rest = MIN_VERIFY_MS - (SystemClock.elapsedRealtime() - started)
                if (rest > 0L) delay(rest)
                ensureActive()
                _state.value = UpdateState.Ready(offer)
                // With installs already allowed there is nothing left to ask here: Android shows its own confirmation next.
                if (Permissions.canInstallApps(context)) install()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                clearDownloads()
                fail(e, offer, UpdateStage.DOWNLOAD)
            }
        }
    }

    private suspend fun fetchApk(offer: UpdateOffer): File {
        val dir = downloadDir()
        dir.deleteRecursively()
        if (!dir.mkdirs() && !dir.isDirectory) throw UpdateFailure(UpdateProblem.STORAGE, "no folder for the file")
        val target = apkFile(offer)
        val part = File(dir, target.name + ".part")
        if (offer.sizeBytes > 0L && dir.usableSpace < offer.sizeBytes * 2L + EXTRA_SPACE) {
            throw UpdateFailure(UpdateProblem.STORAGE, "not enough free space")
        }
        // Downloads can take longer than the 15 seconds the shared client allows for a whole call.
        val client = secure.newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).readTimeout(25, TimeUnit.SECONDS).build()
        val request = Request.Builder()
            .url(offer.asset.url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/octet-stream")
            .build()
        val running = client.newCall(request)
        call = running
        try {
            running.execute().use { response ->
                if (!response.isSuccessful) throw UpdateFailure(UpdateProblem.SERVER, "HTTP ${response.code}")
                val body = response.body ?: throw UpdateFailure(UpdateProblem.SERVER, "empty answer")
                val total = body.contentLength().takeIf { it > 0L } ?: offer.sizeBytes
                val buffer = ByteArray(BUFFER)
                var done = 0L
                var speed = 0.0
                var tickAt = SystemClock.elapsedRealtime()
                var tickBytes = 0L
                body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            val now = SystemClock.elapsedRealtime()
                            if (now - tickAt >= TICK_MS) {
                                speed = TransferMath.smooth(speed, (done - tickBytes) * 1000.0 / (now - tickAt))
                                tickAt = now
                                tickBytes = done
                                if (_state.value is UpdateState.Downloading) {
                                    _state.value = UpdateState.Downloading(offer, done, total, speed)
                                }
                            }
                        }
                        out.flush()
                        out.fd.sync()
                    }
                }
                if (_state.value is UpdateState.Downloading) {
                    _state.value = UpdateState.Downloading(offer, done, total, speed)
                }
            }
        } finally {
            call = null
        }
        if (!part.renameTo(target)) throw UpdateFailure(UpdateProblem.STORAGE, "could not save the file")
        return target
    }

    /** The file must be whole, match GitHub's checksum when there is one, be this app, and carry the same signing key. */
    @Suppress("DEPRECATION")
    private fun verify(offer: UpdateOffer, file: File) {
        if (offer.sizeBytes > 0L && file.length() != offer.sizeBytes) {
            throw UpdateFailure(UpdateProblem.NOT_COMPLETE, "${file.length()} of ${offer.sizeBytes} bytes")
        }
        val expected = offer.asset.sha256
        if (expected != null && !sha256(file).equals(expected, ignoreCase = true)) throw UpdateFailure(UpdateProblem.CHECKSUM)

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw UpdateFailure(UpdateProblem.NOT_THIS_APP, "not a readable package")
        if (archive.packageName != context.packageName) throw UpdateFailure(UpdateProblem.NOT_THIS_APP, archive.packageName)

        val archiveCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        if (archiveCode < BuildConfig.VERSION_CODE.toLong()) {
            throw UpdateFailure(UpdateProblem.OLDER_BUILD, "$archiveCode is older than ${BuildConfig.VERSION_CODE}")
        }

        // Android refuses an update signed by another key. Say so now, in words, instead of after the installer failed.
        val mine = try {
            signers(pm.getPackageInfo(context.packageName, flags), installedApp = true)
        } catch (_: Exception) {
            emptySet()
        }
        val theirs = signers(archive, installedApp = false)
        if (mine.isNotEmpty() && theirs.isNotEmpty() && mine.none { it in theirs }) throw UpdateFailure(UpdateProblem.SIGNATURE)
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo, installedApp: Boolean): Set<String> {
        val list: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo
            when {
                signing == null -> null
                signing.hasMultipleSigners() -> signing.apkContentsSigners
                installedApp -> signing.signingCertificateHistory ?: signing.apkContentsSigners
                else -> signing.apkContentsSigners
            }
        } else {
            info.signatures
        }
        if (list == null) return emptySet()
        val out = HashSet<String>()
        for (signature in list) {
            out.add(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).toHex())
        }
        return out
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { String.format("%02x", it) }

    /** Stops a download that is running. The file is removed and the update is offered again. */
    fun cancel() {
        val offer = when (val s = _state.value) {
            is UpdateState.Downloading -> s.offer
            is UpdateState.Verifying -> s.offer
            else -> return
        }
        job?.cancel()
        call?.cancel()
        clearDownloads()
        _state.value = UpdateState.Available(offer, lastCheckMs())
    }

    // ---------------------------------------------------------------------------------------------
    // Installing
    // ---------------------------------------------------------------------------------------------

    /** Hands the checked file to Android's installer. Android asks the person before it replaces anything. */
    fun install() {
        val offer = when (val s = _state.value) {
            is UpdateState.Ready -> s.offer
            is UpdateState.Failed -> {
                val kept = s.offer
                if (s.stage != UpdateStage.INSTALL || kept == null) return
                kept
            }
            else -> return
        }
        val file = apkFile(offer)
        if (!file.isFile) {
            startDownload(offer)
            return
        }
        if (!Permissions.canInstallApps(context)) {
            _state.value = UpdateState.Failed(UpdateProblem.INSTALL_BLOCKED, offer, UpdateStage.INSTALL, null)
            return
        }
        prompt = null
        _state.value = UpdateState.Installing(offer, waitingForYou = false)
        job?.cancel()
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) { commit(file) }
                // Android answers through InstallResultReceiver. If nothing comes, do not leave the screen waiting for good.
                delay(ANSWER_WAIT_MS)
                val now = _state.value
                if (now is UpdateState.Installing && !now.waitingForYou) {
                    _state.value = UpdateState.Failed(UpdateProblem.INSTALL_FAILED, offer, UpdateStage.INSTALL, "Android did not answer")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                fail(e, offer, UpdateStage.INSTALL)
            }
        }
    }

    private fun commit(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        // From the second update on, when this app was the installer, Android can skip its dialog.
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("nova-pill.apk", 0L, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, InstallResultReceiver::class.java).setAction(ACTION_RESULT)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            try {
                installer.abandonSession(id)
            } catch (_: Exception) {
                // already gone
            }
            throw e
        }
    }

    /** Called by [InstallResultReceiver] with Android's answer. */
    fun onInstallResult(intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val offer = offerOf(_state.value)
        when (status) {
            InstallStatus.PENDING_USER_ACTION -> {
                val confirm = readPrompt(intent)
                if (confirm == null) {
                    _state.value = UpdateState.Failed(UpdateProblem.INSTALL_FAILED, offer, UpdateStage.INSTALL, "no install dialog")
                } else {
                    prompt = confirm
                    openPrompt(confirm, offer)
                }
            }
            InstallStatus.SUCCESS -> {
                // Android replaces the app and closes it. If this process lives on for a moment, it forgets the update.
                store(null, System.currentTimeMillis())
                clearDownloads()
                _state.value = UpdateState.Idle
            }
            else -> {
                _state.value = UpdateState.Failed(InstallStatus.problemFor(status), offer, UpdateStage.INSTALL, message?.take(160))
            }
        }
    }

    /** Shows Android's install dialog again, for a person who dismissed it by accident or never saw it. */
    fun reopenPrompt() {
        val confirm = prompt ?: return
        openPrompt(confirm, offerOf(_state.value))
    }

    private fun openPrompt(confirm: Intent, offer: UpdateOffer?) {
        try {
            context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            if (offer != null) _state.value = UpdateState.Installing(offer, waitingForYou = true)
        } catch (e: Exception) {
            diagnostics.error("update-prompt", e)
            if (offer != null) _state.value = UpdateState.Failed(UpdateProblem.INSTALL_BLOCKED, offer, UpdateStage.INSTALL, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun readPrompt(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        }

    private fun offerOf(state: UpdateState): UpdateOffer? = when (state) {
        is UpdateState.Available -> state.offer
        is UpdateState.Downloading -> state.offer
        is UpdateState.Verifying -> state.offer
        is UpdateState.Ready -> state.offer
        is UpdateState.Installing -> state.offer
        is UpdateState.Failed -> state.offer
        else -> null
    }

    // ---------------------------------------------------------------------------------------------
    // After a failure
    // ---------------------------------------------------------------------------------------------

    /** "Try again" from the step that failed. */
    fun retry(includePre: Boolean) {
        val s = _state.value as? UpdateState.Failed ?: return
        when (s.stage) {
            UpdateStage.CHECK -> check(includePre)
            UpdateStage.DOWNLOAD -> {
                val offer = s.offer
                if (offer != null) startDownload(offer) else check(includePre)
            }
            UpdateStage.INSTALL -> install()
        }
    }

    private fun fail(e: Exception, offer: UpdateOffer?, stage: UpdateStage) {
        if (e !is UpdateFailure) diagnostics.error("update-${stage.name.lowercase()}", e)
        _state.value = UpdateState.Failed(problemOf(e, stage), offer, stage, (e as? UpdateFailure)?.detail)
    }

    private fun problemOf(e: Exception, stage: UpdateStage): UpdateProblem = when {
        e is UpdateFailure -> e.problem
        stage == UpdateStage.INSTALL -> UpdateProblem.INSTALL_FAILED
        e is IOException && (e.message.orEmpty().contains("ENOSPC") || e.message.orEmpty().contains("No space left")) -> UpdateProblem.STORAGE
        e is IOException -> UpdateProblem.OFFLINE
        else -> UpdateProblem.SERVER
    }

    // ---------------------------------------------------------------------------------------------
    // Files
    // ---------------------------------------------------------------------------------------------

    private fun downloadDir(): File = File(context.cacheDir, "updates")

    private fun apkFile(offer: UpdateOffer): File = File(downloadDir(), "NOVA-PILL-${offer.version}.apk")

    private fun clearDownloads() {
        try {
            downloadDir().deleteRecursively()
        } catch (_: Exception) {
            // a leftover file in the cache is harmless
        }
    }

    private companion object {
        const val PREFS = "updates"
        const val KEY_CHECKED = "checkedAt"
        const val KEY_FOUND = "found"
        const val ACTION_RESULT = "app.novapill.android.UPDATE_INSTALL_RESULT"
        const val MIN_CHECK_MS = 1_100L
        const val MIN_VERIFY_MS = 900L
        const val STALE_MS = 30L * 60L * 1000L
        const val MAX_FEED_BYTES = 2_000_000L
        const val BUFFER = 64 * 1024
        const val TICK_MS = 120L
        const val EXTRA_SPACE = 8_000_000L
        const val ANSWER_WAIT_MS = 30_000L
    }
}
