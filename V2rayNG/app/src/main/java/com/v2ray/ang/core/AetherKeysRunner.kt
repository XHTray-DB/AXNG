package com.v2ray.ang.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Gets new WARP keys: runs the Aether binary with `--register`, which registers the keys and ends. The new key
 * files are gathered in a folder of their own and moved over the ones in use only when the run succeeds, so a
 * failed run leaves the old keys alone.
 */
object AetherKeysRunner {

    const val ECH_DNS = "udp://1.1.1.1"
    const val ECH_DOMAIN = "cloudflare-ech.com"

    enum class Kind(val label: String, val register: String) {
        ALL("All", "all"),
        WIREGUARD("WireGuard", "wg"),
        MASQUE("MASQUE", "masque"),
        GOOL("WARP-in-WARP", "gool-classic"),
        MIM("MASQUE-in-MASQUE", "mim"),
        WG_OVER_MASQUE("WireGuard over MASQUE", "gool"),
    }

    data class Settings(
        val kind: Kind = Kind.ALL,
        val apiAddress: String = "",
        val apiSni: String = "",
        val apiHost: String = "",
        val fragment: Boolean = false,
        val ech: Boolean = false,
    )

    /** Names of the key files by what they hold, as the core writes them. */
    private val KEY_LABELS = linkedMapOf(
        "aether-wg.toml" to "WireGuard key",
        "aether-wg-secondary.toml" to "WireGuard inner hop key",
        "aether-masque.toml" to "MASQUE key",
        "aether-masque-secondary.toml" to "MASQUE inner hop key",
        "aether-masque-gool.toml" to "WireGuard over MASQUE key",
    )

    private val identityField = Regex("""^(device_id|ipv4|ipv6)\s*=\s*"([^"]*)"$""")

    fun arguments(s: Settings): List<String> = buildList {
        addAll(listOf("--register", s.kind.register))
        s.apiAddress.trim().takeIf { it.isNotEmpty() }?.let { addAll(listOf("--api-address", it)) }
        s.apiSni.trim().takeIf { it.isNotEmpty() }?.let { addAll(listOf("--api-sni", it)) }
        s.apiHost.trim().takeIf { it.isNotEmpty() }?.let { addAll(listOf("--api-host", it)) }
        if (s.fragment) add("--fragment")
        if (s.ech) addAll(listOf("--ech", "auto", "--ech-dns", ECH_DNS, "--ech-domain", ECH_DOMAIN))
    }

    /** The command line as the page shows it. */
    fun command(args: List<String>): String =
        "axng-tunnel " + args.joinToString(" ") { if (it.isEmpty() || it.any(Char::isWhitespace)) "\"$it\"" else it }

    /** The arguments of a command line written by hand: split on spaces, quotes keep words whole; a leading "aether" goes. */
    fun parseCommand(text: String): List<String> {
        val words = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        var has = false
        for (c in text) {
            when {
                c == '"' -> { quoted = !quoted; has = true }
                c.isWhitespace() && !quoted -> if (has) { words += cur.toString(); cur.clear(); has = false }
                else -> { cur.append(c); has = true }
            }
        }
        if (has) words += cur.toString()
        return when (words.firstOrNull()) {
            "aether", "axng-tunnel" -> words.drop(1)
            else -> words
        }
    }

    /** The keys in use, one line each. */
    suspend fun keysInUse(context: Context): List<String> = withContext(Dispatchers.IO) {
        KEY_LABELS.mapNotNull { (file, label) ->
            val f = File(context.filesDir, file).takeIf { it.isFile } ?: return@mapNotNull null
            val fields = mutableMapOf<String, String>()
            f.readLines().forEach { line ->
                identityField.matchEntire(line.trim())?.destructured?.let { (k, v) -> fields.putIfAbsent(k, v) }
            }
            val id = fields["device_id"] ?: return@mapNotNull null
            "$label: device ${id.take(8)}\u2026, IPv4 ${fields["ipv4"].orEmpty()}, IPv6 ${fields["ipv6"].orEmpty()}"
        }
    }

    /** Runs the core on [args]; true when new keys replaced the old ones. [onLine] gets each line of its output, on a worker thread. */
    suspend fun run(context: Context, args: List<String>, onLine: (String) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            AetherProcessEnvironment.platformError()?.let {
                onLine(it)
                return@withContext false
            }
            val bin = File(context.applicationInfo.nativeLibraryDir, AetherRunner.LIB_NAME)
            if (!bin.canExecute()) {
                onLine("Tunnel engine (${AetherRunner.LIB_NAME}) is not executable for this device ABI")
                return@withContext false
            }
            val work = File(context.filesDir, "aether-renewal")
            work.deleteRecursively()
            work.mkdirs()
            try {
                val pb = ProcessBuilder(listOf(bin.absolutePath) + args).directory(work).redirectErrorStream(true)
                AetherProcessEnvironment.configure(context, pb, work)
                val p = pb.start()
                try { p.outputStream.close() } catch (_: Exception) {}
                val reader = Thread {
                    try { p.inputStream.bufferedReader().forEachLine(onLine) } catch (_: Exception) {}
                }.apply { isDaemon = true; start() }
                if (!p.waitFor(180, TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    onLine("Timed out after 180 s; the old keys stay")
                    return@withContext false
                }
                reader.join(2000)
                val keys = work.listFiles { f -> f.name.startsWith("aether-") && f.name.endsWith(".toml") }.orEmpty()
                if (p.exitValue() != 0 || keys.isEmpty()) {
                    onLine("No new keys (exit code ${p.exitValue()}); the old ones stay")
                    return@withContext false
                }
                keys.forEach { it.copyTo(File(context.filesDir, it.name), overwrite = true) }
                true
            } catch (e: Exception) {
                onLine("Failed: ${e.message ?: e.javaClass.simpleName}")
                false
            } finally {
                work.deleteRecursively()
            }
        }
}
