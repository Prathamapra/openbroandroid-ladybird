package dev.openbro.ladybird

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.Log
import dev.openbro.ladybird.service.BaseHelperService
import dev.openbro.ladybird.service.ImageDecoderService
import dev.openbro.ladybird.service.RequestServerService
import dev.openbro.ladybird.service.WebContentService
import java.io.FileDescriptor

/**
 * Manages Android service processes mirroring upstream Ladybird's multi-process
 * architecture (WebContent, RequestServer, ImageDecoder) connected via AF_UNIX
 * socketpairs transferred across Binder.
 */
class LadybirdEngineHost(private val context: Context) {

    private data class ServiceHandle(
        val kind: Int,
        val serviceClass: Class<out BaseHelperService>,
        val name: String,
        var connection: ServiceConnection? = null,
        var messenger: Messenger? = null,
        var hostFd: ParcelFileDescriptor? = null,
    )

    private val handles = listOf(
        ServiceHandle(LadybirdBridge.SERVICE_REQUEST_SERVER, RequestServerService::class.java, "RequestServer"),
        ServiceHandle(LadybirdBridge.SERVICE_IMAGE_DECODER, ImageDecoderService::class.java, "ImageDecoder"),
        ServiceHandle(LadybirdBridge.SERVICE_WEB_CONTENT, WebContentService::class.java, "WebContent"),
    )

    private var envPaths: AndroidEnvironmentBootstrap.EnvPaths? = null
    private var started = false

    fun start(): Boolean {
        if (started) return true
        val env = AndroidEnvironmentBootstrap.prepare(context)
        envPaths = env

        val dpr = context.resources.displayMetrics.density
        val initialized = LadybirdBridge.nativeInitEngine(
            resourceDir = env.resourceDir.absolutePath,
            cacheDir = env.cacheDir.absolutePath,
            caCertDir = env.caCertDir.absolutePath,
            caBundlePath = env.caBundleFile.absolutePath,
            fontDirs = env.fontDirs,
            devicePixelRatio = dpr,
        )
        if (!initialized) {
            Log.e(TAG, "Failed to initialize native Ladybird engine bridge")
            return false
        }

        handles.forEach { bindHelper(it, env) }
        started = true
        return true
    }

    fun stop() {
        if (!started) return
        handles.forEach { handle ->
            handle.connection?.let { conn ->
                runCatching { context.unbindService(conn) }
            }
            handle.connection = null
            handle.messenger = null
            runCatching { handle.hostFd?.close() }
            handle.hostFd = null
        }
        LadybirdBridge.nativeDestroyEngine()
        started = false
    }

    private fun bindHelper(handle: ServiceHandle, env: AndroidEnvironmentBootstrap.EnvPaths) {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val messenger = Messenger(service ?: return)
                handle.messenger = messenger
                attachIpcSocket(handle, messenger, env)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                Log.w(TAG, "Helper service disconnected: ${handle.name}")
                handle.messenger = null
                runCatching { handle.hostFd?.close() }
                handle.hostFd = null
            }
        }

        val intent = Intent(context, handle.serviceClass)
        handle.connection = conn
        val bound = context.bindService(intent, conn, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)
        if (!bound) {
            Log.e(TAG, "Could not bind helper service: ${handle.name}")
        }
    }

    private fun attachIpcSocket(
        handle: ServiceHandle,
        messenger: Messenger,
        env: AndroidEnvironmentBootstrap.EnvPaths,
    ) {
        try {
            val hostRaw = FileDescriptor()
            val childRaw = FileDescriptor()
            Os.socketpair(OsConstants.AF_UNIX, OsConstants.SOCK_STREAM, 0, hostRaw, childRaw)

            val hostPfd = ParcelFileDescriptor.dup(hostRaw)
            val childPfd = ParcelFileDescriptor.dup(childRaw)
            runCatching { Os.close(hostRaw) }
            runCatching { Os.close(childRaw) }

            handle.hostFd = hostPfd
            val registered = LadybirdBridge.nativeRegisterServiceFd(handle.kind, hostPfd.fd)
            if (!registered) {
                Log.e(TAG, "Native side rejected host FD for ${handle.name}")
                childPfd.close()
                return
            }

            val payload = Bundle().apply {
                putInt(BaseHelperService.KEY_SERVICE_KIND, handle.kind)
                putParcelable(BaseHelperService.KEY_IPC_FD, childPfd)
                putString(BaseHelperService.KEY_RESOURCE_DIR, env.resourceDir.absolutePath)
                putString(BaseHelperService.KEY_CA_CERT_DIR, env.caCertDir.absolutePath)
                putString(BaseHelperService.KEY_CA_BUNDLE_PATH, env.caBundleFile.absolutePath)
                putStringArray(BaseHelperService.KEY_FONT_DIRS, env.fontDirs)
            }

            val msg = Message.obtain(null, BaseHelperService.MSG_BOOTSTRAP).apply {
                data = payload
            }
            messenger.send(msg)
            childPfd.close()
            Log.i(TAG, "Connected IPC socketpair to ${handle.name} service process")
        } catch (t: Throwable) {
            Log.e(TAG, "IPC setup failed for ${handle.name}", t)
        }
    }

    companion object {
        private const val TAG = "LadybirdEngineHost"
    }
}
