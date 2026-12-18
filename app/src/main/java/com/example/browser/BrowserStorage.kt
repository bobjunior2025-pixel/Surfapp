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
            .putString(KEY_SEARCH_ENGINE, settings.searchEngine.id)
            .putString(KEY_THEME_MODE, settings.themeMode.id)
            .putStringSet(KEY_ALLOWED_HOSTS, settings.allowedHosts)
            .putLong(KEY_TOTAL_BLOCKED, settings.totalBlockedAllTime)
            .apply()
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

    companion object {
        private const val PREFS_NAME = "papersurf_prefs"
        private const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
        private const val KEY_COSMETIC_FILTER = "cosmetic_filter"
        private const val KEY_POPUP_BLOCKER = "popup_blocker"
        private const val KEY_JS_ENABLED = "js_enabled"
        private const val KEY_DESKTOP_DEFAULT = "desktop_default"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ALLOWED_HOSTS = "allowed_hosts"
        private const val KEY_TOTAL_BLOCKED = "total_blocked"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_HISTORY = "history"
        private const val MAX_HISTORY_ITEMS = 120
    }
}
