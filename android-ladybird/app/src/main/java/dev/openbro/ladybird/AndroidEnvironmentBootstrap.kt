package dev.openbro.ladybird

import android.content.Context
import java.io.File
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * Prepares Android-native runtime paths for upstream Ladybird so LibCore,
 * LibTLS, and LibGfx do not depend on Linux desktop paths (/etc/ssl/certs,
 * /usr/share/fonts, fontconfig).
 */
object AndroidEnvironmentBootstrap {
    data class EnvPaths(
        val resourceDir: File,
        val cacheDir: File,
        val caCertDir: File,
        val caBundleFile: File,
        val fontDirs: Array<String>,
    )

    fun prepare(context: Context): EnvPaths {
        val resourceDir = File(context.filesDir, "ladybird/res").apply { mkdirs() }
        val cacheDir = File(context.cacheDir, "ladybird").apply { mkdirs() }

        // Android stores system CAs under /system/etc/security/cacerts (or APEX conscrypt on API 34+).
        val systemCertDir = listOf(
            File("/apex/com.android.conscrypt/cacerts"),
            File("/system/etc/security/cacerts"),
        ).firstOrNull { it.isDirectory && !it.list().isNullOrEmpty() } ?: File("/system/etc/security/cacerts")

        val caBundleFile = File(context.filesDir, "ladybird/cacert.pem")
        if (!caBundleFile.exists() || caBundleFile.length() == 0L) {
            exportAndroidCaBundle(caBundleFile)
        }

        val fontDirs = listOf(
            "/system/fonts",
            "/system/product/fonts",
            "/product/fonts",
            "/vendor/fonts",
        ).filter { File(it).isDirectory }.toTypedArray()

        return EnvPaths(
            resourceDir = resourceDir,
            cacheDir = cacheDir,
            caCertDir = systemCertDir,
            caBundleFile = caBundleFile,
            fontDirs = fontDirs,
        )
    }

    private fun exportAndroidCaBundle(target: File) {
        target.parentFile?.mkdirs()
        runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
            val encoder = Base64.getMimeEncoder(64, "\n".toByteArray(Charsets.US_ASCII))
            target.bufferedWriter(Charsets.US_ASCII).use { writer ->
                val aliases = ks.aliases()
                while (aliases.hasMoreElements()) {
                    val alias = aliases.nextElement()
                    val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
                    writer.write("-----BEGIN CERTIFICATE-----\n")
                    writer.write(encoder.encodeToString(cert.encoded))
                    writer.write("\n-----END CERTIFICATE-----\n")
                }
            }
        }
    }
}
