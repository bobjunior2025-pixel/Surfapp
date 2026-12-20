package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONTokener

private const val MENU_ID_SEARCH_GOOGLE_NEW_TAB = 900101
private const val MENU_ID_SEARCH_GOOGLE_CURRENT_TAB = 900102

data class LongPressedLink(
    val url: String,
    val title: String,
)

data class LongPressedImage(
    val imageUrl: String,
    val linkUrl: String? = null,
    val title: String = "",
)

/**
 * Custom WebView that:
 * 1) Keeps "Nova aba" / "Pesquisar no Google" right inside the native floating text-selection menu,
 *    reading window.getSelection() BEFORE calling mode.finish() so selection is never lost.
 * 2) Properly supports opening links in a new tab via long-press context menu (including image-links).
 */
@SuppressLint("ViewConstructor")
class PaperSurfWebView(
    context: Context,
    private val onSearchInNewTab: (String) -> Unit,
    private val onSearchInCurrentTab: (String) -> Unit,
    private val onScrollCollapseChanged: (Boolean) -> Unit,
) : WebView(context) {

    private var accumulatedDy = 0
    private var lastReportedCollapsed = false
    private var lastToggleTimestampMs = 0L

    fun syncCollapsedState(collapsed: Boolean) {
        if (lastReportedCollapsed != collapsed) {
            lastReportedCollapsed = collapsed
            accumulatedDy = 0
            lastToggleTimestampMs = android.os.SystemClock.uptimeMillis()
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        val now = android.os.SystemClock.uptimeMillis()
        val dy = t - oldt
        if (dy == 0) return

        // Always restore bars when user returns near the very top of the page.
        if (t <= 28) {
            accumulatedDy = 0
            if (lastReportedCollapsed) {
                lastReportedCollapsed = false
                lastToggleTimestampMs = now
                onScrollCollapseChanged(false)
            }
            return
        }

        // Brief cooldown avoids feedback loops while Compose animates the bars out/in.
        if (now - lastToggleTimestampMs < 280L) {
            accumulatedDy = 0
            return
        }

        // Reset accumulation when direction reverses so reversal feels snappy.
        if ((dy > 0 && accumulatedDy < 0) || (dy < 0 && accumulatedDy > 0)) {
            accumulatedDy = 0
        }
        accumulatedDy += dy

        if (accumulatedDy > 64 && t > 110 && !lastReportedCollapsed) {
            lastReportedCollapsed = true
            lastToggleTimestampMs = now
            accumulatedDy = 0
            onScrollCollapseChanged(true)
        } else if (accumulatedDy < -44 && lastReportedCollapsed) {
            lastReportedCollapsed = false
            lastToggleTimestampMs = now
            accumulatedDy = 0
            onScrollCollapseChanged(false)
        }
    }

    override fun startActionMode(callback: ActionMode.Callback): ActionMode? {
        return super.startActionMode(wrapCallback(callback))
    }

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
        return if (type == ActionMode.TYPE_FLOATING && callback is ActionMode.Callback2) {
            super.startActionMode(wrapCallback2(callback), type)
        } else {
            super.startActionMode(wrapCallback(callback), type)
        }
    }

    private fun addSearchItems(menu: Menu) {
        if (menu.findItem(MENU_ID_SEARCH_GOOGLE_NEW_TAB) == null) {
            menu.add(
                Menu.NONE,
                MENU_ID_SEARCH_GOOGLE_NEW_TAB,
                0,
                "Pesquisar em nova aba",
            ).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        if (menu.findItem(MENU_ID_SEARCH_GOOGLE_CURRENT_TAB) == null) {
            menu.add(
                Menu.NONE,
                MENU_ID_SEARCH_GOOGLE_CURRENT_TAB,
                1,
                "Pesquisar no Google",
            ).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    private fun handleSearchMenuItem(item: MenuItem, mode: ActionMode): Boolean {
        val searchAction: ((String) -> Unit)? = when (item.itemId) {
            MENU_ID_SEARCH_GOOGLE_NEW_TAB -> onSearchInNewTab
            MENU_ID_SEARCH_GOOGLE_CURRENT_TAB -> onSearchInCurrentTab
            else -> null
        }
        if (searchAction == null) return false

        // IMPORTANT: Do NOT call mode.finish() before evaluateJavascript returns!
        // Finishing ActionMode clears window.getSelection() immediately in Chromium.
        evaluateJavascript(
            "(function(){ var s = window.getSelection ? window.getSelection().toString() : ''; return s || ''; })();"
        ) { raw ->
            val selected = decodeJsString(raw).trim()
            post {
                if (selected.isNotEmpty()) {
                    searchAction(selected)
                }
                mode.finish()
            }
        }
        return true
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            val parsed = JSONTokener(raw).nextValue()
            parsed as? String ?: raw.trim('"')
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    private fun wrapCallback(original: ActionMode.Callback): ActionMode.Callback =
        object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                val created = original.onCreateActionMode(mode, menu)
                if (created) addSearchItems(menu)
                return created
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                val prepared = original.onPrepareActionMode(mode, menu)
                addSearchItems(menu)
                return prepared
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                return if (handleSearchMenuItem(item, mode)) {
                    true
                } else {
                    original.onActionItemClicked(mode, item)
                }
            }

            override fun onDestroyActionMode(mode: ActionMode) {
                original.onDestroyActionMode(mode)
            }
        }

    private fun wrapCallback2(original: ActionMode.Callback2): ActionMode.Callback2 =
        object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                val created = original.onCreateActionMode(mode, menu)
                if (created) addSearchItems(menu)
                return created
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                val prepared = original.onPrepareActionMode(mode, menu)
                addSearchItems(menu)
                return prepared
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                return if (handleSearchMenuItem(item, mode)) {
                    true
                } else {
                    original.onActionItemClicked(mode, item)
                }
            }

            override fun onDestroyActionMode(mode: ActionMode) {
                original.onDestroyActionMode(mode)
            }

            override fun onGetContentRect(
                mode: ActionMode,
                view: View,
                outRect: android.graphics.Rect,
            ) {
                original.onGetContentRect(mode, view, outRect)
            }
        }
}

data class WebViewCallbacks(
    val settingsProvider: () -> BrowserSettings,
    val onPageStarted: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onPageFinished: (tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onProgressChanged: (tabId: String, progress: Int) -> Unit,
    val onTitleChanged: (tabId: String, title: String) -> Unit,
    val onHistoryChanged: (tabId: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onAdBlocked: (tabId: String, blockedHost: String) -> Unit,
    val onOpenNewTab: (url: String, isPrivate: Boolean) -> Unit,
    val onLinkLongPressed: (link: LongPressedLink) -> Unit,
    val onImageLongPressed: (image: LongPressedImage) -> Unit,
    val onVideoDetected: (tabId: String, video: DetectedVideo) -> Unit,
    val onVideosReset: (tabId: String) -> Unit,
    val onSearchSelectionInNewTab: (query: String, isPrivate: Boolean) -> Unit,
    val onSearchSelectionInCurrentTab: (query: String, tabId: String) -> Unit,
    val onScrollCollapseChanged: (tabId: String, collapsed: Boolean) -> Unit,
    val onDownloadRequested: (
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        contentLength: Long,
    ) -> Unit,
    val onFindResult: (activeOrdinal: Int, matchCount: Int) -> Unit,
    val onShowCustomView: (view: View, callback: WebChromeClient.CustomViewCallback) -> Unit,
    val onHideCustomView: () -> Unit,
    val onShowFileChooser: (callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams?) -> Boolean,
)

class WebViewManager(
    private val context: Context,
    private val callbacks: WebViewCallbacks,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViews = mutableMapOf<String, WebView>()
    private val currentHosts = mutableMapOf<String, String>()
    private val defaultUserAgents = mutableMapOf<String, String>()
    private val pendingScrollRestores = mutableMapOf<String, Int>()

    fun getOrCreate(tab: BrowserTab): WebView {
        webViews[tab.id]?.let { existing ->
            return existing
        }
        return createWebView(tab).also { created ->
            webViews[tab.id] = created
            if (tab.url.isNotBlank()) {
                currentHosts[tab.id] = UrlUtils.extractHost(tab.url)
                created.loadUrl(tab.url, portugueseHeaders)
            }
        }
    }

    fun loadUrl(tabId: String, url: String) {
        webViews[tabId]?.loadUrl(url, portugueseHeaders)
    }

    fun get(tabId: String): WebView? = webViews[tabId]

    fun remove(tabId: String) {
        val wv = webViews.remove(tabId) ?: return
        currentHosts.remove(tabId)
        defaultUserAgents.remove(tabId)
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    fun destroyAll() {
        val ids = webViews.keys.toList()
        ids.forEach { remove(it) }
    }

    fun applyDesktopMode(tabId: String, desktop: Boolean) {
        val wv = webViews[tabId] ?: return
        val mobileUa = defaultUserAgents[tabId] ?: wv.settings.userAgentString
        wv.settings.userAgentString = if (desktop) DESKTOP_USER_AGENT else mobileUa
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.reload()
    }

    fun applyJavaScript(tabId: String, enabled: Boolean) {
        val wv = webViews[tabId] ?: return
        @SuppressLint("SetJavaScriptEnabled")
        wv.settings.javaScriptEnabled = enabled
    }

    fun savePageForOffline(
        tabId: String,
        targetFile: java.io.File,
        onResult: (savedPath: String?) -> Unit,
    ) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        try {
            wv.saveWebArchive(targetFile.absolutePath, false) { savedPath ->
                mainHandler.post { onResult(savedPath) }
            }
        } catch (_: Exception) {
            onResult(null)
        }
    }

    fun syncChromeCollapsed(tabId: String, collapsed: Boolean) {
        (webViews[tabId] as? PaperSurfWebView)?.syncCollapsedState(collapsed)
    }

    fun getScrollY(tabId: String): Int = webViews[tabId]?.scrollY?.coerceAtLeast(0) ?: 0

    fun scheduleScrollRestore(tabId: String, scrollY: Int) {
        if (scrollY > 0) {
            pendingScrollRestores[tabId] = scrollY
        }
    }

    fun scanPageVideos(tabId: String, onResult: (List<DetectedVideo>) -> Unit) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(emptyList())
            return
        }
        val pageTitle = wv.title.orEmpty()
        wv.evaluateJavascript(MediaHelper.VIDEO_SCAN_JS) { raw ->
            val parsed = mutableListOf<DetectedVideo>()
            try {
                val jsonText = JSONTokener(raw).nextValue() as? String
                if (!jsonText.isNullOrBlank()) {
                    val arr = org.json.JSONArray(jsonText)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val url = obj.optString("url").trim()
                        if (url.isBlank()) continue
                        val w = obj.optInt("width", 0)
                        val h = obj.optInt("height", 0)
                        val isBlobOrHls = url.startsWith("blob:", ignoreCase = true) ||
                            MediaHelper.isHlsStreamUrl(url)
                        parsed.add(
                            DetectedVideo(
                                url = url,
                                title = obj.optString("title").ifBlank { pageTitle },
                                formatLabel = MediaHelper.detectFormatLabel(url),
                                resolution = if (w > 0 && h > 0) "${w}x${h}" else "",
                                durationSec = obj.optInt("duration", 0),
                                isStreamOnly = isBlobOrHls,
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // Ignora erro de parse JS em páginas restritas
            }
            mainHandler.post { onResult(parsed) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: BrowserTab): WebView {
        val settingsSnapshot = callbacks.settingsProvider()
        return PaperSurfWebView(
            context = context,
            onSearchInNewTab = { selected ->
                callbacks.onSearchSelectionInNewTab(selected, tab.isPrivate)
            },
            onSearchInCurrentTab = { selected ->
                callbacks.onSearchSelectionInCurrentTab(selected, tab.id)
            },
            onScrollCollapseChanged = { collapsed ->
                if (callbacks.settingsProvider().autoHideBarsOnScroll) {
                    callbacks.onScrollCollapseChanged(tab.id, collapsed)
                }
            },
        ).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )

            defaultUserAgents[tab.id] = settings.userAgentString

            settings.apply {
                javaScriptEnabled = settingsSnapshot.javaScriptEnabled
                domStorageEnabled = !tab.isPrivate
                databaseEnabled = !tab.isPrivate
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = true
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                cacheMode = if (tab.isPrivate) {
                    WebSettings.LOAD_NO_CACHE
                } else {
                    WebSettings.LOAD_DEFAULT
                }
                if (tab.isDesktopMode) {
                    userAgentString = DESKTOP_USER_AGENT
                }
            }

            // Persist Google account sign-in cookies smoothly across restarts
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(!tab.isPrivate)
            cookieManager.setAcceptThirdPartyCookies(this, !tab.isPrivate)

            // Long-press images (standalone or wrapped in links) for Chrome-style menu,
            // and plain links for open-in-new-tab / download menu.
            setOnLongClickListener { view ->
                val wv = view as? WebView ?: return@setOnLongClickListener false
                val hit = wv.hitTestResult
                when (hit.type) {
                    WebView.HitTestResult.IMAGE_TYPE -> {
                        val imgUrl = hit.extra
                        if (!imgUrl.isNullOrBlank()) {
                            callbacks.onImageLongPressed(
                                LongPressedImage(
                                    imageUrl = imgUrl,
                                    linkUrl = null,
                                    title = wv.title.orEmpty(),
                                )
                            )
                            true
                        } else {
                            false
                        }
                    }
                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                        val fallbackImgUrl = hit.extra
                        val handler = Handler(Looper.getMainLooper()) { msg ->
                            val linkUrl = msg.data.getString("url")?.takeIf { it.isNotBlank() }
                            val imgUrl = msg.data.getString("src")?.takeIf { it.isNotBlank() }
                                ?: fallbackImgUrl
                            val title = msg.data.getString("title").orEmpty().ifBlank { wv.title.orEmpty() }
                            if (!imgUrl.isNullOrBlank()) {
                                callbacks.onImageLongPressed(
                                    LongPressedImage(
                                        imageUrl = imgUrl,
                                        linkUrl = linkUrl,
                                        title = title,
                                    )
                                )
                            } else if (!linkUrl.isNullOrBlank() && linkUrl.startsWith("http", ignoreCase = true)) {
                                callbacks.onLinkLongPressed(
                                    LongPressedLink(
                                        url = linkUrl,
                                        title = title.ifBlank { UrlUtils.formatAddressLabel(linkUrl) },
                                    )
                                )
                            }
                            true
                        }
                        wv.requestFocusNodeHref(Message.obtain(handler))
                        true
                    }
                    WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                        val directUrl = hit.extra
                        val hrefHandler = Handler(Looper.getMainLooper()) { msg ->
                            val resolvedUrl = msg.data.getString("url")?.takeIf { it.isNotBlank() }
                                ?: directUrl
                            val resolvedTitle = msg.data.getString("title").orEmpty()
                            if (!resolvedUrl.isNullOrBlank() && resolvedUrl.startsWith("http", ignoreCase = true)) {
                                callbacks.onLinkLongPressed(
                                    LongPressedLink(
                                        url = resolvedUrl,
                                        title = resolvedTitle.ifBlank { UrlUtils.formatAddressLabel(resolvedUrl) },
                                    )
                                )
                            }
                            true
                        }
                        val hrefMessage = Message.obtain(hrefHandler)
                        wv.requestFocusNodeHref(hrefMessage)
                        true
                    }
                    else -> false
                }
            }

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                callbacks.onFindResult(activeMatchOrdinal, numberOfMatches)
            }

            setDownloadListener(
                DownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                    callbacks.onDownloadRequested(
                        url,
                        userAgent.orEmpty(),
                        contentDisposition.orEmpty(),
                        mimeType.orEmpty(),
                        contentLength,
                    )
                }
            )

            webViewClient = object : WebViewClient() {

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    val currentSettings = callbacks.settingsProvider()
                    val pageHost = currentHosts[tab.id].orEmpty()
                    if (request?.isForMainFrame != true &&
                        currentSettings.adBlockEnabled &&
                        AdBlocker.shouldBlock(reqUrl, pageHost, currentSettings.allowedHosts)
                    ) {
                        val blockedHost = AdBlocker.extractBlockedHost(reqUrl)
                        mainHandler.post {
                            callbacks.onAdBlocked(tab.id, blockedHost)
                        }
                        return AdBlocker.emptyResponse()
                    }
                    if (MediaHelper.isDirectVideoUrl(reqUrl) || MediaHelper.isHlsStreamUrl(reqUrl)) {
                        val isStream = MediaHelper.isHlsStreamUrl(reqUrl)
                        mainHandler.post {
                            callbacks.onVideoDetected(
                                tab.id,
                                DetectedVideo(
                                    url = reqUrl,
                                    title = UrlUtils.formatAddressLabel(reqUrl),
                                    formatLabel = MediaHelper.detectFormatLabel(reqUrl),
                                    isStreamOnly = isStream,
                                )
                            )
                        }
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return false
                    val url = uri.toString()

                    if (url.startsWith("file://", ignoreCase = true)) {
                        return !DownloadHelper.isInsideOfflineDir(context, url)
                    }

                    if (UrlUtils.isExternalScheme(url)) {
                        try {
                            val intent = if (url.startsWith("intent://")) {
                                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                            } else {
                                Intent(Intent.ACTION_VIEW, uri)
                            }
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            // Ignora intents externos não suportados
                        }
                        return true
                    }

                    val currentSettings = callbacks.settingsProvider()
                    val pageHost = currentHosts[tab.id].orEmpty()
                    if (currentSettings.adBlockEnabled &&
                        AdBlocker.isHostBlocked(uri.host.orEmpty()) &&
                        !currentSettings.allowedHosts.contains(pageHost)
                    ) {
                        val blockedHost = AdBlocker.extractBlockedHost(url)
                        callbacks.onAdBlocked(tab.id, blockedHost)
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safeUrl = url ?: return
                    currentHosts[tab.id] = UrlUtils.extractHost(safeUrl)
                    callbacks.onVideosReset(tab.id)
                    callbacks.onPageStarted(
                        tab.id,
                        safeUrl,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                    )
                    injectCosmeticFilterIfEnabled(view, safeUrl)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = url ?: return
                    currentHosts[tab.id] = UrlUtils.extractHost(safeUrl)
                    callbacks.onPageFinished(
                        tab.id,
                        safeUrl,
                        view?.title,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                    )
                    injectCosmeticFilterIfEnabled(view, safeUrl)
                    val restoreY = pendingScrollRestores.remove(tab.id)
                    if (restoreY != null && restoreY > 0 && view != null) {
                        mainHandler.postDelayed({
                            view.scrollTo(0, restoreY)
                        }, 240L)
                    }
                    if (!tab.isPrivate) {
                        CookieManager.getInstance().flush()
                    }
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean,
                ) {
                    if (url != null) {
                        currentHosts[tab.id] = UrlUtils.extractHost(url)
                    }
                    callbacks.onHistoryChanged(
                        tab.id,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                    )
                }

                private fun injectCosmeticFilterIfEnabled(view: WebView?, url: String) {
                    val currentSettings = callbacks.settingsProvider()
                    val host = UrlUtils.extractHost(url)
                    if (currentSettings.adBlockEnabled &&
                        currentSettings.cosmeticFilterEnabled &&
                        currentSettings.javaScriptEnabled &&
                        !currentSettings.allowedHosts.contains(host)
                    ) {
                        view?.evaluateJavascript(AdBlocker.COSMETIC_FILTER_JS, null)
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    callbacks.onProgressChanged(tab.id, newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        callbacks.onTitleChanged(tab.id, title)
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    val currentSettings = callbacks.settingsProvider()
                    if (currentSettings.popupBlockerEnabled && !isUserGesture) {
                        callbacks.onAdBlocked(tab.id, "popup-bloqueado")
                        return false
                    }

                    // Helper to open URL safely with AdBlock check
                    fun openTargetIfAllowed(targetUrl: String) {
                        if (!targetUrl.startsWith("http", ignoreCase = true)) return
                        if (currentSettings.adBlockEnabled &&
                            AdBlocker.isHostBlocked(UrlUtils.extractHost(targetUrl))
                        ) {
                            callbacks.onAdBlocked(tab.id, AdBlocker.extractBlockedHost(targetUrl))
                        } else {
                            callbacks.onOpenNewTab(targetUrl, tab.isPrivate)
                        }
                    }

                    // 1) Try direct HitTestResult first (fast path for anchor taps)
                    val directExtra = view?.hitTestResult?.extra
                    if (!directExtra.isNullOrBlank() && directExtra.startsWith("http", ignoreCase = true)) {
                        openTargetIfAllowed(directExtra)
                        return true
                    }

                    // 2) Transport WebView fallback — handles both shouldOverrideUrlLoading AND onPageStarted
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    var handled = false
                    val tempWebView = WebView(context)
                    tempWebView.settings.javaScriptEnabled = false
                    tempWebView.webViewClient = object : WebViewClient() {
                        private fun dispatchOnce(popupUrl: String?) {
                            if (handled || popupUrl.isNullOrBlank()) return
                            if (popupUrl.startsWith("http", ignoreCase = true)) {
                                handled = true
                                mainHandler.post {
                                    openTargetIfAllowed(popupUrl)
                                    tempWebView.stopLoading()
                                    tempWebView.destroy()
                                }
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            wv: WebView?,
                            req: WebResourceRequest?,
                        ): Boolean {
                            dispatchOnce(req?.url?.toString())
                            return true
                        }

                        override fun onPageStarted(
                            wv: WebView?,
                            url: String?,
                            favicon: Bitmap?,
                        ) {
                            dispatchOnce(url)
                        }
                    }
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null && callback != null) {
                        callbacks.onShowCustomView(view, callback)
                    }
                }

                override fun onHideCustomView() {
                    callbacks.onHideCustomView()
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    if (filePathCallback == null) return false
                    return callbacks.onShowFileChooser(filePathCallback, fileChooserParams)
                }
            }
        }
    }

    companion object {
        private val portugueseHeaders = mapOf("Accept-Language" to "pt-BR,pt;q=0.9")
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    }
}
