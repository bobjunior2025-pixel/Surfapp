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
    private val initialSettings = storage.loadSettings()
    private val initialSessions = storage.loadSessions()
    private val savedSession = if (initialSettings.restoreLastSession) storage.loadOpenSession() else null
    private val initialLastPage = storage.loadLastPage()
    private val initialTabs = if (savedSession != null && savedSession.tabs.isNotEmpty()) {
        val validSessionIds = initialSessions.map { it.id }.toHashSet()
        val fallbackSession = initialSessions.first().id
        savedSession.tabs.map { tab ->
            if (validSessionIds.contains(tab.sessionId)) tab
            else tab.copy(sessionId = fallbackSession)
        }
    } else {
        DefaultSessions.seedTabs().map {
            it.copy(isDesktopMode = initialSettings.desktopModeDefault)
        }
    }
    private val initialSessionId = savedSession?.activeSessionId
        ?.takeIf { id -> initialSessions.any { it.id == id } }
        ?: initialSessions.firstOrNull { it.id == DEFAULT_SESSION_WORK_ID }?.id
        ?: initialSessions.first().id
    private val initialTabId = savedSession?.activeTabId
        ?.takeIf { id -> initialTabs.any { it.id == id } }
        ?: initialTabs.firstOrNull { it.sessionId == initialSessionId }?.id
        ?: initialTabs.first().id
    private val initialPendingScroll: Pair<String, Int>? = if (
        savedSession != null &&
        initialLastPage != null &&
        initialLastPage.scrollY > 0 &&
        initialTabs.firstOrNull { it.id == initialTabId }?.url == initialLastPage.url
    ) {
        initialTabId to initialLastPage.scrollY
    } else {
        null
    }

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            sessions = initialSessions,
            activeSessionId = initialSessionId,
            tabs = initialTabs,
            activeTabId = initialTabId,
            appScreenMode = AppScreenMode.BROWSER,
            settings = initialSettings,
            bookmarks = storage.loadBookmarks(),
            history = storage.loadHistory(),
            downloads = storage.loadDownloads(),
            offlinePages = storage.loadOfflinePages(),
            lastPage = initialLastPage,
            pendingRestoreScroll = initialPendingScroll,
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    @Volatile
    private var settingsSnapshot: BrowserSettings = _uiState.value.settings

    @Volatile
    private var blockedPersistCounter = 0

    fun currentSettingsSnapshot(): BrowserSettings = settingsSnapshot

    // --- Navegação e abas ---

    fun navigateToInput(
        rawInput: String,
        targetTabId: String = _uiState.value.focusedTab.id,
    ) {
        val resolved = UrlUtils.resolveInput(rawInput, _uiState.value.settings.searchEngine)
        if (resolved.isEmpty()) return
        navigateToUrl(resolved, targetTabId)
    }

    fun searchOnGoogleInNewTab(
        rawQuery: String,
        isPrivate: Boolean = _uiState.value.focusedTab.isPrivate,
    ) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val searchUrl = SearchEngine.GOOGLE.searchUrlTemplate.format(encoded)
        addTab(url = searchUrl, isPrivate = isPrivate, select = true)
    }

    fun navigateToUrl(
        url: String,
        targetTabId: String = _uiState.value.focusedTab.id,
    ) {
        _uiState.update { state ->
            val targetTab = state.tabs.firstOrNull { it.id == targetTabId }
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
            val nextSessionId = targetTab?.sessionId ?: state.activeSessionId
            state.copy(
                tabs = updatedTabs,
                activeSessionId = nextSessionId,
                activeTabId = if (state.splitState.isEnabled) state.activeTabId else targetTabId,
                appScreenMode = AppScreenMode.BROWSER,
                isCommandSearchOpen = false,
                isChromeCollapsed = false,
                commandQuery = "",
                pendingUrl = url,
                pendingTargetTabId = targetTabId,
                navigationRequestId = state.navigationRequestId + 1L,
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    fun consumePendingUrl() {
        _uiState.update { it.copy(pendingUrl = null, pendingTargetTabId = null) }
    }

    fun goHome() {
        val tabId = _uiState.value.focusedTab.id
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
                appScreenMode = AppScreenMode.BROWSER,
                isChromeCollapsed = false,
                findState = FindInPageState(),
            )
        }
    }

    fun setAppScreenMode(mode: AppScreenMode) {
        _uiState.update {
            it.copy(
                appScreenMode = mode,
                isCommandSearchOpen = false,
                isChromeCollapsed = false,
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    // --- Sessões de trabalho (Workspaces) ---

    fun selectSession(sessionId: String, openBrowser: Boolean = true) {
        _uiState.update { state ->
            if (state.sessions.none { it.id == sessionId }) return@update state
            val tabsInSession = state.tabs.filter { it.sessionId == sessionId }
            val nextTabs = if (tabsInSession.isEmpty()) {
                state.tabs + BrowserTab(
                    sessionId = sessionId,
                    isDesktopMode = state.settings.desktopModeDefault,
                )
            } else {
                state.tabs
            }
            val nextActiveTab = nextTabs.first { it.sessionId == sessionId }
            state.copy(
                sessions = state.sessions,
                activeSessionId = sessionId,
                tabs = nextTabs,
                activeTabId = nextActiveTab.id,
                splitState = state.splitState.copy(isEnabled = false),
                appScreenMode = if (openBrowser) AppScreenMode.BROWSER else state.appScreenMode,
                isCommandSearchOpen = false,
                isChromeCollapsed = false,
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    fun createSession(name: String, category: SessionCategory, colorHex: Long) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val session = BrowserSession(
            name = cleanName,
            category = category,
            colorHex = colorHex,
        )
        val firstTab = BrowserTab(
            sessionId = session.id,
            isDesktopMode = _uiState.value.settings.desktopModeDefault,
        )
        var savedSessions: List<BrowserSession> = emptyList()
        _uiState.update { state ->
            savedSessions = state.sessions + session
            state.copy(
                sessions = savedSessions,
                activeSessionId = session.id,
                tabs = state.tabs + firstTab,
                activeTabId = firstTab.id,
                activeSheet = BrowserSheet.NONE,
                statusMessage = "Sessão \"$cleanName\" criada.",
                statusMessageId = state.statusMessageId + 1L,
            )
        }
        storage.saveSessions(savedSessions)
    }

    fun deleteSession(sessionId: String): List<String> {
        val state = _uiState.value
        if (state.sessions.size <= 1) return emptyList()
        val removedTabIds = state.tabs.filter { it.sessionId == sessionId }.map { it.id }
        var savedSessions: List<BrowserSession> = emptyList()
        _uiState.update { current ->
            val remainingSessions = current.sessions.filterNot { it.id == sessionId }
            savedSessions = remainingSessions
            val remainingTabs = current.tabs.filterNot { it.sessionId == sessionId }
            val nextSessionId = if (current.activeSessionId == sessionId) {
                remainingSessions.first().id
            } else {
                current.activeSessionId
            }
            val nextActiveTabId = remainingTabs.firstOrNull { it.sessionId == nextSessionId }?.id
                ?: remainingTabs.first().id
            current.copy(
                sessions = remainingSessions,
                activeSessionId = nextSessionId,
                tabs = remainingTabs,
                activeTabId = nextActiveTabId,
                splitState = current.splitState.copy(isEnabled = false),
            )
        }
        storage.saveSessions(savedSessions)
        return removedTabIds
    }

    // --- Tela dividida (Split Screen) ---

    fun toggleSplitScreen() {
        _uiState.update { state ->
            if (state.splitState.isEnabled) {
                return@update state.copy(
                    splitState = SplitScreenState(isEnabled = false),
                    appScreenMode = AppScreenMode.BROWSER,
                )
            }

            val leftTab = state.activeTab
            val candidateRight = state.sessionTabs.firstOrNull { it.id != leftTab.id }
            val updatedTabs = if (candidateRight == null) {
                val created = BrowserTab(
                    sessionId = state.activeSessionId,
                    url = "https://www.google.com/?hl=pt-BR",
                    title = "Google",
                    isDesktopMode = state.settings.desktopModeDefault,
                )
                state.tabs + created
            } else {
                state.tabs
            }
            val rightTabId = candidateRight?.id ?: updatedTabs.last().id

            state.copy(
                tabs = updatedTabs,
                appScreenMode = AppScreenMode.BROWSER,
                isChromeCollapsed = false,
                splitState = SplitScreenState(
                    isEnabled = true,
                    leftTabId = leftTab.id,
                    rightTabId = rightTabId,
                    focusedPane = ActiveSplitPane.LEFT,
                    splitRatio = 0.5f,
                ),
            )
        }
    }

    fun focusSplitPane(pane: ActiveSplitPane) {
        _uiState.update { state ->
            val targetId = if (pane == ActiveSplitPane.LEFT) {
                state.splitState.leftTabId
            } else {
                state.splitState.rightTabId
            }
            state.copy(
                splitState = state.splitState.copy(focusedPane = pane),
                activeTabId = targetId ?: state.activeTabId,
            )
        }
    }

    fun updateSplitRatio(deltaFraction: Float) {
        _uiState.update { state ->
            val nextRatio = (state.splitState.splitRatio + deltaFraction).coerceIn(0.28f, 0.72f)
            state.copy(splitState = state.splitState.copy(splitRatio = nextRatio))
        }
    }

    fun swapSplitPanes() {
        _uiState.update { state ->
            val split = state.splitState
            if (!split.isEnabled) return@update state
            state.copy(
                splitState = split.copy(
                    leftTabId = split.rightTabId,
                    rightTabId = split.leftTabId,
                )
            )
        }
    }

    // --- Busca única de comandos ---

    fun openCommandSearch() {
        _uiState.update {
            it.copy(
                isCommandSearchOpen = true,
                isChromeCollapsed = false,
                commandQuery = "",
                commandFilter = CommandFilter.ALL,
                activeSheet = BrowserSheet.NONE,
            )
        }
    }

    fun closeCommandSearch() {
        _uiState.update {
            it.copy(
                isCommandSearchOpen = false,
                commandQuery = "",
            )
        }
    }

    fun updateCommandQuery(query: String) {
        _uiState.update { it.copy(commandQuery = query) }
    }

    fun updateCommandFilter(filter: CommandFilter) {
        _uiState.update { it.copy(commandFilter = filter) }
    }

    // --- Abas ---

    fun addTab(
        url: String = "",
        isPrivate: Boolean = false,
        select: Boolean = true,
        sessionId: String = _uiState.value.activeSessionId,
    ): String {
        val newTab = BrowserTab(
            sessionId = sessionId,
            url = url,
            title = if (url.isNotBlank()) UrlUtils.formatAddressLabel(url) else "",
            isPrivate = isPrivate,
            isDesktopMode = _uiState.value.settings.desktopModeDefault,
            isLoading = url.isNotBlank(),
            progress = if (url.isNotBlank()) 8 else 0,
        )
        _uiState.update { state ->
            val nextSplit = if (select && state.splitState.isEnabled) {
                if (state.splitState.focusedPane == ActiveSplitPane.RIGHT) {
                    state.splitState.copy(rightTabId = newTab.id)
                } else {
                    state.splitState.copy(leftTabId = newTab.id)
                }
            } else {
                state.splitState
            }
            state.copy(
                tabs = state.tabs + newTab,
                activeSessionId = if (select) sessionId else state.activeSessionId,
                activeTabId = if (select) newTab.id else state.activeTabId,
                splitState = nextSplit,
                appScreenMode = if (select) AppScreenMode.BROWSER else state.appScreenMode,
                isCommandSearchOpen = if (select) false else state.isCommandSearchOpen,
                isChromeCollapsed = if (select) false else state.isChromeCollapsed,
                pendingUrl = if (select && url.isNotBlank()) url else state.pendingUrl,
                pendingTargetTabId = if (select && url.isNotBlank()) newTab.id else state.pendingTargetTabId,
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
            val target = state.tabs.firstOrNull { it.id == tabId } ?: return@update state
            val nextSplit = if (state.splitState.isEnabled) {
                if (state.splitState.focusedPane == ActiveSplitPane.RIGHT) {
                    state.splitState.copy(rightTabId = tabId)
                } else {
                    state.splitState.copy(leftTabId = tabId)
                }
            } else {
                state.splitState
            }
            state.copy(
                activeSessionId = target.sessionId,
                activeTabId = tabId,
                splitState = nextSplit,
                appScreenMode = AppScreenMode.BROWSER,
                isCommandSearchOpen = false,
                isChromeCollapsed = false,
                activeSheet = BrowserSheet.NONE,
                findState = FindInPageState(),
            )
        }
    }

    fun duplicateTab(tabId: String) {
        val source = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        addTab(
            url = source.url,
            isPrivate = source.isPrivate,
            select = true,
            sessionId = source.sessionId,
        )
    }

    fun closeTab(tabId: String): String? {
        var removedId: String? = null
        _uiState.update { state ->
            val target = state.tabs.firstOrNull { it.id == tabId } ?: return@update state
            val sessionTabs = state.tabs.filter { it.sessionId == target.sessionId }
            removedId = tabId

            if (sessionTabs.size <= 1) {
                val replacement = BrowserTab(
                    sessionId = target.sessionId,
                    isDesktopMode = state.settings.desktopModeDefault,
                )
                val updated = state.tabs.map { if (it.id == tabId) replacement else it }
                return@update state.copy(
                    tabs = updated,
                    activeTabId = if (state.activeTabId == tabId) replacement.id else state.activeTabId,
                    splitState = state.splitState.copy(isEnabled = false),
                    findState = FindInPageState(),
                )
            }

            val index = sessionTabs.indexOfFirst { it.id == tabId }
            val remainingAll = state.tabs.filterNot { it.id == tabId }
            val remainingInSession = sessionTabs.filterNot { it.id == tabId }
            val nextActiveId = if (state.activeTabId == tabId) {
                remainingInSession[index.coerceAtMost(remainingInSession.lastIndex)].id
            } else {
                state.activeTabId
            }
            val nextSplit = if (state.splitState.isEnabled &&
                (state.splitState.leftTabId == tabId || state.splitState.rightTabId == tabId)
            ) {
                state.splitState.copy(isEnabled = false)
            } else {
                state.splitState
            }
            state.copy(
                tabs = remainingAll,
                activeTabId = nextActiveId,
                splitState = nextSplit,
                findState = if (state.activeTabId == tabId) FindInPageState() else state.findState,
            )
        }
        return removedId
    }

    fun closeAllTabsInActiveSession(): List<String> {
        val currentSessionId = _uiState.value.activeSessionId
        val removed = _uiState.value.tabs.filter { it.sessionId == currentSessionId }.map { it.id }
        val freshTab = BrowserTab(
            sessionId = currentSessionId,
            isDesktopMode = _uiState.value.settings.desktopModeDefault,
        )
        _uiState.update { state ->
            val keptOtherSessions = state.tabs.filterNot { it.sessionId == currentSessionId }
            state.copy(
                tabs = keptOtherSessions + freshTab,
                activeTabId = freshTab.id,
                splitState = state.splitState.copy(isEnabled = false),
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

    // --- Callbacks WebView ---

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
                (listOf(HistoryItem(url = url, title = cleanTitle)) + filtered).take(200)
            } else {
                state.history
            }
            updatedHistory = nextHistory

            state.copy(tabs = updatedTabs, history = nextHistory)
        }

        if (shouldSaveHistory) {
            storage.saveHistory(updatedHistory)
        }
        val currentState = _uiState.value
        val activePublic = currentState.activeTab
        if (!activePublic.isPrivate &&
            activePublic.id == tabId &&
            (url.startsWith("http", ignoreCase = true) || UrlUtils.isOfflineArchive(url))
        ) {
            val savedRecord = LastPageRecord(url = url, title = cleanTitle, scrollY = 0)
            _uiState.update { it.copy(lastPage = savedRecord) }
            storage.saveLastPage(savedRecord)
        }
        storage.saveOpenSession(currentState.activeSessionId, currentState.activeTabId, currentState.tabs)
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

    // --- Importar e exportar ---

    fun importFromZipBytes(zipBytes: ByteArray) {
        val parsed = BrowserDataImporter.parseZipBytes(zipBytes)
        applyImportedData(parsed)
    }

    fun importFromContent(rawContent: String, importPlainLinksAsHistory: Boolean = false) {
        val parsed = BrowserDataImporter.parse(rawContent, importPlainLinksAsHistory)
        applyImportedData(parsed)
    }

    private fun applyImportedData(parsed: ImportedBrowserData) {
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

    // --- Configurações e bloqueador ---

    fun toggleCurrentSiteAllowlist() {
        val host = UrlUtils.extractHost(_uiState.value.focusedTab.url)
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

    fun toggleShowBookmarksBar(enabled: Boolean) {
        updateSettings { it.copy(showBookmarksBar = enabled) }
    }

    fun toggleBookmarksBarAlwaysVisible(enabled: Boolean) {
        updateSettings { it.copy(bookmarksBarAlwaysVisible = enabled) }
    }

    fun toggleAutoHideBars(enabled: Boolean) {
        updateSettings { it.copy(autoHideBarsOnScroll = enabled) }
        if (!enabled) {
            setChromeCollapsed(false)
        }
    }

    fun toggleShowBottomBar(enabled: Boolean) {
        updateSettings { it.copy(showBottomBar = enabled) }
    }

    fun setChromeCollapsed(collapsed: Boolean) {
        _uiState.update { state ->
            val shouldCollapse = collapsed &&
                state.settings.autoHideBarsOnScroll &&
                state.appScreenMode == AppScreenMode.BROWSER &&
                !state.focusedTab.isHomePage &&
                !state.splitState.isEnabled &&
                !state.findState.isVisible &&
                !state.isCommandSearchOpen
            if (state.isChromeCollapsed == shouldCollapse) state
            else state.copy(isChromeCollapsed = shouldCollapse)
        }
    }

    fun toggleDesktopModeForActiveTab() {
        val focused = _uiState.value.focusedTab
        val next = !focused.isDesktopMode
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == focused.id) tab.copy(isDesktopMode = next) else tab
                }
            )
        }
        dispatchAction(BrowserAction.ToggleDesktopMode(next))
    }

    fun toggleBookmarkForCurrentTab(addedMessage: String, removedMessage: String) {
        val tab = _uiState.value.focusedTab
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

    // --- Downloads e páginas off-line ---

    fun registerDownload(record: DownloadRecord) {
        var saved: List<DownloadRecord> = emptyList()
        _uiState.update { state ->
            saved = (listOf(record) + state.downloads).take(100)
            state.copy(downloads = saved)
        }
        storage.saveDownloads(saved)
    }

    fun updateDownloads(updated: List<DownloadRecord>) {
        if (updated == _uiState.value.downloads) return
        _uiState.update { it.copy(downloads = updated) }
        storage.saveDownloads(updated)
    }

    fun removeDownload(recordId: String): Long? {
        var systemIdToRemove: Long? = null
        var saved: List<DownloadRecord> = emptyList()
        _uiState.update { state ->
            val target = state.downloads.firstOrNull { it.id == recordId }
            systemIdToRemove = target?.systemDownloadId?.takeIf { it >= 0L }
            saved = state.downloads.filterNot { it.id == recordId }
            state.copy(downloads = saved)
        }
        storage.saveDownloads(saved)
        return systemIdToRemove
    }

    fun clearCompletedDownloads() {
        var saved: List<DownloadRecord> = emptyList()
        _uiState.update { state ->
            saved = state.downloads.filter { it.status.isActive }
            state.copy(downloads = saved)
        }
        storage.saveDownloads(saved)
    }

    fun registerOfflinePage(record: OfflinePageRecord) {
        var saved: List<OfflinePageRecord> = emptyList()
        _uiState.update { state ->
            val deduped = state.offlinePages.filterNot { it.url == record.url && record.url.isNotBlank() }
            saved = (listOf(record) + deduped).take(100)
            state.copy(offlinePages = saved)
        }
        storage.saveOfflinePages(saved)
    }

    fun removeOfflinePage(recordId: String): String? {
        var pathToDelete: String? = null
        var saved: List<OfflinePageRecord> = emptyList()
        _uiState.update { state ->
            val target = state.offlinePages.firstOrNull { it.id == recordId }
            pathToDelete = target?.filePath
            saved = state.offlinePages.filterNot { it.id == recordId }
            state.copy(offlinePages = saved)
        }
        storage.saveOfflinePages(saved)
        return pathToDelete
    }

    fun openOfflinePage(record: OfflinePageRecord, inNewTab: Boolean = true) {
        val archiveUrl = "file://${record.filePath}"
        if (inNewTab) {
            addTab(url = archiveUrl, select = true)
        } else {
            navigateToUrl(archiveUrl)
        }
    }

    // --- Vídeos detectados na página ---

    fun clearDetectedVideos(tabId: String) {
        _uiState.update { state ->
            if (!state.detectedVideos.containsKey(tabId)) state
            else state.copy(detectedVideos = state.detectedVideos - tabId)
        }
    }

    fun addDetectedVideo(tabId: String, video: DetectedVideo) {
        _uiState.update { state ->
            val current = state.detectedVideos[tabId].orEmpty()
            if (current.any { it.url == video.url }) return@update state
            state.copy(
                detectedVideos = state.detectedVideos + (tabId to (current + video).take(25))
            )
        }
    }

    fun mergeScannedVideos(tabId: String, scanned: List<DetectedVideo>) {
        if (scanned.isEmpty()) return
        _uiState.update { state ->
            val current = state.detectedVideos[tabId].orEmpty()
            val merged = LinkedHashMap<String, DetectedVideo>()
            scanned.forEach { merged[it.url] = it }
            current.forEach { existing -> merged.putIfAbsent(existing.url, existing) }
            state.copy(
                detectedVideos = state.detectedVideos + (tabId to merged.values.toList().take(25))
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
                isChromeCollapsed = false,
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

    fun toggleRestoreLastSession(enabled: Boolean) {
        updateSettings { it.copy(restoreLastSession = enabled) }
    }

    fun persistCurrentSession(activeScrollY: Int = 0) {
        val state = _uiState.value
        storage.saveOpenSession(state.activeSessionId, state.activeTabId, state.tabs)
        val tab = state.focusedTab
        if (!tab.isPrivate &&
            (tab.url.startsWith("http", ignoreCase = true) || UrlUtils.isOfflineArchive(tab.url))
        ) {
            val record = LastPageRecord(
                url = tab.url,
                title = tab.title.ifBlank { UrlUtils.formatAddressLabel(tab.url) },
                scrollY = activeScrollY.coerceAtLeast(0),
                savedAt = System.currentTimeMillis(),
            )
            storage.saveLastPage(record)
            _uiState.update { it.copy(lastPage = record) }
        }
    }

    fun dismissLastPage() {
        storage.saveLastPage(null)
        _uiState.update { it.copy(lastPage = null) }
    }

    fun consumePendingRestoreScroll() {
        _uiState.update { it.copy(pendingRestoreScroll = null) }
    }

    fun continueLastPage(record: LastPageRecord) {
        val targetTabId = _uiState.value.focusedTab.id
        navigateToUrl(record.url, targetTabId)
        if (record.scrollY > 0) {
            _uiState.update { it.copy(pendingRestoreScroll = targetTabId to record.scrollY) }
        }
    }

    override fun onCleared() {
        persistCurrentSession(0)
        storage.saveSettings(settingsSnapshot)
        super.onCleared()
    }
}
