package com.example.browser

import java.util.UUID

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val searchUrlTemplate: String,
) {
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s&hl=pt-BR"),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s&kl=br-pt"),
    BRAVE("brave", "Brave", "https://search.brave.com/search?q=%s&lang=pt");

    companion object {
        fun fromId(id: String?): SearchEngine =
            entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

enum class ThemeMode(val id: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class SessionCategory(val id: String) {
    STUDY("study"),
    WORK("work"),
    LEISURE("leisure"),
    CUSTOM("custom");

    companion object {
        fun fromId(id: String?): SessionCategory =
            entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

enum class BrowserSheet {
    NONE,
    ADBLOCK,
    TABS,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    VIDEOS,
    IMPORT_DATA,
    SETTINGS,
    NEW_SESSION,
}

enum class AppScreenMode {
    BROWSER,
    SESSIONS,
}

enum class CommandFilter {
    ALL,
    TABS,
    BOOKMARKS,
    HISTORY,
}

enum class ActiveSplitPane {
    LEFT,
    RIGHT,
}

data class BrowserSession(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: SessionCategory = SessionCategory.CUSTOM,
    val colorHex: Long = 0xFF7AF527L,
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String = DEFAULT_SESSION_WORK_ID,
    val url: String = "",
    val title: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isPrivate: Boolean = false,
    val isDesktopMode: Boolean = false,
    val blockedCount: Int = 0,
    val blockedDomains: List<String> = emptyList(),
) {
    val isHomePage: Boolean get() = url.isBlank()
}

data class BookmarkItem(
    val url: String,
    val title: String,
    val addedAt: Long = System.currentTimeMillis(),
)

data class HistoryItem(
    val url: String,
    val title: String,
    val visitedAt: Long = System.currentTimeMillis(),
)

enum class DownloadStatus(val id: String) {
    PENDING("pending"),
    RUNNING("running"),
    PAUSED("paused"),
    SUCCESS("success"),
    FAILED("failed");

    val isActive: Boolean get() = this == PENDING || this == RUNNING || this == PAUSED

    companion object {
        fun fromId(id: String?): DownloadStatus =
            entries.firstOrNull { it.id == id } ?: PENDING
    }
}

data class DownloadRecord(
    val id: String = UUID.randomUUID().toString(),
    val systemDownloadId: Long = -1L,
    val fileName: String,
    val url: String,
    val mimeType: String = "",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val localUri: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class OfflinePageRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val savedAt: Long = System.currentTimeMillis(),
)

data class LastPageRecord(
    val url: String,
    val title: String,
    val scrollY: Int = 0,
    val savedAt: Long = System.currentTimeMillis(),
)

data class SavedSessionSnapshot(
    val activeSessionId: String,
    val activeTabId: String,
    val tabs: List<BrowserTab>,
)

data class DetectedVideo(
    val url: String,
    val title: String = "",
    val formatLabel: String = "MP4",
    val resolution: String = "",
    val durationSec: Int = 0,
    val isStreamOnly: Boolean = false,
)

data class QuickShortcut(
    val label: String,
    val url: String,
    val shortCode: String,
    val badgeColorHex: Long = 0xFF2EDB4AL,
)

data class SplitScreenState(
    val isEnabled: Boolean = false,
    val leftTabId: String? = null,
    val rightTabId: String? = null,
    val focusedPane: ActiveSplitPane = ActiveSplitPane.LEFT,
    val splitRatio: Float = 0.5f,
)

data class BrowserSettings(
    val adBlockEnabled: Boolean = true,
    val cosmeticFilterEnabled: Boolean = true,
    val popupBlockerEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val showBookmarksBar: Boolean = true,
    val bookmarksBarAlwaysVisible: Boolean = false,
    val autoHideBarsOnScroll: Boolean = true,
    val showBottomBar: Boolean = true,
    val restoreLastSession: Boolean = true,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val allowedHosts: Set<String> = emptySet(),
    val totalBlockedAllTime: Long = 0L,
)

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeMatchIndex: Int = 0,
    val totalMatches: Int = 0,
)

data class BrowserUiState(
    val sessions: List<BrowserSession> = DefaultSessions.list,
    val activeSessionId: String = DEFAULT_SESSION_WORK_ID,
    val tabs: List<BrowserTab> = DefaultSessions.seedTabs(),
    val activeTabId: String = "",
    val appScreenMode: AppScreenMode = AppScreenMode.BROWSER,
    val splitState: SplitScreenState = SplitScreenState(),
    val isCommandSearchOpen: Boolean = false,
    val isChromeCollapsed: Boolean = false,
    val commandQuery: String = "",
    val commandFilter: CommandFilter = CommandFilter.ALL,
    val settings: BrowserSettings = BrowserSettings(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val downloads: List<DownloadRecord> = emptyList(),
    val offlinePages: List<OfflinePageRecord> = emptyList(),
    val detectedVideos: Map<String, List<DetectedVideo>> = emptyMap(),
    val lastPage: LastPageRecord? = null,
    val pendingRestoreScroll: Pair<String, Int>? = null,
    val activeSheet: BrowserSheet = BrowserSheet.NONE,
    val findState: FindInPageState = FindInPageState(),
    val lastImportSummary: String? = null,
    val navigationRequestId: Long = 0L,
    val pendingUrl: String? = null,
    val pendingTargetTabId: String? = null,
    val pendingAction: BrowserAction? = null,
    val pendingActionId: Long = 0L,
    val statusMessage: String? = null,
    val statusMessageId: Long = 0L,
) {
    val activeSession: BrowserSession
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.first()

    val sessionTabs: List<BrowserTab>
        get() = tabs.filter { it.sessionId == activeSessionId }.ifEmpty {
            listOf(tabs.firstOrNull() ?: BrowserTab(sessionId = activeSessionId))
        }

    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: sessionTabs.first()

    val leftSplitTab: BrowserTab
        get() = splitState.leftTabId?.let { id -> tabs.firstOrNull { it.id == id } } ?: activeTab

    val rightSplitTab: BrowserTab?
        get() = splitState.rightTabId?.let { id -> tabs.firstOrNull { it.id == id } }

    val focusedTab: BrowserTab
        get() = if (splitState.isEnabled) {
            if (splitState.focusedPane == ActiveSplitPane.RIGHT && rightSplitTab != null) {
                rightSplitTab!!
            } else {
                leftSplitTab
            }
        } else {
            activeTab
        }
}

sealed interface BrowserAction {
    data object Back : BrowserAction
    data object Forward : BrowserAction
    data object Reload : BrowserAction
    data object Stop : BrowserAction
    data class Find(val query: String) : BrowserAction
    data class FindNext(val forward: Boolean) : BrowserAction
    data object ClearFind : BrowserAction
    data class ToggleDesktopMode(val enabled: Boolean) : BrowserAction
    data class SetJavaScript(val enabled: Boolean) : BrowserAction
}

const val DEFAULT_SESSION_STUDY_ID = "session_estudo"
const val DEFAULT_SESSION_WORK_ID = "session_trabalho"
const val DEFAULT_SESSION_LEISURE_ID = "session_lazer"

object DefaultSessions {
    val list = listOf(
        BrowserSession(
            id = DEFAULT_SESSION_STUDY_ID,
            name = "Estudo",
            category = SessionCategory.STUDY,
            colorHex = 0xFF7AF527L,
        ),
        BrowserSession(
            id = DEFAULT_SESSION_WORK_ID,
            name = "Trabalho",
            category = SessionCategory.WORK,
            colorHex = 0xFF2CA8FFL,
        ),
        BrowserSession(
            id = DEFAULT_SESSION_LEISURE_ID,
            name = "Lazer",
            category = SessionCategory.LEISURE,
            colorHex = 0xFF9E6BFFL,
        ),
    )

    fun seedTabs(): List<BrowserTab> = listOf(
        BrowserTab(
            id = "tab_estudo_youtube",
            sessionId = DEFAULT_SESSION_STUDY_ID,
            url = "https://m.youtube.com",
            title = "YouTube",
        ),
        BrowserTab(
            id = "tab_estudo_wiki",
            sessionId = DEFAULT_SESSION_STUDY_ID,
            url = "https://pt.wikipedia.org",
            title = "Wikipédia",
        ),
        BrowserTab(
            id = "tab_trabalho_google",
            sessionId = DEFAULT_SESSION_WORK_ID,
            url = "https://www.google.com/?hl=pt-BR",
            title = "Google",
        ),
        BrowserTab(
            id = "tab_trabalho_github",
            sessionId = DEFAULT_SESSION_WORK_ID,
            url = "https://github.com",
            title = "GitHub",
        ),
        BrowserTab(
            id = "tab_trabalho_g1",
            sessionId = DEFAULT_SESSION_WORK_ID,
            url = "https://g1.globo.com",
            title = "G1 Notícias",
        ),
        BrowserTab(
            id = "tab_lazer_reddit",
            sessionId = DEFAULT_SESSION_LEISURE_ID,
            url = "https://www.reddit.com",
            title = "Reddit",
        ),
        BrowserTab(
            id = "tab_lazer_youtube",
            sessionId = DEFAULT_SESSION_LEISURE_ID,
            url = "https://m.youtube.com",
            title = "YouTube",
        ),
    )
}

object DefaultShortcuts {
    val list = listOf(
        QuickShortcut("Google", "https://www.google.com/?hl=pt-BR", "G", 0xFF7AF527L),
        QuickShortcut("YouTube", "https://m.youtube.com", "YT", 0xFFFF3333L),
        QuickShortcut("GitHub", "https://github.com", "GH", 0xFF708090L),
        QuickShortcut("Wikipédia", "https://pt.wikipedia.org", "W", 0xFFDADCDAL),
        QuickShortcut("G1 Notícias", "https://g1.globo.com", "G1", 0xFFDD2C2CL),
        QuickShortcut("DuckDuckGo", "https://duckduckgo.com/?kl=br-pt", "DD", 0xFFFF7A30L),
    )
}
