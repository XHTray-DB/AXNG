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
fun CdnScannerDialog(
    port: Int,
    onApply: (String) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    initialSni: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(CdnScannerSupport.Source.CLOUDFLARE) }
    var sni by remember {
        mutableStateOf(initialSni?.takeIf { it.isNotBlank() } ?: source.defaultSni.orEmpty())
    }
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
                runCatching { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } }
                    .getOrDefault(emptyList())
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
            val assetName = source.assetName ?: return@launch
            val ips = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open("cdn/$assetName").bufferedReader().use { reader ->
                        CdnScannerSupport.sampleIps(reader.readLines(), 500)
                    }
                }.getOrDefault(emptyList())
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
                    CdnScannerSupport.availableSources.forEach { item ->
                        TextButton(enabled = !scanning, onClick = {
                            source = item
                            if (initialSni.isNullOrBlank()) sni = item.defaultSni.orEmpty()
                        }) {
                            Text(if (item == source) "● ${item.label}" else item.label)
                        }
                    }
                }
                Text(CdnScannerSupport.unavailableSourcesMessage)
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
