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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.BrowserAction
import com.example.browser.BrowserSheet
import com.example.browser.BrowserViewModel
import com.example.browser.UrlUtils
import com.example.browser.WebViewCallbacks
import com.example.browser.WebViewManager
import com.example.ui.components.AdBlockShieldSheet
import com.example.ui.components.AddressToolbar
import com.example.ui.components.BookmarksSheet
import com.example.ui.components.CompactBottomNavBar
import com.example.ui.components.DesktopTabStrip
import com.example.ui.components.FindInPageBar
import com.example.ui.components.HistorySheet
import com.example.ui.components.NewTabHomePage
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TabsOverviewSheet

@Composable
fun PaperSurfApp(
    viewModel: BrowserViewModel,
    initialExternalUrl: String? = null,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTab = state.activeTab
    val snackbarHostState = remember { SnackbarHostState() }

    val addedBookmarkMsg = stringResource(R.string.bookmark_added)
    val removedBookmarkMsg = stringResource(R.string.bookmark_removed)
    val historyClearedMsg = stringResource(R.string.history_cleared)
    val linkCopiedMsg = stringResource(R.string.link_copied)

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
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

    // Handle external URL launched via VIEW intent
    LaunchedEffect(initialExternalUrl) {
        if (!initialExternalUrl.isNullOrBlank()) {
            viewModel.addTab(url = initialExternalUrl, select = true)
        }
    }

    // Load pending URL into the active tab's WebView
    LaunchedEffect(state.navigationRequestId, state.pendingUrl) {
        val url = state.pendingUrl ?: return@LaunchedEffect
        val tab = state.activeTab
        val wv = webViewManager.getOrCreate(tab)
        wv.loadUrl(url)
        viewModel.consumePendingUrl()
    }

    // Execute imperative browser actions on active WebView
    LaunchedEffect(state.pendingActionId, state.pendingAction) {
        val action = state.pendingAction ?: return@LaunchedEffect
        val wv = webViewManager.get(state.activeTab.id)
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
                state.activeTab.id,
                action.enabled,
            )
            is BrowserAction.SetJavaScript -> webViewManager.applyJavaScript(
                state.activeTab.id,
                action.enabled,
            )
        }
        viewModel.consumePendingAction()
    }

    // Snackbar feedback
    LaunchedEffect(state.statusMessageId, state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    val handleBack: () -> Unit = {
        val wv = webViewManager.get(activeTab.id)
        when {
            customView != null -> {
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
            state.activeSheet != BrowserSheet.NONE -> viewModel.closeSheet()
            state.findState.isVisible -> viewModel.closeFindInPage()
            !activeTab.isHomePage && wv?.canGoBack() == true -> wv.goBack()
            !activeTab.isHomePage -> viewModel.goHome()
        }
    }

    BackHandler(
        enabled = customView != null ||
            state.activeSheet != BrowserSheet.NONE ||
            state.findState.isVisible ||
            !activeTab.isHomePage,
        onBack = handleBack,
    )

    val activeHost = UrlUtils.extractHost(activeTab.url)
    val isAdBlockActiveForPage = state.settings.adBlockEnabled &&
        (activeHost.isEmpty() || !state.settings.allowedHosts.contains(activeHost))
    val isBookmarked = activeTab.url.isNotBlank() &&
        state.bookmarks.any { it.url == activeTab.url }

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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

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
                        tabs = state.tabs,
                        activeTabId = state.activeTabId,
                        isActivePrivate = activeTab.isPrivate,
                        onSelectTab = { viewModel.selectTab(it) },
                        onCloseTab = { tabId ->
                            val removed = viewModel.closeTab(tabId)
                            if (removed != null) webViewManager.remove(removed)
                        },
                        onNewTab = { viewModel.addTab() },
                        onOpenTabOverview = { viewModel.openSheet(BrowserSheet.TABS) },
                    )

                    AddressToolbar(
                        activeTab = activeTab,
                        isAdBlockActiveForPage = isAdBlockActiveForPage,
                        isBookmarked = isBookmarked,
                        onNavigateInput = { viewModel.navigateToInput(it) },
                        onBack = { viewModel.dispatchAction(BrowserAction.Back) },
                        onForward = { viewModel.dispatchAction(BrowserAction.Forward) },
                        onReloadOrStop = {
                            if (activeTab.isLoading) {
                                viewModel.dispatchAction(BrowserAction.Stop)
                            } else {
                                viewModel.dispatchAction(BrowserAction.Reload)
                            }
                        },
                        onHome = { viewModel.goHome() },
                        onToggleBookmark = {
                            viewModel.toggleBookmarkForCurrentTab(
                                addedBookmarkMsg,
                                removedBookmarkMsg,
                            )
                        },
                        onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                        onNewTab = { viewModel.addTab() },
                        onNewPrivateTab = { viewModel.addTab(isPrivate = true) },
                        onOpenBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                        onOpenHistory = { viewModel.openSheet(BrowserSheet.HISTORY) },
                        onOpenFindInPage = { viewModel.openFindInPage() },
                        onToggleDesktopMode = { viewModel.toggleDesktopModeForActiveTab() },
                        onShare = {
                            if (activeTab.url.isNotBlank()) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, activeTab.url)
                                    putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        },
                        onCopyLink = {
                            if (activeTab.url.isNotBlank()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("URL", activeTab.url)
                                )
                                viewModel.showMessage(linkCopiedMsg)
                            }
                        },
                        onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
                    )

                    FindInPageBar(
                        state = state.findState,
                        onQueryChange = { viewModel.updateFindQuery(it) },
                        onNext = { viewModel.dispatchAction(BrowserAction.FindNext(true)) },
                        onPrevious = { viewModel.dispatchAction(BrowserAction.FindNext(false)) },
                        onClose = { viewModel.closeFindInPage() },
                    )
                }
            },
            bottomBar = {
                if (!isWide) {
                    CompactBottomNavBar(
                        canGoBack = activeTab.canGoBack,
                        canGoForward = activeTab.canGoForward,
                        isHomePage = activeTab.isHomePage,
                        isBookmarked = isBookmarked,
                        isPrivate = activeTab.isPrivate,
                        onBack = { viewModel.dispatchAction(BrowserAction.Back) },
                        onForward = { viewModel.dispatchAction(BrowserAction.Forward) },
                        onHome = { viewModel.goHome() },
                        onToggleBookmark = {
                            viewModel.toggleBookmarkForCurrentTab(
                                addedBookmarkMsg,
                                removedBookmarkMsg,
                            )
                        },
                        onNewTab = { viewModel.addTab() },
                        modifier = Modifier.navigationBarsPadding(),
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .let { base ->
                        if (isWide) base.navigationBarsPadding() else base
                    },
            ) {
                if (activeTab.isHomePage) {
                    NewTabHomePage(
                        isPrivate = activeTab.isPrivate,
                        adBlockEnabled = state.settings.adBlockEnabled,
                        totalBlockedAllTime = state.settings.totalBlockedAllTime,
                        searchEngine = state.settings.searchEngine,
                        bookmarks = state.bookmarks,
                        onSearch = { viewModel.navigateToInput(it) },
                        onOpenUrl = { viewModel.navigateToUrl(it) },
                        onOpenShield = { viewModel.openSheet(BrowserSheet.ADBLOCK) },
                    )
                } else {
                    AndroidView(
                        factory = { ctx -> FrameLayout(ctx) },
                        update = { container ->
                            val targetWebView = webViewManager.getOrCreate(activeTab)
                            val currentChild = container.getChildAt(0)
                            if (currentChild !== targetWebView) {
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

    when (state.activeSheet) {
        BrowserSheet.ADBLOCK -> AdBlockShieldSheet(
            activeTab = activeTab,
            settings = state.settings,
            onDismiss = { viewModel.closeSheet() },
            onToggleGlobal = { viewModel.toggleAdBlockGlobal(it) },
            onToggleSiteAllowlist = { viewModel.toggleCurrentSiteAllowlist() },
            onToggleCosmeticFilter = { viewModel.toggleCosmeticFilter(it) },
            onTogglePopupBlocker = { viewModel.togglePopupBlocker(it) },
        )

        BrowserSheet.TABS -> TabsOverviewSheet(
            tabs = state.tabs,
            activeTabId = state.activeTabId,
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
                val removed = viewModel.closeAllTabs()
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

        BrowserSheet.SETTINGS -> SettingsSheet(
            settings = state.settings,
            onDismiss = { viewModel.closeSheet() },
            onSelectSearchEngine = { viewModel.setSearchEngine(it) },
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onToggleDesktopDefault = { viewModel.toggleDesktopModeDefault(it) },
            onToggleJavaScript = { viewModel.toggleJavaScript(it) },
            onToggleAdBlock = { viewModel.toggleAdBlockGlobal(it) },
            onClearHistory = { viewModel.clearHistory(historyClearedMsg) },
        )

        BrowserSheet.NONE -> Unit
    }
}
