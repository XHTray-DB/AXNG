package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.IPAPIInfo
import com.v2ray.ang.dto.UrlContentRequest
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException

object SpeedtestManager {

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
        var socket: Socket? = null
        val start = System.currentTimeMillis()

        try {
            socket = Socket()
            socket.connect(InetSocketAddress(url, port), timeoutMs)

            return System.currentTimeMillis() - start
        } catch (e: UnknownHostException) {
            LogUtil.e(AppConfig.TAG, "Unknown host: $url", e)
        } catch (e: IOException) {
            LogUtil.e(AppConfig.TAG, "socketConnectTime IOException: ${e.message}")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to establish socket connection to $url:$port", e)
        } finally {
            socket?.let { s ->
                try {
                    if (!s.isClosed) {
                        s.close()
                    }
                } catch (closeEx: IOException) {
                }
            }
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
