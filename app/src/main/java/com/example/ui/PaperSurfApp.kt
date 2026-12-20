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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.AppScreenMode
import com.example.browser.BrowserAction
import com.example.browser.BrowserSheet
import com.example.browser.BrowserViewModel
import com.example.browser.LongPressedImage
import com.example.browser.LongPressedLink
import com.example.browser.MediaHelper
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.example.browser.DownloadHelper
import com.example.browser.OfflinePageRecord
import com.example.ui.components.DownloadsSheet
import com.example.ui.components.ImageOptionsSheet
import com.example.ui.components.ImagePreviewDialog
import com.example.ui.components.PaperSurfOverflowMenu
import com.example.ui.components.VideoDownloaderSheet
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    var longPressedImage by remember { mutableStateOf<LongPressedImage?>(null) }
    var previewingImage by remember { mutableStateOf<LongPressedImage?>(null) }
    var isScanningVideos by remember { mutableStateOf(false) }
    var clipboardImportCandidate by remember { mutableStateOf<String?>(null) }
    var toolbarMenuExpanded by remember { mutableStateOf(false) }
    var downloadsInitialTab by remember { mutableStateOf(0) }

    val downloadFailedMsg = stringResource(R.string.download_failed)
    val downloadOpenErrorMsg = stringResource(R.string.download_open_error)
    val savingOfflineMsg = stringResource(R.string.saving_page_offline)
    val saveOfflineErrorMsg = stringResource(R.string.page_save_offline_error)
    val imageCopiedMsg = stringResource(R.string.image_copied)
    val imageUrlCopiedMsg = stringResource(R.string.image_url_copied)
    val imageSaveErrorMsg = stringResource(R.string.image_save_error)

    val startFileDownload: (String, String, String, String, Long) -> Unit =
        { url, userAgent, contentDisposition, mimeType, contentLength ->
            val record = DownloadHelper.enqueueSystemDownload(
                context = context,
                url = url,
                userAgent = userAgent.ifBlank { null },
                contentDisposition = contentDisposition.ifBlank { null },
                mimeType = mimeType.ifBlank { null },
                contentLength = contentLength,
            )
            if (record != null) {
                viewModel.registerDownload(record)
                viewModel.showMessage(context.getString(R.string.download_started, record.fileName))
            } else {
                viewModel.showMessage(downloadFailedMsg)
            }
        }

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
                onImageLongPressed = { image ->
                    longPressedImage = image
                },
                onVideoDetected = { tabId, video ->
                    viewModel.addDetectedVideo(tabId, video)
                },
                onVideosReset = { tabId ->
                    viewModel.clearDetectedVideos(tabId)
                },
                onSearchSelectionInNewTab = { query, isPrivate ->
                    viewModel.searchOnGoogleInNewTab(query, isPrivate)
                },
                onSearchSelectionInCurrentTab = { query, tabId ->
                    val searchUrl = UrlUtils.resolveInput(query, SearchEngine.GOOGLE)
                    viewModel.navigateToUrl(searchUrl, targetTabId = tabId)
                },
                onScrollCollapseChanged = { tabId, collapsed ->
                    if (tabId == viewModel.uiState.value.focusedTab.id) {
                        viewModel.setChromeCollapsed(collapsed)
                    }
                },
                onDownloadRequested = { url, userAgent, contentDisposition, mimeType, contentLength ->
                    startFileDownload(url, userAgent, contentDisposition, mimeType, contentLength)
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

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, webViewManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val activeId = viewModel.uiState.value.focusedTab.id
                val scrollY = webViewManager.getScrollY(activeId)
                viewModel.persistCurrentSession(scrollY)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.pendingRestoreScroll) {
        val pending = state.pendingRestoreScroll ?: return@LaunchedEffect
        webViewManager.scheduleScrollRestore(pending.first, pending.second)
        viewModel.consumePendingRestoreScroll()
    }

    val rescanCurrentTabVideos: () -> Unit = {
        val tabId = viewModel.uiState.value.focusedTab.id
        isScanningVideos = true
        webViewManager.scanPageVideos(tabId) { scanned ->
            viewModel.mergeScannedVideos(tabId, scanned)
            isScanningVideos = false
        }
    }

    val scanVideosAndOpenSheet: () -> Unit = {
        viewModel.openSheet(BrowserSheet.VIDEOS)
        rescanCurrentTabVideos()
    }

    val downloadImageAction: (LongPressedImage) -> Unit = { image ->
        val url = image.imageUrl
        val label = image.title.ifBlank { UrlUtils.formatAddressLabel(url).ifBlank { "imagem" } }
        if (MediaHelper.isDataImageUrl(url)) {
            scope.launch {
                val savedName = withContext(Dispatchers.IO) {
                    val decoded = MediaHelper.decodeDataImage(url) ?: return@withContext null
                    MediaHelper.saveImageBytesToGallery(context, decoded.first, decoded.second, label)
                }
                if (savedName != null) {
                    viewModel.showMessage(context.getString(R.string.image_saved, savedName))
                } else {
                    viewModel.showMessage(imageSaveErrorMsg)
                }
            }
        } else {
            val record = DownloadHelper.enqueueSystemDownload(
                context = context,
                url = url,
                userAgent = null,
                contentDisposition = null,
                mimeType = "image/*",
                contentLength = -1L,
            )
            if (record != null) {
                viewModel.registerDownload(record)
                viewModel.showMessage(context.getString(R.string.download_started, record.fileName))
            } else {
                scope.launch {
                    val savedName = withContext(Dispatchers.IO) {
                        val fetched = MediaHelper.fetchImageBytes(url) ?: return@withContext null
                        MediaHelper.saveImageBytesToGallery(context, fetched.first, fetched.second, label)
                    }
                    if (savedName != null) {
                        viewModel.showMessage(context.getString(R.string.image_saved, savedName))
                    } else {
                        viewModel.showMessage(imageSaveErrorMsg)
                    }
                }
            }
        }
    }

    val saveCurrentPageOffline: () -> Unit = {
        val tab = viewModel.uiState.value.focusedTab
        if (tab.url.startsWith("http", ignoreCase = true)) {
            val targetTitle = tab.title.ifBlank { UrlUtils.formatAddressLabel(tab.url) }
            val targetFile = DownloadHelper.buildOfflineArchiveFile(context, targetTitle)
            viewModel.showMessage(savingOfflineMsg)
            webViewManager.savePageForOffline(tab.id, targetFile) { savedPath ->
                if (!savedPath.isNullOrBlank()) {
                    val savedFile = File(savedPath)
                    viewModel.registerOfflinePage(
                        OfflinePageRecord(
                            title = targetTitle,
                            url = tab.url,
                            filePath = savedPath,
                            sizeBytes = if (savedFile.exists()) savedFile.length() else 0L,
                        )
                    )
                    viewModel.showMessage(context.getString(R.string.page_saved_offline, targetTitle))
                } else {
                    viewModel.showMessage(saveOfflineErrorMsg)
                }
            }
        } else {
            viewModel.showMessage(saveOfflineErrorMsg)
        }
    }

    // Receive DownloadManager completion notifications immediately
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                val currentList = viewModel.uiState.value.downloads
                val updated = DownloadHelper.queryUpdatedRecords(context, currentList)
                viewModel.updateDownloads(updated)
                val doneRecord = updated.firstOrNull { it.systemDownloadId == completedId }
                if (doneRecord != null && doneRecord.status == com.example.browser.DownloadStatus.SUCCESS) {
                    viewModel.showMessage(
                        context.getString(R.string.download_completed, doneRecord.fileName)
                    )
                }
            }
        }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
                // Ignora se já foi desregistrado
            }
        }
    }

    // Poll active downloads smoothly while any download is running or sheet is visible
    val hasActiveDownloads = state.downloads.any { it.status.isActive }
    LaunchedEffect(hasActiveDownloads, state.activeSheet == BrowserSheet.DOWNLOADS) {
        while (hasActiveDownloads || state.activeSheet == BrowserSheet.DOWNLOADS) {
            val updated = withContext(Dispatchers.IO) {
                DownloadHelper.queryUpdatedRecords(context, viewModel.uiState.value.downloads)
            }
            viewModel.updateDownloads(updated)
            if (updated.none { it.status.isActive }) break
            delay(1200L)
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

    LaunchedEffect(state.isChromeCollapsed, focusedTab.id) {
        webViewManager.syncChromeCollapsed(focusedTab.id, state.isChromeCollapsed)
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
            previewingImage != null -> previewingImage = null
            longPressedImage != null -> longPressedImage = null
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
            previewingImage != null ||
            longPressedImage != null ||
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

    val isChromeCollapsed = state.isChromeCollapsed &&
        state.settings.autoHideBarsOnScroll &&
        state.appScreenMode == AppScreenMode.BROWSER &&
        !focusedTab.isHomePage &&
        !state.splitState.isEnabled &&
        !state.findState.isVisible &&
        !state.isCommandSearchOpen

    val showBookmarksBarNow = state.settings.showBookmarksBar &&
        (focusedTab.isHomePage || state.settings.bookmarksBarAlwaysVisible)

    val showBottomBarNow = state.appScreenMode == AppScreenMode.SESSIONS ||
        state.settings.showBottomBar

    val shareCurrentTab: () -> Unit = {
        if (focusedTab.url.isNotBlank()) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, focusedTab.url)
                putExtra(Intent.EXTRA_SUBJECT, focusedTab.title)
            }
            context.startActivity(Intent.createChooser(sendIntent, null))
        }
    }

    val copyCurrentLink: () -> Unit = {
        if (focusedTab.url.isNotBlank()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                as? ClipboardManager
            clipboard?.setPrimaryClip(
                ClipData.newPlainText("Link", focusedTab.url)
            )
            viewModel.showMessage(linkCopiedMsg)
        }
    }

    // Approximate heights for smooth WebView offset without frame-by-frame reflow jumps
    val baseTopChromeHeight = when {
        state.appScreenMode == AppScreenMode.SESSIONS -> 38.dp
        showBookmarksBarNow -> 121.dp // 38 tab strip + 46 address bar + 34 bookmarks + 3 divider/progress
        else -> 86.dp // 38 tab strip + 46 address bar + divider
    } + if (state.appScreenMode == AppScreenMode.BROWSER && state.findState.isVisible) 56.dp else 0.dp
    val targetTopContentPadding by animateDpAsState(
        targetValue = if (isChromeCollapsed) 0.dp else baseTopChromeHeight,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "top_chrome_padding",
    )
    val targetBottomContentPadding by animateDpAsState(
        targetValue = when {
            isChromeCollapsed -> 0.dp
            state.appScreenMode == AppScreenMode.SESSIONS -> 65.dp
            state.settings.showBottomBar -> 45.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "bottom_chrome_padding",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = targetBottomContentPadding + 8.dp),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Main content fills screen; smoothly yields space when bars are shown
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = targetTopContentPadding,
                            bottom = targetBottomContentPadding,
                        ),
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
                                lastPage = state.lastPage,
                                onContinueLastPage = { viewModel.continueLastPage(it) },
                                onDismissLastPage = { viewModel.dismissLastPage() },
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

                // Collapsible PC-style Top Chrome (Tab Strip + Address Bar + optional Bookmarks Bar)
                AnimatedVisibility(
                    visible = !isChromeCollapsed,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        initialOffsetY = { -it },
                    ) + fadeIn(tween(150)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        targetOffsetY = { -it },
                    ) + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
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
                                showBookmarksBar = showBookmarksBarNow,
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
                                detectedVideoCount = state.detectedVideos[focusedTab.id]?.size ?: 0,
                                onOpenVideos = scanVideosAndOpenSheet,
                                trailingMenuContent = if (!state.settings.showBottomBar) {
                                    {
                                        Box {
                                            Box(
                                                modifier = Modifier
                                                    .height(38.dp)
                                                    .width(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { toolbarMenuExpanded = true }
                                                    .testTag("toolbar_overflow_button"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = stringResource(R.string.menu),
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                            PaperSurfOverflowMenu(
                                                expanded = toolbarMenuExpanded,
                                                isHomePage = focusedTab.isHomePage,
                                                isDesktopMode = focusedTab.isDesktopMode,
                                                isSplitScreenEnabled = state.splitState.isEnabled,
                                                onDismiss = { toolbarMenuExpanded = false },
                                                onNewTab = { viewModel.addTab() },
                                                onNewPrivateTab = { viewModel.addTab(isPrivate = true) },
                                                onToggleSplitScreen = { viewModel.toggleSplitScreen() },
                                                onOpenBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                                                onOpenHistory = { viewModel.openSheet(BrowserSheet.HISTORY) },
                                                onOpenDownloads = {
                                                    downloadsInitialTab = 0
                                                    viewModel.openSheet(BrowserSheet.DOWNLOADS)
                                                },
                                                onSavePageOffline = saveCurrentPageOffline,
                                                onOpenVideos = scanVideosAndOpenSheet,
                                                onOpenImportExport = {
                                                    viewModel.clearImportSummary()
                                                    viewModel.openSheet(BrowserSheet.IMPORT_DATA)
                                                },
                                                onOpenFindInPage = { viewModel.openFindInPage() },
                                                onToggleDesktopMode = { viewModel.toggleDesktopModeForActiveTab() },
                                                onShare = shareCurrentTab,
                                                onCopyLink = copyCurrentLink,
                                                onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
                                            )
                                        }
                                    }
                                } else null,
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
                }

                // Subtle tap-to-reveal handle when reading with bars collapsed
                AnimatedVisibility(
                    visible = isChromeCollapsed,
                    enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { -it }),
                    exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { -it }),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { viewModel.setChromeCollapsed(false) }
                            .testTag("reveal_bars_pill"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.show_bars_hint),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = UrlUtils.formatAddressLabel(focusedTab.url).take(22),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Collapsible / optional Slim Bottom Bar
                AnimatedVisibility(
                    visible = !isChromeCollapsed && showBottomBarNow,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        initialOffsetY = { it },
                    ) + fadeIn(tween(150)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    if (state.appScreenMode == AppScreenMode.SESSIONS) {
                        HubBottomBar(
                            onOpenBrowser = { viewModel.setAppScreenMode(AppScreenMode.BROWSER) },
                            onNewTab = { viewModel.addTab() },
                            onOpenBookmarks = { viewModel.openSheet(BrowserSheet.BOOKMARKS) },
                            onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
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
                            onOpenDownloads = {
                                downloadsInitialTab = 0
                                viewModel.openSheet(BrowserSheet.DOWNLOADS)
                            },
                            onSavePageOffline = saveCurrentPageOffline,
                            onOpenVideos = scanVideosAndOpenSheet,
                            onOpenImportExport = {
                                viewModel.clearImportSummary()
                                viewModel.openSheet(BrowserSheet.IMPORT_DATA)
                            },
                            onOpenFindInPage = { viewModel.openFindInPage() },
                            onToggleDesktopMode = { viewModel.toggleDesktopModeForActiveTab() },
                            onShare = shareCurrentTab,
                            onCopyLink = copyCurrentLink,
                            onOpenSettings = { viewModel.openSheet(BrowserSheet.SETTINGS) },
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
            onDownloadLink = {
                longPressedLink = null
                startFileDownload(link.url, "", "", "", -1L)
            },
        )
    }

    // Chrome-style long-press image menu with thumbnail preview & actions
    longPressedImage?.let { image ->
        ImageOptionsSheet(
            image = image,
            onDismiss = { longPressedImage = null },
            onOpenImageInNewTab = {
                longPressedImage = null
                viewModel.addTab(url = image.imageUrl, isPrivate = focusedTab.isPrivate, select = true)
            },
            onPreviewImage = {
                longPressedImage = null
                previewingImage = image
            },
            onCopyImage = {
                longPressedImage = null
                scope.launch {
                    val copied = withContext(Dispatchers.IO) {
                        MediaHelper.copyImageToClipboard(context, image.imageUrl)
                    }
                    if (copied) {
                        viewModel.showMessage(imageCopiedMsg)
                    } else {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Imagem", image.imageUrl))
                        viewModel.showMessage(imageUrlCopiedMsg)
                    }
                }
            },
            onDownloadImage = {
                longPressedImage = null
                downloadImageAction(image)
            },
            onSearchWithLens = {
                longPressedImage = null
                val lensUrl = MediaHelper.buildGoogleLensSearchUrl(image.imageUrl)
                viewModel.addTab(url = lensUrl, isPrivate = focusedTab.isPrivate, select = true)
            },
            onShareImage = {
                longPressedImage = null
                scope.launch {
                    withContext(Dispatchers.IO) {
                        MediaHelper.shareImage(context, image.imageUrl, image.title)
                    }
                }
            },
            onOpenLinkInNewTab = image.linkUrl?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { linkUrl ->
                {
                    longPressedImage = null
                    viewModel.addTab(url = linkUrl, isPrivate = focusedTab.isPrivate, select = true)
                }
            },
            onDownloadLink = image.linkUrl?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { linkUrl ->
                {
                    longPressedImage = null
                    startFileDownload(linkUrl, "", "", "", -1L)
                }
            },
        )
    }

    previewingImage?.let { image ->
        ImagePreviewDialog(
            image = image,
            onDismiss = { previewingImage = null },
            onDownload = { downloadImageAction(image) },
            onShare = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        MediaHelper.shareImage(context, image.imageUrl, image.title)
                    }
                }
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

        BrowserSheet.DOWNLOADS -> DownloadsSheet(
            downloads = state.downloads,
            offlinePages = state.offlinePages,
            canSaveCurrentPage = focusedTab.url.startsWith("http", ignoreCase = true),
            initialTab = downloadsInitialTab,
            onDismiss = { viewModel.closeSheet() },
            onSaveCurrentPageOffline = {
                viewModel.closeSheet()
                saveCurrentPageOffline()
            },
            onOpenDownload = { record ->
                if (!DownloadHelper.openDownloadedFile(context, record)) {
                    viewModel.showMessage(downloadOpenErrorMsg)
                }
            },
            onRemoveDownload = { record ->
                val sysId = viewModel.removeDownload(record.id)
                if (sysId != null) DownloadHelper.removeSystemDownload(context, sysId)
            },
            onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
            onOpenOfflinePage = { page -> viewModel.openOfflinePage(page, inNewTab = true) },
            onRemoveOfflinePage = { page ->
                val path = viewModel.removeOfflinePage(page.id)
                if (!path.isNullOrBlank()) {
                    try {
                        File(path).delete()
                    } catch (_: Exception) {
                        // Ignora se já removido
                    }
                }
            },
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
            onToggleBookmarksBarAlwaysVisible = { viewModel.toggleBookmarksBarAlwaysVisible(it) },
            onToggleAutoHideBars = { viewModel.toggleAutoHideBars(it) },
            onToggleShowBottomBar = { viewModel.toggleShowBottomBar(it) },
            onToggleRestoreLastSession = { viewModel.toggleRestoreLastSession(it) },
            onToggleDesktopDefault = { viewModel.toggleDesktopModeDefault(it) },
            onToggleJavaScript = { viewModel.toggleJavaScript(it) },
            onToggleAdBlock = { viewModel.toggleAdBlockGlobal(it) },
            onOpenImportExport = {
                viewModel.clearImportSummary()
                viewModel.openSheet(BrowserSheet.IMPORT_DATA)
            },
            onClearHistory = { viewModel.clearHistory(historyClearedMsg) },
        )

        BrowserSheet.VIDEOS -> VideoDownloaderSheet(
            videos = state.detectedVideos[focusedTab.id].orEmpty(),
            isScanning = isScanningVideos,
            onDismiss = { viewModel.closeSheet() },
            onRescan = rescanCurrentTabVideos,
            onDownloadVideo = { video ->
                viewModel.closeSheet()
                startFileDownload(video.url, "", "", "", -1L)
            },
            onOpenVideoInNewTab = { video ->
                viewModel.closeSheet()
                viewModel.addTab(url = video.url, isPrivate = focusedTab.isPrivate, select = true)
            },
            onCopyVideoUrl = { video ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Vídeo", video.url))
                viewModel.showMessage(linkCopiedMsg)
            },
        )

        BrowserSheet.NONE -> Unit
    }
}
