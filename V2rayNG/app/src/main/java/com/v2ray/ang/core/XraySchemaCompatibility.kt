package com.v2ray.ang.core

import com.google.gson.JsonArray

/** Return a clear error rather than letting Xray 26.12+ or Gson silently drop legacy fields. */
internal fun legacyXrayOutboundSchemaError(outbounds: JsonArray?): String? {
    if (outbounds == null) return null

    outbounds.forEachIndexed { index, element ->
        val outbound = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
        val protocol = outbound.get("protocol")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString
            ?.lowercase()
            .orEmpty()
        val tag = outbound.get("tag")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString
            ?.takeIf { it.isNotBlank() }
        val label = tag?.let { "Outbound '$it'" } ?: "Outbound at index $index"

        if (outbound.has("mux")) {
            return "$label uses legacy top-level `mux`; Xray 26.12+ requires `settings.multiplex`. No automatic conversion was applied."
        }

        val settings = outbound.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
        if (protocol in setOf("vless", "vmess") && settings.has("vnext")) {
            return "$label uses legacy `settings.vnext`; Xray 26.12+ requires flat `settings.address`, `port`, and user fields. No automatic conversion was applied."
        }
        if (protocol in setOf("http", "socks", "shadowsocks", "trojan") && settings.has("servers")) {
            return "$label uses legacy `settings.servers`; Xray 26.12+ requires flat `settings.address`, `port`, and credential fields. No automatic conversion was applied."
        }
    }

    return null
}
