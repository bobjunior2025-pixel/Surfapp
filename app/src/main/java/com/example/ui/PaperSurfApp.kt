package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.AppScreenMode
import com.example.browser.BrowserAction
import com.example.browser.BrowserSheet
import com.example.browser.BrowserViewModel
import com.example.browser.LongPressedLink
import com.example.browser.SearchEngine
import com.example.browser.UrlUtils
import com.example.browser.WebViewCallbacks
import com.example.browser.WebViewManager
import com.example.ui.components.AdBlockShieldSheet
import com.example.ui.components.AddressToolbar
import com.example.ui.components.BookmarksSheet
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.DesktopTabStrip
import com.example.ui.components.FindInPageBar
import com.example.ui.components.HistorySheet
import com.example.ui.components.HubBottomBar
import com.example.ui.components.ImportExportSheet
import com.example.ui.components.LinkOptionsSheet
import com.example.ui.components.NewSessionSheet
import com.example.ui.components.NewTabHomePage
import com.example.ui.components.SessionsDashboard
import com.example.ui.components.SettingsSheet
import com.example.ui.components.SplitScreenWorkspace
import com.example.ui.components.TabsOverviewSheet
import com.example.ui.components.UnifiedCommandSearchOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PaperSurfApp(
    viewModel: BrowserViewModel,
    initialExternalUrl: Pair<Long, String>? = null,
    externalSearchRequest: Pair<Long, String>? = null,
    externalImportUri: Pair<Long, Uri>? = null,
    externalImportText: Pair<Long, String>? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusedTab = state.focusedTab
    val sessionTabs = state.sessionTabs
    val snackbarHostState = remember { SnackbarHostState() }

    val addedBookmarkMsg = stringResource(R.string.bookmark_added)
    val removedBookmarkMsg = stringResource(R.string.bookmark_removed)
    val historyClearedMsg = stringResource(R.string.history_cleared)
    val linkCopiedMsg = stringResource(R.string.link_copied)
    val importReadErrorMsg = stringResource(R.string.import_read_error)
    val exportDoneMsg = stringResource(R.string.export_done)
    val exportErrorMsg = stringResource(R.string.export_error)

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var longPressedLink by remember { mutableStateOf<LongPressedLink?>(null) }
    var clipboardImportCandidate by remember { mutableStateOf<String?>(null) }

    fun importFromUri(uri: Uri) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
            }
            if (bytes == null || bytes.isEmpty()) {
                viewModel.showMessage(importReadErrorMsg)
                return@launch
            }
            val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
            if (isZip) {
                viewModel.importFromZipBytes(bytes)
            } else {
                val text = String(bytes, Charsets.UTF_8)
                viewModel.importFromContent(text)
            }
        }
    }

    fun detectClipboardLinks(): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        return if (!text.isNullOrBlank() && (text.contains("http://") || text.contains("https://") || text.contains("<a ", ignoreCase = true))) {
            text
        } else {
            null
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importFromUri(uri)
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val html = viewModel.buildBookmarksHtmlExport()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(html.toByteArray(Charsets.UTF_8))
                    }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            viewModel.showMessage(if (ok) exportDoneMsg else exportErrorMsg)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val json = viewModel.buildBackupJsonExport()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            viewModel.showMessage(if (ok) exportDoneMsg else exportErrorMsg)
        }
    }

    val webViewManager = remember(context) {
        WebViewManager(
            context = context,
            callbacks = WebViewCallbacks(
                settingsProvider = { viewModel.currentSettingsSnapshot() },
                onPageStarted = { tabId, url, canBack, canForward ->
                    viewModel.onPageStarted(tabId, url, canBack, canForward)
                },
                onPageFinished = { tabId, url, title, canBack, canForward ->
                    viewModel.onPageFinished(tabId, url, title, canBack, canForward)
                },
                onProgressChanged = { tabId, progress ->
                    viewModel.onProgressChanged(tabId, progress)
                },
                onTitleChanged = { tabId, title ->
                    viewModel.onTitleChanged(tabId, title)
                },
                onHistoryChanged = { tabId, canBack, canForward ->
                    viewModel.onHistoryStateChanged(tabId, canBack, canForward)
                },
                onAdBlocked = { tabId, host ->
                    viewModel.onAdBlocked(tabId, host)
                },
                onOpenNewTab = { url, isPrivate ->
                    viewModel.addTab(url = url, isPrivate = isPrivate, select = true)
                },
                onLinkLongPressed = { link ->
                    longPressedLink = link
                },
                onSearchSelectionInNewTab = { query, isPrivate ->
                    viewModel.searchOnGoogleInNewTab(query, isPrivate)
                },
                onSearchSelectionInCurrentTab = { query, tabId ->
                    val searchUrl = UrlUtils.resolveInput(query, SearchEngine.GOOGLE)
                    viewModel.navigateToUrl(searchUrl, targetTabId = tabId)
                },
                onDownloadRequested = { fileName, _ ->
                    viewModel.showMessage(context.getString(R.string.download_started, fileName))
                },
                onFindResult = { activeOrdinal, count ->
                    viewModel.onFindResultsUpdated(activeOrdinal, count)
                },
                onShowCustomView = { view, callback ->
                    customView = view
                    customViewCallback = callback
                },
                onHideCustomView = {
                    customView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                },
                onShowFileChooser = { callback, _ ->
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = callback
                    try {
                        filePickerLauncher.launch(arrayOf("*/*"))
                        true
                    } catch (_: Exception) {
                        pendingFileCallback = null
                        false
                    }
                },
            ),
        )
    }

    DisposableEffect(webViewManager) {
        onDispose {
            webViewManager.destroyAll()
        }
    }

    LaunchedEffect(initialExternalUrl) {
        val url = initialExternalUrl?.second
        if (!url.isNullOrBlank()) {
            viewModel.addTab(url = url, select = true)
        }
    }

    LaunchedEffect(externalSearchRequest) {
        val query = externalSearchRequest?.second
        if (!query.isNullOrBlank()) {
            viewModel.searchOnGoogleInNewTab(query)
        }
    }

    LaunchedEffect(externalImportUri) {
        val uri = externalImportUri?.second ?: return@LaunchedEffect
        importFromUri(uri)
        viewModel.openSheet(BrowserSheet.IMPORT_DATA)
    }

    LaunchedEffect(externalImportText) {
        val text = externalImportText?.second ?: return@LaunchedEffect
        if (text.contains("<a ", ignoreCase = true) || text.lines().size > 2) {
            viewModel.importFromContent(text)
            viewModel.openSheet(BrowserSheet.IMPORT_DATA)
        } else {
            val resolved = UrlUtils.resolveInput(text, SearchEngine.GOOGLE)
            viewModel.addTab(url = resolved, select = true)
        }
    }

    LaunchedEffect(state.activeSheet) {
        if (state.activeSheet == BrowserSheet.IMPORT_DATA) {
            clipboardImportCandidate = detectClipboardLinks()
        }
    }

    LaunchedEffect(state.navigationRequestId, state.pendingUrl) {
        val url = state.pendingUrl ?: return@LaunchedEffect
        val targetId = state.pendingTargetTabId ?: state.focusedTab.id
        val tab = state.tabs.firstOrNull { it.id == targetId } ?: state.focusedTab
        webViewManager.getOrCreate(tab)
        webViewManager.loadUrl(tab.id, url)
        viewModel.consumePendingUrl()
    }

    LaunchedEffect(state.pendingActionId, state.pendingAction) {
        val action = state.pendingAction ?: return@LaunchedEffect
        val wv = webViewManager.get(state.focusedTab.id)
        when (action) {
            BrowserAction.Back -> {
                if (wv?.canGoBack() == true) {
                    wv.goBack()
                } else {
                    viewModel.goHome()
                }
            }
            BrowserAction.Forward -> if (wv?.canGoForward() == true) wv.goForward()
            BrowserAction.Reload -> wv?.reload()
            BrowserAction.Stop -> wv?.stopLoading()
            is BrowserAction.Find -> wv?.findAllAsync(action.query)
            is BrowserAction.FindNext -> wv?.findNext(action.forward)
            BrowserAction.ClearFind -> wv?.clearMatches()
            is BrowserAction.ToggleDesktopMode -> webViewManager.applyDesktopMode(
                state.focusedTab.id,
                action.enabled,
            )
            is BrowserAction.SetJavaScript -> webViewManager.applyJavaScript(
                state.focusedTab.id,
                action.enabled,
            )
        }
        viewModel.consumePendingAction()
    }

    LaunchedEffect(state.statusMessageId, state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    val handleBack: () -> Unit = {
        val wv = webViewManager.get(focusedTab.id)
        when {
            customView != null -> {
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
            longPressedLink != null -> longPressedLink = null
            state.isCommandSearchOpen -> viewModel.closeCommandSearch()
            state.activeSheet != BrowserSheet.NONE -> viewModel.closeSheet()
            state.findState.isVisible -> viewModel.closeFindInPage()
            state.appScreenMode == AppScreenMode.SESSIONS -> viewModel.setAppScreenMode(AppScreenMode.BROWSER)
            state.splitState.isEnabled && wv?.canGoBack() == true -> wv.goBack()
            state.splitState.isEnabled -> viewModel.toggleSplitScreen()
            !focusedTab.isHomePage && wv?.canGoBack() == true -> wv.goBack()
            !focusedTab.isHomePage -> viewModel.goHome()
        }
    }

    BackHandler(
        enabled = customView != null ||
            longPressedLink != null ||
            state.isCommandSearchOpen ||
            state.activeSheet != BrowserSheet.NONE ||
            state.findState.isVisible ||
            state.appScreenMode == AppScreenMode.SESSIONS ||
            state.splitState.isEnabled ||
            !focusedTab.isHomePage,
        onBack = handleBack,
    )

    val activeHost = UrlUtils.extractHost(focusedTab.url)
    val isAdBlockActiveForPage = state.settings.adBlockEnabled &&
        (activeHost.isEmpty() || !state.settings.allowedHosts.contains(activeHost))
    val isBookmarked = focusedTab.url.isNotBlank() &&
        state.bookmarks.any { it.url == focusedTab.url }

    if (customView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val v = customView
                        if (v != null) {
                            (v.parent as? ViewGroup)?.removeView(v)
                            addView(
                                v,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .statusBarsPadding(),
                ) {
                    DesktopTabStrip(
                        tabs = sessionTabs,
                        activeTabId = focusedTab.id,
                        isActivePrivate = focusedTab.isPrivate,
                        isSplitScreenEnabled = state.splitState.isEnabled,
                        onSelectTab = { viewModel.selectTab(it) },
                        onCloseTab = { tabId ->
                            val removed = viewModel.closeTab(tabId)
                            if (removed != null) webViewManager.remove(removed)
                        },
                        onNewTab = { viewModel.addTab() },
                        onToggleSplitScreen = { viewModel.toggleSplitScreen() },
                    )

                    if (state.appScreenMode == AppScreenMode.BROWSER) {
                        AddressToolbar(
                            activeTab = focusedTab,
                            isAdBlockActiveForPage = isAdBlockActiveForPage,
                            isBookmarked = isBookmarked,
                            showBookmarksBar = state.settings.showBookmarksBar,
                            bookmarks = state.bookmarks,
                            onOpenCommandSearch = { viewModel.openCommandSearch() },
                            onReloadOrStop = {
                                if (focusedTab.isLoading) {
                                    viewModel.dispatchAction(BrowserAction.Stop)
                                } else {
                                    viewModel.dispatchAction(BrowserAction.Reload)
                                }
                            },
                            onToggleBookmark = {
                                viewModel.toggleBookmarkForCurrentTab(
                                    addedBookmarkMsg,
                                    removedBookmarkMsg,
                                )
                            },
                            onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                            onHome = { viewModel.goHome() },
                            onOpenUrl = { viewModel.navigateToUrl(it) },
                            onOpenAllBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                        )

                        FindInPageBar(
                            state = state.findState,
                            onQueryChange = { viewModel.updateFindQuery(it) },
                            onNext = { viewModel.dispatchAction(BrowserAction.FindNext(true)) },
                            onPrevious = { viewModel.dispatchAction(BrowserAction.FindNext(false)) },
                            onClose = { viewModel.closeFindInPage() },
                        )
                    }
                }
            },
            bottomBar = {
                if (state.appScreenMode == AppScreenMode.SESSIONS) {
                    HubBottomBar(
                        onOpenBrowser = { viewModel.setAppScreenMode(AppScreenMode.BROWSER) },
                        onNewTab = { viewModel.addTab() },
                        onOpenBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                        onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
                        modifier = Modifier.navigationBarsPadding(),
                    )
                } else {
                    BrowserBottomBar(
                        canGoBack = focusedTab.canGoBack,
                        canGoForward = focusedTab.canGoForward,
                        isHomePage = focusedTab.isHomePage,
                        isSplitScreenEnabled = state.splitState.isEnabled,
                        tabCount = state.tabs.size,
                        isPrivate = focusedTab.isPrivate,
                        isDesktopMode = focusedTab.isDesktopMode,
                        onBack = { viewModel.dispatchAction(BrowserAction.Back) },
                        onForward = { viewModel.dispatchAction(BrowserAction.Forward) },
                        onOpenSessions = { viewModel.setAppScreenMode(AppScreenMode.SESSIONS) },
                        onToggleSplitScreen = { viewModel.toggleSplitScreen() },
                        onOpenTabOverview = { viewModel.openSheet(BrowserSheet.TABS) },
                        onNewTab = { viewModel.addTab() },
                        onNewPrivateTab = { viewModel.addTab(isPrivate = true) },
                        onOpenBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                        onOpenHistory = { viewModel.openSheet(BrowserSheet.HISTORY) },
                        onOpenImportExport = {
                            viewModel.clearImportSummary()
                            viewModel.openSheet(BrowserSheet.IMPORT_DATA)
                        },
                        onOpenFindInPage = { viewModel.openFindInPage() },
                        onToggleDesktopMode = { viewModel.toggleDesktopModeForActiveTab() },
                        onShare = {
                            if (focusedTab.url.isNotBlank()) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, focusedTab.url)
                                    putExtra(Intent.EXTRA_SUBJECT, focusedTab.title)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        },
                        onCopyLink = {
                            if (focusedTab.url.isNotBlank()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Link", focusedTab.url)
                                )
                                viewModel.showMessage(linkCopiedMsg)
                            }
                        },
                        onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
                        modifier = Modifier.navigationBarsPadding(),
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
            ) {
                when {
                    state.appScreenMode == AppScreenMode.SESSIONS -> {
                        SessionsDashboard(
                            sessions = state.sessions,
                            activeSessionId = state.activeSessionId,
                            allTabs = state.tabs,
                            totalBlockedAllTime = state.settings.totalBlockedAllTime,
                            onSelectSession = { viewModel.selectSession(it) },
                            onSelectTab = { viewModel.selectTab(it) },
                            onCreateSessionClick = { viewModel.openSheet(BrowserSheet.NEW_SESSION) },
                            onDeleteSession = { sessionId ->
                                val removed = viewModel.deleteSession(sessionId)
                                removed.forEach { webViewManager.remove(it) }
                            },
                            onOpenCommandSearch = { viewModel.openCommandSearch() },
                            onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                        )
                    }

                    state.splitState.isEnabled && state.rightSplitTab != null -> {
                        SplitScreenWorkspace(
                            splitState = state.splitState,
                            leftTab = state.leftSplitTab,
                            rightTab = state.rightSplitTab!!,
                            webViewManager = webViewManager,
                            adBlockEnabled = state.settings.adBlockEnabled,
                            totalBlockedAllTime = state.settings.totalBlockedAllTime,
                            searchEngine = state.settings.searchEngine,
                            bookmarks = state.bookmarks,
                            onFocusPane = { viewModel.focusSplitPane(it) },
                            onDragRatio = { viewModel.updateSplitRatio(it) },
                            onSwapPanes = { viewModel.swapSplitPanes() },
                            onCloseSplit = { viewModel.toggleSplitScreen() },
                            onNavigateInTab = { tabId, input ->
                                viewModel.navigateToInput(input, targetTabId = tabId)
                            },
                            onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                        )
                    }

                    focusedTab.isHomePage -> {
                        NewTabHomePage(
                            isPrivate = focusedTab.isPrivate,
                            adBlockEnabled = state.settings.adBlockEnabled,
                            totalBlockedAllTime = state.settings.totalBlockedAllTime,
                            searchEngine = state.settings.searchEngine,
                            bookmarks = state.bookmarks,
                            onSearch = { viewModel.navigateToInput(it) },
                            onOpenUrl = { viewModel.navigateToUrl(it) },
                            onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                        )
                    }

                    else -> {
                        AndroidView(
                            factory = { ctx -> FrameLayout(ctx) },
                            update = { container ->
                                val targetWebView = webViewManager.getOrCreate(focusedTab)
                                if (container.getChildAt(0) !== targetWebView) {
                                    container.removeAllViews()
                                    (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                                    container.addView(
                                        targetWebView,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        if (state.isCommandSearchOpen) {
            UnifiedCommandSearchOverlay(
                query = state.commandQuery,
                activeFilter = state.commandFilter,
                allTabs = state.tabs,
                bookmarks = state.bookmarks,
                history = state.history,
                searchEngine = state.settings.searchEngine,
                onQueryChange = { viewModel.updateCommandQuery(it) },
                onFilterChange = { viewModel.updateCommandFilter(it) },
                onSubmitQuery = { viewModel.navigateToInput(it) },
                onSearchInNewTab = { viewModel.searchOnGoogleInNewTab(it) },
                onSelectTab = { viewModel.selectTab(it) },
                onOpenUrl = { viewModel.navigateToUrl(it) },
                onOpenUrlInNewTab = { url -> viewModel.addTab(url = url, select = true) },
                onClose = { viewModel.closeCommandSearch() },
            )
        }
    }

    // Long-press link menu ("Abrir em nova aba", "Segundo plano", "Aba privada", "Copiar", "Compartilhar")
    longPressedLink?.let { link ->
        LinkOptionsSheet(
            url = link.url,
            title = link.title,
            onDismiss = { longPressedLink = null },
            onOpenInNewTab = {
                longPressedLink = null
                viewModel.addTab(url = link.url, isPrivate = focusedTab.isPrivate, select = true)
            },
            onOpenInBackgroundTab = {
                longPressedLink = null
                viewModel.addTab(url = link.url, isPrivate = focusedTab.isPrivate, select = false)
                viewModel.showMessage("Link aberto em uma nova aba.")
            },
            onOpenInPrivateTab = {
                longPressedLink = null
                viewModel.addTab(url = link.url, isPrivate = true, select = true)
            },
            onCopyLink = {
                longPressedLink = null
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Link", link.url))
                viewModel.showMessage(linkCopiedMsg)
            },
            onShareLink = {
                longPressedLink = null
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, link.url)
                    putExtra(Intent.EXTRA_SUBJECT, link.title)
                }
                context.startActivity(Intent.createChooser(sendIntent, null))
            },
        )
    }

    when (state.activeSheet) {
        BrowserSheet.ADBLOCK -> AdBlockShieldSheet(
            activeTab = focusedTab,
            settings = state.settings,
            onDismiss = { viewModel.closeSheet() },
            onToggleGlobal = { viewModel.toggleAdBlockGlobal(it) },
            onToggleSiteAllowlist = { viewModel.toggleCurrentSiteAllowlist() },
            onToggleCosmeticFilter = { viewModel.toggleCosmeticFilter(it) },
            onTogglePopupBlocker = { viewModel.togglePopupBlocker(it) },
        )

        BrowserSheet.TABS -> TabsOverviewSheet(
            tabs = sessionTabs,
            activeTabId = focusedTab.id,
            onDismiss = { viewModel.closeSheet() },
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { tabId ->
                val removed = viewModel.closeTab(tabId)
                if (removed != null) webViewManager.remove(removed)
            },
            onDuplicateTab = { viewModel.duplicateTab(it) },
            onNewTab = { viewModel.addTab() },
            onNewPrivateTab = { viewModel.addTab(isPrivate = true) },
            onCloseAllTabs = {
                val removed = viewModel.closeAllTabsInActiveSession()
                removed.forEach { webViewManager.remove(it) }
            },
        )

        BrowserSheet.BOOKMARKS -> BookmarksSheet(
            bookmarks = state.bookmarks,
            onDismiss = { viewModel.closeSheet() },
            onOpenUrl = { viewModel.navigateToUrl(it) },
            onRemoveBookmark = { viewModel.removeBookmark(it) },
        )

        BrowserSheet.HISTORY -> HistorySheet(
            history = state.history,
            onDismiss = { viewModel.closeSheet() },
            onOpenUrl = { viewModel.navigateToUrl(it) },
            onClearHistory = { viewModel.clearHistory(historyClearedMsg) },
        )

        BrowserSheet.IMPORT_DATA -> ImportExportSheet(
            lastImportSummary = state.lastImportSummary,
            clipboardPreview = clipboardImportCandidate,
            hasBookmarks = state.bookmarks.isNotEmpty(),
            hasHistory = state.history.isNotEmpty(),
            onDismiss = { viewModel.closeSheet() },
            onOpenUrlInNewTab = { url -> viewModel.addTab(url = url, select = true) },
            onImportClipboard = {
                val text = clipboardImportCandidate
                if (!text.isNullOrBlank()) {
                    viewModel.importFromContent(text)
                    clipboardImportCandidate = null
                }
            },
            onPickFile = {
                importFileLauncher.launch(
                    arrayOf(
                        "application/zip",
                        "text/html",
                        "application/json",
                        "text/csv",
                        "text/plain",
                        "*/*",
                    )
                )
            },
            onImportPastedText = { content, asHistory ->
                viewModel.importFromContent(content, asHistory)
            },
            onExportBookmarksHtml = {
                exportHtmlLauncher.launch("favoritos_papersurf.html")
            },
            onExportBackupJson = {
                exportJsonLauncher.launch("backup_papersurf.json")
            },
        )

        BrowserSheet.NEW_SESSION -> NewSessionSheet(
            onDismiss = { viewModel.closeSheet() },
            onCreateSession = { name, category, colorHex ->
                viewModel.createSession(name, category, colorHex)
            },
        )

        BrowserSheet.SETTINGS -> SettingsSheet(
            settings = state.settings,
            onDismiss = { viewModel.closeSheet() },
            onSelectSearchEngine = { viewModel.setSearchEngine(it) },
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onToggleShowBookmarksBar = { viewModel.toggleShowBookmarksBar(it) },
            onToggleDesktopDefault = { viewModel.toggleDesktopModeDefault(it) },
            onToggleJavaScript = { viewModel.toggleJavaScript(it) },
            onToggleAdBlock = { viewModel.toggleAdBlockGlobal(it) },
            onOpenImportExport = {
                viewModel.clearImportSummary()
                viewModel.openSheet(BrowserSheet.IMPORT_DATA)
            },
            onClearHistory = { viewModel.clearHistory(historyClearedMsg) },
        )

        BrowserSheet.NONE -> Unit
    }
}
