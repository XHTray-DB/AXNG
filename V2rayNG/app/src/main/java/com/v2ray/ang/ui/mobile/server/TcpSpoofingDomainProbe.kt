package com.v2ray.ang.ui.mobile.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

internal data class TcpSpoofingProbeResult(
    val domain: String,
    val ip: String?,
    val latencyMillis: Long?,
)

/** Resolves the chosen spoof hostnames and measures TCP+TLS handshake latency to every answer. */
internal object TcpSpoofingDomainProbe {
    private const val TIMEOUT_MILLIS = 2_500
    private const val MAX_PARALLEL_PROBES = 12

    suspend fun resolveAndProbe(domains: List<String>, port: Int): List<TcpSpoofingProbeResult> {
        if (domains.isEmpty() || port !in 1..65_535) return emptyList()

        val endpoints = withContext(Dispatchers.IO) {
            domains.flatMap { domain ->
                val addresses = runCatching {
                    InetAddress.getAllByName(domain)
                        .mapNotNull { it.hostAddress?.substringBefore('%') }
                        .distinct()
                }.getOrDefault(emptyList())
                if (addresses.isEmpty()) {
                    listOf(domain to null)
                } else {
                    addresses.map { domain to it }
                }
            }
        }
        val semaphore = Semaphore(MAX_PARALLEL_PROBES)
        return coroutineScope {
            endpoints.map { (domain, ip) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        TcpSpoofingProbeResult(
                            domain = domain,
                            ip = ip,
                            latencyMillis = ip?.let { probeTls(it, port, domain) },
                        )
                    }
                }
            }.awaitAll()
        }
    }

    fun fastest(results: List<TcpSpoofingProbeResult>): TcpSpoofingProbeResult? =
        results.asSequence()
            .filter {
                it.ip != null && ':' !in it.ip &&
                    it.latencyMillis != null && it.latencyMillis >= 0L
            }
            .minByOrNull { it.latencyMillis!! }

    private fun probeTls(ip: String, port: Int, serverName: String): Long? = runCatching {
        val startedAt = System.nanoTime()
        Socket().use { raw ->
            raw.connect(InetSocketAddress(ip, port), TIMEOUT_MILLIS)
            raw.soTimeout = TIMEOUT_MILLIS
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(raw, serverName, port, true) as SSLSocket).use {
                it.startHandshake()
            }
        }
        (System.nanoTime() - startedAt) / 1_000_000
    }.getOrNull()
}
