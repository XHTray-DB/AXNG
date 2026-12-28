package com.v2ray.ang.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.JsonUtil

/** Applies profile-level options to the primary proxy outbound without round-tripping custom JSON. */
internal object CustomProfileConfigOverlay {
    private fun isProxyOutbound(outbound: JsonObject): Boolean {
        val protocol = outbound.get("protocol")?.takeIf { it.isJsonPrimitive }?.asString ?: return false
        return EConfigType.entries.any { type -> type.name.equals(protocol, ignoreCase = true) }
    }

    fun applyProfileOptions(config: JsonObject, profile: ProfileItem, globalMuxEnabled: Boolean = false) {
        val outbounds = config.get("outbounds")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        val proxyOutbound = outbounds.firstNotNullOfOrNull { element ->
            val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@firstNotNullOfOrNull null
            outbound.takeIf(::isProxyOutbound)
        } ?: return

        val protocol = proxyOutbound.get("protocol")?.takeIf { it.isJsonPrimitive }?.asString
        val muxSupported = CoreOutboundBuilder.supportsMuxProfileProtocol(protocol)
        val existingStream = proxyOutbound.get("streamSettings")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
        val network = existingStream?.get("network")?.takeIf { it.isJsonPrimitive }?.asString
        val isXdrive = network.equals(com.v2ray.ang.enums.NetworkType.XDRIVE.type, ignoreCase = true)
        val isXhttp = network.equals(com.v2ray.ang.enums.NetworkType.XHTTP.type, ignoreCase = true)
        val shouldApplyMux = muxSupported && !isXhttp &&
            (isXdrive || profile.muxEnabled != null || globalMuxEnabled)
        val mux = if (shouldApplyMux) {
            CoreOutboundBuilder.buildMuxForProfile(
                profile = profile,
                protocol = protocol,
                streamNetwork = network,
                muxEnabled = profile.muxEnabled ?: globalMuxEnabled,
            )
        } else {
            null
        }
        val settings = proxyOutbound.get("settings")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
        if (mux != null) {
            val targetSettings = settings ?: JsonObject().also { proxyOutbound.add("settings", it) }
            targetSettings.add("multiplex", JsonParser.parseString(JsonUtil.toJson(mux)))
        } else if (shouldApplyMux && !isXdrive) {
            settings?.remove("multiplex")
        }

        val dialMode = profile.dialMode?.trim()?.takeIf { it.isNotEmpty() }
        val tcpUserTimeout = TcpUserTimeoutRule.valueOf(profile)?.takeIf { it > 0 }
        val finalMask = profile.finalMask?.takeIf { it.isNotBlank() }?.let(JsonUtil::parseString)
        val cipherSuites = profile.cipherSuites?.trim()
            ?.replace(Regex("[,\\s]+"), ":")
            ?.takeIf { it.isNotEmpty() }
        if (dialMode == null && tcpUserTimeout == null && finalMask == null && cipherSuites == null) return

        val stream = existingStream
            ?: JsonObject().also { proxyOutbound.add("streamSettings", it) }

        if (dialMode != null || tcpUserTimeout != null) {
            val sockopt = stream.get("sockopt")
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?: JsonObject().also { stream.add("sockopt", it) }
            dialMode?.let { sockopt.addProperty("dialMode", it) }
            tcpUserTimeout?.let { sockopt.addProperty("tcpUserTimeout", it) }
        }
        finalMask?.let { stream.add("finalmask", it) }
        if (cipherSuites != null) {
            stream.get("tlsSettings")
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.addProperty("cipherSuites", cipherSuites)
        }
    }

    /** The native delay probe dials the first outbound directly and does not evaluate routing rules. */
    fun prepareForSpeedtest(config: JsonObject) {
        listOf("inbounds", "routing", "dns", "fakedns", "stats", "policy").forEach(config::remove)
        val outbounds = config.get("outbounds")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        val primary = outbounds.indexOfFirst { it.isJsonObject && isProxyOutbound(it.asJsonObject) }
        if (primary > 0) {
            val reordered = JsonArray()
            reordered.add(outbounds[primary])
            outbounds.forEachIndexed { index, outbound -> if (index != primary) reordered.add(outbound) }
            config.add("outbounds", reordered)
        }
        outbounds.forEach { element ->
            val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val stream = outbound.get("streamSettings")?.takeIf { it.isJsonObject }?.asJsonObject
            val network = stream?.get("network")?.takeIf { it.isJsonPrimitive }?.asString
            if (network.equals("xdrive", ignoreCase = true)) return@forEach
            outbound.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject?.remove("multiplex")
        }
    }
}
