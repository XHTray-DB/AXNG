package com.v2ray.ang.core

import android.content.Context
import com.google.gson.JsonObject
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import java.io.File

/** Runs the bundled tunnel engine and exposes its local SOCKS5 proxy to the core. */
object AetherRunner {
    const val SOCKS_PORT = AppConfig.AETHER_PORT
    const val TOR_PORT = SOCKS_PORT + 1
    const val PSIPHON_PORT = SOCKS_PORT + 2

    /** Local SOCKS port of Xray that Aether dials out through (the exit-node), see [usesExitNode]. */
    const val EXIT_PORT = SOCKS_PORT + 3
    const val LIB_NAME = "libaxng-tunnel.so"
    private const val TAG = "AXNGTunnel"
    private const val BUNDLED_SERVER_ENTRIES = "@bundled-signed-server-list@"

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

    /** The edge lists built into Psiphon that --psiphon-cdn-sets takes. */
    val PSIPHON_CDN_SETS = listOf(
        "cloudflare", "fastly", "cloudfront", "psiphon-akamai", "psiphon-bunny",
        "vercel", "github", "curated-fronting", "legacy-android-overrides",
    )

    private val ENDPOINT = Regex("""^(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})$""")
    private val RANGE = Regex("""^\d{1,5}(-\d{1,5})?$""")

    /** [raw] as the core takes a numeric peer, ip:port or [ipv6]:port; null when invalid. */
    fun endpoint(raw: String): String? {
        val value = raw.trim()
        val match = ENDPOINT.matchEntire(value) ?: return null
        val host = match.groupValues[1].removePrefix("[").removeSuffix("]")
        val port = match.groupValues[2].toIntOrNull() ?: return null
        return value.takeIf { Utils.isPureIpAddress(host) && port in 1..65535 }
    }

    data class ConfiguredEndpoint(val address: String, val port: Int) {
        val authority: String
            get() = "${if (address.contains(':')) "[$address]" else address}:$port"
    }

    /** Explicit remote peers configured in the profile; the local SOCKS bind is never included. */
    fun configuredEndpoints(profile: ProfileItem): List<ConfiguredEndpoint> {
        val rawConfig = profile.aetherConfig
        if (rawConfig.isNullOrBlank()) return emptyList()
        val cfg = try {
            JsonUtil.parseString(rawConfig)
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        val protocol = str(cfg, "protocol", "wg")
        val rawEndpoints = if (protocol in setOf("gool", "gool-classic", "mim")) {
            listOf(str(cfg, "wiwOuter"), str(cfg, "wiwInner"))
        } else {
            val address = str(cfg, "address").let {
                if (it.contains(':') && !it.startsWith("[")) "[$it]" else it
            }
            val port = str(cfg, "port")
            listOf(if (address.isNotEmpty() && port.isNotEmpty()) "$address:$port" else "")
        }
        return rawEndpoints.mapNotNull(::parseConfiguredEndpoint).distinctBy { it.authority }
    }

    fun configuredEndpointText(profile: ProfileItem): String? =
        configuredEndpoints(profile).takeIf { it.isNotEmpty() }
            ?.joinToString(" → ") { it.authority }

    /** First configured hop is the directly reachable target for the card's TCP test. */
    fun tcpingEndpoint(profile: ProfileItem): ConfiguredEndpoint? = configuredEndpoints(profile).firstOrNull()

    private fun parseConfiguredEndpoint(raw: String): ConfiguredEndpoint? {
        val value = endpoint(raw) ?: return null
        val port = value.substringAfterLast(':').toIntOrNull() ?: return null
        val address = if (value.startsWith("[")) {
            value.substringAfter('[').substringBefore(']')
        } else {
            value.substringBeforeLast(':')
        }
        return ConfiguredEndpoint(address, port)
    }

    private fun on(cfg: JsonObject?, key: String) = str(cfg, key) == "true"

    /** Command-line flags (without the binary) for the given form values; [exitPort] makes Aether dial through Xray. */
    fun flags(
        cfg: JsonObject?,
        configPath: String? = null,
        exitPort: Int? = null,
        includeExtra: Boolean = true,
    ): List<String> {
        val a = mutableListOf<String>()
        a += listOf("--bind", "127.0.0.1:$SOCKS_PORT")
        val protocol = str(cfg, "protocol", "wg")
        val tor = str(cfg, "tor", "off")
        val psiphon = str(cfg, "psiphon", "off")
        // WireGuard over MASQUE (gool), MASQUE-in-MASQUE and plain MASQUE all carry the tunnel over MASQUE.
        val overMasque = protocol == "masque" || protocol == "mim" || protocol == "gool"
        val h2 = overMasque && str(cfg, "transport", "h3") == "h2"
        val handshakeVia = str(cfg, "handshakeVia").takeIf { overMasque && !h2 && it.isNotEmpty() }
        if (protocol == "gool-classic") a += "--gool-classic" else a += listOf("--protocol", protocol)
        a += listOf("--scan", str(cfg, "scan", "balanced"))
        // Obfuscation shapes the UDP of WireGuard and HTTP/3; MASQUE over HTTP/2 has none of it.
        val noize = str(cfg, "noize", "auto")
        if (noize != "auto" && !h2) a += listOf("--noize", noize)
        a += listOf("--ip", str(cfg, "ip", "v4"))
        str(cfg, "dns").takeIf { it.isNotEmpty() }?.let { a += listOf("--dns", it) }
        str(cfg, "exitLoc").takeIf { it.isNotEmpty() }?.let { a += listOf("--exit-loc", it) }

        if (overMasque) {
            a += AetherTls.arguments(str(cfg, "fingerprint"))
            str(cfg, "masqueSni").takeIf { it.isNotEmpty() }?.let { a += listOf("--masque-sni", it) }
            if (h2) {
                a += "--h2"
                if (on(cfg, "fragment")) {
                    a += "--fragment"
                    str(cfg, "fragmentSize").takeIf { RANGE.matches(it) }?.let { a += listOf("--fragment-size", it) }
                    str(cfg, "fragmentDelay").takeIf { RANGE.matches(it) }?.let { a += listOf("--fragment-delay", it) }
                }
            }
            if (on(cfg, "ech")) {
                a += listOf("--ech", "auto")
                a += listOf("--ech-dns", str(cfg, "echDns", AetherKeysRunner.ECH_DNS))
                a += listOf("--ech-domain", str(cfg, "echDomain", AetherKeysRunner.ECH_DOMAIN))
            }
            // What goes ahead of every HTTP/3 handshake; auto is the core's own choice, and HTTP/2 makes none.
            if (!h2) str(cfg, "opener", "auto").takeIf { it != "auto" }?.let { a += listOf("--opener", it) }
            handshakeVia?.let { a += listOf("--handshake-via", it) }
        }

        when (protocol) {
            "gool" -> {
                // The outer hop is a MASQUE gateway, the inner one the WireGuard endpoint dialled inside the tunnel.
                endpoint(str(cfg, "wiwOuter"))?.let { a += listOf("--peer", it) }
                endpoint(str(cfg, "wiwInner"))?.let { a += listOf("--gool-peer", it) }
                str(cfg, "nat64").takeIf { it.isNotEmpty() }?.let { a += listOf("--nat64", it) }
            }
            "gool-classic", "mim" -> {
                val hop = if (protocol == "mim") "--mim" else "--wiw"
                val outer = endpoint(str(cfg, "wiwOuter"))
                val inner = endpoint(str(cfg, "wiwInner"))
                outer?.let { a += listOf("$hop-outer", it) }
                inner?.let { a += listOf("$hop-inner", it) }
                if (outer == null && inner == null) a += "$hop-scan"
            }
            else -> {
                val addr = str(cfg, "address").let { if (it.contains(':') && !it.startsWith("[")) "[$it]" else it }
                val port = str(cfg, "port")
                if (addr.isNotEmpty() && port.isNotEmpty()) {
                    endpoint("$addr:$port")?.let { a += listOf("--peer", it) }
                }
            }
        }

        when (tor) {
            "chain" -> a += "--tor"
            "reverse" -> a += "--tor-reverse"
            "only" -> a += "--tor-only"
        }
        if (tor != "off") {
            a += listOf("--tor-bind", "127.0.0.1:$TOR_PORT")
            val bridges = str(cfg, "torBridges", "auto")
            when (bridges) {
                "first" -> a += "--tor-bridges"
                "never" -> a += "--no-tor-bridges"
                "own" -> str(cfg, "torBridgeLines").lines().map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .forEach { a += listOf("--tor-bridge", it) }
            }
            // Where fetched bridges come from; with the profile's own lines, or none at all, nothing is fetched.
            if (bridges == "auto" || bridges == "first") {
                str(cfg, "torRelays", "auto").takeIf { it != "auto" }?.let { a += listOf("--tor-relays", it) }
            }
        }

        when (psiphon) {
            "chain" -> a += "--psiphon"
            "reverse" -> a += "--psiphon-reverse"
            "only" -> a += "--psiphon-only"
        }
        if (psiphon != "off") a += listOf("--psiphon-bind", "127.0.0.1:$PSIPHON_PORT")
        // The Psiphon that makes the HTTP/3 handshake takes these settings as well, but the exit country.
        if (psiphon != "off" || handshakeVia != null) {
            val mode = str(cfg, "psiphonMode", "auto")
            if (mode != "auto") a += listOf("--psiphon-mode", mode)
            if (mode != "direct") {
                val ips = str(cfg, "psiphonCdnIps")
                if (ips.isNotEmpty()) {
                    a += listOf("--psiphon-cdn-ips", ips)
                    str(cfg, "psiphonCdnSni").takeIf { it.isNotEmpty() }?.let { a += listOf("--psiphon-cdn-sni", it) }
                }
                val sets = str(cfg, "psiphonCdnSets").split(',').map { it.trim() }.filter { it in PSIPHON_CDN_SETS }
                if (sets.isNotEmpty()) a += listOf("--psiphon-cdn-sets", sets.joinToString(","))
            }
            if (psiphon != "off") {
                str(cfg, "psiphonRegion").uppercase().takeIf { it.isNotEmpty() }?.let { a += listOf("--psiphon-region", it) }
            }
            a += listOf("--psiphon-server-entries", BUNDLED_SERVER_ENTRIES)
        }
        a += "--quick-reconnect"
        configPath?.let { a += listOf("--config", it) }
        exitPort?.let { a += listOf("--upstream", "socks5://127.0.0.1:$it") }
        if (includeExtra) {
            str(cfg, "extra").split(Regex("\\s+")).filter { it.isNotEmpty() }.let { a += it }
        }
        return a
    }

    @Synchronized
    fun start(context: Context, profile: ProfileItem) {
        stop()
        AetherProcessEnvironment.platformError()?.let { error(it) }
        val bin = File(context.applicationInfo.nativeLibraryDir, LIB_NAME)
        if (!bin.canExecute()) error("Tunnel engine ($LIB_NAME) is not executable for this device ABI")
        val cfg = JsonUtil.parseString(profile.aetherConfig)
        val args = flags(
            cfg,
            File(context.filesDir, "aether.toml").absolutePath,
            EXIT_PORT.takeIf { usesExitNode(profile) },
        ).toMutableList()
        if (args.any { it.startsWith("--psiphon") }) {
            val helper = File(context.applicationInfo.nativeLibraryDir, AetherProcessEnvironment.PSIPHON_BINARY)
            if (!helper.canExecute()) error("Psiphon helper is unavailable for this CPU architecture")
            val option = args.indexOf("--psiphon-server-entries")
            if (option >= 0 && option + 1 < args.size) {
                val seedList = PsiphonServerList.entriesFile(context, context.filesDir)
                if (seedList != null) args[option + 1] = seedList.absolutePath
                else args.removeAt(option + 1).also { args.removeAt(option) }
            }
        }
        if (args.any { it.startsWith("--tor") }) {
            val helper = File(context.applicationInfo.nativeLibraryDir, AetherProcessEnvironment.TOR_TRANSPORT_BINARY)
            if (!helper.canExecute()) error("Tor transport helper is unavailable for this CPU architecture")
        }
        val cmd = mutableListOf(bin.absolutePath)
        cmd += args
        LogUtil.i(TAG, cmd.joinToString(" "))
        val pb = ProcessBuilder(cmd).directory(context.filesDir).redirectErrorStream(true)
        AetherProcessEnvironment.configure(context, pb)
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
