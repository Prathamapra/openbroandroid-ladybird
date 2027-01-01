package dev.openbro.ladybird.service

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.util.Log
import dev.openbro.ladybird.LadybirdBridge
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Base Android Service running in a dedicated OS process to host one of
 * upstream Ladybird's out-of-process services without spawning child binaries.
 */
abstract class BaseHelperService(
    private val expectedKind: Int,
    private val serviceLabel: String,
) : Service() {

    private val launched = AtomicBoolean(false)
    private var workerThread: Thread? = null

    private val incomingHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (msg.what != MSG_BOOTSTRAP) {
                super.handleMessage(msg)
                return
            }
            if (!launched.compareAndSet(false, true)) {
                Log.w(TAG, "$serviceLabel already launched; ignoring duplicate bootstrap")
                return
            }

            val data = msg.data
            val kind = data.getInt(KEY_SERVICE_KIND, expectedKind)
            val pfd: ParcelFileDescriptor? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data.getParcelable(KEY_IPC_FD, ParcelFileDescriptor::class.java)
            } else {
                @Suppress("DEPRECATION")
                data.getParcelable(KEY_IPC_FD)
            }
            if (pfd == null) {
                Log.e(TAG, "$serviceLabel missing IPC ParcelFileDescriptor")
                return
            }

            val ipcFd = pfd.detachFd()
            val resourceDir = data.getString(KEY_RESOURCE_DIR).orEmpty()
            val caCertDir = data.getString(KEY_CA_CERT_DIR).orEmpty()
            val caBundlePath = data.getString(KEY_CA_BUNDLE_PATH).orEmpty()
            val fontDirs = data.getStringArray(KEY_FONT_DIRS) ?: emptyArray()

            workerThread = Thread(
                {
                    Log.i(TAG, "Starting native $serviceLabel on ipcFd=$ipcFd")
                    val code = LadybirdBridge.nativeRunHelperService(
                        serviceKind = kind,
                        ipcFd = ipcFd,
                        resourceDir = resourceDir,
                        caCertDir = caCertDir,
                        caBundlePath = caBundlePath,
                        fontDirs = fontDirs,
                    )
                    Log.i(TAG, "Native $serviceLabel exited with code=$code")
                },
                "ladybird-$serviceLabel",
            ).apply {
                isDaemon = false
                start()
            }
        }
    }

    private val messenger = Messenger(incomingHandler)

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    companion object {
        private const val TAG = "LadybirdHelperService"
        const val MSG_BOOTSTRAP = 1
        const val KEY_SERVICE_KIND = "service_kind"
        const val KEY_IPC_FD = "ipc_fd"
        const val KEY_RESOURCE_DIR = "resource_dir"
        const val KEY_CA_CERT_DIR = "ca_cert_dir"
        const val KEY_CA_BUNDLE_PATH = "ca_bundle_path"
        const val KEY_FONT_DIRS = "font_dirs"
    }
}
