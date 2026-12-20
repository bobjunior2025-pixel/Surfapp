package com.example.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import java.io.File
import java.util.Locale

object DownloadHelper {

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "arquivo_${System.currentTimeMillis()}" }.take(120)
    }

    fun offlineDir(context: Context): File {
        val dir = File(context.filesDir, "offline_pages")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun buildOfflineArchiveFile(context: Context, title: String): File {
        val safeTitle = sanitizeFileName(title)
            .replace(Regex("\\s+"), "_")
            .take(40)
            .ifBlank { "pagina" }
        return File(offlineDir(context), "${safeTitle}_${System.currentTimeMillis()}.mht")
    }

    fun isInsideOfflineDir(context: Context, url: String): Boolean {
        return try {
            val expectedPrefix = "file://${offlineDir(context).canonicalPath}/"
            val parsedPath = Uri.parse(url).path ?: return false
            val canonicalTarget = File(parsedPath).canonicalPath
            url.startsWith("file://", ignoreCase = true) &&
                "file://$canonicalTarget".startsWith(expectedPrefix)
        } catch (_: Exception) {
            false
        }
    }

    fun enqueueSystemDownload(
        context: Context,
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L,
    ): DownloadRecord? {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return null

        val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val safeName = sanitizeFileName(guessedName)

        return try {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(safeName)
                setDescription("PaperSurf")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType)
                }
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
                } else {
                    setDestinationInExternalFilesDir(
                        context,
                        Environment.DIRECTORY_DOWNLOADS,
                        safeName,
                    )
                }
            }
            val sysId = dm.enqueue(request)
            DownloadRecord(
                systemDownloadId = sysId,
                fileName = safeName,
                url = url,
                mimeType = mimeType.orEmpty(),
                totalBytes = contentLength.takeIf { it > 0L } ?: -1L,
                status = DownloadStatus.RUNNING,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun queryUpdatedRecords(
        context: Context,
        current: List<DownloadRecord>,
    ): List<DownloadRecord> {
        val activeIds = current
            .filter { it.systemDownloadId >= 0L && it.status.isActive }
            .map { it.systemDownloadId }
            .toLongArray()
        if (activeIds.isEmpty()) return current

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return current

        val updates = mutableMapOf<Long, DownloadManagerSnapshot>()
        val query = DownloadManager.Query().setFilterById(*activeIds)
        dm.query(query)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val downloadedIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
            val mimeIdx = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)

            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val dmStatus = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                val mappedStatus = when (dmStatus) {
                    DownloadManager.STATUS_PENDING -> DownloadStatus.PENDING
                    DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                    DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                    DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.SUCCESS
                    DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                    else -> DownloadStatus.RUNNING
                }
                val downloaded = if (downloadedIdx >= 0) cursor.getLong(downloadedIdx).coerceAtLeast(0L) else 0L
                val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                val localUri = if (uriIdx >= 0) cursor.getString(uriIdx).orEmpty() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                updates[id] = DownloadManagerSnapshot(mappedStatus, downloaded, total, localUri, mime)
            }
        }

        if (updates.isEmpty()) return current
        return current.map { record ->
            val snap = updates[record.systemDownloadId] ?: return@map record
            record.copy(
                status = snap.status,
                bytesDownloaded = snap.bytesDownloaded,
                totalBytes = if (snap.totalBytes > 0L) snap.totalBytes else record.totalBytes,
                localUri = snap.localUri.ifBlank { record.localUri },
                mimeType = snap.mimeType.ifBlank { record.mimeType },
            )
        }
    }

    fun removeSystemDownload(context: Context, systemDownloadId: Long) {
        if (systemDownloadId < 0L) return
        try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            dm?.remove(systemDownloadId)
        } catch (_: Exception) {
            // Ignora caso já tenha sido removido pelo sistema
        }
    }

    fun openDownloadedFile(context: Context, record: DownloadRecord): Boolean {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        val contentUri: Uri? = try {
            when {
                record.systemDownloadId >= 0L -> dm?.getUriForDownloadedFile(record.systemDownloadId)
                record.localUri.isNotBlank() -> Uri.parse(record.localUri)
                else -> null
            }
        } catch (_: Exception) {
            null
        } ?: return false

        val mime = record.mimeType.ifBlank {
            dm?.getMimeTypeForDownloadedFile(record.systemDownloadId) ?: "*/*"
        }

        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mime)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, record.fileName))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.forLanguageTag("pt-BR"), "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    private data class DownloadManagerSnapshot(
        val status: DownloadStatus,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val localUri: String,
        val mimeType: String,
    )
}
