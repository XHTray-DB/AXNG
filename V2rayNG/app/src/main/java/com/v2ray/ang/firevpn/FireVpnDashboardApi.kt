package com.v2ray.ang.firevpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal data class FireVpnLocation(
    val code: String,
    val name: String,
    val city: String,
    val recommended: Boolean,
    val pingMs: Int,
    val pingError: String,
)

internal data class FireVpnDashboardSnapshot(
    val accountCount: Int,
    val enabledAccountCount: Int,
    val accountsNeedingSignIn: Int,
    val accountStateCode: String,
    val selectedCountry: String,
    val selectedLocationName: String,
    val locations: List<FireVpnLocation>,
) {
    val needsAccountAttention: Boolean
        get() = accountCount == 0 || accountStateCode == "no_usable_account" ||
            (accountCount > 0 && enabledAccountCount == 0) ||
            (enabledAccountCount > 0 && accountsNeedingSignIn == enabledAccountCount)
}

internal enum class FireVpnSelectionMode { RECOMMENDED, FASTEST, MANUAL }

internal fun fireVpnSelectionMode(country: String): FireVpnSelectionMode = when (country.trim()) {
    "" -> FireVpnSelectionMode.RECOMMENDED
    "fastest" -> FireVpnSelectionMode.FASTEST
    else -> FireVpnSelectionMode.MANUAL
}

internal fun buildFireVpnAccountsUrl(address: String, path: String): String {
    require(isValidFireVpnDashboardAddress(address)) { "FireVPN returned an invalid local dashboard address" }
    require(path.startsWith("/app/login/") && !path.contains("..") &&
        !path.contains('\\') && !path.contains('?') && !path.contains('#')) {
        "FireVPN returned an invalid sign-in path"
    }
    val code = path.removePrefix("/app/login/")
    require(code.isNotBlank() && '/' !in code) { "FireVPN returned an invalid sign-in path" }
    // The fragment selects the Accounts page after the one-use local sign-in link redirects.
    return "http://$address$path#accounts"
}

internal fun isValidFireVpnDashboardAddress(address: String): Boolean {
    val match = Regex("^127\\.0\\.0\\.1:([0-9]{1,5})$").matchEntire(address) ?: return false
    val port = match.groupValues[1].toIntOrNull() ?: return false
    return port in 1..65535
}

internal class FireVpnDashboardApi(context: Context, private val address: String) {
    private val appContext = context.applicationContext
    private val tokenFile = File(appContext.filesDir, "firevpn/local-api.token")

    init {
        require(isValidFireVpnDashboardAddress(address)) {
            "FireVPN returned an invalid local dashboard address"
        }
    }

    fun loadSnapshot(): FireVpnDashboardSnapshot {
        val status = requestJson("GET", "/api/status")
        val accounts = requestJson("GET", "/api/accounts").optJSONArray("accounts") ?: JSONArray()
        val locationsJson = requestJson("GET", "/api/locations")
        val settings = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        val proxySettings = settings.optJSONObject("proxy") ?: JSONObject()
        val statusState = status.optJSONObject("state") ?: JSONObject()
        val statusProxy = status.optJSONObject("proxy") ?: JSONObject()
        val accountStateCode = statusState.optString("code")
        var enabled = 0
        var needsSignIn = 0
        for (index in 0 until accounts.length()) {
            val account = accounts.optJSONObject(index) ?: continue
            if (account.optBoolean("enabled")) {
                enabled++
                if (account.optString("status") == "reauth_required" ||
                    account.optString("reason_code") == "not_entitled") {
                    needsSignIn++
                }
            }
        }
        val locations = parseFireVpnLocations(locationsJson)
        return FireVpnDashboardSnapshot(
            accountCount = accounts.length(),
            enabledAccountCount = enabled,
            accountsNeedingSignIn = needsSignIn,
            accountStateCode = accountStateCode,
            selectedCountry = proxySettings.optString("country"),
            selectedLocationName = status.optString("selection_name").ifBlank {
                statusProxy.optString("country_name")
            },
            locations = locations,
        )
    }

    fun createAccountsUrl(): String {
        val answer = requestJson("POST", "/api/session/link", JSONObject())
        return buildFireVpnAccountsUrl(address, answer.optString("path"))
    }

    fun setLocation(country: String) {
        require(country.isEmpty() || country == "fastest" || country.matches(Regex("[A-Za-z0-9_-]{1,16}"))) {
            "FireVPN returned an invalid location code"
        }
        requestJson("POST", "/api/location", JSONObject().put("country", country))
    }

    private fun parseFireVpnLocations(payload: JSONObject): List<FireVpnLocation> {
        val array = payload.optJSONArray("locations") ?: JSONArray()
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val code = item.optString("code")
                if (code.isBlank()) continue
                add(
                    FireVpnLocation(
                        code = code,
                        name = item.optString("name").ifBlank { code },
                        city = item.optString("city"),
                        recommended = item.optBoolean("recommended"),
                        pingMs = item.optInt("ping_ms"),
                        pingError = item.optString("ping_error").ifBlank { item.optString("error") },
                    )
                )
            }
        }
    }

    private fun requestJson(method: String, path: String, body: JSONObject? = null): JSONObject {
        val token = tokenFile.readText().trim()
        check(token.isNotBlank()) { "FireVPN's local API token is missing" }
        val connection = (URL("http://$address$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 10_000
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Local-Token", token)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            check(code in 200..299) { "FireVPN local API request failed (HTTP $code)" }
            val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
            return if (responseBody.isBlank()) JSONObject() else JSONObject(responseBody)
        } finally {
            connection.disconnect()
        }
    }
}
