package com.v2ray.ang.ui.mobile.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.v2ray.ang.R
import com.v2ray.ang.ui.mobile.compose.FormDropdownField
import com.v2ray.ang.ui.mobile.compose.FormTextField

/**
 * Core-only fields as separate inputs. They are stored in the same `coreExtra` JSON string as before
 * ({ "sockopt": {...}, "tlsHandshakeTimeout": N }), so share links and saved profiles stay compatible.
 * Keys this screen does not edit (for example sockopt.dialMode, which has its own field) are kept as is.
 */
private fun parseExtra(raw: String): JsonObject =
    try {
        if (raw.isBlank()) JsonObject() else JsonParser.parseString(raw).asJsonObject
    } catch (e: Exception) {
        JsonObject()
    }

private fun JsonObject.child(name: String): JsonObject? =
    get(name)?.takeIf { it.isJsonObject }?.asJsonObject

private fun JsonObject.str(name: String): String =
    get(name)?.takeIf { it.isJsonPrimitive }?.asString ?: ""

/** Sets or removes [key] inside the object at [path]; empty parents are dropped. */
private fun JsonObject.put(path: List<String>, key: String, value: com.google.gson.JsonElement?) {
    if (path.isEmpty()) {
        if (value == null) remove(key) else add(key, value)
        return
    }
    val head = path.first()
    val child = child(head) ?: JsonObject()
    child.put(path.drop(1), key, value)
    if (child.size() == 0) remove(head) else add(head, child)
}

private fun JsonObject.at(path: List<String>): JsonObject? {
    var cur: JsonObject? = this
    for (p in path) cur = cur?.child(p)
    return cur
}

private fun numberOrNull(text: String) = text.trim().toLongOrNull()?.let { com.google.gson.JsonPrimitive(it) }

@Composable
internal fun CoreExtraFields(value: String, onChange: (String) -> Unit) {
    val obj = parseExtra(value)

    fun update(path: List<String>, key: String, element: com.google.gson.JsonElement?) {
        val next = parseExtra(value)
        next.put(path, key, element)
        onChange(if (next.size() == 0) "" else next.toString())
    }

    @Composable
    fun NumberField(label: String, path: List<String>, key: String) {
        FormTextField(
            label,
            obj.at(path)?.str(key) ?: "",
            { update(path, key, numberOrNull(it)) },
            keyboardType = KeyboardType.Number
        )
    }

    @Composable
    fun TextField(label: String, path: List<String>, key: String) {
        FormTextField(
            label,
            obj.at(path)?.str(key) ?: "",
            { update(path, key, it.takeIf { s -> s.isNotBlank() }?.let { s -> com.google.gson.JsonPrimitive(s) }) }
        )
    }

    @Composable
    fun BoolField(label: String, path: List<String>, key: String) {
        val current = obj.at(path)?.get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: "default"
        FormDropdownField(
            label, current, listOf("default", "true", "false"),
            { update(path, key, if (it == "default") null else com.google.gson.JsonPrimitive(it == "true")) }
        )
    }

    val sockopt = listOf("sockopt")
    val happy = listOf("sockopt", "happyEyeballs")

    NumberField(stringResource(R.string.core_extra_tcp_keepalive_count), sockopt, "tcpKeepAliveCount")
    NumberField(stringResource(R.string.core_extra_tcp_handshake_timeout), sockopt, "tcpHandshakeTimeout")
    NumberField(stringResource(R.string.core_extra_tls_handshake_timeout), emptyList(), "tlsHandshakeTimeout")

    // fallback is an object; keep the text locally while it is not valid JSON yet.
    val fallbackJson = obj.at(sockopt)?.child("fallback")?.toString() ?: ""
    var fallbackText by remember { mutableStateOf(fallbackJson) }
    val fallbackInvalid = fallbackText.isNotBlank() && try {
        JsonParser.parseString(fallbackText).isJsonObject.not()
    } catch (e: Exception) {
        true
    }
    FormTextField(
        stringResource(R.string.core_extra_fallback),
        fallbackText,
        {
            fallbackText = it
            if (it.isBlank()) {
                update(sockopt, "fallback", null)
            } else {
                try {
                    JsonParser.parseString(it).takeIf { e -> e.isJsonObject }?.let { e -> update(sockopt, "fallback", e) }
                } catch (_: Exception) {
                }
            }
        },
        isError = fallbackInvalid,
        supportingText = if (fallbackInvalid) stringResource(R.string.core_extra_invalid_json) else null
    )

    BoolField(stringResource(R.string.core_extra_he_prioritize_ipv6), happy, "prioritizeIPv6")
    NumberField(stringResource(R.string.core_extra_he_max_concurrent_try), happy, "maxConcurrentTry")
    NumberField(stringResource(R.string.core_extra_he_try_delay_ms), happy, "tryDelayMs")
    NumberField(stringResource(R.string.core_extra_he_interleave), happy, "interleave")
    TextField(stringResource(R.string.core_extra_he_success_definition), happy, "successDefinition")
    BoolField(stringResource(R.string.core_extra_he_assurance_first_interleave), happy, "assuranceFirstInterleave")
}
