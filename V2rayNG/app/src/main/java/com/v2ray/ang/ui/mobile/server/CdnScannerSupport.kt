package com.v2ray.ang.ui.mobile.server

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.GsonBuilder
import com.v2ray.ang.enums.EConfigType
import java.math.BigInteger
import java.net.InetAddress
import java.util.Random

internal object CdnScannerSupport {
    enum class Source(val label: String, val assetName: String?, val defaultSni: String?) {
        CLOUDFLARE("Cloudflare", "Cloudflare.txt", "speed.cloudflare.com"),
        BUNNY("Bunny", "Bunny.txt", "bunny.net"),
        FASTLY("Fastly", "Fastly.txt", "www.fastly.com"),
        GCORE("Gcore", "Gcore.txt", "gcore.com"),
        AKAMAI_UNAVAILABLE("Akamai (unavailable)", null, null),
        CDN77_UNAVAILABLE("CDN77 (unavailable)", null, null),
    }

    val availableSources = listOf(Source.CLOUDFLARE, Source.BUNNY, Source.FASTLY, Source.GCORE)
    val unavailableSources = listOf(Source.AKAMAI_UNAVAILABLE, Source.CDN77_UNAVAILABLE)
    const val unavailableSourcesMessage =
        "Akamai and CDN77 scanning is unavailable because neither has a public complete IP feed."

    data class IpAddress(val family: Int, val value: BigInteger) {
        fun asText(): String {
            val byteCount = if (family == 4) 4 else 16
            val raw = value.toByteArray()
            val bytes = ByteArray(byteCount)
            val copyFrom = (raw.size - byteCount).coerceAtLeast(0)
            val copyLength = (raw.size - copyFrom).coerceAtMost(byteCount)
            raw.copyInto(bytes, byteCount - copyLength, copyFrom, copyFrom + copyLength)
            return if (family == 4) {
                bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
            } else {
                InetAddress.getByAddress(bytes).hostAddress
            }
        }
    }

    data class IpRange(val family: Int, val first: BigInteger, val size: BigInteger) {
        val last: BigInteger get() = first + size - BigInteger.ONE
    }

    data class ScanTarget(val address: String, val port: Int, val sni: String?)

    sealed interface CustomTargetResult {
        data class Supported(val target: ScanTarget) : CustomTargetResult
        data object InvalidJson : CustomTargetResult
        data object Unsupported : CustomTargetResult
    }

    fun parseIp(value: String): IpAddress? {
        if (value.isEmpty() || value != value.trim() || '%' in value) return null
        if (':' in value) {
            // Only colon-containing IPv6 literals reach the resolver; asset hostnames never do.
            val bytes = runCatching { InetAddress.getByName(value).address }.getOrNull()
                ?.takeIf { it.size == 16 } ?: return null
            return IpAddress(6, BigInteger(1, bytes))
        }
        val octets = value.split('.')
        if (octets.size != 4) return null
        var number = BigInteger.ZERO
        for (octet in octets) {
            if (octet.isEmpty() || octet.any { !it.isDigit() }) return null
            val part = octet.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            number = number.shiftLeft(8).or(BigInteger.valueOf(part.toLong()))
        }
        return IpAddress(4, number)
    }

    fun parseRange(entry: String): IpRange? {
        val value = entry.trim()
        if (value.isEmpty()) return null
        val slash = value.indexOf('/')
        if (slash >= 0 && value.indexOf('/', slash + 1) >= 0) return null
        val addressText = if (slash < 0) value else value.substring(0, slash)
        val address = parseIp(addressText) ?: return null
        val width = if (address.family == 4) 32 else 128
        val prefix = if (slash < 0) width else {
            val rawPrefix = value.substring(slash + 1)
            if (rawPrefix.isEmpty() || rawPrefix.any { !it.isDigit() }) return null
            rawPrefix.toIntOrNull()?.takeIf { it in 0..width } ?: return null
        }
        val hostBits = width - prefix
        val size = BigInteger.ONE.shiftLeft(hostBits)
        val first = address.value.shiftRight(hostBits).shiftLeft(hostBits)
        return IpRange(address.family, first, size)
    }

    fun sampleIps(entries: List<String>, count: Int, random: Random = Random()): List<String> {
        if (count <= 0) return emptyList()
        val ranges = entries.mapNotNull(::parseRange)
        val total = ranges.fold(BigInteger.ZERO) { sum, range -> sum + range.size }
        if (total.signum() == 0) return emptyList()

        val result = LinkedHashSet<String>()
        val maxAttempts = count.toLong() * 20L
        var attempts = 0L
        while (result.size < count && attempts < maxAttempts) {
            attempts++
            var offset = randomBelow(total, random)
            var selected: IpRange? = null
            for (range in ranges) {
                if (offset < range.size) {
                    selected = range
                    break
                }
                offset -= range.size
            }
            val range = selected ?: continue
            result += IpAddress(range.family, range.first + offset).asText()
        }
        return result.toList()
    }

    fun inspectCustomConfig(raw: String): CustomTargetResult {
        val root = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return CustomTargetResult.InvalidJson
        val outbounds = root.get("outbounds")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return CustomTargetResult.Unsupported
        val proxy = outbounds.firstNotNullOfOrNull { element ->
            val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@firstNotNullOfOrNull null
            val protocol = outbound.stringValue("protocol") ?: return@firstNotNullOfOrNull null
            outbound.takeIf { isProxyProtocol(protocol) }
        } ?: return CustomTargetResult.Unsupported

        val protocol = proxy.stringValue("protocol")
        val settings = proxy.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject
        val endpoint = if (protocol.equals(EConfigType.WIREGUARD.name, ignoreCase = true)) {
            wireGuardEndpoint(settings)?.let { ScanTarget(it.first, it.second, null) }
        } else {
            endpointLocation(settings)?.let { location ->
                ScanTarget(location.addressObject.stringValue(location.addressField).orEmpty(), location.port, null)
            }
        } ?: return CustomTargetResult.Unsupported
        val (address, port) = endpoint.address to endpoint.port
        if (address.isBlank() || port !in 1..65535) return CustomTargetResult.Unsupported
        val stream = proxy.get("streamSettings")?.takeIf { it.isJsonObject }?.asJsonObject
        val tls = stream?.get("tlsSettings")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: stream?.get("realitySettings")?.takeIf { it.isJsonObject }?.asJsonObject
        val sni = tls?.stringValue("serverName")?.takeIf { it.isNotBlank() }
        return CustomTargetResult.Supported(ScanTarget(address, port, sni))
    }

    fun replacePrimaryAddress(raw: String, newAddress: String): String? {
        if (parseIp(newAddress) == null) return null
        return replacePrimaryTarget(raw, newAddress)
    }

    /** Replaces the first proxy endpoint with a DNS hostname or IP chosen by a DialMode probe. */
    fun replacePrimaryTarget(raw: String, newAddress: String): String? {
        if (parseIp(newAddress) == null && !isValidHostname(newAddress)) return null
        val root = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val outbounds = root.get("outbounds")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val proxy = outbounds.firstNotNullOfOrNull { element ->
            val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@firstNotNullOfOrNull null
            val protocol = outbound.stringValue("protocol") ?: return@firstNotNullOfOrNull null
            outbound.takeIf { isProxyProtocol(protocol) }
        } ?: return null
        val protocol = proxy.stringValue("protocol")
        val settings = proxy.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        if (protocol.equals(EConfigType.WIREGUARD.name, ignoreCase = true)) {
            val peers = settings.get("peers")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
            val peer = peers.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
            val endpoint = peer.stringValue("endpoint") ?: return null
            val parsed = splitEndpoint(endpoint) ?: return null
            peer.addProperty("endpoint", formatEndpoint(newAddress, parsed.second))
        } else {
            val location = endpointLocation(settings) ?: return null
            location.addressObject.addProperty(location.addressField, newAddress)
        }
        return GsonBuilder().setPrettyPrinting().create().toJson(root)
    }

    private fun isValidHostname(value: String): Boolean {
        if (value.isBlank() || value != value.trim() || value.length > 253 || value.endsWith('.')) return false
        return value.split('.').all { label ->
            label.isNotEmpty() && label.length <= 63 &&
                label.first().isLetterOrDigit() && label.last().isLetterOrDigit() &&
                label.all { it.isLetterOrDigit() || it == '-' }
        }
    }

    private data class EndpointLocation(
        val addressObject: JsonObject,
        val addressField: String,
        val port: Int,
    )

    /** Finds the first endpoint in standard Xray `address`/`port`, `vnext`, or `servers` shapes. */
    private fun endpointLocation(settings: JsonObject?): EndpointLocation? {
        settings ?: return null
        val candidates = buildList {
            add(settings)
            listOf("vnext", "servers").forEach { key ->
                settings.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject?.let { add(it) }
            }
        }
        return candidates.firstNotNullOfOrNull { candidate ->
            val addressField = when {
                candidate.stringValue("address") != null -> "address"
                candidate.stringValue("server") != null -> "server"
                else -> return@firstNotNullOfOrNull null
            }
            val port = candidate.intValue("port")?.takeIf { it in 1..65535 }
                ?: return@firstNotNullOfOrNull null
            EndpointLocation(candidate, addressField, port)
        }
    }

    private fun isProxyProtocol(protocol: String): Boolean = EConfigType.entries.any { type ->
        type != EConfigType.CUSTOM && type != EConfigType.CUSTOM_OUTBOUND &&
            type != EConfigType.POLICYGROUP && type != EConfigType.PROXYCHAIN &&
            type.name.equals(protocol, ignoreCase = true)
    }

    private fun wireGuardEndpoint(settings: JsonObject?): Pair<String, Int>? {
        val peers = settings?.get("peers")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val endpoint = peers.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            ?.stringValue("endpoint") ?: return null
        return splitEndpoint(endpoint)
    }

    private fun splitEndpoint(endpoint: String): Pair<String, Int>? {
        val address: String
        val portText: String
        if (endpoint.startsWith("[")) {
            val close = endpoint.indexOf(']')
            if (close < 0 || endpoint.getOrNull(close + 1) != ':') return null
            address = endpoint.substring(1, close)
            portText = endpoint.substring(close + 2)
        } else {
            if (endpoint.count { it == ':' } != 1) return null
            address = endpoint.substringBeforeLast(':')
            portText = endpoint.substringAfterLast(':')
        }
        val port = portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return address.takeIf { it.isNotBlank() }?.let { it to port }
    }

    private fun formatEndpoint(address: String, port: Int): String =
        if (':' in address) "[$address]:$port" else "$address:$port"

    private fun JsonObject.stringValue(name: String): String? = get(name)
        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
        ?.asString

    private fun JsonObject.intValue(name: String): Int? {
        val primitive = get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: return null
        return primitive.asString.toIntOrNull()
    }

    private fun randomBelow(limit: BigInteger, random: Random): BigInteger {
        if (limit == BigInteger.ONE) return BigInteger.ZERO
        var candidate: BigInteger
        do {
            candidate = BigInteger(limit.bitLength(), random)
        } while (candidate >= limit)
        return candidate
    }
}
