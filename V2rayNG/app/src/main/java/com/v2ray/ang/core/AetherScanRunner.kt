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

    // The core's own log lines: "selected WireGuard endpoint 1.2.3.4:2408", "selected MASQUE gateway ...",
    // "using cloudflare edge ..." and "cached gateway ... still works".
    private val ANNOUNCED = Regex(
        """(?:selected (?:WireGuard endpoint|MASQUE gateway)|using cloudflare edge|cached gateway)\s+""" +
            """(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})"""
    )

    private const val EP = """(\[[0-9a-fA-F:]+\]|\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5})"""
    private val TWO_HOPS = Regex("""(?:using cloudflare edge|masque-in-masque ready:)\s+$EP\s+\(outer\)\s+and\s+(\S+)\s+\(inner\)""")

    /** The endpoint the core picks for [cfg], or null; [onLine] gets each line of its output, on a worker thread. */
    suspend fun scan(context: Context, cfg: JsonObject, onLine: (String) -> Unit): Endpoint? =
        withContext(Dispatchers.IO) {
            if (AetherRunner.isRunning()) {
                onLine("Disconnect first: the scan needs the Aether core to itself.")
                return@withContext null
            }
            val bin = File(context.applicationInfo.nativeLibraryDir, AetherRunner.LIB_NAME)
            if (!bin.exists()) {
                onLine("Aether binary (${AetherRunner.LIB_NAME}) is not bundled for this device ABI")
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
            }
            val args = AetherRunner.flags(scanCfg, File(context.filesDir, "aether.toml").absolutePath, null).toMutableList()
            // A free port of its own, so the scan never clashes with the profile's.
            val bindAt = args.indexOf("--bind")
            if (bindAt >= 0 && bindAt + 1 < args.size) {
                args[bindAt + 1] = "127.0.0.1:" + ServerSocket(0).use { it.localPort }
            }
            var process: Process? = null
            try {
                val pb = ProcessBuilder(listOf(bin.absolutePath) + args).directory(context.filesDir).redirectErrorStream(true)
                pb.environment()["HOME"] = context.filesDir.absolutePath
                pb.environment()["AETHER_LOG_LEVEL"] = "info"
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
                            TWO_HOPS.find(line)?.let { m ->
                                return@withContext Endpoint(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                            }
                            ANNOUNCED.find(line)?.let { m ->
                                return@withContext Endpoint(m.groupValues[1], m.groupValues[2])
                            }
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
