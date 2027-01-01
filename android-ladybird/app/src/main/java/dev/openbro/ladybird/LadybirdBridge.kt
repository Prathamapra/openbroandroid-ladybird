package dev.openbro.ladybird

import android.view.Surface

/**
 * JNI bridge to libopenbro_ladybird.so (linked directly against upstream
 * LadybirdBrowser/ladybird when built with ENABLE_LADYBIRD_ENGINE=ON).
 */
object LadybirdBridge {
    const val SERVICE_WEB_CONTENT = 1
    const val SERVICE_REQUEST_SERVER = 2
    const val SERVICE_IMAGE_DECODER = 3

    interface Listener {
        fun onPageStarted(url: String)
        fun onPageFinished(url: String, success: Boolean)
        fun onUrlChanged(url: String)
        fun onTitleChanged(title: String)
        fun onProgressChanged(progress: Int)
        fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean)
        fun onEngineError(message: String)
    }

    init {
        System.loadLibrary("openbro_ladybird")
    }

    @Volatile
    private var listener: Listener? = null

    fun setListener(newListener: Listener?) {
        listener = newListener
    }

    external fun nativeIsUpstreamEngineLinked(): Boolean
    external fun nativeGetEngineStatus(): String

    external fun nativeInitEngine(
        resourceDir: String,
        cacheDir: String,
        caCertDir: String,
        caBundlePath: String,
        fontDirs: Array<String>,
        devicePixelRatio: Float,
    ): Boolean

    external fun nativeDestroyEngine()

    external fun nativeRegisterServiceFd(serviceKind: Int, fd: Int): Boolean
    external fun nativeRunHelperService(
        serviceKind: Int,
        ipcFd: Int,
        resourceDir: String,
        caCertDir: String,
        caBundlePath: String,
        fontDirs: Array<String>,
    ): Int

    external fun nativeAttachSurface(surface: Surface, width: Int, height: Int, dpr: Float)
    external fun nativeResizeViewport(width: Int, height: Int, dpr: Float)
    external fun nativeDetachSurface()

    external fun nativeLoadUrl(url: String)
    external fun nativeGoBack()
    external fun nativeGoForward()
    external fun nativeReload()
    external fun nativeStop()

    external fun nativeDispatchPointerEvent(action: Int, x: Float, y: Float, pointerId: Int)
    external fun nativeDispatchScrollEvent(x: Float, y: Float, deltaX: Float, deltaY: Float)
    external fun nativeDispatchTextInput(text: String)
    external fun nativeDispatchKeyEvent(keyCode: Int, isDown: Boolean, metaState: Int)

    // Called from native code via AttachCurrentThread.
    @JvmStatic
    @Suppress("unused")
    fun dispatchPageStarted(url: String) {
        listener?.onPageStarted(url)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchPageFinished(url: String, success: Boolean) {
        listener?.onPageFinished(url, success)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchUrlChanged(url: String) {
        listener?.onUrlChanged(url)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchTitleChanged(title: String) {
        listener?.onTitleChanged(title)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchProgressChanged(progress: Int) {
        listener?.onProgressChanged(progress)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) {
        listener?.onNavigationStateChanged(canGoBack, canGoForward)
    }

    @JvmStatic
    @Suppress("unused")
    fun dispatchEngineError(message: String) {
        listener?.onEngineError(message)
    }
}
