package com.example.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class BrowserStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): BrowserSettings {
        val allowedSet = prefs.getStringSet(KEY_ALLOWED_HOSTS, emptySet())?.toSet() ?: emptySet()
        return BrowserSettings(
            adBlockEnabled = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true),
            cosmeticFilterEnabled = prefs.getBoolean(KEY_COSMETIC_FILTER, true),
            popupBlockerEnabled = prefs.getBoolean(KEY_POPUP_BLOCKER, true),
            javaScriptEnabled = prefs.getBoolean(KEY_JS_ENABLED, true),
            desktopModeDefault = prefs.getBoolean(KEY_DESKTOP_DEFAULT, false),
            showBookmarksBar = prefs.getBoolean(KEY_SHOW_BOOKMARKS_BAR, true),
            bookmarksBarAlwaysVisible = prefs.getBoolean(KEY_BOOKMARKS_BAR_ALWAYS, false),
            autoHideBarsOnScroll = prefs.getBoolean(KEY_AUTO_HIDE_BARS, true),
            showBottomBar = prefs.getBoolean(KEY_SHOW_BOTTOM_BAR, true),
            restoreLastSession = prefs.getBoolean(KEY_RESTORE_LAST_SESSION, true),
            searchEngine = SearchEngine.fromId(prefs.getString(KEY_SEARCH_ENGINE, null)),
            themeMode = ThemeMode.fromId(prefs.getString(KEY_THEME_MODE, null)),
            allowedHosts = allowedSet,
            totalBlockedAllTime = prefs.getLong(KEY_TOTAL_BLOCKED, 0L),
        )
    }

    fun saveSettings(settings: BrowserSettings) {
        prefs.edit()
            .putBoolean(KEY_ADBLOCK_ENABLED, settings.adBlockEnabled)
            .putBoolean(KEY_COSMETIC_FILTER, settings.cosmeticFilterEnabled)
            .putBoolean(KEY_POPUP_BLOCKER, settings.popupBlockerEnabled)
            .putBoolean(KEY_JS_ENABLED, settings.javaScriptEnabled)
            .putBoolean(KEY_DESKTOP_DEFAULT, settings.desktopModeDefault)
            .putBoolean(KEY_SHOW_BOOKMARKS_BAR, settings.showBookmarksBar)
            .putBoolean(KEY_BOOKMARKS_BAR_ALWAYS, settings.bookmarksBarAlwaysVisible)
            .putBoolean(KEY_AUTO_HIDE_BARS, settings.autoHideBarsOnScroll)
            .putBoolean(KEY_SHOW_BOTTOM_BAR, settings.showBottomBar)
            .putBoolean(KEY_RESTORE_LAST_SESSION, settings.restoreLastSession)
            .putString(KEY_SEARCH_ENGINE, settings.searchEngine.id)
            .putString(KEY_THEME_MODE, settings.themeMode.id)
            .putStringSet(KEY_ALLOWED_HOSTS, settings.allowedHosts)
            .putLong(KEY_TOTAL_BLOCKED, settings.totalBlockedAllTime)
            .apply()
    }

    fun loadSessions(): List<BrowserSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return DefaultSessions.list
        return try {
            val array = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(
                            BrowserSession(
                                id = id,
                                name = name,
                                category = SessionCategory.fromId(obj.optString("category")),
                                colorHex = obj.optLong("colorHex", 0xFF7AF527L),
                            )
                        )
                    }
                }
            }
            parsed.ifEmpty { DefaultSessions.list }
        } catch (_: Exception) {
            DefaultSessions.list
        }
    }

    fun saveSessions(sessions: List<BrowserSession>) {
        val array = JSONArray()
        sessions.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("category", s.category.id)
                    .put("colorHex", s.colorHex)
            )
        }
        prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
    }

    fun loadBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(
                            BookmarkItem(
                                url = url,
                                title = obj.optString("title").ifBlank { url },
                                addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("addedAt", item.addedAt)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, array.toString()).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(
                            HistoryItem(
                                url = url,
                                title = obj.optString("title").ifBlank { url },
                                visitedAt = obj.optLong("visitedAt", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(items: List<HistoryItem>) {
        val array = JSONArray()
        items.take(MAX_HISTORY_ITEMS).forEach { item ->
            array.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("visitedAt", item.visitedAt)
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun loadDownloads(): List<DownloadRecord> {
        val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val fileName = obj.optString("fileName")
                    val url = obj.optString("url")
                    if (id.isNotBlank() && fileName.isNotBlank()) {
                        add(
                            DownloadRecord(
                                id = id,
                                systemDownloadId = obj.optLong("systemDownloadId", -1L),
                                fileName = fileName,
                                url = url,
                                mimeType = obj.optString("mimeType"),
                                bytesDownloaded = obj.optLong("bytesDownloaded", 0L),
                                totalBytes = obj.optLong("totalBytes", -1L),
                                status = DownloadStatus.fromId(obj.optString("status")),
                                localUri = obj.optString("localUri"),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDownloads(items: List<DownloadRecord>) {
        val array = JSONArray()
        items.take(MAX_DOWNLOAD_ITEMS).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("systemDownloadId", item.systemDownloadId)
                    .put("fileName", item.fileName)
                    .put("url", item.url)
                    .put("mimeType", item.mimeType)
                    .put("bytesDownloaded", item.bytesDownloaded)
                    .put("totalBytes", item.totalBytes)
                    .put("status", item.status.id)
                    .put("localUri", item.localUri)
                    .put("createdAt", item.createdAt)
            )
        }
        prefs.edit().putString(KEY_DOWNLOADS, array.toString()).apply()
    }

    fun loadOfflinePages(): List<OfflinePageRecord> {
        val raw = prefs.getString(KEY_OFFLINE_PAGES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val filePath = obj.optString("filePath")
                    if (id.isNotBlank() && filePath.isNotBlank()) {
                        add(
                            OfflinePageRecord(
                                id = id,
                                title = obj.optString("title").ifBlank { "Página off-line" },
                                url = obj.optString("url"),
                                filePath = filePath,
                                sizeBytes = obj.optLong("sizeBytes", 0L),
                                savedAt = obj.optLong("savedAt", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveOfflinePages(items: List<OfflinePageRecord>) {
        val array = JSONArray()
        items.take(MAX_OFFLINE_ITEMS).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("filePath", item.filePath)
                    .put("sizeBytes", item.sizeBytes)
                    .put("savedAt", item.savedAt)
            )
        }
        prefs.edit().putString(KEY_OFFLINE_PAGES, array.toString()).apply()
    }

    fun saveOpenSession(
        activeSessionId: String,
        activeTabId: String,
        tabs: List<BrowserTab>,
    ) {
        val publicTabs = tabs.filterNot { it.isPrivate }
        val array = JSONArray()
        publicTabs.forEach { tab ->
            array.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("sessionId", tab.sessionId)
                    .put("url", tab.url)
                    .put("title", tab.title)
                    .put("isDesktopMode", tab.isDesktopMode)
            )
        }
        val safeActiveTabId = publicTabs.firstOrNull { it.id == activeTabId }?.id
            ?: publicTabs.firstOrNull()?.id.orEmpty()
        prefs.edit()
            .putString(KEY_SAVED_OPEN_TABS, array.toString())
            .putString(KEY_SAVED_ACTIVE_SESSION, activeSessionId)
            .putString(KEY_SAVED_ACTIVE_TAB, safeActiveTabId)
            .apply()
    }

    fun loadOpenSession(): SavedSessionSnapshot? {
        val raw = prefs.getString(KEY_SAVED_OPEN_TABS, null) ?: return null
        return try {
            val array = JSONArray(raw)
            val tabs = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val sessionId = obj.optString("sessionId")
                    if (id.isNotBlank() && sessionId.isNotBlank()) {
                        add(
                            BrowserTab(
                                id = id,
                                sessionId = sessionId,
                                url = obj.optString("url"),
                                title = obj.optString("title"),
                                isDesktopMode = obj.optBoolean("isDesktopMode", false),
                            )
                        )
                    }
                }
            }
            if (tabs.isEmpty()) return null
            val activeSessionId = prefs.getString(KEY_SAVED_ACTIVE_SESSION, null)
                ?.takeIf { it.isNotBlank() } ?: tabs.first().sessionId
            val activeTabId = prefs.getString(KEY_SAVED_ACTIVE_TAB, null)
                ?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.first().id
            SavedSessionSnapshot(
                activeSessionId = activeSessionId,
                activeTabId = activeTabId,
                tabs = tabs,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveLastPage(record: LastPageRecord?) {
        if (record == null || record.url.isBlank()) {
            prefs.edit().remove(KEY_LAST_PAGE).apply()
            return
        }
        val obj = JSONObject()
            .put("url", record.url)
            .put("title", record.title)
            .put("scrollY", record.scrollY.coerceAtLeast(0))
            .put("savedAt", record.savedAt)
        prefs.edit().putString(KEY_LAST_PAGE, obj.toString()).apply()
    }

    fun loadLastPage(): LastPageRecord? {
        val raw = prefs.getString(KEY_LAST_PAGE, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val url = obj.optString("url")
            if (url.isBlank()) return null
            LastPageRecord(
                url = url,
                title = obj.optString("title").ifBlank { UrlUtils.formatAddressLabel(url) },
                scrollY = obj.optInt("scrollY", 0).coerceAtLeast(0),
                savedAt = obj.optLong("savedAt", System.currentTimeMillis()),
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "papersurf_prefs"
        private const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
        private const val KEY_COSMETIC_FILTER = "cosmetic_filter"
        private const val KEY_POPUP_BLOCKER = "popup_blocker"
        private const val KEY_JS_ENABLED = "js_enabled"
        private const val KEY_DESKTOP_DEFAULT = "desktop_default"
        private const val KEY_SHOW_BOOKMARKS_BAR = "show_bookmarks_bar"
        private const val KEY_BOOKMARKS_BAR_ALWAYS = "bookmarks_bar_always_visible"
        private const val KEY_AUTO_HIDE_BARS = "auto_hide_bars_on_scroll"
        private const val KEY_SHOW_BOTTOM_BAR = "show_bottom_bar"
        private const val KEY_RESTORE_LAST_SESSION = "restore_last_session"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ALLOWED_HOSTS = "allowed_hosts"
        private const val KEY_TOTAL_BLOCKED = "total_blocked"
        private const val KEY_SESSIONS = "sessions"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_HISTORY = "history"
        private const val KEY_DOWNLOADS = "downloads"
        private const val KEY_OFFLINE_PAGES = "offline_pages"
        private const val KEY_SAVED_OPEN_TABS = "saved_open_tabs"
        private const val KEY_SAVED_ACTIVE_SESSION = "saved_active_session"
        private const val KEY_SAVED_ACTIVE_TAB = "saved_active_tab"
        private const val KEY_LAST_PAGE = "last_page"
        private const val MAX_HISTORY_ITEMS = 200
        private const val MAX_DOWNLOAD_ITEMS = 100
        private const val MAX_OFFLINE_ITEMS = 100
    }
}
