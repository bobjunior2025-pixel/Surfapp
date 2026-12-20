package com.example.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object MediaHelper {

    private val videoExtensions = listOf(".mp4", ".webm", ".mov", ".m4v", ".3gp", ".mkv")

    const val VIDEO_SCAN_JS = """
        (function() {
            var found = [];
            var seen = {};
            function add(url, title, w, h, dur) {
                if (!url || typeof url !== 'string') return;
                url = url.trim();
                if (!url || seen[url]) return;
                if (url.indexOf('data:') === 0) return;
                seen[url] = true;
                found.push({
                    url: url,
                    title: (title || document.title || 'Vídeo').slice(0, 80),
                    width: w || 0,
                    height: h || 0,
                    duration: isFinite(dur) ? Math.round(dur) : 0
                });
            }
            var videos = document.querySelectorAll('video');
            for (var i = 0; i < videos.length; i++) {
                var v = videos[i];
                var label = v.getAttribute('aria-label') || v.getAttribute('title') || document.title;
                if (v.currentSrc) add(v.currentSrc, label, v.videoWidth, v.videoHeight, v.duration);
                if (v.src) add(v.src, label, v.videoWidth, v.videoHeight, v.duration);
                var sources = v.querySelectorAll('source');
                for (var j = 0; j < sources.length; j++) {
                    if (sources[j].src) add(sources[j].src, label, v.videoWidth, v.videoHeight, v.duration);
                }
            }
            var metas = document.querySelectorAll('meta[property="og:video"], meta[property="og:video:secure_url"], meta[property="og:video:url"]');
            for (var k = 0; k < metas.length; k++) {
                var c = metas[k].getAttribute('content');
                if (c) add(c, document.title, 0, 0, 0);
            }
            return JSON.stringify(found);
        })();
    """

    fun buildGoogleLensSearchUrl(imageUrl: String): String {
        val encoded = URLEncoder.encode(imageUrl, StandardCharsets.UTF_8.name())
        return "https://lens.google.com/uploadbyurl?url=$encoded"
    }

    fun isDataImageUrl(url: String): Boolean =
        url.startsWith("data:image/", ignoreCase = true)

    fun isDirectVideoUrl(url: String, mimeType: String? = null): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (videoExtensions.any { pathOnly.endsWith(it) }) return true
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return mime.startsWith("video/") && !mime.contains("mpegurl") && !mime.contains("mp2t")
    }

    fun isHlsStreamUrl(url: String, mimeType: String? = null): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return pathOnly.endsWith(".m3u8") || mime.contains("mpegurl")
    }

    fun detectFormatLabel(url: String): String {
        val lower = url.lowercase(Locale.ROOT)
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        return when {
            lower.startsWith("blob:") -> "BLOB"
            pathOnly.endsWith(".m3u8") -> "HLS"
            pathOnly.endsWith(".webm") -> "WEBM"
            pathOnly.endsWith(".mov") -> "MOV"
            pathOnly.endsWith(".m4v") -> "M4V"
            pathOnly.endsWith(".mkv") -> "MKV"
            pathOnly.endsWith(".3gp") -> "3GP"
            else -> "MP4"
        }
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun decodeDataImage(dataUrl: String): Pair<ByteArray, String>? {
        return try {
            val commaIndex = dataUrl.indexOf(',')
            if (commaIndex <= 0) return null
            val header = dataUrl.substring(5, commaIndex).lowercase(Locale.ROOT)
            val mime = header.substringBefore(';').ifBlank { "image/jpeg" }
            val payload = dataUrl.substring(commaIndex + 1)
            val bytes = if (header.contains(";base64")) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                payload.toByteArray(Charsets.UTF_8)
            }
            if (bytes.isEmpty()) null else bytes to mime
        } catch (_: Exception) {
            null
        }
    }

    fun fetchImageBytes(url: String): Pair<ByteArray, String>? {
        if (isDataImageUrl(url)) {
            return decodeDataImage(url)
        }
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/*,*/*;q=0.8")
                val cookies = try {
                    CookieManager.getInstance().getCookie(url)
                } catch (_: Exception) {
                    null
                }
                if (!cookies.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookies)
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) return null
            val mime = connection.contentType?.substringBefore(';')?.trim()
                ?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 15 * 1024 * 1024) null else bytes to mime
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int = 1080): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun extensionForMime(mime: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        else -> "jpg"
    }

    fun writeTempSharedImage(context: Context, bytes: ByteArray, mime: String): Uri? {
        return try {
            val dir = File(context.cacheDir, "shared_images").apply { if (!exists()) mkdirs() }
            // Keep cache compact
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
            val ext = extensionForMime(mime)
            val file = File(dir, "papersurf_img_${System.currentTimeMillis()}.$ext")
            file.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun saveImageBytesToGallery(
        context: Context,
        bytes: ByteArray,
        mime: String,
        title: String,
    ): String? {
        val ext = extensionForMime(mime)
        val fileName = "${DownloadHelper.sanitizeFileName(title).take(40)}_${System.currentTimeMillis()}.$ext"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PaperSurf")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                fileName
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "PaperSurf")
                if (!dir.exists()) dir.mkdirs()
                File(dir, fileName).writeBytes(bytes)
                fileName
            }
        } catch (_: Exception) {
            null
        }
    }

    fun copyImageToClipboard(context: Context, imageUrl: String): Boolean {
        val fetched = fetchImageBytes(imageUrl)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        if (fetched != null) {
            val uri = writeTempSharedImage(context, fetched.first, fetched.second)
            if (uri != null) {
                clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Imagem", uri))
                return true
            }
        }
        return false
    }

    fun shareImage(context: Context, imageUrl: String, title: String) {
        val fetched = fetchImageBytes(imageUrl)
        val uri = fetched?.let { writeTempSharedImage(context, it.first, it.second) }
        val sendIntent = if (uri != null && fetched != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = fetched.second
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, imageUrl)
                putExtra(Intent.EXTRA_SUBJECT, title)
            }
        }
        val chooser = Intent.createChooser(sendIntent, title.ifBlank { "Compartilhar imagem" })
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
