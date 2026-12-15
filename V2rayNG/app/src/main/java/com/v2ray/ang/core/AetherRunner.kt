package com.v2ray.ang.core

import android.content.Context
import com.google.gson.JsonObject
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import java.io.File

/** Runs the bundled Aether binary (libaether.so) and exposes its local SOCKS5 proxy to the core. */
object AetherRunner {
    const val SOCKS_PORT = AppConfig.AETHER_PORT
    const val TOR_PORT = SOCKS_PORT + 1
    const val PSIPHON_PORT = SOCKS_PORT + 2

    /** Local SOCKS port of Xray that Aether dials out through (the exit-node), see [usesExitNode]. */
    const val EXIT_PORT = SOCKS_PORT + 3
    const val LIB_NAME = "libaether.so"
    private const val TAG = "Aether"

    @Volatile
    private var process: Process? = null

    private fun str(cfg: JsonObject?, key: String, def: String = ""): String {
        val v = cfg?.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        return v.ifEmpty { def }
    }

    /** Port of the SOCKS5 proxy the core must dial for this profile. */
    fun outboundPort(profile: ProfileItem): Int {
        val cfg = JsonUtil.parseString(profile.aetherConfig)
        return when {
            str(cfg, "tor", "off") == "chain" -> TOR_PORT
            str(cfg, "psiphon", "off") == "chain" -> PSIPHON_PORT
            else -> SOCKS_PORT
        }
    }

    /** True when the profile's finalMask or dialMode must apply: Aether then dials out through Xray's exit-node. */
    fun usesExitNode(profile: ProfileItem): Boolean {
        if (profile.aetherExitNode.isNullOrBlank() && profile.finalMask.isNullOrBlank() && profile.dialMode.isNullOrBlank() && TcpUserTimeoutRule.valueOf(profile) == null) return false
        return !str(JsonUtil.parseString(profile.aetherConfig), "extra").contains("--upstream")
    }

    /** Command-line flags (without the binary) for the given form values; [exitPort] makes Aether dial through Xray. */
    fun flags(cfg: JsonObject?, configPath: String? = null, exitPort: Int? = null): List<String> {
        val a = mutableListOf<String>()
        a += listOf("--bind", "127.0.0.1:$SOCKS_PORT")
        val protocol = str(cfg, "protocol", "wg")
        if (protocol == "gool-classic") a += "--gool-classic" else a += listOf("--protocol", protocol)
        a += listOf("--scan", str(cfg, "scan", "balanced"))
        val noize = str(cfg, "noize", "auto")
        if (noize != "auto") a += listOf("--noize", noize)
        a += listOf("--ip", str(cfg, "ip", "v4"))
        val addr = str(cfg, "address")
        val port = str(cfg, "port")
        if (addr.isNotEmpty() && port.isNotEmpty()) a += listOf("--peer", "$addr:$port")
        when (str(cfg, "tor", "off")) {
            "chain" -> a += "--tor"
            "reverse" -> a += "--tor-reverse"
            "only" -> a += "--tor-only"
        }
        if (str(cfg, "tor", "off") != "off") a += listOf("--tor-bind", "127.0.0.1:$TOR_PORT")
        when (str(cfg, "psiphon", "off")) {
            "chain" -> a += "--psiphon"
            "reverse" -> a += "--psiphon-reverse"
            "only" -> a += "--psiphon-only"
        }
        if (str(cfg, "psiphon", "off") != "off") a += listOf("--psiphon-bind", "127.0.0.1:$PSIPHON_PORT")
        a += "--quick-reconnect"
        configPath?.let { a += listOf("--config", it) }
        exitPort?.let { a += listOf("--upstream", "socks5://127.0.0.1:$it") }
        str(cfg, "extra").split(Regex("\\s+")).filter { it.isNotEmpty() }.let { a += it }
        return a
    }

    @Synchronized
    fun start(context: Context, profile: ProfileItem) {
        stop()
        val bin = File(context.applicationInfo.nativeLibraryDir, LIB_NAME)
        if (!bin.exists()) error("Aether binary ($LIB_NAME) is not bundled for this device ABI")
        val cfg = JsonUtil.parseString(profile.aetherConfig)
        val cmd = mutableListOf(bin.absolutePath)
        cmd += flags(
            cfg,
            File(context.filesDir, "aether.toml").absolutePath,
            EXIT_PORT.takeIf { usesExitNode(profile) },
        )
        LogUtil.i(TAG, cmd.joinToString(" "))
        val pb = ProcessBuilder(cmd).directory(context.filesDir).redirectErrorStream(true)
        pb.environment()["HOME"] = context.filesDir.absolutePath
        pb.environment()["AETHER_LOG_LEVEL"] = "info"
        val p = pb.start()
        try { p.outputStream.close() } catch (_: Exception) {}
        process = p
        Thread {
            try {
                p.inputStream.bufferedReader().forEachLine { LogUtil.i(TAG, it) }
            } catch (_: Exception) {
            }
            LogUtil.i(TAG, "aether exited")
        }.apply { isDaemon = true }.start()
    }

    /** True while the core started by [start] is still alive. */
    @Synchronized
    fun isRunning(): Boolean = process?.isAlive == true

    @Synchronized
    fun stop() {
        try {
            process?.destroyForcibly()
        } catch (e: Exception) {
            LogUtil.e(TAG, "Failed to stop aether", e)
        }
        process = null
    }
}
