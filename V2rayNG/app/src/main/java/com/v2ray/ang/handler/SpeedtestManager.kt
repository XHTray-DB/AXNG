package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.IPAPIInfo
import com.v2ray.ang.dto.UrlContentRequest
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutionException
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

object SpeedtestManager {

    private val tcpingDnsExecutor = ThreadPoolExecutor(
        4,
        8,
        30L,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(128),
        ThreadFactory { runnable -> Thread(runnable, "AXNG-TCPing-DNS").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

    data class RemoteEndpointInfo(
        val country: String?,
        val ipAddress: String?,
        val ipv4: String? = null,
        val ipv6: String? = null,
    )

    /**
     * Measures the time taken to establish a TCP connection to a given URL and port.
     *
     * @param url The URL to connect to.
     * @param port The port to connect to.
     * @return The connection time in milliseconds, or -1 if the connection failed.
     */
    fun socketConnectTime(url: String, port: Int, timeoutMs: Int = 1500): Long {
        if (url.isBlank() || port !in 1..65535 || timeoutMs <= 0) return -1

        val startNanos = System.nanoTime()
        val deadlineNanos = startNanos + TimeUnit.MILLISECONDS.toNanos(timeoutMs.toLong())
        var resolveFuture: java.util.concurrent.Future<Array<InetAddress>>? = null
        try {
            resolveFuture = tcpingDnsExecutor.submit<Array<InetAddress>> { InetAddress.getAllByName(url) }
            val addresses = resolveFuture.get(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            var lastConnectError: IOException? = null
            for (address in addresses) {
                val remainingNanos = deadlineNanos - System.nanoTime()
                if (remainingNanos <= 0L) return -1
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(remainingNanos).coerceAtLeast(1L).toInt()
                val socket = Socket()
                try {
                    socket.connect(InetSocketAddress(address, port), remainingMs)
                    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(1L)
                } catch (e: IOException) {
                    lastConnectError = e
                } finally {
                    try {
                        socket.close()
                    } catch (_: IOException) {
                    }
                }
            }
            lastConnectError?.let { LogUtil.e(AppConfig.TAG, "socketConnectTime IOException: ${it.message}") }
        } catch (e: TimeoutException) {
            resolveFuture?.cancel(true)
            tcpingDnsExecutor.purge()
            LogUtil.w(AppConfig.TAG, "TCPing DNS resolution exceeded ${timeoutMs}ms")
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is UnknownHostException) {
                LogUtil.e(AppConfig.TAG, "Unknown host: $url", cause)
            } else {
                LogUtil.e(AppConfig.TAG, "TCPing address resolution failed", cause ?: e)
            }
        } catch (e: InterruptedException) {
            resolveFuture?.cancel(true)
            tcpingDnsExecutor.purge()
            Thread.currentThread().interrupt()
            LogUtil.w(AppConfig.TAG, "TCPing address resolution interrupted")
        } catch (e: RejectedExecutionException) {
            LogUtil.w(AppConfig.TAG, "TCPing DNS queue is full")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to establish socket connection to $url:$port", e)
        }
        return -1
    }

    fun getRemoteIPInfo(): RemoteEndpointInfo? {
        val url = MmkvManager.decodeSettingsString(AppConfig.PREF_IP_API_URL)
            .takeIf { !it.isNullOrBlank() } ?: AppConfig.IP_API_URL

        val proxyUsername = SettingsManager.getSocksUsername()
        val proxyPassword = SettingsManager.getSocksPassword()
        val httpPort = SettingsManager.getHttpPort()
        if (httpPort == 0) return null
        val content = HttpUtil.getUrlContent(
            UrlContentRequest(
                url = url,
                timeout = 5000,
                httpPort = httpPort,
                proxyUsername = proxyUsername,
                proxyPassword = proxyPassword,
            )
        ) ?: return null
        val ipInfo = JsonUtil.fromJsonSafe(content, IPAPIInfo::class.java)

        val genericIp = listOf(
            ipInfo?.ip,
            ipInfo?.clientIp,
            ipInfo?.ip_addr,
            ipInfo?.query,
            content.trim().takeIf(Utils::isPureIpAddress),
        ).firstOrNull { !it.isNullOrBlank() && Utils.isPureIpAddress(it.trim()) }
            ?.trim()
        val ipv4 = listOf(
            ipInfo?.ipv4,
            ipInfo?.ip4,
            ipInfo?.ip_v4,
            genericIp?.takeIf { !it.contains(':') },
        ).firstOrNull { !it.isNullOrBlank() && !it.contains(':') && Utils.isPureIpAddress(it.trim()) }
            ?.trim()
        var ipv6 = listOf(
            ipInfo?.ipv6,
            ipInfo?.ip6,
            ipInfo?.ip_v6,
            genericIp?.takeIf { it.contains(':') },
        ).firstOrNull { !it.isNullOrBlank() && it.contains(':') && Utils.isPureIpAddress(it.trim()) }
            ?.trim()

        if (ipv6 == null) {
            val ipv6Content = HttpUtil.getUrlContent(
                UrlContentRequest(
                    url = IPV6_ADDRESS_API_URL,
                    timeout = IPV6_LOOKUP_TIMEOUT_MS,
                    httpPort = httpPort,
                    proxyUsername = proxyUsername,
                    proxyPassword = proxyPassword,
                )
            )
            val ipv6Info = ipv6Content?.let { JsonUtil.fromJsonSafe(it, IPAPIInfo::class.java) }
            ipv6 = listOf(
                ipv6Info?.ipv6,
                ipv6Info?.ip6,
                ipv6Info?.ip_v6,
                ipv6Info?.ip,
                ipv6Content?.trim()?.takeIf { it.contains(':') },
            ).firstOrNull { !it.isNullOrBlank() && it.contains(':') && Utils.isPureIpAddress(it.trim()) }
                ?.trim()
        }

        val country = listOf(
            ipInfo?.country_code,
            ipInfo?.country,
            ipInfo?.countryCode,
            ipInfo?.location?.country_code,
        ).firstOrNull { !it.isNullOrBlank() }

        val preferredIp = ipv6 ?: ipv4 ?: genericIp
        return RemoteEndpointInfo(
            country = country,
            ipAddress = preferredIp,
            ipv4 = ipv4,
            ipv6 = ipv6,
        )
    }

    private const val IPV6_ADDRESS_API_URL = "https://api6.ipify.org?format=json"
    private const val IPV6_LOOKUP_TIMEOUT_MS = 2500
}
