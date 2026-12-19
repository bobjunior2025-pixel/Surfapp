package com.example.browser

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

data class ImportedBrowserData(
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val sourceFormat: String = "Desconhecido",
) {
    val totalCount: Int get() = bookmarks.size + history.size
}

object BrowserDataImporter {

    private val anchorTagRegex = Regex(
        pattern = "<a\\b[^>]*?href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val addDateRegex = Regex(
        pattern = "add_date\\s*=\\s*[\"']?(\\d+)[\"']?",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val stripTagsRegex = Regex("<[^>]+>")
    private val plainUrlRegex = Regex("https?://[^\\s<>\"']+")

    /**
     * Parses a Google Takeout / Chrome / Firefox exported ZIP archive, extracting any
     * HTML/JSON/CSV bookmark and history files automatically.
     */
    fun parseZipBytes(zipBytes: ByteArray): ImportedBrowserData {
        val bookmarks = linkedMapOf<String, BookmarkItem>()
        val history = linkedMapOf<String, HistoryItem>()
        var matchedFiles = 0

        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val lowerName = entry.name.lowercase()
                    val isSupported = !entry.isDirectory && (
                        lowerName.endsWith(".html") ||
                            lowerName.endsWith(".htm") ||
                            lowerName.endsWith(".json") ||
                            lowerName.endsWith(".csv")
                        ) && (
                        lowerName.contains("bookmark") ||
                            lowerName.contains("favorit") ||
                            lowerName.contains("history") ||
                            lowerName.contains("historic") ||
                            lowerName.contains("chrome") ||
                            lowerName.endsWith(".html")
                        )

                    if (isSupported) {
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var read = zis.read(chunk)
                        var totalRead = 0
                        val maxEntryBytes = 8 * 1024 * 1024 // 8 MB safety limit per entry
                        while (read > 0 && totalRead < maxEntryBytes) {
                            buffer.write(chunk, 0, read)
                            totalRead += read
                            read = zis.read(chunk)
                        }
                        val text = buffer.toString("UTF-8")
                        val isHistoryFile = lowerName.contains("history") || lowerName.contains("historic")
                        val parsed = parse(text, importPlainLinksAsHistory = isHistoryFile)
                        if (parsed.totalCount > 0) {
                            matchedFiles++
                            parsed.bookmarks.forEach { bookmarks.putIfAbsent(it.url, it) }
                            parsed.history.forEach { history.putIfAbsent(it.url, it) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return ImportedBrowserData()
        }

        return ImportedBrowserData(
            bookmarks = bookmarks.values.toList(),
            history = history.values.toList(),
            sourceFormat = if (matchedFiles > 0) "Google Takeout / ZIP ($matchedFiles arq.)" else "ZIP",
        )
    }

    fun parse(rawContent: String, importPlainLinksAsHistory: Boolean = false): ImportedBrowserData {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return ImportedBrowserData()

        // 1. JSON (PaperSurf backup, Chrome Bookmarks JSON tree, or generic JSON array)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val fromJson = parseJson(trimmed)
            if (fromJson.totalCount > 0) return fromJson
        }

        // 2. Netscape HTML Bookmarks (Chrome, Firefox, Edge, Brave, Opera, Safari)
        if (trimmed.contains("<a ", ignoreCase = true) ||
            trimmed.contains("NETSCAPE-BOOKMARK", ignoreCase = true)
        ) {
            val fromHtml = parseNetscapeHtml(trimmed)
            if (fromHtml.totalCount > 0) return fromHtml
        }

        // 3. CSV export (only safe URL/title fields — ignores password fields)
        if (trimmed.contains(",") && trimmed.lineSequence().count() >= 1) {
            val fromCsv = parseCsv(trimmed, importPlainLinksAsHistory)
            if (fromCsv.totalCount > 0) return fromCsv
        }

        // 4. Plain text containing URLs
        return parsePlainLinks(trimmed, importPlainLinksAsHistory)
    }

    private fun parseNetscapeHtml(html: String): ImportedBrowserData {
        val bookmarks = linkedMapOf<String, BookmarkItem>()
        anchorTagRegex.findAll(html).forEach { match ->
            val rawTag = match.value
            val url = decodeHtmlEntities(match.groupValues[1].trim())
            if (!isImportableUrl(url)) return@forEach

            val rawTitle = match.groupValues[2]
                .replace(stripTagsRegex, "")
                .trim()
            val title = decodeHtmlEntities(rawTitle).ifBlank { UrlUtils.formatAddressLabel(url) }

            val addedAtSeconds = addDateRegex.find(rawTag)?.groupValues?.getOrNull(1)?.toLongOrNull()
            val addedAtMillis = if (addedAtSeconds != null && addedAtSeconds > 0L) {
                if (addedAtSeconds > 1_000_000_000_000L) addedAtSeconds else addedAtSeconds * 1000L
            } else {
                System.currentTimeMillis()
            }

            bookmarks.putIfAbsent(
                url,
                BookmarkItem(url = url, title = title, addedAt = addedAtMillis),
            )
        }
        return ImportedBrowserData(
            bookmarks = bookmarks.values.toList(),
            sourceFormat = "HTML (Favoritos)",
        )
    }

    private fun parseJson(jsonText: String): ImportedBrowserData {
        val bookmarks = linkedMapOf<String, BookmarkItem>()
        val history = linkedMapOf<String, HistoryItem>()

        try {
            if (jsonText.startsWith("[")) {
                val arr = JSONArray(jsonText)
                extractItemsFromJsonArray(arr, bookmarks)
                return ImportedBrowserData(
                    bookmarks = bookmarks.values.toList(),
                    sourceFormat = "JSON",
                )
            }

            val root = JSONObject(jsonText)

            // PaperSurf / generic backup format
            root.optJSONArray("bookmarks")?.let { arr ->
                extractItemsFromJsonArray(arr, bookmarks)
            }
            root.optJSONArray("favoritos")?.let { arr ->
                extractItemsFromJsonArray(arr, bookmarks)
            }
            root.optJSONArray("history")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (!isImportableUrl(url)) continue
                    val title = obj.optString("title").trim().ifBlank { UrlUtils.formatAddressLabel(url) }
                    val visitedAt = obj.optLong("visitedAt", System.currentTimeMillis())
                    history.putIfAbsent(url, HistoryItem(url = url, title = title, visitedAt = visitedAt))
                }
            }
            root.optJSONArray("historico")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (!isImportableUrl(url)) continue
                    val title = obj.optString("title").trim().ifBlank { UrlUtils.formatAddressLabel(url) }
                    val visitedAt = obj.optLong("visitedAt", System.currentTimeMillis())
                    history.putIfAbsent(url, HistoryItem(url = url, title = title, visitedAt = visitedAt))
                }
            }

            // Desktop Chrome / Brave / Edge Bookmarks JSON tree
            root.optJSONObject("roots")?.let { roots ->
                val keys = roots.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val node = roots.optJSONObject(key) ?: continue
                    walkChromeBookmarkNode(node, bookmarks)
                }
            }

            // Firefox JSON backup tree ("children")
            if (root.has("children")) {
                walkChromeBookmarkNode(root, bookmarks)
            }
        } catch (_: Exception) {
            return ImportedBrowserData()
        }

        return ImportedBrowserData(
            bookmarks = bookmarks.values.toList(),
            history = history.values.toList(),
            sourceFormat = "JSON",
        )
    }

    private fun extractItemsFromJsonArray(
        array: JSONArray,
        out: MutableMap<String, BookmarkItem>,
    ) {
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("url").ifBlank { obj.optString("href") }.trim()
            if (!isImportableUrl(url)) continue
            val title = obj.optString("title")
                .ifBlank { obj.optString("name") }
                .trim()
                .ifBlank { UrlUtils.formatAddressLabel(url) }
            val addedAt = obj.optLong("addedAt", System.currentTimeMillis())
            out.putIfAbsent(url, BookmarkItem(url = url, title = title, addedAt = addedAt))
        }
    }

    private fun walkChromeBookmarkNode(
        node: JSONObject,
        out: MutableMap<String, BookmarkItem>,
    ) {
        val type = node.optString("type")
        val url = node.optString("url").ifBlank { node.optString("uri") }.trim()
        if (url.isNotEmpty() && isImportableUrl(url) && (type.isEmpty() || type == "url" || type == "text/x-moz-place")) {
            val title = node.optString("name")
                .ifBlank { node.optString("title") }
                .trim()
                .ifBlank { UrlUtils.formatAddressLabel(url) }
            out.putIfAbsent(url, BookmarkItem(url = url, title = title))
        }
        val children = node.optJSONArray("children") ?: return
        for (i in 0 until children.length()) {
            val child = children.optJSONObject(i) ?: continue
            walkChromeBookmarkNode(child, out)
        }
    }

    private fun parseCsv(csvText: String, asHistory: Boolean): ImportedBrowserData {
        val lines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return ImportedBrowserData()

        val headerCols = splitCsvLine(lines.first()).map { it.lowercase().trim() }
        val urlColIndex = headerCols.indexOfFirst { it in listOf("url", "link", "endereco", "endereço", "site", "href") }
        val titleColIndex = headerCols.indexOfFirst { it in listOf("title", "titulo", "título", "name", "nome") }
        val hasHeader = urlColIndex != -1

        val bookmarks = linkedMapOf<String, BookmarkItem>()
        val history = linkedMapOf<String, HistoryItem>()
        val dataLines = if (hasHeader) lines.drop(1) else lines

        dataLines.forEach { line ->
            val cols = splitCsvLine(line)
            val url = if (hasHeader && urlColIndex < cols.size) {
                cols[urlColIndex].trim()
            } else {
                cols.firstOrNull { isImportableUrl(it.trim()) }?.trim().orEmpty()
            }
            if (!isImportableUrl(url)) return@forEach

            val title = if (hasHeader && titleColIndex in cols.indices) {
                cols[titleColIndex].trim().ifBlank { UrlUtils.formatAddressLabel(url) }
            } else {
                val other = cols.firstOrNull { it.trim() != url && it.trim().isNotEmpty() }
                other?.trim().orEmpty().ifBlank { UrlUtils.formatAddressLabel(url) }
            }

            if (asHistory) {
                history.putIfAbsent(url, HistoryItem(url = url, title = title))
            } else {
                bookmarks.putIfAbsent(url, BookmarkItem(url = url, title = title))
            }
        }

        return ImportedBrowserData(
            bookmarks = bookmarks.values.toList(),
            history = history.values.toList(),
            sourceFormat = "CSV",
        )
    }

    private fun parsePlainLinks(text: String, asHistory: Boolean): ImportedBrowserData {
        val bookmarks = linkedMapOf<String, BookmarkItem>()
        val history = linkedMapOf<String, HistoryItem>()
        plainUrlRegex.findAll(text).forEach { match ->
            val url = match.value.trimEnd('.', ',', ';', ')')
            if (!isImportableUrl(url)) return@forEach
            val title = UrlUtils.formatAddressLabel(url)
            if (asHistory) {
                history.putIfAbsent(url, HistoryItem(url = url, title = title))
            } else {
                bookmarks.putIfAbsent(url, BookmarkItem(url = url, title = title))
            }
        }
        return ImportedBrowserData(
            bookmarks = bookmarks.values.toList(),
            history = history.values.toList(),
            sourceFormat = "Lista de links",
        )
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }

    private fun isImportableUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
    }

    private fun escapeHtml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    fun exportBookmarksAsNetscapeHtml(bookmarks: List<BookmarkItem>): String {
        val builder = StringBuilder()
        builder.appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
        builder.appendLine("<!-- Exportado pelo PaperSurf -->")
        builder.appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
        builder.appendLine("<TITLE>Favoritos do PaperSurf</TITLE>")
        builder.appendLine("<H1>Favoritos do PaperSurf</H1>")
        builder.appendLine("<DL><p>")
        builder.appendLine("    <DT><H3>Favoritos</H3>")
        builder.appendLine("    <DL><p>")
        bookmarks.forEach { item ->
            val addDateSec = (item.addedAt / 1000L).coerceAtLeast(1L)
            builder.appendLine(
                "        <DT><A HREF=\"${escapeHtml(item.url)}\" ADD_DATE=\"$addDateSec\">${escapeHtml(item.title)}</A>"
            )
        }
        builder.appendLine("    </DL><p>")
        builder.appendLine("</DL><p>")
        return builder.toString()
    }

    fun exportBackupAsJson(
        bookmarks: List<BookmarkItem>,
        history: List<HistoryItem>,
    ): String {
        val root = JSONObject()
        root.put("app", "PaperSurf")
        root.put("exportadoEm", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale("pt", "BR")).format(Date()))

        val bmArray = JSONArray()
        bookmarks.forEach { item ->
            bmArray.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("addedAt", item.addedAt)
            )
        }
        root.put("bookmarks", bmArray)

        val histArray = JSONArray()
        history.forEach { item ->
            histArray.put(
                JSONObject()
                    .put("url", item.url)
                    .put("title", item.title)
                    .put("visitedAt", item.visitedAt)
            )
        }
        root.put("history", histArray)

        return root.toString(2)
    }
}
