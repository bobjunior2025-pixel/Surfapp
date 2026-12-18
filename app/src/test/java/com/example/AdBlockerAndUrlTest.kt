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
}
