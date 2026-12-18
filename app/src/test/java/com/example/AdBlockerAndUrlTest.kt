package com.example

import com.example.browser.AdBlocker
import com.example.browser.SearchEngine
import com.example.browser.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `resolves urls and search queries properly`() {
        assertEquals(
            "https://github.com/openai",
            UrlUtils.resolveInput("github.com/openai", SearchEngine.DUCKDUCKGO),
        )
        assertEquals(
            "https://example.org",
            UrlUtils.resolveInput("https://example.org", SearchEngine.GOOGLE),
        )
        assertEquals(
            "https://duckduckgo.com/?q=ondas+de+surf",
            UrlUtils.resolveInput("ondas de surf", SearchEngine.DUCKDUCKGO),
        )
    }
}
