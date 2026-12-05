package app.novapill.android.overlay.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.novapill.android.NovaGraph
import app.novapill.android.core.BrowserLogic
import app.novapill.android.data.BrowserPrefs
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.delay

/**
 * Everything the floating browser knows. The WebView itself is built by [createWebView] inside the window and only
 * reaches back here through [BrowserClient] and [BrowserChrome]; the rest is state the Compose UI reads.
 */
@Stable
internal class BrowserModel(
    private val context: Context,
    private val prefs: BrowserPrefs,
) {
    private var web: WebView? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingReveal = false

    /** True while the start page covers the WebView (nothing opened yet, or the person asked for it). */
    var showStart by mutableStateOf(true)
        private set
    var url by mutableStateOf("")
        private set
    var pageTitle by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var canBack by mutableStateOf(false)
        private set
    var canForward by mutableStateOf(false)
        private set
    var desktop by mutableStateOf(prefs.desktop)
        private set
    var engine by mutableStateOf(prefs.engine)
        private set
    var recent by mutableStateOf(prefs.recent)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var customView by mutableStateOf<View?>(null)
        private set
    var addressFocused by mutableStateOf(false)
        private set
    var armedClear by mutableStateOf(false)
        private set

    /** Bumped when the WebView has to be rebuilt (its renderer died). */
    var generation by mutableIntStateOf(0)
        private set

    var address by mutableStateOf(TextFieldValue(""))
    var menuOpen by mutableStateOf(false)
    var hint by mutableStateOf<String?>(null)

    /** The last error text, kept so the error pane can fade out without its words vanishing first. */
    var lastError: String = ""
        private set

    val hasPage: Boolean get() = url.isNotEmpty()
    val canGoBackNow: Boolean get() = customView != null || error != null || (showStart && hasPage) || canBack
    val addressText: String get() = if (showStart || url.isEmpty()) "" else BrowserLogic.displayHost(url)

    // ---- building and dropping the WebView -------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(ctx: Context): WebView {
        val view = NovaWebView(ctx)
        val settings = view.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.setGeolocationEnabled(false)
        applyUserAgent(view)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.webViewClient = BrowserClient(this)
        view.webChromeClient = BrowserChrome(this)
        view.setDownloadListener { target, agent, disposition, mime, _ -> download(target, agent, disposition, mime) }
        view.onBack = {
            if (canGoBackNow) {
                back()
                true
            } else {
                false
            }
        }
        web = view
        return view
    }

    fun release(view: WebView) {
        if (web === view) web = null
        customCallback?.let { callback -> runCatching { callback.onCustomViewHidden() } }
        customCallback = null
        customView = null
        try {
            view.stopLoading()
            view.webViewClient = WebViewClient()
            view.webChromeClient = null
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        } catch (_: RuntimeException) {
            // A WebView that is already gone has nothing left to release.
        }
    }

    private fun applyUserAgent(view: WebView) {
        val base = WebSettings.getDefaultUserAgent(context)
        view.settings.userAgentString =
            if (desktop) BrowserLogic.desktopUserAgent(base) else BrowserLogic.mobileUserAgent(base)
    }

    // ---- what the person does --------------------------------------------------------------------------------

    /** Opens an address that is already resolved (a quick link, a recent site, or the address bar's result). */
    fun open(target: String) {
        menuOpen = false
        error = null
        pendingReveal = showStart
        url = target
        web?.loadUrl(target)
    }

    fun submit() {
        val target = BrowserLogic.resolve(address.text, engine) ?: return
        open(target)
    }

    fun back() {
        when {
            customView != null -> hideCustom()
            error != null -> {
                error = null
                if (!canBack) showStart = true
            }
            showStart && hasPage -> showStart = false
            canBack -> web?.goBack()
        }
    }

    fun forward() {
        if (!canForward) return
        showStart = false
        web?.goForward()
    }

    fun reloadOrStop() {
        val view = web ?: return
        when {
            loading -> {
                view.stopLoading()
                loading = false
                progress = 0
            }
            error != null -> retry()
            else -> view.reload()
        }
    }

    fun retry() {
        error = null
        if (!hasPage) return
        pendingReveal = showStart
        web?.loadUrl(url)
    }

    fun home() {
        menuOpen = false
        error = null
        pendingReveal = false
        showStart = true
    }

    fun onAddressFocus(focused: Boolean) {
        if (focused == addressFocused) return
        addressFocused = focused
        if (focused) {
            menuOpen = false
            val text = if (showStart) "" else url
            address = TextFieldValue(text, TextRange(0, text.length))
        }
    }

    fun toggleDesktop() {
        desktop = !desktop
        prefs.desktop = desktop
        menuOpen = false
        web?.let { view ->
            applyUserAgent(view)
            if (hasPage && error == null) view.reload()
        }
        hint = if (desktop) "Desktop site is on" else "Mobile site is on"
    }

    fun cycleEngine() {
        engine = engine.next()
        prefs.engine = engine
        hint = "Searching with ${engine.label}"
    }

    fun copyLink() {
        if (!hasPage) return
        menuOpen = false
        hint = try {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Link", url))
            "Link copied"
        } catch (_: RuntimeException) {
            "Android did not allow copying"
        }
    }

    fun share() {
        if (!hasPage) return
        menuOpen = false
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        if (!IntentLauncher.start(context, Intent.createChooser(send, "Share link"))) hint = "No app can take this link"
    }

    fun openExternal() {
        if (!hasPage) return
        menuOpen = false
        if (!IntentLauncher.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) hint = "No app can open this link"
    }

    /** The first tap arms the button and says what will go; the second one, within a few seconds, does it. */
    fun clearData() {
        if (!armedClear) {
            armedClear = true
            hint = "Tap again to clear cookies, cache and recent sites"
            return
        }
        armedClear = false
        menuOpen = false
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        web?.clearCache(true)
        web?.clearHistory()
        prefs.clearRecent()
        recent = emptyList()
        canBack = false
        canForward = false
        hint = "Cookies, cache and recent sites cleared"
    }

    fun disarmClear() {
        armedClear = false
    }

    fun clearRecent() {
        prefs.clearRecent()
        recent = emptyList()
    }

    fun say(message: String?) {
        if (!message.isNullOrBlank()) hint = message.take(80)
    }

    // ---- what the WebView reports ----------------------------------------------------------------------------

    fun shouldOverride(target: String, gesture: Boolean): Boolean = when (BrowserLogic.classify(target)) {
        BrowserLogic.UrlAction.LOAD -> false
        BrowserLogic.UrlAction.BLOCK -> true
        BrowserLogic.UrlAction.HAND_OFF -> {
            if (gesture) handOff(target)
            true
        }
    }

    fun onStarted(started: String?) {
        if (started == null || !BrowserLogic.isWebUrl(started)) return
        loading = true
        error = null
        progress = 6
        pageTitle = ""
        url = started
    }

    fun onProgress(value: Int) {
        if (loading) progress = value
        if (value >= REVEAL_AT) reveal()
    }

    fun onCommit() {
        reveal()
    }

    fun onFinished(view: WebView, finished: String?) {
        loading = false
        progress = 100
        reveal()
        sync(view)
        if (error == null && finished != null && BrowserLogic.isWebUrl(finished)) {
            prefs.visited(finished)
            recent = prefs.recent
        }
    }

    fun sync(view: WebView) {
        canBack = view.canGoBack()
        canForward = view.canGoForward()
        view.url?.takeIf { BrowserLogic.isWebUrl(it) }?.let { url = it }
    }

    fun onTitle(title: String?) {
        pageTitle = title.orEmpty()
    }

    fun onFailed(code: Int) {
        val message = BrowserLogic.errorMessage(code) ?: return
        fail(message)
    }

    fun onCrashed() {
        fail("The page used too much memory and was stopped.")
        canBack = false
        canForward = false
        generation++
    }

    fun showCustom(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customCallback = callback
    }

    fun hideCustom() {
        val callback = customCallback
        customCallback = null
        customView = null
        if (callback != null) runCatching { callback.onCustomViewHidden() }
    }

    private fun fail(message: String) {
        lastError = message
        error = message
        loading = false
    }

    private fun reveal() {
        if (pendingReveal) {
            pendingReveal = false
            showStart = false
        }
    }

    private fun handOff(target: String) {
        val opened = try {
            if (target.startsWith("intent:", ignoreCase = true)) {
                val parsed = Intent.parseUri(target, Intent.URI_INTENT_SCHEME)
                parsed.addCategory(Intent.CATEGORY_BROWSABLE)
                parsed.component = null
                parsed.selector = null
                val fallback = parsed.getStringExtra("browser_fallback_url")
                when {
                    IntentLauncher.start(context, parsed) -> true
                    fallback != null && BrowserLogic.isWebUrl(fallback) -> {
                        open(fallback)
                        true
                    }
                    else -> false
                }
            } else {
                IntentLauncher.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(target)))
            }
        } catch (_: Exception) {
            false
        }
        if (!opened) hint = "No app can open this link"
    }

    private fun download(target: String, agent: String?, disposition: String?, mime: String?) {
        if (!BrowserLogic.isWebUrl(target)) {
            hint = "This file cannot be saved from here"
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            handOff(target)
            return
        }
        try {
            val name = URLUtil.guessFileName(target, disposition, mime)
            val request = DownloadManager.Request(Uri.parse(target))
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            if (!mime.isNullOrBlank()) request.setMimeType(mime)
            CookieManager.getInstance().getCookie(target)?.let { request.addRequestHeader("Cookie", it) }
            if (!agent.isNullOrBlank()) request.addRequestHeader("User-Agent", agent)
            context.getSystemService(DownloadManager::class.java).enqueue(request)
            hint = "Downloading $name"
        } catch (_: RuntimeException) {
            handOff(target)
        }
    }

    private companion object {
        const val REVEAL_AT = 60
    }
}

/** A WebView whose system Back key walks the page history first, so Back does not close the window by surprise. */
private class NovaWebView(context: Context) : WebView(context) {
    var onBack: (() -> Boolean)? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && onBack?.invoke() == true) return true
        return super.onKeyDown(keyCode, event)
    }
}

private class BrowserClient(private val model: BrowserModel) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val req = request ?: return false
        return model.shouldOverride(req.url.toString(), req.hasGesture())
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        model.onStarted(url)
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        model.onCommit()
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        if (view != null) model.onFinished(view, url)
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        if (view != null) model.sync(view)
    }

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        if (request?.isForMainFrame == true && error != null) model.onFailed(error.errorCode)
    }

    // The default for an invalid certificate is to cancel the load, which is what we want; the error code that
    // follows for the page itself is turned into words by onReceivedError.

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        // Returning true keeps the app alive when the page's renderer dies; the window builds a fresh WebView.
        model.onCrashed()
        return true
    }
}

private class BrowserChrome(private val model: BrowserModel) : WebChromeClient() {
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        model.onProgress(newProgress)
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        model.onTitle(title)
    }

    override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
        if (view == null || callback == null) return
        model.showCustom(view, callback)
    }

    override fun onHideCustomView() {
        model.hideCustom()
    }

    // Sites do not get the camera, the microphone or the location from a floating window.
    override fun onPermissionRequest(request: PermissionRequest?) {
        request?.deny()
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
        callback?.invoke(origin, false, false)
    }

    // The system dialogs of a page need an Activity; here an alert becomes a hint and the questions are declined.
    override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
        model.say(message)
        result?.confirm()
        return true
    }

    override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
        result?.cancel()
        return true
    }

    override fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?,
    ): Boolean {
        result?.cancel()
        return true
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?,
    ): Boolean {
        filePathCallback?.onReceiveValue(null)
        model.say("Picking files does not work in this window")
        return true
    }
}

// ---- the window ---------------------------------------------------------------------------------------------

@Composable
internal fun FloatingBrowserWindow(handle: FloatingHandle) {
    val model = remember { BrowserModel(handle.context, NovaGraph.browser) }
    LaunchedEffect(model.hint) {
        if (model.hint != null) {
            delay(2600)
            model.hint = null
        }
    }
    LaunchedEffect(model.armedClear) {
        if (model.armedClear) {
            delay(3200)
            model.disarmClear()
        }
    }
    BackToHistory(model, onExit = { handle.close() })
    val onPage = !model.showStart && model.url.isNotEmpty()
    FloatingFrame(
        title = if (onPage) model.pageTitle.ifBlank { BrowserLogic.displayHost(model.url) } else "BROWSER",
        buttonsZone = 56.dp,
        headerHeight = 44.dp,
        titleStyle = if (onPage) NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp) else NovaType.Label,
        buttons = {
            RoundButton(
                NovaIcon.CLOSE,
                "Close browser",
                { handle.close() },
                size = 36.dp,
                container = NovaColors.Surface3,
                iconSize = 15.dp,
            )
        },
    ) {
        BrowserToolbar(model)
        BrowserMenu(model)
        BrowserCard(model, Modifier.weight(1f))
    }
}

/**
 * Android 13+ delivers the system Back gesture to a callback, not as a key press, because the app opts in to it.
 * While the browser window has the keyboard focus, Back walks the page history and, with nothing left to go back
 * to, closes the window. Before Android 13 the same thing happens through [NovaWebView]'s key handler.
 */
@Composable
private fun BackToHistory(model: BrowserModel, onExit: () -> Unit) {
    val view = LocalView.current
    val exit by rememberUpdatedState(onExit)
    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onDispose { }
        } else {
            val dispatcher = view.findOnBackInvokedDispatcher()
            val callback = OnBackInvokedCallback {
                if (model.canGoBackNow) model.back() else exit()
            }
            dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
        }
    }
}

@Composable
private fun BrowserToolbar(model: BrowserModel) {
    val menuBackground by animateColorAsState(
        targetValue = if (model.menuOpen) NovaColors.Surface3 else Color.Transparent,
        animationSpec = tween(160),
        label = "menuBackground",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(
            NovaIcon.CHEVRON_LEFT,
            "Go back",
            { model.back() },
            size = 36.dp,
            iconSize = 18.dp,
            enabled = model.canGoBackNow,
        )
        RoundButton(
            NovaIcon.CHEVRON_RIGHT,
            "Go forward",
            { model.forward() },
            size = 36.dp,
            iconSize = 18.dp,
            enabled = model.canForward,
        )
        AddressBar(model, Modifier.weight(1f).padding(horizontal = 4.dp))
        ReloadButton(model)
        RoundButton(
            NovaIcon.MORE,
            if (model.menuOpen) "Close menu" else "Open menu",
            { model.menuOpen = !model.menuOpen },
            size = 36.dp,
            iconSize = 18.dp,
            container = menuBackground,
        )
    }
}

/** The address capsule. While a page loads, a crimson wash sweeps through it, so the progress sits where the eyes are. */
@Composable
private fun AddressBar(model: BrowserModel, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val fraction = remember { Animatable(0f) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(model.loading) {
        if (model.loading) {
            fraction.snapTo(0.04f)
            shown.animateTo(1f, tween(100))
        } else if (shown.value > 0f) {
            fraction.animateTo(1f, tween(180))
            shown.animateTo(0f, tween(280))
            fraction.snapTo(0f)
        }
    }
    LaunchedEffect(model.loading, model.progress) {
        if (model.loading) fraction.animateTo(maxOf(model.progress, 8) / 100f, tween(260))
    }
    val textStyle = NovaType.Body.copy(color = NovaColors.Text1, fontSize = 13.sp, lineHeight = 18.sp)
    val value = if (model.addressFocused) model.address else TextFieldValue(model.addressText)
    val leading = when {
        model.showStart || model.url.isEmpty() -> NovaIcon.SEARCH
        BrowserLogic.isSecure(model.url) -> NovaIcon.SHIELD
        else -> NovaIcon.GLOBE
    }
    Row(
        modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(NovaColors.Surface3)
            .drawBehind {
                val reach = this.size.width * fraction.value
                if (reach > 0f && shown.value > 0f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                NovaColors.Crimson.copy(alpha = 0.08f),
                                NovaColors.Crimson.copy(alpha = 0.38f),
                            ),
                            startX = 0f,
                            endX = reach,
                        ),
                        size = Size(reach, this.size.height),
                        alpha = shown.value,
                    )
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(targetState = leading, animationSpec = tween(160), label = "addressIcon") { icon ->
            NovaIconView(icon, NovaColors.Text3, size = 15.dp)
        }
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = { if (model.addressFocused) model.address = it },
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(NovaColors.Crimson),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(
                onGo = {
                    model.submit()
                    focus.clearFocus()
                },
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        PillText("Search or type an address", textStyle, color = NovaColors.Text4)
                    }
                    inner()
                }
            },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { model.onAddressFocus(it.isFocused) },
        )
    }
}

@Composable
private fun ReloadButton(model: BrowserModel) {
    val enabled = model.hasPage
    Box(
        Modifier
            .size(36.dp)
            .pressable(
                enabled = enabled,
                label = if (model.loading) "Stop loading" else "Reload page",
                pressedScale = 0.88f,
                wash = Color.White.copy(alpha = 0.16f),
                onClick = { model.reloadOrStop() },
            )
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = model.loading, animationSpec = tween(160), label = "reloadIcon") { loading ->
            NovaIconView(
                if (loading) NovaIcon.CLOSE else NovaIcon.RESET,
                NovaColors.Text1.copy(alpha = if (enabled) 1f else 0.35f),
                size = 17.dp,
            )
        }
    }
}

private enum class Tone { NORMAL, ACTIVE, DANGER }

@Composable
private fun BrowserMenu(model: BrowserModel) {
    AnimatedVisibility(
        visible = model.menuOpen,
        enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 600f)) + fadeIn(tween(140)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(100)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuChip("Start page", NovaIcon.HOME, { model.home() })
            MenuChip(
                "Desktop site",
                NovaIcon.DESKTOP,
                { model.toggleDesktop() },
                if (model.desktop) Tone.ACTIVE else Tone.NORMAL,
            )
            MenuChip("Copy link", NovaIcon.COPY, { model.copyLink() }, enabled = model.hasPage)
            MenuChip("Share link", NovaIcon.SHARE, { model.share() }, enabled = model.hasPage)
            MenuChip("Open in browser", NovaIcon.OPEN, { model.openExternal() }, enabled = model.hasPage)
            MenuChip("Search with ${model.engine.label}", NovaIcon.SEARCH, { model.cycleEngine() })
            // The one action that cannot be taken back sits apart, last.
            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(NovaColors.Hairline),
            )
            MenuChip(
                if (model.armedClear) "Tap again to clear" else "Clear browsing data",
                NovaIcon.TRASH,
                { model.clearData() },
                if (model.armedClear) Tone.DANGER else Tone.NORMAL,
            )
        }
    }
}

@Composable
private fun MenuChip(
    text: String,
    icon: NovaIcon,
    onClick: () -> Unit,
    tone: Tone = Tone.NORMAL,
    enabled: Boolean = true,
) {
    val container by animateColorAsState(
        targetValue = when (tone) {
            Tone.NORMAL -> NovaColors.Surface3
            Tone.ACTIVE -> NovaColors.Crimson.copy(alpha = 0.24f)
            Tone.DANGER -> NovaColors.Danger.copy(alpha = 0.24f)
        },
        animationSpec = tween(160),
        label = "chipContainer",
    )
    val content by animateColorAsState(
        targetValue = when (tone) {
            Tone.NORMAL -> NovaColors.Text1
            Tone.ACTIVE -> NovaColors.Crimson
            Tone.DANGER -> NovaColors.Danger
        },
        animationSpec = tween(160),
        label = "chipContent",
    )
    PillButton(
        text,
        onClick,
        icon = icon,
        container = container,
        content = content,
        enabled = enabled,
        height = 34.dp,
        fontSize = 12,
    )
}

/** The page area: the WebView, and above it whatever has to be said (start page, error, full-screen video, hint). */
@Composable
private fun BrowserCard(model: BrowserModel, modifier: Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NovaColors.Black),
    ) {
        key(model.generation) {
            AndroidView(
                factory = { ctx -> model.createWebView(ctx) },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view -> model.release(view) },
            )
        }
        AnimatedVisibility(
            visible = model.showStart,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
        ) {
            StartPage(model)
        }
        AnimatedVisibility(
            visible = model.error != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
        ) {
            ErrorPane(model)
        }
        val custom = model.customView
        if (custom != null) {
            key(custom) { VideoLayer(model, custom) }
        }
        AnimatedContent(
            targetState = model.hint,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(10.dp),
            transitionSpec = {
                (fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 3 }) togetherWith fadeOut(tween(120))
            },
            label = "browserHint",
        ) { text ->
            if (text != null) HintChip(text)
        }
    }
}

@Composable
private fun StartPage(model: BrowserModel) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NovaColors.Black)
            .pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (pair in BrowserLogic.QUICK_LINKS.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (link in pair) {
                    SiteChip(link.label, Modifier.weight(1f)) { model.open(link.url) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (model.recent.isEmpty()) {
            PillText(
                "Sites you open will show up here. Type an address or a search in the bar above.",
                NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
                color = NovaColors.Text3,
                maxLines = 3,
            )
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillText(
                    "Recent",
                    NovaType.BodyStrong.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    Modifier.weight(1f),
                    color = NovaColors.Text2,
                )
                PillText(
                    "Clear",
                    NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    Modifier
                        .clip(CircleShape)
                        .pressable(label = "Clear recent sites", onClick = { model.clearRecent() })
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    color = NovaColors.Crimson,
                )
            }
            Column {
                for ((index, address) in model.recent.withIndex()) {
                    if (index > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(NovaColors.Hairline),
                        )
                    }
                    RecentRow(address) { model.open(address) }
                }
            }
        }
    }
}

@Composable
private fun SiteChip(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .pressable(label = "Open $label", pressedScale = 0.96f, onClick = onClick)
            .height(40.dp)
            .clip(CircleShape)
            .background(NovaColors.Surface2)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        PillText(label, NovaType.BodyStrong.copy(fontSize = 13.sp, lineHeight = 18.sp))
    }
}

@Composable
private fun RecentRow(address: String, onClick: () -> Unit) {
    val label = remember(address) { BrowserLogic.recentLabel(address) }
    val icon = remember(address) { if (BrowserLogic.searchQuery(address) != null) NovaIcon.SEARCH else NovaIcon.GLOBE }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(label = "Open $label", pressedScale = 0.985f, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NovaIconView(icon, NovaColors.Text3, size = 16.dp)
        PillText(label, NovaType.Body.copy(fontSize = 13.sp, lineHeight = 18.sp), Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun ErrorPane(model: BrowserModel) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NovaColors.Black)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NovaIconView(NovaIcon.GLOBE, NovaColors.Text4, size = 40.dp)
        Spacer(Modifier.height(10.dp))
        PillText("Page not available", NovaType.BodyStrong, color = NovaColors.Text1)
        PillText(
            model.lastError,
            NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
            Modifier.padding(top = 4.dp),
            color = NovaColors.Text3,
            maxLines = 4,
            align = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Start page", { model.home() }, icon = NovaIcon.HOME)
            PillButton(
                "Try again",
                { model.retry() },
                icon = NovaIcon.RESET,
                container = NovaColors.Crimson,
                content = NovaColors.White,
            )
        }
    }
}

@Composable
private fun VideoLayer(model: BrowserModel, custom: View) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        AndroidView(factory = { custom }, modifier = Modifier.fillMaxSize())
        RoundButton(
            NovaIcon.CLOSE,
            "Leave full screen",
            { model.hideCustom() },
            Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            size = 40.dp,
            container = Color.Black.copy(alpha = 0.6f),
            iconSize = 16.dp,
        )
    }
}
