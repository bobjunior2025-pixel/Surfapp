package com.example.browser

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlocker {

    /**
     * Curated host blocklist covering major ad networks, trackers, pop-under networks,
     * analytics beacons, and crypto miners commonly encountered on the mobile web.
     */
    private val blockedHosts: Set<String> = hashSetOf(
        // Google / DoubleClick ads & tracking
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "fundingchoicesmessages.google.com",
        "2mdn.net",
        "admob.com",

        // Major programmatic ad exchanges & SSPs
        "adnxs.com",
        "adsrvr.org",
        "advertising.com",
        "amazon-adsystem.com",
        "adform.net",
        "adroll.com",
        "casalemedia.com",
        "criteo.com",
        "criteo.net",
        "demdex.net",
        "dotomi.com",
        "exponential.com",
        "flashtalking.com",
        "indexww.com",
        "lijit.com",
        "media.net",
        "openx.net",
        "pubmatic.com",
        "quantserve.com",
        "rubiconproject.com",
        "sharethrough.com",
        "smartadserver.com",
        "sonobi.com",
        "sovrn.com",
        "spotxchange.com",
        "teads.tv",
        "triplelift.com",
        "turn.com",
        "yieldmo.com",
        "33across.com",
        "adcolony.com",
        "applovin.com",
        "bidswitch.net",
        "bidvertiser.com",
        "contextweb.com",
        "gumgum.com",
        "inmobi.com",
        "kargo.com",
        "lkqd.net",
        "madsone.com",
        "mathtag.com",
        "mopub.com",
        "narrative.io",
        "nativeads.com",
        "onetag-sys.com",
        "outbrain.com",
        "revcontent.com",
        "rtbhouse.com",
        "serving-sys.com",
        "sitescout.com",
        "smaato.net",
        "springserve.com",
        "stickyadstv.com",
        "taboola.com",
        "tapjoy.com",
        "undertone.com",
        "unityads.unity3d.com",
        "vungle.com",
        "zemanta.com",
        "mgid.com",
        "zergnet.com",
        "buysellads.com",
        "carbonads.net",

        // Pop-under, redirect & aggressive mobile ad networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitabledisplaynetwork.com",
        "profitablegatecpm.com",
        "exoclick.com",
        "exosrv.com",
        "trafficjunky.net",
        "trafficstars.com",
        "juicyads.com",
        "clickadu.com",
        "hilltopads.net",
        "evadav.com",
        "pushame.com",
        "admaven.com",
        "onclickads.net",
        "realsrv.com",
        "adcash.com",
        "yllix.com",
        "popmyads.com",
        "revenuehits.com",
        "plugrush.com",
        "a-ads.com",
        "mellowads.com",

        // Trackers, pixels, telemetry & session replay
        "scorecardresearch.com",
        "chartbeat.com",
        "chartbeat.net",
        "hotjar.com",
        "mouseflow.com",
        "fullstory.com",
        "crazyegg.com",
        "luckyorange.com",
        "clarity.ms",
        "newrelic.com",
        "nr-data.net",
        "mixpanel.com",
        "amplitude.com",
        "segment.io",
        "segment.com",
        "heapanalytics.com",
        "branch.io",
        "adjust.com",
        "appsflyer.com",
        "kochava.com",
        "moengage.com",
        "onesignal.com",
        "bluekai.com",
        "krxd.net",
        "exelator.com",
        "rlcdn.com",
        "crwdcntrl.net",
        "eyeota.net",
        "tapad.com",
        "agkn.com",
        "addthis.com",
        "sharethis.com",
        "pixel.wp.com",
        "stats.wp.com",
        "analytics.tiktok.com",
        "ads-api.twitter.com",
        "ads.twitter.com",
        "analytics.twitter.com",
        "an.facebook.com",
        "pixel.facebook.com",
        "ads.yahoo.com",
        "analytics.yahoo.com",
        "bat.bing.com",
        "mc.yandex.ru",
        "an.yandex.ru",

        // Crypto miners & malware telemetry
        "coinhive.com",
        "coin-hive.com",
        "cryptoloot.pro",
        "minero.cc",
        "webminepool.com",
    )

    private val blockedSubdomainPrefixes: Set<String> = hashSetOf(
        "ads.",
        "ad.",
        "adserver.",
        "adservice.",
        "adtech.",
        "analytics.",
        "banner.",
        "banners.",
        "metrics.",
        "pagead.",
        "pixel.",
        "pixels.",
        "pop.",
        "popup.",
        "pubads.",
        "telemetry.",
        "track.",
        "tracker.",
        "tracking.",
    )

    private val blockedPathPatterns: List<String> = listOf(
        "/pagead/",
        "/adserver/",
        "/adsense/",
        "/popunder",
        "/prebid",
        "/gpt/pubads",
        "/doubleclick/",
        "/googleads/",
        "/adsbygoogle",
        "/adunit/",
    )

    fun isHostBlocked(rawHost: String): Boolean {
        val host = rawHost.lowercase().trim()
        if (host.isEmpty()) return false

        var candidate = host
        while (candidate.contains('.')) {
            if (blockedHosts.contains(candidate)) return true
            val dotIndex = candidate.indexOf('.')
            candidate = candidate.substring(dotIndex + 1)
        }

        return blockedSubdomainPrefixes.any { host.startsWith(it) }
    }

    fun shouldBlock(requestUrl: String, pageHost: String, allowedHosts: Set<String>): Boolean {
        val normalizedPageHost = pageHost.lowercase().trim()
        if (normalizedPageHost.isNotEmpty() && allowedHosts.contains(normalizedPageHost)) {
            return false
        }

        return try {
            val uri = Uri.parse(requestUrl)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false

            val host = uri.host?.lowercase() ?: return false
            if (normalizedPageHost.isNotEmpty() && host == normalizedPageHost) {
                val path = uri.path?.lowercase() ?: ""
                return blockedPathPatterns.any { path.contains(it) }
            }

            if (isHostBlocked(host)) return true

            val path = uri.path?.lowercase() ?: ""
            blockedPathPatterns.any { path.contains(it) }
        } catch (_: Exception) {
            false
        }
    }

    fun extractBlockedHost(requestUrl: String): String {
        return try {
            val host = Uri.parse(requestUrl).host?.lowercase()?.trim() ?: requestUrl
            if (host.startsWith("www.")) host.removePrefix("www.") else host
        } catch (_: Exception) {
            requestUrl
        }
    }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        ByteArrayInputStream(ByteArray(0)),
    )

    /**
     * Lightweight cosmetic filter that hides leftover empty ad frames and sticky banners.
     */
    const val COSMETIC_FILTER_JS: String = """
        (function() {
            if (window.__papersurfAdBlockInjected) return;
            window.__papersurfAdBlockInjected = true;
            var style = document.createElement('style');
            style.type = 'text/css';
            style.appendChild(document.createTextNode(
                'ins.adsbygoogle, [id^="google_ads_"], [id^="div-gpt-ad"], ' +
                '.adsbygoogle, .ad-banner, .ad-container, .ad-slot, .ad-wrapper, ' +
                '.sponsored-content, .taboola-widget, #taboola-below-article-thumbnails, ' +
                '.OUTBRAIN, .outbrain-widget, iframe[src*="doubleclick.net"], ' +
                'iframe[src*="googlesyndication.com"], iframe[src*="taboola.com"], ' +
                'iframe[src*="outbrain.com"] { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; }'
            ));
            (document.head || document.documentElement).appendChild(style);
        })();
    """
}
