package com.v2ray.ang.core

import android.content.Context
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ServerSocket

/**
 * Runs the Aether core only to find an endpoint: it starts the core with the profile's scan settings,
 * reads the endpoint the core announces in its log, and stops it at once.
 */
object AetherScanRunner {
    /** [inner] is set when the core announces two hops at once (WARP-in-WARP, MASQUE-in-MASQUE). */
    data class Endpoint(val address: String, val port: String, val inner: String? = null)

    private const val TIMEOUT_SECONDS = 120L

    // Only fresh selections are accepted. A cached gateway may be stale when the device is offline.
    private val ANNOUNCED = Regex(
        """selected (?:WireGuard endpoint|MASQUE gateway)\s+""" +
            """(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})(?=\s|$)"""
    )

    private const val EP = """(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})"""
    private val TWO_HOPS = Regex("""(?:using cloudflare edge|masque-in-masque ready:)\s+$EP\s+\(outer\)\s+and\s+(\S+)\s+\(inner\)""")
    private val PEER = Regex("""^(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})$""")
    private val TWO_HOP_PROTOCOLS = setOf("gool", "gool-classic", "mim")

    private val SCAN_VALUE_OPTIONS = setOf(
        "--psiphon-bind", "--psiphon-cdn-ips", "--psiphon-cdn-sni", "--psiphon-cdn-sets",
        "--psiphon-config", "--psiphon-dir", "--psiphon-http", "--psiphon-mode",
        "--psiphon-region", "--psiphon-server-entries", "--psiphon-tactics", "--psiphon-bin",
        "--tor-bind", "--tor-bridge", "--tor-bridge-file", "--tor-dir", "--tor-http",
        "--tor-relays", "--tor-relay-ports", "--tor-pt", "--tor-pt-dir",
    )

    /** Scans must ignore cached gateways, custom helper flags, and Tor/Psiphon relays. */
    internal fun freshScanArgs(args: List<String>): List<String> {
        val fresh = mutableListOf<String>()
        var index = 0
        while (index < args.size) {
            val arg = args[index]
            when {
                arg == "--quick-reconnect" || arg == "--no-quick-reconnect" -> index++
                arg == "--native-lib-dir" -> index += 2
                arg.startsWith("--tor") || arg.startsWith("--psiphon") ->
                    index += if (arg in SCAN_VALUE_OPTIONS) 2 else 1
                else -> { fresh += arg; index++ }
            }
        }
        return fresh + "--no-quick-reconnect"
    }

    /** Parse an endpoint only from a fresh selection log, never from a cached-gateway notice. */
    internal fun parseEndpointLine(line: String, protocol: String? = null): Endpoint? {
        if (line.contains("cached gateway", ignoreCase = true)) return null
        TWO_HOPS.find(line)?.let { m ->
            val outer = m.groupValues[1] to m.groupValues[2]
            val inner = parsePeer(m.groupValues[3]) ?: return null
            if (isValidPeer(outer.first, outer.second)) {
                return Endpoint(outer.first.removeSurrounding("[", "]"), outer.second, "${inner.first}:${inner.second}")
            }
            return null
        }
        if (protocol?.let { it in TWO_HOP_PROTOCOLS } == true) return null
        ANNOUNCED.find(line)?.let { m ->
            if (isValidPeer(m.groupValues[1], m.groupValues[2])) {
                return Endpoint(m.groupValues[1].removeSurrounding("[", "]"), m.groupValues[2])
            }
        }
        return null
    }

    private fun parsePeer(raw: String): Pair<String, String>? = PEER.matchEntire(raw)?.let {
        val address = it.groupValues[1]
        val port = it.groupValues[2]
        (address to port).takeIf { isValidPeer(address, port) }
    }

    private fun isValidPeer(address: String, port: String): Boolean {
        val numericPort = port.toIntOrNull() ?: return false
        return numericPort in 1..65535 && AetherRunner.endpoint("$address:$port") != null
    }

    /** The endpoint the core picks for [cfg], or null; [onLine] gets each line of its output, on a worker thread. */
    suspend fun scan(context: Context, cfg: JsonObject, onLine: (String) -> Unit): Endpoint? =
        withContext(Dispatchers.IO) {
            AetherProcessEnvironment.platformError()?.let {
                onLine(it)
                return@withContext null
            }
            if (AetherRunner.isRunning()) {
                onLine("Disconnect first: endpoint scan needs the tunnel engine to be idle.")
                return@withContext null
            }
            val bin = File(context.applicationInfo.nativeLibraryDir, AetherRunner.LIB_NAME)
            if (!bin.canExecute()) {
                onLine("Tunnel engine (${AetherRunner.LIB_NAME}) is not executable for this device ABI")
                return@withContext null
            }
            // Only the scan itself: no fixed peer, no Tor or Psiphon, no exit-node.
            val scanCfg = cfg.deepCopy().apply {
                addProperty("address", "")
                addProperty("port", "")
                // A scan finds the outer hop afresh; the inner one stays only where no scan looks for it (gool).
                addProperty("wiwOuter", "")
                if (get("protocol")?.takeIf { it.isJsonPrimitive }?.asString != "gool") addProperty("wiwInner", "")
                addProperty("tor", "off")
                addProperty("psiphon", "off")
                addProperty("handshakeVia", "")
            }
            val scanProtocol = scanCfg.get("protocol")?.takeIf { it.isJsonPrimitive }?.asString ?: "wg"
            // User extras can force stale peers or override the selected protocol, so scans omit them.
            val args = freshScanArgs(
                AetherRunner.flags(
                    scanCfg,
                    File(context.filesDir, "aether.toml").absolutePath,
                    null,
                    includeExtra = false,
                ),
            ).toMutableList()
            // A free port of its own, so the scan never clashes with the profile's.
            val bindAt = args.indexOf("--bind")
            if (bindAt >= 0 && bindAt + 1 < args.size) {
                args[bindAt + 1] = "127.0.0.1:" + ServerSocket(0).use { it.localPort }
            }
            var process: Process? = null
            try {
                val pb = ProcessBuilder(listOf(bin.absolutePath) + args).directory(context.filesDir).redirectErrorStream(true)
                AetherProcessEnvironment.configure(context, pb)
                val p = pb.start()
                process = p
                try { p.outputStream.close() } catch (_: Exception) {}
                val watchdog = Thread {
                    try {
                        Thread.sleep(TIMEOUT_SECONDS * 1000)
                        onLine("Timed out after $TIMEOUT_SECONDS s")
                        p.destroyForcibly()
                    } catch (_: InterruptedException) {
                    }
                }.apply { isDaemon = true; start() }
                try {
                    p.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            onLine(line)
                            parseEndpointLine(line, scanProtocol)?.let { return@withContext it }
                        }
                    }
                } finally {
                    watchdog.interrupt()
                }
                onLine("The core exited (code ${runCatching { p.waitFor() }.getOrNull()}) without announcing an endpoint")
                null
            } catch (e: Exception) {
                onLine("Failed: ${e.message ?: e.javaClass.simpleName}")
                null
            } finally {
                process?.destroyForcibly()
            }
        }
}
