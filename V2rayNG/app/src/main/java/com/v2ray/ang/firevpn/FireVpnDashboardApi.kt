package com.v2ray.ang.firevpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class FireVpnLocation(
    val code: String,
    val name: String,
    val city: String,
    val recommended: Boolean,
    val pingMs: Int,
    val pingError: String,
)

/** No email or other account-identifying data is exposed by the native list. */
internal data class FireVpnAccount(
    val id: String,
    val enabled: Boolean,
    val active: Boolean,
    val status: String,
    val reasonCode: String,
)

internal data class FireVpnConnectionTest(
    val atMillis: Long?,
    val ok: Boolean,
    val httpStatus: Int,
    val tunnelMs: Long,
    val tlsMs: Long,
    val responseMs: Long,
    val totalMs: Long,
)

internal data class FireVpnDashboardSnapshot(
    val accountCount: Int,
    val enabledAccountCount: Int,
    val accountsNeedingSignIn: Int,
    val accountStateCode: String,
    val selectedCountry: String,
    val selectedLocationName: String,
    val locations: List<FireVpnLocation>,
    val accounts: List<FireVpnAccount>,
    val connectionPhase: String,
    val proxyTransport: String,
    val proxyStartedAtMillis: Long?,
    val proxyIsSleeping: Boolean,
    val uploadRateBytesPerSecond: Long,
    val downloadRateBytesPerSecond: Long,
    val passSecondsUntilRenewal: Long,
    val lastConnectionTest: FireVpnConnectionTest?,
) {
    val needsAccountAttention: Boolean
        get() = accountCount == 0 || accountStateCode == "no_usable_account" ||
            (accountCount > 0 && enabledAccountCount == 0) ||
            (enabledAccountCount > 0 && accountsNeedingSignIn == enabledAccountCount)

    val activeAccountReady: Boolean
        get() = accounts.any { it.active && it.enabled && it.status == "ready" }
}

internal enum class FireVpnSelectionMode { RECOMMENDED, FASTEST, MANUAL }

internal fun fireVpnSelectionMode(country: String): FireVpnSelectionMode = when (country.trim()) {
    "" -> FireVpnSelectionMode.RECOMMENDED
    "fastest" -> FireVpnSelectionMode.FASTEST
    else -> FireVpnSelectionMode.MANUAL
}

internal fun isValidFireVpnDashboardAddress(address: String): Boolean {
    val match = Regex("^127\\.0\\.0\\.1:([0-9]{1,5})$").matchEntire(address) ?: return false
    val port = match.groupValues[1].toIntOrNull() ?: return false
    return port in 1..65535
}

internal fun isValidFireVpnSessionToken(token: String): Boolean =
    Regex("^[0-9a-fA-F]{64}$").matches(token)

internal fun isAllowedFireVpnLoginUrl(url: String): Boolean = runCatching {
    val uri = java.net.URI(url)
    uri.scheme.equals("https", ignoreCase = true) &&
        uri.host.equals("accounts.firefox.com", ignoreCase = true) &&
        uri.userInfo == null && uri.port in listOf(-1, 443)
}.getOrDefault(false)

internal fun parseFireVpnTimestampMillis(value: String): Long? = runCatching {
    val match = Regex("^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.\\d+)?(Z|[+-]\\d{2}:?\\d{2})$")
        .matchEntire(value) ?: return null
    val offset = match.groupValues[2]
    val zoneId = if (offset == "Z") "UTC" else "GMT${offset.replace(Regex("(\\d{2})(\\d{2})$"), "$1:$2") }"
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone(zoneId)
    }.parse(match.groupValues[1])?.time
}.getOrNull()

internal class FireVpnDashboardApi(context: Context, private val address: String) {
    private val appContext = context.applicationContext
    private val tokenFile = File(appContext.filesDir, "firevpn/local-api.token")

    init {
        require(isValidFireVpnDashboardAddress(address)) {
            "The local connection address is invalid"
        }
    }

    fun loadSnapshot(): FireVpnDashboardSnapshot {
        val status = requestJson("GET", "/api/status")
        val accountsJson = requestJson("GET", "/api/accounts").optJSONArray("accounts") ?: JSONArray()
        val locationsJson = requestJson("GET", "/api/locations")
        val settings = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        val proxySettings = settings.optJSONObject("proxy") ?: JSONObject()
        val statusState = status.optJSONObject("state") ?: JSONObject()
        val statusProxy = status.optJSONObject("proxy") ?: JSONObject()
        val traffic = status.optJSONObject("traffic") ?: JSONObject()
        val pass = status.optJSONObject("pass") ?: JSONObject()
        val accounts = parseAccounts(accountsJson)
        val needsSignIn = accounts.count {
            it.enabled && (it.status == "reauth_required" || it.reasonCode == "not_entitled")
        }
        return FireVpnDashboardSnapshot(
            accountCount = accountsJson.length(),
            enabledAccountCount = accounts.count(FireVpnAccount::enabled),
            accountsNeedingSignIn = needsSignIn,
            accountStateCode = statusState.optString("code"),
            selectedCountry = proxySettings.optString("country"),
            selectedLocationName = status.optString("selection_name").ifBlank {
                statusProxy.optString("country_name")
            },
            locations = parseFireVpnLocations(locationsJson),
            accounts = accounts,
            connectionPhase = statusState.optString("phase"),
            proxyTransport = statusProxy.optString("transport"),
            proxyStartedAtMillis = parseFireVpnTimestampMillis(statusProxy.optString("started_at")),
            proxyIsSleeping = statusProxy.optString("sleeping_since").isNotBlank(),
            uploadRateBytesPerSecond = traffic.optLong("up_rate"),
            downloadRateBytesPerSecond = traffic.optLong("down_rate"),
            passSecondsUntilRenewal = pass.optLong("seconds_until_expiry"),
            lastConnectionTest = status.optJSONObject("last_test")?.let(::parseConnectionTest),
        )
    }

    fun testConnection(): FireVpnConnectionTest =
        parseConnectionTest(requestJson("POST", "/api/test", JSONObject()))

    fun restartProxy() {
        requestJson("POST", "/api/proxy/restart", JSONObject())
    }

    fun openBrowserSignInProxy(): String {
        val response = requestJson("POST", "/api/signin/browser/proxy", JSONObject().put("port", 0))
        val proxyAddress = response.optString("address")
        require(isValidFireVpnDashboardAddress(proxyAddress)) {
            "The in-app sign-in proxy returned an invalid local address"
        }
        return proxyAddress
    }

    fun closeBrowserSignInProxy() {
        requestJson("DELETE", "/api/signin/browser/proxy")
    }

    fun startBrowserSignIn(email: String, sessionToken: String): FireVpnSignInState {
        require(email.isNotBlank() && email.length <= 320) { "The account sign-in did not return an email address" }
        require(isValidFireVpnSessionToken(sessionToken)) { "The account sign-in returned an invalid session" }
        return parseSignInState(
            requestJson(
                "POST",
                "/api/signin/browser",
                JSONObject().put("email", email).put("session_token", sessionToken),
            ),
        )
    }

    fun loadSignInState(id: String): FireVpnSignInState =
        parseSignInState(requestJson("GET", "/api/signin/${pathSegment(id)}"))

    fun answerSignIn(id: String, value: String): FireVpnSignInState {
        require(value.isNotBlank() && value.length <= 4096) { "Enter the requested verification response" }
        return parseSignInState(
            requestJson("POST", "/api/signin/${pathSegment(id)}", JSONObject().put("value", value.trim())),
        )
    }

    fun cancelSignIn(id: String) {
        requestJson("DELETE", "/api/signin/${pathSegment(id)}")
    }

    fun activateAccount(id: String) {
        requestJson("POST", "/api/accounts/${pathSegment(id)}/activate", JSONObject())
    }

    fun setAccountEnabled(id: String, enabled: Boolean) {
        requestJson("POST", "/api/accounts/${pathSegment(id)}/enabled", JSONObject().put("enabled", enabled))
    }

    fun refreshAccount(id: String) {
        requestJson("POST", "/api/accounts/${pathSegment(id)}/refresh", JSONObject())
    }

    fun removeAccount(id: String) {
        requestJson("DELETE", "/api/accounts/${pathSegment(id)}")
    }

    fun setAccountOrder(ids: List<String>) {
        val array = JSONArray()
        ids.forEach { array.put(pathSegment(it)) }
        requestJson("POST", "/api/accounts/order", JSONObject().put("ids", array))
    }

    fun setLocation(country: String) {
        require(country.isEmpty() || country == "fastest" || country.matches(Regex("[A-Za-z0-9_-]{1,16}"))) {
            "The selected location code is invalid"
        }
        requestJson("POST", "/api/location", JSONObject().put("country", country))
    }

    private fun parseAccounts(array: JSONArray): List<FireVpnAccount> = buildList(array.length()) {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            if (id.isBlank()) continue
            add(
                FireVpnAccount(
                    id = id,
                    enabled = item.optBoolean("enabled"),
                    active = item.optBoolean("active"),
                    status = item.optString("status"),
                    reasonCode = item.optString("reason_code"),
                ),
            )
        }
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
                    ),
                )
            }
        }
    }

    private fun parseConnectionTest(payload: JSONObject): FireVpnConnectionTest = FireVpnConnectionTest(
        atMillis = parseFireVpnTimestampMillis(payload.optString("at")),
        ok = payload.optBoolean("ok"),
        httpStatus = payload.optInt("http_status"),
        tunnelMs = payload.optLong("tunnel_ms"),
        tlsMs = payload.optLong("tls_ms"),
        responseMs = payload.optLong("response_ms"),
        totalMs = payload.optLong("total_ms"),
    )

    private fun parseSignInState(payload: JSONObject): FireVpnSignInState = FireVpnSignInState(
        id = payload.optString("id"),
        email = payload.optString("email"),
        step = payload.optString("step"),
        message = payload.optString("message"),
        error = payload.optString("error"),
        errorCode = payload.optString("error_code"),
        captcha = payload.optString("captcha"),
        accountId = payload.optString("account_id"),
    )

    private fun pathSegment(value: String): String {
        require(value.matches(Regex("[A-Za-z0-9_-]{1,128}"))) { "The local service returned an invalid item identifier" }
        return value
    }

    private fun requestJson(method: String, path: String, body: JSONObject? = null): JSONObject {
        val token = tokenFile.readText().trim()
        check(token.isNotBlank()) { "The local connection token is missing" }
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
            check(code in 200..299) { "Local service request failed (HTTP $code)" }
            val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
            return if (responseBody.isBlank()) JSONObject() else JSONObject(responseBody)
        } finally {
            connection.disconnect()
        }
    }
}
