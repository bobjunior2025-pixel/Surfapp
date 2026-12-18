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
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class BrowserSheet {
    NONE,
    ADBLOCK,
    TABS,
    BOOKMARKS,
    HISTORY,
    IMPORT_DATA,
    SETTINGS,
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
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

data class QuickShortcut(
    val label: String,
    val url: String,
    val shortCode: String,
)

data class BrowserSettings(
    val adBlockEnabled: Boolean = true,
    val cosmeticFilterEnabled: Boolean = true,
    val popupBlockerEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val settings: BrowserSettings = BrowserSettings(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val activeSheet: BrowserSheet = BrowserSheet.NONE,
    val findState: FindInPageState = FindInPageState(),
    val lastImportSummary: String? = null,
    val navigationRequestId: Long = 0L,
    val pendingUrl: String? = null,
    val pendingAction: BrowserAction? = null,
    val pendingActionId: Long = 0L,
    val statusMessage: String? = null,
    val statusMessageId: Long = 0L,
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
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

object DefaultShortcuts {
    val list = listOf(
        QuickShortcut("Google", "https://www.google.com/?hl=pt-BR", "G"),
        QuickShortcut("Wikipédia", "https://pt.wikipedia.org", "W"),
        QuickShortcut("YouTube", "https://m.youtube.com", "YT"),
        QuickShortcut("G1 Notícias", "https://g1.globo.com", "G1"),
        QuickShortcut("GitHub", "https://github.com", "GH"),
        QuickShortcut("DuckDuckGo", "https://duckduckgo.com/?kl=br-pt", "DD"),
    )
}
