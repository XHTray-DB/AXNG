package com.v2ray.ang.core

import android.content.Context
import android.os.Build
import java.io.File

/** Shared runtime setup for AXNG's native tunnel engine and its optional helper processes. */
internal object AetherProcessEnvironment {
    const val MIN_ANDROID_API = 29
    const val PSIPHON_BINARY = "libpsiphon-tunnel-core.so"
    const val TOR_TRANSPORT_BINARY = "liblyrebird.so"
    private val SUPPORTED_ABIS = setOf("armeabi-v7a", "arm64-v8a", "x86_64")
    private val TOR_TRANSPORTS = listOf("obfs4", "snowflake", "webtunnel", "meek_lite", "obfs3", "scramblesuit")
    private val ANDROID_CERTIFICATE_DIRS = listOf(
        "/apex/com.android.conscrypt/cacerts",
        "/system/etc/security/cacerts",
    )

    fun platformError(): String? = platformError(Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS)

    internal fun platformError(apiLevel: Int, abis: Array<String>): String? = when {
        apiLevel < MIN_ANDROID_API -> "AXNG tunnel mode requires Android 10 (API 29) or later"
        abis.none { it in SUPPORTED_ABIS } -> "AXNG tunnel mode is unavailable for this CPU architecture"
        else -> null
    }

    fun configure(context: Context, builder: ProcessBuilder, home: File = context.filesDir) {
        val environment = builder.environment()
        environment["HOME"] = home.absolutePath
        environment["TMPDIR"] = context.cacheDir.absolutePath
        environment["AETHER_LOG_LEVEL"] = "info"

        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        File(nativeDir, PSIPHON_BINARY).takeIf(File::canExecute)?.let {
            environment["AETHER_PSIPHON_BIN"] = it.absolutePath
        }
        File(nativeDir, TOR_TRANSPORT_BINARY).takeIf(File::canExecute)?.let { transport ->
            environment["AETHER_TOR_PT"] = TOR_TRANSPORTS.joinToString(";") { "$it=${transport.absolutePath}" }
        }
        ANDROID_CERTIFICATE_DIRS.filter { File(it).isDirectory }
            .takeIf { it.isNotEmpty() }
            ?.let { environment["SSL_CERT_DIR"] = it.joinToString(":") }
        environment["AETHER_PSIPHON_DIR"] = File(context.filesDir, "psiphon").apply { mkdirs() }.absolutePath
    }
}
