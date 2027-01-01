package dev.openbro.browser

object OpenBroCoreBridge {
    init {
        System.loadLibrary("openbro_core")
    }

    external fun stripTrackingParams(url: String): String
    external fun shouldBlockHost(requestUrl: String, pageUrl: String): Boolean
}
