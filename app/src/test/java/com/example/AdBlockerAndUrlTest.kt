package com.example

import com.example.browser.AdBlocker
import com.example.browser.BrowserDataImporter
import com.example.browser.SearchEngine
import com.example.browser.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdBlockerAndUrlTest {

    @Test
    fun `blocks known ad and tracker hosts and subdomains`() {
        assertTrue(AdBlocker.isHostBlocked("pagead2.googlesyndication.com"))
        assertTrue(AdBlocker.isHostBlocked("static.doubleclick.net"))
        assertTrue(AdBlocker.isHostBlocked("ads.example.com"))
        assertFalse(AdBlocker.isHostBlocked("pt.wikipedia.org"))
        assertFalse(AdBlocker.isHostBlocked("github.com"))
    }

    @Test
    fun `resolves urls and google pt-br search queries properly`() {
        assertEquals(
            "https://github.com/openai",
            UrlUtils.resolveInput("github.com/openai", SearchEngine.GOOGLE),
        )
        assertEquals(
            "https://example.org",
            UrlUtils.resolveInput("https://example.org", SearchEngine.GOOGLE),
        )
        assertEquals(
            "https://www.google.com/search?q=ondas+de+surf&hl=pt-BR",
            UrlUtils.resolveInput("ondas de surf", SearchEngine.GOOGLE),
        )
    }

    @Test
    fun `imports netscape html bookmarks from other browsers`() {
        val html = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><A HREF="https://pt.wikipedia.org" ADD_DATE="1700000000">Wikipédia &amp; Saber</A>
                <DT><A HREF="https://g1.globo.com">G1 Notícias</A>
                <DT><A HREF="javascript:alert(1)">Ignorar</A>
            </DL><p>
        """.trimIndent()

        val result = BrowserDataImporter.parse(html)
        assertEquals(2, result.bookmarks.size)
        assertEquals("Wikipédia & Saber", result.bookmarks[0].title)
        assertEquals("https://g1.globo.com", result.bookmarks[1].url)
    }

    @Test
    fun `imports chrome json bookmark tree and exports html`() {
        val chromeJson = """
            {
              "roots": {
                "bookmark_bar": {
                  "type": "folder",
                  "children": [
                    { "type": "url", "name": "Google", "url": "https://www.google.com" },
                    { "type": "url", "name": "GitHub", "url": "https://github.com" }
                  ]
                }
              }
            }
        """.trimIndent()

        val imported = BrowserDataImporter.parse(chromeJson)
        assertEquals(2, imported.bookmarks.size)

        val exportedHtml = BrowserDataImporter.exportBookmarksAsNetscapeHtml(imported.bookmarks)
        assertTrue(exportedHtml.contains("https://www.google.com"))
        assertTrue(exportedHtml.contains("GitHub"))
    }

    @Test
    fun `imports bookmarks from google takeout zip archive`() {
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("Takeout/Chrome/Bookmarks.html"))
            val html = """
                <!DOCTYPE NETSCAPE-Bookmark-file-1>
                <DL><p>
                    <DT><A HREF="https://pt.wikipedia.org">Wikipédia</A>
                    <DT><A HREF="https://github.com">GitHub</A>
                </DL><p>
            """.trimIndent()
            zos.write(html.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val imported = BrowserDataImporter.parseZipBytes(baos.toByteArray())
        assertEquals(2, imported.bookmarks.size)
        assertEquals("https://pt.wikipedia.org", imported.bookmarks[0].url)
        assertEquals("GitHub", imported.bookmarks[1].title)
    }

    @Test
    fun `sanitizes download filenames formats bytes and identifies offline archives`() {
        assertEquals(
            "relatorio_final_2026.pdf",
            com.example.browser.DownloadHelper.sanitizeFileName("relatorio/final:2026.pdf"),
        )
        assertEquals("0 B", com.example.browser.DownloadHelper.formatBytes(0L))
        assertEquals("512 B", com.example.browser.DownloadHelper.formatBytes(512L))
        assertEquals("2 KB", com.example.browser.DownloadHelper.formatBytes(2048L))
        assertTrue(
            UrlUtils.isOfflineArchive("file:///data/user/0/com.example/files/offline_pages/artigo_1.mht")
        )
        assertEquals(
            "Página off-line",
            UrlUtils.formatAddressLabel("file:///data/user/0/com.example/files/offline_pages/artigo_1.mht"),
        )
        assertFalse(UrlUtils.isOfflineArchive("https://pt.wikipedia.org/wiki/Brasil"))
    }

    @Test
    fun `persists non-private open tabs and last page with scroll offset`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val storage = com.example.browser.BrowserStorage(context)

        val tabs = listOf(
            com.example.browser.BrowserTab(
                id = "tab_pub_1",
                sessionId = "session_trabalho",
                url = "https://pt.wikipedia.org/wiki/Brasil",
                title = "Brasil",
            ),
            com.example.browser.BrowserTab(
                id = "tab_priv_1",
                sessionId = "session_trabalho",
                url = "https://segredo.exemplo.com",
                title = "Privado",
                isPrivate = true,
            ),
        )
        storage.saveOpenSession("session_trabalho", "tab_pub_1", tabs)
        val loaded = storage.loadOpenSession()
        assertEquals(1, loaded?.tabs?.size)
        assertEquals("https://pt.wikipedia.org/wiki/Brasil", loaded?.tabs?.first()?.url)
        assertEquals("tab_pub_1", loaded?.activeTabId)

        storage.saveLastPage(
            com.example.browser.LastPageRecord(
                url = "https://pt.wikipedia.org/wiki/Brasil",
                title = "Brasil",
                scrollY = 480,
            )
        )
        val last = storage.loadLastPage()
        assertEquals("https://pt.wikipedia.org/wiki/Brasil", last?.url)
        assertEquals(480, last?.scrollY)
    }
}
