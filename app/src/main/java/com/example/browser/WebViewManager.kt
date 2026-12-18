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

/**
 * Custom WebView that injects Portuguese Google Search actions into the native text-selection
 * floating menu ("Pesquisar em nova aba" & "Pesquisar no Google").
 */
@SuppressLint("ViewConstructor")
class PaperSurfWebView(
    context: Context,
    private val onSearchInNewTab: (String) -> Unit,
    private val onSearchInCurrentTab: (String) -> Unit,
) : WebView(context) {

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
            ).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        if (menu.findItem(MENU_ID_SEARCH_GOOGLE_CURRENT_TAB) == null) {
            menu.add(
                Menu.NONE,
                MENU_ID_SEARCH_GOOGLE_CURRENT_TAB,
                1,
                "Pesquisar no Google",
            ).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        }
    }

    private fun handleSearchMenuItem(item: MenuItem, mode: ActionMode): Boolean {
        val searchAction: ((String) -> Unit)? = when (item.itemId) {
            MENU_ID_SEARCH_GOOGLE_NEW_TAB -> onSearchInNewTab
            MENU_ID_SEARCH_GOOGLE_CURRENT_TAB -> onSearchInCurrentTab
            else -> null
        }
        if (searchAction == null) return false

        evaluateJavascript("(function(){return window.getSelection().toString();})();") { raw ->
            val selected = decodeJsString(raw).trim()
            if (selected.isNotEmpty()) {
                searchAction(selected)
            }
        }
        mode.finish()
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
    val onSearchSelectionInNewTab: (query: String, isPrivate: Boolean) -> Unit,
    val onSearchSelectionInCurrentTab: (query: String, tabId: String) -> Unit,
    val onDownloadRequested: (fileName: String, url: String) -> Unit,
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
                cacheMode = if (tab.isPrivate) {
                    WebSettings.LOAD_NO_CACHE
                } else {
                    WebSettings.LOAD_DEFAULT
                }
                if (tab.isDesktopMode) {
                    userAgentString = DESKTOP_USER_AGENT
                }
            }

            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                callbacks.onFindResult(activeMatchOrdinal, numberOfMatches)
            }

            setDownloadListener(
                DownloadListener { url, _, contentDisposition, mimeType, _ ->
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    callbacks.onDownloadRequested(fileName, url)
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // Tratado com aviso na barra inferior
                    }
                }
            )

            webViewClient = object : WebViewClient() {

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    val currentSettings = callbacks.settingsProvider()
                    if (!currentSettings.adBlockEnabled) return null
                    if (request.isForMainFrame) return null

                    val pageHost = currentHosts[tab.id].orEmpty()
                    if (AdBlocker.shouldBlock(reqUrl, pageHost, currentSettings.allowedHosts)) {
                        val blockedHost = AdBlocker.extractBlockedHost(reqUrl)
                        mainHandler.post {
                            callbacks.onAdBlocked(tab.id, blockedHost)
                        }
                        return AdBlocker.emptyResponse()
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return false
                    val url = uri.toString()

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

                    val hitResult = view?.hitTestResult
                    val targetUrl = hitResult?.extra
                    if (!targetUrl.isNullOrBlank() && targetUrl.startsWith("http")) {
                        if (currentSettings.adBlockEnabled &&
                            AdBlocker.isHostBlocked(UrlUtils.extractHost(targetUrl))
                        ) {
                            callbacks.onAdBlocked(tab.id, AdBlocker.extractBlockedHost(targetUrl))
                            return false
                        }
                        callbacks.onOpenNewTab(targetUrl, tab.isPrivate)
                        return true
                    }

                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    val tempWebView = WebView(context)
                    tempWebView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            wv: WebView?,
                            req: WebResourceRequest?,
                        ): Boolean {
                            val popupUrl = req?.url?.toString()
                            if (!popupUrl.isNullOrBlank()) {
                                val blocked = currentSettings.adBlockEnabled &&
                                    AdBlocker.isHostBlocked(UrlUtils.extractHost(popupUrl))
                                if (blocked) {
                                    callbacks.onAdBlocked(
                                        tab.id,
                                        AdBlocker.extractBlockedHost(popupUrl),
                                    )
                                } else {
                                    callbacks.onOpenNewTab(popupUrl, tab.isPrivate)
                                }
                            }
                            tempWebView.destroy()
                            return true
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
