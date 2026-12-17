package com.v2ray.ang.ui.mobile.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

private val cdnSni = linkedMapOf(
    "Cloudflare" to "speed.cloudflare.com",
    "Akamai" to "www.akamai.com",
    "Gcore" to "gcore.com",
    "Fastly" to "www.fastly.com",
    "CDN77" to "www.cdn77.com",
    "Bunny" to "bunny.net",
)

/** Picks random host addresses, weighting each IPv4 range by its size. */
private fun randomIps(cidrs: List<String>, count: Int): List<String> {
    val ranges = cidrs.mapNotNull { line ->
        val parts = line.trim().split('/')
        val octets = parts[0].split('.').mapNotNull { it.toLongOrNull() }
        if (octets.size != 4) return@mapNotNull null
        val bits = parts.getOrNull(1)?.toIntOrNull() ?: 32
        val size = 1L shl (32 - bits)
        val base = octets.fold(0L) { acc, o -> (acc shl 8) or o }
        (base and (size - 1).inv()) to size
    }
    val total = ranges.sumOf { it.second }
    if (total == 0L) return emptyList()
    return List(count) {
        var n = (0 until total).random()
        val (base, _) = ranges.first { r -> (n < r.second).also { hit -> if (!hit) n -= r.second } }
        val ip = base + n
        "${ip shr 24 and 255}.${ip shr 16 and 255}.${ip shr 8 and 255}.${ip and 255}"
    }.distinct()
}

/** TCP + TLS handshake time in ms, or null when the address is not usable. */
private fun probe(ip: String, port: Int, sni: String): Long? = runCatching {
    val start = System.nanoTime()
    Socket().use { raw ->
        raw.connect(InetSocketAddress(ip, port), 2500)
        raw.soTimeout = 2500
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        (factory.createSocket(raw, sni, port, true) as SSLSocket).use { it.startHandshake() }
    }
    (System.nanoTime() - start) / 1_000_000
}.getOrNull()

@Composable
fun CdnScannerDialog(port: Int, onApply: (String) -> Unit, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cdn by remember { mutableStateOf("Cloudflare") }
    var sni by remember { mutableStateOf(cdnSni.getValue("Cloudflare")) }
    var job by remember { mutableStateOf<Job?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    val results = remember { mutableStateListOf<Pair<String, Long>>() }

    var domain by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    fun resolve() {
        job?.cancel()
        scanning = false
        results.clear()
        done = 0
        total = 0
        val host = domain.trim().removePrefix("https://").substringBefore('/')
        if (host.isEmpty()) return
        job = scope.launch {
            status = "Resolving..."
            val ips = withContext(Dispatchers.IO) {
                runCatching { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } }.getOrDefault(emptyList())
            }
            total = ips.size
            for (ip in ips) {
                val ms = withContext(Dispatchers.IO) { probe(ip, port, host) }
                done++
                results.add(ip to (ms ?: -1L))
            }
            status = if (ips.isEmpty()) "Not found" else "Tap an IP to use it"
        }
    }

    fun stop() {
        job?.cancel()
        scanning = false
    }

    fun start() {
        results.clear()
        done = 0
        total = 0
        scanning = true
        status = "Scanning..."
        job = scope.launch {
            val ips = withContext(Dispatchers.IO) {
                randomIps(context.assets.open("cdn/$cdn.txt").bufferedReader().readLines(), 500)
            }
            total = ips.size
            val limit = Semaphore(32)
            val host = sni.trim()
            coroutineScope {
                ips.map { ip ->
                    async {
                        limit.withPermit {
                            val ms = withContext(Dispatchers.IO) { probe(ip, port, host) }
                            done++
                            if (ms != null) {
                                val at = results.indexOfFirst { it.second > ms }
                                results.add(if (at < 0) results.size else at, ip to ms)
                            }
                        }
                    }
                }.awaitAll()
            }
            // The first pass is a single noisy sample: re-test the leaders and rank them
            // by success count, then by average time.
            status = "Re-testing the best..."
            val ranked = results.take(20).map { (ip, _) ->
                async {
                    val times = withContext(Dispatchers.IO) { List(4) { probe(ip, port, host) }.filterNotNull() }
                    Triple(ip, times.size, if (times.isEmpty()) -1L else times.sum() / times.size)
                }
            }.awaitAll().filter { it.second > 0 }.sortedWith(compareBy({ -it.second }, { it.third }))
            results.clear()
            results.addAll(ranked.map { it.first to it.third })
            val best = ranked.firstOrNull()?.first
            if (best != null) onApply(best)
            status = if (best != null) "Best applied: $best" else "No working IP"
            scanning = false
        }
    }

    AlertDialog(
        onDismissRequest = { stop(); onDismiss() },
        title = { Text("CDN Scanner") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(domain, { domain = it }, Modifier.weight(1f), label = { Text("Domain → IP") }, singleLine = true)
                    TextButton(enabled = !scanning, onClick = { resolve() }) { Text("Get IP") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    cdnSni.keys.forEach { name ->
                        TextButton(enabled = !scanning, onClick = { cdn = name; sni = cdnSni.getValue(name) }) {
                            Text(if (name == cdn) "● $name" else name)
                        }
                    }
                }
                OutlinedTextField(sni, { sni = it }, label = { Text("SNI") }, singleLine = true, enabled = !scanning)
                Text("$done / $total  —  $status", Modifier.padding(vertical = 8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    items(results) { (ip, ms) ->
                        Text(
                            if (ms < 0) "$ip    failed" else "$ip    $ms ms",
                            Modifier.fillMaxWidth().clickable { stop(); onPick(ip) }.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (scanning) stop() else start() }) { Text(if (scanning) "Stop" else "Scan") }
        },
        dismissButton = { TextButton(onClick = { stop(); onDismiss() }) { Text("Close") } }
    )
}
