package dev.openbro.ladybird

import java.net.URI

/**
 * Wraps the shared Rust openbro_core JNI library when bundled, with a matching
 * pure-Kotlin fallback so the Ladybird Android shell can build independently.
 */
object OpenBroCoreBridge {
    private val nativeLoaded: Boolean = try {
        System.loadLibrary("openbro_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "twclid", "ttclid", "mc_cid", "mc_eid",
        "igshid", "yclid", "_hsenc", "_hsmi", "mkt_tok",
    )

    private val blockedHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "connect.facebook.net",
        "analytics.twitter.com",
        "ads.linkedin.com",
        "bat.bing.com",
        "scorecardresearch.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "hotjar.com",
        "mixpanel.com",
    )

    fun stripTrackingParams(url: String): String {
        if (nativeLoaded) {
            return runCatching { nativeStripTrackingParams(url) }.getOrElse { fallbackStrip(url) }
        }
        return fallbackStrip(url)
    }

    fun shouldBlockHost(requestUrl: String, pageUrl: String): Boolean {
        if (nativeLoaded) {
            return runCatching { nativeShouldBlockHost(requestUrl, pageUrl) }.getOrElse { fallbackBlock(requestUrl, pageUrl) }
        }
        return fallbackBlock(requestUrl, pageUrl)
    }

    private fun fallbackStrip(raw: String): String {
        return try {
            val uri = URI(raw)
            val query = uri.rawQuery ?: return raw
            val kept = query.split("&").filter { pair ->
                val key = pair.substringBefore("=").lowercase()
                !key.startsWith("utm_") && key !in trackingParams
            }
            URI(uri.scheme, uri.authority, uri.path, kept.takeIf { it.isNotEmpty() }?.joinToString("&"), uri.fragment).toString()
        } catch (_: Exception) {
            raw
        }
    }

    private fun fallbackBlock(requestUrl: String, pageUrl: String): Boolean {
        return try {
            val rh = URI(requestUrl).host?.lowercase() ?: return false
            val ph = URI(pageUrl).host?.lowercase() ?: return false
            if (rh == ph || rh.endsWith(".$ph")) return false
            blockedHosts.any { rule -> rh == rule || rh.endsWith(".$rule") }
        } catch (_: Exception) {
            false
        }
    }

    @JvmStatic
    private external fun nativeStripTrackingParams(url: String): String

    @JvmStatic
    private external fun nativeShouldBlockHost(requestUrl: String, pageUrl: String): Boolean
}
