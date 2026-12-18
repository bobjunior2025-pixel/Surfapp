package com.example.browser

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = BrowserStorage(application.applicationContext)

    private val initialTab = BrowserTab(
        isDesktopMode = storage.loadSettings().desktopModeDefault,
    )

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
            settings = storage.loadSettings(),
            bookmarks = storage.loadBookmarks(),
            history = storage.loadHistory(),
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    @Volatile
    private var settingsSnapshot: BrowserSettings = _uiState.value.settings

    @Volatile
    private var blockedPersistCounter = 0

    fun currentSettingsSnapshot(): BrowserSettings = settingsSnapshot

    fun navigateToInput(rawInput: String, targetTabId: String = _uiState.value.activeTab.id) {
        val resolved = UrlUtils.resolveInput(rawInput, _uiState.value.settings.searchEngine)
        if (resolved.isEmpty()) return
        navigateToUrl(resolved, targetTabId)
    }

    fun searchOnGoogleInNewTab(rawQuery: String, isPrivate: Boolean = _uiState.value.activeTab.isPrivate) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val searchUrl = SearchEngine.GOOGLE.searchUrlTemplate.format(encoded)
        addTab(url = searchUrl, isPrivate = isPrivate, select = true)
    }

    fun navigateToUrl(url: String, targetTabId: String = _uiState.value.activeTab.id) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == targetTabId) {
                    tab.copy(
                        url = url,
                        title = tab.title.ifBlank { UrlUtils.formatAddressLabel(url) },
                        isLoading = true,
                        progress = 8,
                        blockedCount = 0,
                        blockedDomains = emptyList(),
                    )
                } else {
                    tab
                }
            }
            state.copy(
                tabs = updatedTabs,
                activeTabId = targetTabId,
                pendingUrl = url,
                navigationRequestId = state.navigationRequestId + 1L,
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    fun consumePendingUrl() {
        _uiState.update { it.copy(pendingUrl = null) }
    }

    fun goHome() {
        val tabId = _uiState.value.activeTab.id
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(
                            url = "",
                            title = "",
                            isLoading = false,
                            progress = 0,
                            canGoBack = false,
                            canGoForward = false,
                            blockedCount = 0,
                            blockedDomains = emptyList(),
                        )
                    } else {
                        tab
                    }
                },
                findState = FindInPageState(),
            )
        }
    }

    fun addTab(url: String = "", isPrivate: Boolean = false, select: Boolean = true): String {
        val newTab = BrowserTab(
            url = url,
            title = if (url.isNotBlank()) UrlUtils.formatAddressLabel(url) else "",
            isPrivate = isPrivate,
            isDesktopMode = _uiState.value.settings.desktopModeDefault,
            isLoading = url.isNotBlank(),
            progress = if (url.isNotBlank()) 8 else 0,
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = if (select) newTab.id else state.activeTabId,
                pendingUrl = if (select && url.isNotBlank()) url else state.pendingUrl,
                navigationRequestId = if (select && url.isNotBlank()) {
                    state.navigationRequestId + 1L
                } else {
                    state.navigationRequestId
                },
                activeSheet = BrowserSheet.NONE,
                findState = if (select) FindInPageState() else state.findState,
            )
        }
        return newTab.id
    }

    fun selectTab(tabId: String) {
        _uiState.update { state ->
            if (state.tabs.none { it.id == tabId }) return@update state
            state.copy(
                activeTabId = tabId,
                activeSheet = BrowserSheet.NONE,
                findState = FindInPageState(),
            )
        }
    }

    fun duplicateTab(tabId: String) {
        val source = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        addTab(url = source.url, isPrivate = source.isPrivate, select = true)
    }

    fun closeTab(tabId: String): String? {
        var removedId: String? = null
        _uiState.update { state ->
            if (state.tabs.size <= 1) {
                removedId = tabId
                val replacement = BrowserTab(isDesktopMode = state.settings.desktopModeDefault)
                return@update state.copy(
                    tabs = listOf(replacement),
                    activeTabId = replacement.id,
                    findState = FindInPageState(),
                )
            }

            val index = state.tabs.indexOfFirst { it.id == tabId }
            if (index == -1) return@update state
            removedId = tabId
            val remaining = state.tabs.filterNot { it.id == tabId }
            val nextActiveId = if (state.activeTabId == tabId) {
                remaining[index.coerceAtMost(remaining.lastIndex)].id
            } else {
                state.activeTabId
            }
            state.copy(
                tabs = remaining,
                activeTabId = nextActiveId,
                findState = if (state.activeTabId == tabId) FindInPageState() else state.findState,
            )
        }
        return removedId
    }

    fun closeOtherTabs(keepTabId: String): List<String> {
        val removed = _uiState.value.tabs.filterNot { it.id == keepTabId }.map { it.id }
        _uiState.update { state ->
            val keep = state.tabs.firstOrNull { it.id == keepTabId } ?: return@update state
            state.copy(
                tabs = listOf(keep),
                activeTabId = keep.id,
                activeSheet = BrowserSheet.NONE,
            )
        }
        return removed
    }

    fun closeAllTabs(): List<String> {
        val removed = _uiState.value.tabs.map { it.id }
        val freshTab = BrowserTab(isDesktopMode = _uiState.value.settings.desktopModeDefault)
        _uiState.update { state ->
            state.copy(
                tabs = listOf(freshTab),
                activeTabId = freshTab.id,
                activeSheet = BrowserSheet.NONE,
                findState = FindInPageState(),
            )
        }
        return removed
    }

    fun dispatchAction(action: BrowserAction) {
        _uiState.update { state ->
            state.copy(
                pendingAction = action,
                pendingActionId = state.pendingActionId + 1L,
            )
        }
    }

    fun consumePendingAction() {
        _uiState.update { it.copy(pendingAction = null) }
    }

    fun onPageStarted(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        val isNewHost = UrlUtils.extractHost(tab.url) != UrlUtils.extractHost(url)
                        tab.copy(
                            url = url,
                            isLoading = true,
                            progress = 15,
                            canGoBack = canGoBack,
                            canGoForward = canGoForward,
                            blockedCount = if (isNewHost) 0 else tab.blockedCount,
                            blockedDomains = if (isNewHost) emptyList() else tab.blockedDomains,
                        )
                    } else {
                        tab
                    }
                }
            )
        }
    }

    fun onPageFinished(
        tabId: String,
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
    ) {
        val cleanTitle = title?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("about:") }
            ?: UrlUtils.formatAddressLabel(url)

        var shouldSaveHistory = false
        var updatedHistory: List<HistoryItem> = emptyList()

        _uiState.update { state ->
            val target = state.tabs.firstOrNull { it.id == tabId }
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        url = url,
                        title = cleanTitle,
                        isLoading = false,
                        progress = 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward,
                    )
                } else {
                    tab
                }
            }

            val nextHistory = if (target != null && !target.isPrivate &&
                url.startsWith("http", ignoreCase = true)
            ) {
                shouldSaveHistory = true
                val filtered = state.history.filterNot { it.url == url }
                (listOf(HistoryItem(url = url, title = cleanTitle)) + filtered).take(120)
            } else {
                state.history
            }
            updatedHistory = nextHistory

            state.copy(tabs = updatedTabs, history = nextHistory)
        }

        if (shouldSaveHistory) {
            storage.saveHistory(updatedHistory)
        }
    }

    fun onProgressChanged(tabId: String, progress: Int) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(progress = progress, isLoading = progress in 1..99)
                    } else {
                        tab
                    }
                }
            )
        }
    }

    fun onTitleChanged(tabId: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(title = clean) else tab
                }
            )
        }
    }

    fun onHistoryStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(canGoBack = canGoBack, canGoForward = canGoForward)
                    } else {
                        tab
                    }
                }
            )
        }
    }

    fun onAdBlocked(tabId: String, blockedHost: String) {
        var latestSettings: BrowserSettings? = null
        _uiState.update { state ->
            val newSettings = state.settings.copy(
                totalBlockedAllTime = state.settings.totalBlockedAllTime + 1L
            )
            settingsSnapshot = newSettings
            latestSettings = newSettings

            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    val nextDomains = if (blockedHost.isNotBlank() &&
                        !tab.blockedDomains.contains(blockedHost)
                    ) {
                        (listOf(blockedHost) + tab.blockedDomains).take(15)
                    } else {
                        tab.blockedDomains
                    }
                    tab.copy(
                        blockedCount = tab.blockedCount + 1,
                        blockedDomains = nextDomains,
                    )
                } else {
                    tab
                }
            }
            state.copy(tabs = updatedTabs, settings = newSettings)
        }

        blockedPersistCounter++
        if (blockedPersistCounter >= 5) {
            blockedPersistCounter = 0
            latestSettings?.let { storage.saveSettings(it) }
        }
    }

    fun importFromContent(rawContent: String, importPlainLinksAsHistory: Boolean = false) {
        val parsed = BrowserDataImporter.parse(rawContent, importPlainLinksAsHistory)
        if (parsed.totalCount == 0) {
            _uiState.update { state ->
                val msg = "Nenhum favorito ou histórico válido foi encontrado."
                state.copy(
                    lastImportSummary = msg,
                    statusMessage = msg,
                    statusMessageId = state.statusMessageId + 1L,
                )
            }
            return
        }

        var addedBookmarks = 0
        var addedHistory = 0
        var savedBookmarks: List<BookmarkItem> = emptyList()
        var savedHistory: List<HistoryItem> = emptyList()

        _uiState.update { state ->
            val existingBmUrls = state.bookmarks.map { it.url }.toHashSet()
            val newBookmarks = parsed.bookmarks.filter { existingBmUrls.add(it.url) }
            addedBookmarks = newBookmarks.size
            savedBookmarks = newBookmarks + state.bookmarks

            val existingHistUrls = state.history.map { it.url }.toHashSet()
            val newHistory = parsed.history.filter { existingHistUrls.add(it.url) }
            addedHistory = newHistory.size
            savedHistory = (newHistory + state.history).take(250)

            val summary = buildString {
                append("Importação concluída (${parsed.sourceFormat}): ")
                val parts = mutableListOf<String>()
                if (addedBookmarks > 0) parts.add("$addedBookmarks favorito(s)")
                if (addedHistory > 0) parts.add("$addedHistory item(ns) no histórico")
                if (parts.isEmpty()) {
                    append("todos os links já estavam salvos.")
                } else {
                    append(parts.joinToString(" e "))
                    append(" adicionado(s).")
                }
            }

            state.copy(
                bookmarks = savedBookmarks,
                history = savedHistory,
                lastImportSummary = summary,
                statusMessage = summary,
                statusMessageId = state.statusMessageId + 1L,
            )
        }

        if (addedBookmarks > 0) storage.saveBookmarks(savedBookmarks)
        if (addedHistory > 0) storage.saveHistory(savedHistory)
    }

    fun buildBookmarksHtmlExport(): String =
        BrowserDataImporter.exportBookmarksAsNetscapeHtml(_uiState.value.bookmarks)

    fun buildBackupJsonExport(): String =
        BrowserDataImporter.exportBackupAsJson(_uiState.value.bookmarks, _uiState.value.history)

    fun clearImportSummary() {
        _uiState.update { it.copy(lastImportSummary = null) }
    }

    fun toggleCurrentSiteAllowlist() {
        val host = UrlUtils.extractHost(_uiState.value.activeTab.url)
        if (host.isEmpty()) return
        updateSettings { settings ->
            val next = if (settings.allowedHosts.contains(host)) {
                settings.allowedHosts - host
            } else {
                settings.allowedHosts + host
            }
            settings.copy(allowedHosts = next)
        }
        dispatchAction(BrowserAction.Reload)
    }

    fun toggleAdBlockGlobal(enabled: Boolean) {
        updateSettings { it.copy(adBlockEnabled = enabled) }
        dispatchAction(BrowserAction.Reload)
    }

    fun toggleCosmeticFilter(enabled: Boolean) {
        updateSettings { it.copy(cosmeticFilterEnabled = enabled) }
        dispatchAction(BrowserAction.Reload)
    }

    fun togglePopupBlocker(enabled: Boolean) {
        updateSettings { it.copy(popupBlockerEnabled = enabled) }
    }

    fun toggleJavaScript(enabled: Boolean) {
        updateSettings { it.copy(javaScriptEnabled = enabled) }
        dispatchAction(BrowserAction.SetJavaScript(enabled))
        dispatchAction(BrowserAction.Reload)
    }

    fun setSearchEngine(engine: SearchEngine) {
        updateSettings { it.copy(searchEngine = engine) }
    }

    fun setThemeMode(mode: ThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun toggleDesktopModeDefault(enabled: Boolean) {
        updateSettings { it.copy(desktopModeDefault = enabled) }
    }

    fun toggleDesktopModeForActiveTab() {
        val active = _uiState.value.activeTab
        val next = !active.isDesktopMode
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == active.id) tab.copy(isDesktopMode = next) else tab
                }
            )
        }
        dispatchAction(BrowserAction.ToggleDesktopMode(next))
    }

    fun toggleBookmarkForCurrentTab(addedMessage: String, removedMessage: String) {
        val tab = _uiState.value.activeTab
        if (tab.url.isBlank()) return
        val existing = _uiState.value.bookmarks.any { it.url == tab.url }
        val next = if (existing) {
            _uiState.value.bookmarks.filterNot { it.url == tab.url }
        } else {
            listOf(
                BookmarkItem(
                    url = tab.url,
                    title = tab.title.ifBlank { UrlUtils.formatAddressLabel(tab.url) },
                )
            ) + _uiState.value.bookmarks
        }
        storage.saveBookmarks(next)
        _uiState.update { state ->
            state.copy(
                bookmarks = next,
                statusMessage = if (existing) removedMessage else addedMessage,
                statusMessageId = state.statusMessageId + 1L,
            )
        }
    }

    fun removeBookmark(url: String) {
        val next = _uiState.value.bookmarks.filterNot { it.url == url }
        storage.saveBookmarks(next)
        _uiState.update { it.copy(bookmarks = next) }
    }

    fun clearHistory(message: String) {
        storage.saveHistory(emptyList())
        _uiState.update { state ->
            state.copy(
                history = emptyList(),
                statusMessage = message,
                statusMessageId = state.statusMessageId + 1L,
            )
        }
    }

    fun openSheet(sheet: BrowserSheet) {
        _uiState.update { it.copy(activeSheet = sheet) }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = BrowserSheet.NONE) }
    }

    fun openFindInPage() {
        _uiState.update {
            it.copy(
                findState = it.findState.copy(isVisible = true),
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    fun updateFindQuery(query: String) {
        _uiState.update {
            it.copy(
                findState = it.findState.copy(
                    query = query,
                    activeMatchIndex = 0,
                    totalMatches = if (query.isBlank()) 0 else it.findState.totalMatches,
                )
            )
        }
        if (query.isBlank()) {
            dispatchAction(BrowserAction.ClearFind)
        } else {
            dispatchAction(BrowserAction.Find(query))
        }
    }

    fun onFindResultsUpdated(activeOrdinal: Int, count: Int) {
        _uiState.update {
            it.copy(
                findState = it.findState.copy(
                    activeMatchIndex = if (count > 0) activeOrdinal + 1 else 0,
                    totalMatches = count,
                )
            )
        }
    }

    fun closeFindInPage() {
        _uiState.update { it.copy(findState = FindInPageState()) }
        dispatchAction(BrowserAction.ClearFind)
    }

    fun showMessage(message: String) {
        _uiState.update { state ->
            state.copy(
                statusMessage = message,
                statusMessageId = state.statusMessageId + 1L,
            )
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            settingsSnapshot = updated
            storage.saveSettings(updated)
            state.copy(settings = updated)
        }
    }

    override fun onCleared() {
        storage.saveSettings(settingsSnapshot)
        super.onCleared()
    }
}
