package com.v2ray.ang.firevpn

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class FireVpnLocation(
    val code: String,
    val name: String,
    val city: String,
    val recommended: Boolean,
    val pingMs: Int,
    val pingError: String,
)

internal data class FireVpnExitInfo(
    val ipv4: String,
    val ipv6: String,
    val countryCode: String,
    val countryName: String,
)

internal sealed interface FireVpnPingEvent {
    data class Started(val codes: List<String>) : FireVpnPingEvent
    data class Location(val code: String, val pingMs: Int, val pingError: String) : FireVpnPingEvent
    data class Finished(
        val locations: List<FireVpnLocation>,
        val pingedAtMillis: Long?,
        val pingedThroughWarp: Boolean,
    ) : FireVpnPingEvent
    data object Failed : FireVpnPingEvent
}

internal fun fireVpnCountryFlag(code: String?): String {
    val country = code?.trim()?.uppercase(Locale.ROOT).orEmpty()
    if (country.length != 2 || !country.all { it in 'A'..'Z' }) return ""
    return buildString {
        country.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) }
    }
}

internal fun sortFireVpnLocationsByLatency(locations: List<FireVpnLocation>): List<FireVpnLocation> =
    locations.sortedWith(
        compareBy<FireVpnLocation> { if (it.pingMs > 0) 0 else 1 }
            .thenBy { it.pingMs.takeIf { ping -> ping > 0 } ?: Int.MAX_VALUE }
            .thenBy { it.name.lowercase(Locale.ROOT) }
            .thenBy { it.code.uppercase(Locale.ROOT) },
    )

/** No email or other account-identifying data is exposed by the native list. */
internal data class FireVpnAccount(
    val id: String,
    val email: String,
    val name: String,
    val enabled: Boolean,
    val active: Boolean,
    val status: String,
    val reasonCode: String,
    val quotaUnlimited: Boolean,
    val quotaLimitBytes: Long,
    val quotaRemainingBytes: Long,
    val quotaResetAtMillis: Long?,
)

internal data class FireVpnSignInState(
    val id: String,
    val email: String,
    val step: String,
    val message: String,
    val error: String,
    val errorCode: String,
    val captcha: String,
    val accountId: String,
    val passwordAccepted: Boolean = false,
) {
    val isFinished: Boolean get() = step in setOf("done", "failed", "cancelled")
    val needsAnswer: Boolean get() = step in setOf("need_email_code", "need_totp", "need_unblock_code", "need_captcha")
}

internal enum class FireVpnSignInMethod { DIRECT, BROWSER }

internal fun fireVpnSignInMethodFromPreference(value: String?): FireVpnSignInMethod =
    if (value == "browser") FireVpnSignInMethod.BROWSER else FireVpnSignInMethod.DIRECT

internal class FireVpnHttpException(val statusCode: Int, message: String) : IOException(message)

internal fun buildFireVpnSignInPayload(email: String = "", password: String = "", accountId: String = ""): JSONObject {
    if (accountId.isNotBlank()) {
        require(accountId.matches(Regex("[A-Za-z0-9_-]{1,128}"))) { "The account identifier is invalid" }
        return JSONObject().put("account_id", accountId)
    }
    require(email.isNotBlank() && email.length <= 320) { "Enter the account email address" }
    require(password.isNotEmpty()) { "Enter the account password" }
    return JSONObject().put("email", email.trim()).put("password", password)
}

internal fun fireVpnShouldFallbackToPasswordEntry(error: Throwable): Boolean =
    error is FireVpnHttpException && error.statusCode == 409

internal fun parseFireVpnSignInState(payload: JSONObject): FireVpnSignInState = FireVpnSignInState(
    id = payload.optString("id"),
    email = payload.optString("email"),
    step = payload.optString("step"),
    message = payload.optString("message"),
    error = payload.optString("error"),
    errorCode = payload.optString("error_code"),
    captcha = payload.optString("captcha"),
    accountId = payload.optString("account_id"),
    passwordAccepted = payload.optBoolean("password_accepted"),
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

internal data class FireVpnHomeStatus(
    val exitInfo: FireVpnExitInfo = FireVpnExitInfo("", "", "", ""),
    val uploadRateBytesPerSecond: Long = 0L,
    val downloadRateBytesPerSecond: Long = 0L,
    val lastConnectionTest: FireVpnConnectionTest? = null,
)

internal data class FireVpnNativeSettings(
    val transport: String,
    val ipVersion: String,
    val tunMtu: Int,
    val accountThresholdPercent: Int,
    val proxyListen: String,
    val proxyUsername: String,
    val proxyHasPassword: Boolean,
    val routingEnabled: Boolean,
    val routingRegion: String,
    val routingGeoSiteUrl: String,
    val routingGeoIpUrl: String,
    val routingUpdateInterval: String,
    val routingResolveDomains: Boolean,
    val routingProxyRules: List<String>,
    val routingDirectRules: List<String>,
    val routingBlockRules: List<String>,
    val routingWarpRules: List<String>,
    val routingWarpServices: List<String>,
    val routingWarpOtherPorts: Boolean,
    val dnsServers: List<String>,
    val dnsFallbackToSystem: Boolean,
    val sharedRelayEnabled: Boolean,
    val apiRelay: String,
    val apiRelayEnabled: Boolean,
    val helloSplit: String,
    val warpAvailable: Boolean,
    val warpWays: List<String>,
    val warpEnabled: Boolean,
    val warpAlways: Boolean,
    val warpOnly: Boolean,
    val warpTransport: String,
    val warpNoize: String,
    val warpScan: String,
    val warpFingerprint: String,
    val warpWay: String,
    val warpIp: String,
    val warpSni: String,
    val warpEndpoint: String,
    val warpMtu: Int,
    val upstreamProxyEnabled: Boolean,
    val upstreamProxyAddress: String,
    val upstreamProxyUsername: String,
    val upstreamProxyHasLogin: Boolean,
    val verboseLogs: Boolean,
)

internal data class FireVpnLogEntry(
    val id: Long,
    val atMillis: Long?,
    val level: String,
    val message: String,
)

internal data class FireVpnUsageDay(
    val date: String,
    val vpnUploadBytes: Long,
    val vpnDownloadBytes: Long,
    val directUploadBytes: Long,
    val directDownloadBytes: Long,
)

internal data class FireVpnDnsResult(
    val host: String,
    val elapsedMillis: Long,
    val error: String,
    val filtered: Boolean,
)

internal data class FireVpnRoutingFile(val name: String, val sizeBytes: Long, val updatedAtMillis: Long?)

internal data class FireVpnRoutingStatus(
    val enabled: Boolean,
    val active: Boolean,
    val region: String,
    val directRules: List<String>,
    val regionRules: List<String>,
    val source: String,
    val summary: String,
    val error: String,
    val missingTags: List<String>,
    val files: List<FireVpnRoutingFile>,
    val updating: Boolean,
    val lastCheckMillis: Long?,
    val lastError: String,
)

internal data class FireVpnDestinationTest(
    val host: String,
    val port: String,
    val route: String,
    val rule: String,
    val resolved: String,
    val portRefused: Boolean,
    val note: String,
)

internal data class FireVpnRelayTestStep(
    val stage: String,
    val status: String,
    val code: String,
    val detail: String,
    val elapsedMillis: Long,
)

internal data class FireVpnRelayTest(
    val ok: Boolean,
    val host: String,
    val totalMillis: Long,
    val steps: List<FireVpnRelayTestStep>,
)

internal data class FireVpnUpstreamProxyTest(
    val ok: Boolean,
    val stage: String,
    val error: String,
    val kinds: List<String>,
    val elapsedMillis: Long,
    val country: String,
)

internal data class FireVpnWarpStatus(
    val available: Boolean,
    val on: Boolean,
    val only: Boolean,
    val chosen: Boolean,
    val active: Boolean,
    val ready: Boolean,
    val gateway: String,
    val colo: String,
    val coloCity: String,
    val latencyMillis: Long,
    val network: String,
    val networkCountry: String,
    val sni: String,
    val sniNames: List<String>,
    val lines: List<String>,
)

internal data class FireVpnWarpTest(
    val ok: Boolean,
    val elapsedMillis: Long,
    val colo: String,
    val coloCity: String,
    val country: String,
    val error: String,
)

internal data class FireVpnBackupInspection(val accountCount: Int, val existingCount: Int)
internal data class FireVpnBackupImportResult(val added: Int, val updated: Int)

internal data class FireVpnDashboardSnapshot(
    val accountCount: Int,
    val enabledAccountCount: Int,
    val accountsNeedingSignIn: Int,
    val accountSwitchThresholdPercent: Int?,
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
    val exitIpv4: String,
    val exitIpv6: String,
    val settings: FireVpnNativeSettings,
    val exitCountryCode: String = "",
    val exitCountryName: String = "",
) {
    val needsAccountAttention: Boolean
        get() = accountCount == 0 || accountStateCode == "no_usable_account" ||
            (accountCount > 0 && enabledAccountCount == 0) ||
            (enabledAccountCount > 0 && accountsNeedingSignIn == enabledAccountCount)

    val activeAccountReady: Boolean
        get() = accounts.any { it.active && it.enabled && it.status == "ready" }

    val exitInfo: FireVpnExitInfo
        get() = FireVpnExitInfo(exitIpv4, exitIpv6, exitCountryCode, exitCountryName)
}

internal enum class FireVpnSelectionMode { RECOMMENDED, FASTEST, MANUAL }

internal fun fireVpnSelectionMode(country: String): FireVpnSelectionMode = when (country.trim()) {
    "" -> FireVpnSelectionMode.RECOMMENDED
    "fastest" -> FireVpnSelectionMode.FASTEST
    else -> FireVpnSelectionMode.MANUAL
}

internal data class FireVpnHomeLocationDisplay(
    val name: String,
    val selectionLabel: String,
    val countryCode: String,
)

internal fun fireVpnHomeLocationDisplay(
    selectedCountry: String,
    selectedLocationName: String,
    locations: List<FireVpnLocation>,
    exitCountryCode: String,
    exitCountryName: String,
    connected: Boolean,
): FireVpnHomeLocationDisplay {
    val mode = fireVpnSelectionMode(selectedCountry)
    val selectionLabel = when (mode) {
        FireVpnSelectionMode.RECOMMENDED -> "Recommended location"
        FireVpnSelectionMode.FASTEST -> "Fastest available"
        FireVpnSelectionMode.MANUAL -> "Manual selection"
    }
    val manualLocation = locations.firstOrNull { it.code.equals(selectedCountry.trim(), ignoreCase = true) }
    val liveName = exitCountryName.trim().ifBlank { selectedLocationName.trim().ifBlank { exitCountryCode.trim().uppercase(Locale.ROOT) } }
    val name = when {
        connected && liveName.isNotBlank() -> liveName
        mode == FireVpnSelectionMode.MANUAL -> manualLocation?.let {
            if (it.city.isBlank()) it.name else "${it.name} · ${it.city}"
        } ?: selectedLocationName.trim().ifBlank { selectedCountry.trim() }
        else -> selectedLocationName.trim()
    }.ifBlank { selectionLabel }
    val rawCode = when {
        connected -> exitCountryCode
        mode == FireVpnSelectionMode.MANUAL -> selectedCountry
        else -> locations.firstOrNull { location ->
            location.name.equals(name, ignoreCase = true) ||
                (location.city.isNotBlank() && location.city.equals(name, ignoreCase = true)) ||
                (location.city.isNotBlank() && "${location.name} · ${location.city}".equals(name, ignoreCase = true))
        }?.code.orEmpty()
    }
    val countryCode = rawCode.trim().uppercase(Locale.ROOT).takeIf { code ->
        code.length == 2 && code.all { it in 'A'..'Z' }
    }.orEmpty()
    return FireVpnHomeLocationDisplay(name, selectionLabel, countryCode)
}

internal enum class FireVpnAccountAllowanceState { UNKNOWN, UNLIMITED, LIMITED }

internal fun fireVpnAccountAllowanceState(account: FireVpnAccount?): FireVpnAccountAllowanceState = when {
    account == null -> FireVpnAccountAllowanceState.UNKNOWN
    account.quotaUnlimited -> FireVpnAccountAllowanceState.UNLIMITED
    account.quotaLimitBytes > 0L -> FireVpnAccountAllowanceState.LIMITED
    else -> FireVpnAccountAllowanceState.UNKNOWN
}

internal fun fireVpnReportedSwitchThreshold(accountsResponse: JSONObject, config: JSONObject): Int? {
    fun reportedPercent(source: JSONObject?): Int? {
        if (source == null || !source.has("switch_threshold_percent") || source.isNull("switch_threshold_percent")) {
            return null
        }
        val value = source.optDouble("switch_threshold_percent", Double.NaN)
        if (!value.isFinite() || value % 1.0 != 0.0) return null
        return value.toInt().takeIf { it in 1..100 }
    }

    return reportedPercent(accountsResponse) ?: reportedPercent(config.optJSONObject("accounts"))
}

internal fun fireVpnAccountWasAddedAtEnd(accountId: String, previousIds: Set<String>, orderedIds: List<String>): Boolean =
    accountId.isNotBlank() && accountId !in previousIds && orderedIds.lastOrNull() == accountId

internal fun isValidFireVpnDashboardAddress(address: String): Boolean {
    val match = Regex("^127\\.0\\.0\\.1:([0-9]{1,5})$").matchEntire(address) ?: return false
    val port = match.groupValues[1].toIntOrNull() ?: return false
    return port in 1..65535
}

internal enum class FireVpnAccountListState { LOADING, UNAVAILABLE, EMPTY, AVAILABLE }

internal fun fireVpnAccountListState(
    hasSnapshot: Boolean,
    hasAccounts: Boolean,
    isLoading: Boolean,
): FireVpnAccountListState = when {
    !hasSnapshot && isLoading -> FireVpnAccountListState.LOADING
    !hasSnapshot -> FireVpnAccountListState.UNAVAILABLE
    hasAccounts -> FireVpnAccountListState.AVAILABLE
    else -> FireVpnAccountListState.EMPTY
}

internal fun fireVpnDashboardShouldLoadSnapshot(address: String, state: String): Boolean =
    isValidFireVpnDashboardAddress(address) &&
        state in setOf(
            FireVpnVpnService.STATE_READY,
            FireVpnVpnService.STATE_CONNECTING,
            FireVpnVpnService.STATE_CONNECTED,
            FireVpnVpnService.STATE_ERROR,
        )

internal fun buildFireVpnAccountsUrl(address: String, loginPath: String): String {
    require(isValidFireVpnDashboardAddress(address)) { "FireVPN dashboard address must be local" }
    require(Regex("^/app/login/[A-Za-z0-9_-]{1,128}$").matches(loginPath)) {
        "Unexpected FireVPN account login path"
    }
    return "http://$address$loginPath#accounts"
}

internal fun isValidFireVpnSessionToken(token: String): Boolean =
    Regex("^[0-9a-fA-F]{64}$").matches(token)

private val FIREVPN_SIGN_IN_DOMAIN_FAMILIES = setOf(
    "firefox.com",
    "mozilla.com",
    "mozilla.org",
    "mozilla.net",
)

/** The explicit Google and Apple hosts used by the pinned account sign-in flow. */
private val FIREVPN_SIGN_IN_PROVIDER_HOSTS = setOf(
    "accounts.google.com",
    "accounts.youtube.com",
    "apis.google.com",
    "play.google.com",
    "www.google.com",
    "ssl.gstatic.com",
    "www.gstatic.com",
    "fonts.gstatic.com",
    "fonts.googleapis.com",
    "lh3.googleusercontent.com",
    "appleid.apple.com",
    "appleid.cdn-apple.com",
    "idmsa.apple.com",
    "iforgot.apple.com",
    "www.apple.com",
)

internal fun isAllowedFireVpnLoginUrl(url: String): Boolean = runCatching {
    val uri = java.net.URI(url)
    val host = uri.host?.lowercase(Locale.ROOT)?.removeSuffix(".") ?: return@runCatching false
    val isMozillaAccountHost = FIREVPN_SIGN_IN_DOMAIN_FAMILIES.any { domain ->
        host == domain || host.endsWith(".$domain")
    }
    uri.scheme.equals("https", ignoreCase = true) &&
        (isMozillaAccountHost || host in FIREVPN_SIGN_IN_PROVIDER_HOSTS) &&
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

internal fun parseFireVpnExitInfo(status: JSONObject): FireVpnExitInfo {
    val exit = status.optJSONObject("exit") ?: JSONObject()
    val rawCountryCode = exit.optString("country_code").trim().uppercase(Locale.ROOT)
    val countryCode = rawCountryCode.takeIf { it.length == 2 && it.all { char -> char in 'A'..'Z' } }.orEmpty()
    return FireVpnExitInfo(
        ipv4 = exit.optString("ipv4"),
        ipv6 = exit.optString("ipv6"),
        countryCode = countryCode,
        countryName = exit.optString("country_name").trim(),
    )
}

internal fun parseFireVpnConnectionTest(payload: JSONObject): FireVpnConnectionTest = FireVpnConnectionTest(
    atMillis = parseFireVpnTimestampMillis(payload.optString("at")),
    ok = payload.optBoolean("ok"),
    httpStatus = payload.optInt("http_status"),
    tunnelMs = payload.optLong("tunnel_ms"),
    tlsMs = payload.optLong("tls_ms"),
    responseMs = payload.optLong("response_ms"),
    totalMs = payload.optLong("total_ms"),
)

internal fun parseFireVpnHomeStatus(status: JSONObject): FireVpnHomeStatus {
    val traffic = status.optJSONObject("traffic") ?: JSONObject()
    return FireVpnHomeStatus(
        exitInfo = parseFireVpnExitInfo(status),
        uploadRateBytesPerSecond = traffic.optLong("up_rate").coerceAtLeast(0L),
        downloadRateBytesPerSecond = traffic.optLong("down_rate").coerceAtLeast(0L),
        lastConnectionTest = status.optJSONObject("last_test")?.let(::parseFireVpnConnectionTest),
    )
}

private val FIREVPN_IRAN_DIRECT_RULES = listOf("geosite:ir", "ext:iran.dat:ir", "geoip:ir")
private val FIREVPN_REQUIRED_DIRECT_RULES = FIREVPN_IRAN_DIRECT_RULES + "geoip:private"
private val FIREVPN_IRAN_DIRECT_RULE_SET = FIREVPN_IRAN_DIRECT_RULES.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
private val FIREVPN_REQUIRED_DIRECT_RULE_SET = FIREVPN_REQUIRED_DIRECT_RULES.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }

internal fun mergeFireVpnIranDirectRules(existing: List<String>): List<String> =
    FIREVPN_REQUIRED_DIRECT_RULES + existing.filterNot {
        it.trim().lowercase(Locale.ROOT) in FIREVPN_REQUIRED_DIRECT_RULE_SET
    }

/** Preserve user policy precedence while installing the Iran and standard private-network direct matchers. */
internal fun normalizeFireVpnIranDirectRouting(config: JSONObject): Boolean {
    val before = config.toString()
    val routing = config.optJSONObject("routing") ?: JSONObject().also { config.put("routing", it) }
    routing.put("enabled", true)

    val previousDirect = routing.optJSONArray("direct")
    val direct = JSONArray()
    val previousDirectStrings = mutableListOf<String>()
    val previousDirectOtherValues = mutableListOf<Any?>()
    if (previousDirect != null) {
        for (index in 0 until previousDirect.length()) {
            val value = previousDirect.opt(index)
            if (value is String) previousDirectStrings.add(value) else previousDirectOtherValues.add(value)
        }
    }
    mergeFireVpnIranDirectRules(previousDirectStrings).forEach { direct.put(it) }
    previousDirectOtherValues.forEach { direct.put(it) }
    routing.put("direct", direct)

    listOf("proxy", "block").forEach { listName ->
        val previous = routing.optJSONArray(listName) ?: return@forEach
        val filtered = JSONArray()
        for (index in 0 until previous.length()) {
            val value = previous.opt(index)
            if (value is String && value.trim().lowercase(Locale.ROOT) in FIREVPN_IRAN_DIRECT_RULE_SET) continue
            filtered.put(value)
        }
        routing.put(listName, filtered)
    }
    return before != config.toString()
}

internal fun parseFireVpnLocations(payload: JSONObject): List<FireVpnLocation> {
    val array = payload.optJSONArray("locations") ?: JSONArray()
    return buildList(array.length()) {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val code = item.optString("code").trim()
            if (code.isBlank()) continue
            add(
                FireVpnLocation(
                    code = code,
                    name = item.optString("name").ifBlank { code },
                    city = item.optString("city"),
                    recommended = item.optBoolean("recommended"),
                    pingMs = item.optInt("ping_ms").coerceAtLeast(0),
                    pingError = item.optString("ping_error").ifBlank { item.optString("error") },
                ),
            )
        }
    }
}

internal fun parseFireVpnPingEvent(line: String): FireVpnPingEvent? {
    val event = runCatching { JSONObject(line) }.getOrNull() ?: return null
    return when (event.optString("type")) {
        "start" -> {
            val codes = event.optJSONArray("codes") ?: JSONArray()
            FireVpnPingEvent.Started(buildList(codes.length()) {
                for (index in 0 until codes.length()) codes.optString(index).takeIf(String::isNotBlank)?.let(::add)
            })
        }
        "location" -> event.optJSONObject("location")?.let { location ->
            val code = location.optString("code").trim()
            if (code.isBlank()) return null
            FireVpnPingEvent.Location(
                code = code,
                pingMs = location.optInt("ping_ms").coerceAtLeast(0),
                pingError = location.optString("error").ifBlank { location.optString("ping_error") },
            )
        }
        "result" -> event.optJSONObject("result")?.let { result ->
            FireVpnPingEvent.Finished(
                locations = parseFireVpnLocations(result),
                pingedAtMillis = parseFireVpnTimestampMillis(result.optString("pinged_at")),
                pingedThroughWarp = result.optBoolean("pinged_through_warp"),
            )
        }
        "error" -> FireVpnPingEvent.Failed
        else -> null
    }
}

internal fun redactFireVpnLogMessage(message: String): String {
    val accountEvent = Regex("(?i)\\b(account|accounts|sign[-_ ]?in|signin|reauth|quota|email)\\b")
    if (accountEvent.containsMatchIn(message)) return "<account event hidden>"
    return message
        .replace(Regex("(?i)[A-Za-z0-9._%+*~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "<account>")
        .replace(Regex("(?i)(?:account[_ -]?)?(?:id|identifier)\\s*[:=]\\s*[^\\s,;]+"), "id=<hidden>")
        .replace(Regex("(?i)\\b(token|password|secret)\\s*[:=]\\s*[^\\s,;]+"), "$1=<hidden>")
        .replace(Regex("(?i)(?<![0-9a-f:.])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?::[0-9]{1,5})?(?![0-9a-f:.])"), "<ip>")
        .replace(Regex("(?i)(?<![0-9a-f:.])(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}(?![0-9a-f:.])"), "<ip>")
}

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
        val accountsResponse = requestJson("GET", "/api/accounts")
        val accountsJson = accountsResponse.optJSONArray("accounts") ?: JSONArray()
        val locationsJson = requestJson("GET", "/api/locations")
        val config = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        val proxySettings = config.optJSONObject("proxy") ?: JSONObject()
        val statusState = status.optJSONObject("state") ?: JSONObject()
        val statusProxy = status.optJSONObject("proxy") ?: JSONObject()
        val warpStatus = status.optJSONObject("warp") ?: JSONObject()
        val traffic = status.optJSONObject("traffic") ?: JSONObject()
        val pass = status.optJSONObject("pass") ?: JSONObject()
        val exit = status.optJSONObject("exit") ?: JSONObject()
        val lastTestJson = status.optJSONObject("last_test")
        val exitInfo = parseFireVpnExitInfo(status)
        val accounts = parseAccounts(accountsJson)
        val reportedSwitchThreshold = fireVpnReportedSwitchThreshold(accountsResponse, config)
        val needsSignIn = accounts.count {
            it.enabled && (it.status == "reauth_required" || it.reasonCode == "not_entitled")
        }
        return FireVpnDashboardSnapshot(
            accountCount = accountsJson.length(),
            enabledAccountCount = accounts.count(FireVpnAccount::enabled),
            accountsNeedingSignIn = needsSignIn,
            accountSwitchThresholdPercent = reportedSwitchThreshold,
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
            lastConnectionTest = lastTestJson?.let(::parseFireVpnConnectionTest),
            exitIpv4 = exitInfo.ipv4,
            exitIpv6 = exitInfo.ipv6,
            settings = parseNativeSettings(
                config,
                reportedSwitchThreshold ?: 95,
                warpStatus,
            ),
            exitCountryCode = exitInfo.countryCode,
            exitCountryName = exitInfo.countryName,
        )
    }

    fun loadExitInfo(): FireVpnExitInfo = parseFireVpnExitInfo(requestJson("GET", "/api/status"))

    fun loadHomeStatus(): FireVpnHomeStatus = parseFireVpnHomeStatus(requestJson("GET", "/api/status"))

    fun testConnection(): FireVpnConnectionTest =
        parseFireVpnConnectionTest(requestJson("POST", "/api/test", JSONObject()))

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

    fun startDirectSignIn(email: String, password: String): FireVpnSignInState =
        parseSignInState(requestJson("POST", "/api/signin", buildFireVpnSignInPayload(email, password)))

    fun startAccountReauthentication(accountId: String): FireVpnSignInState =
        parseSignInState(requestJson("POST", "/api/signin", buildFireVpnSignInPayload(accountId = accountId)))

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

    fun updateSettings(changes: Map<List<String>, Any?>) {
        require(changes.isNotEmpty() && changes.keys.all { path ->
            path.isNotEmpty() && path.size <= 3 && path.all { it.matches(Regex("[a-z_]{1,48}")) }
        }) { "The settings change is invalid" }
        val config = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        changes.forEach { (path, value) ->
            var parent = config
            path.dropLast(1).forEach { key ->
                val child = parent.optJSONObject(key) ?: JSONObject().also { parent.put(key, it) }
                parent = child
            }
            parent.put(path.last(), jsonValue(value))
        }
        normalizeFireVpnIranDirectRouting(config)
        requestJson("PUT", "/api/settings", JSONObject().put("config", config))
    }

    fun ensureIranDirectRouting() {
        val config = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        if (normalizeFireVpnIranDirectRouting(config)) {
            requestJson("PUT", "/api/settings", JSONObject().put("config", config))
        }
    }

    fun loadRoutingStatus(): FireVpnRoutingStatus = parseRoutingStatus(requestJson("GET", "/api/routing"))

    fun updateRoutingLists(): FireVpnRoutingStatus = parseRoutingStatus(
        requestJson("POST", "/api/routing/update", JSONObject(), readTimeoutMs = 180_000),
    )

    fun testRoutingDestination(target: String): FireVpnDestinationTest {
        require(target.isNotBlank() && target.length <= 2048) { "Enter a site, address, host:port, or URL" }
        val payload = requestJson(
            "POST",
            "/api/routing/test",
            JSONObject().put("target", target.trim()),
            readTimeoutMs = 30_000,
        )
        return FireVpnDestinationTest(
            host = payload.optString("host"),
            port = payload.optString("port"),
            route = payload.optString("route"),
            rule = payload.optString("rule"),
            resolved = payload.optString("resolved"),
            portRefused = payload.optBoolean("port_refused"),
            note = payload.optString("note"),
        )
    }

    fun testSavedRelay(): FireVpnRelayTest {
        val payload = requestJson("POST", "/api/relay/test", JSONObject(), readTimeoutMs = 35_000)
        val array = payload.optJSONArray("steps") ?: JSONArray()
        val steps = buildList(array.length()) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    FireVpnRelayTestStep(
                        stage = item.optString("stage"),
                        status = item.optString("status"),
                        code = item.optString("code"),
                        detail = item.optString("detail"),
                        elapsedMillis = item.optLong("elapsed_ms"),
                    ),
                )
            }
        }
        return FireVpnRelayTest(
            ok = payload.optBoolean("ok"),
            host = payload.optString("host"),
            totalMillis = payload.optLong("total_ms"),
            steps = steps,
        )
    }

    fun testSavedUpstreamProxy(): FireVpnUpstreamProxyTest {
        val config = requestJson("GET", "/api/settings").optJSONObject("config") ?: JSONObject()
        val network = config.optJSONObject("network") ?: JSONObject()
        val payload = requestJson(
            "POST",
            "/api/upstream-proxy/test",
            JSONObject()
                .put("type", "")
                .put("address", network.optString("upstream_proxy"))
                .put("username", network.optString("upstream_proxy_username"))
                .put("password", network.optString("upstream_proxy_password")),
            readTimeoutMs = 35_000,
        )
        val kindsJson = payload.optJSONArray("kinds") ?: JSONArray()
        return FireVpnUpstreamProxyTest(
            ok = payload.optBoolean("ok"),
            stage = payload.optString("stage"),
            error = payload.optString("error"),
            kinds = buildList(kindsJson.length()) { for (index in 0 until kindsJson.length()) add(kindsJson.optString(index)) },
            elapsedMillis = payload.optLong("ms"),
            country = payload.optString("country"),
        )
    }

    fun loadWarpStatus(): FireVpnWarpStatus = parseWarpStatus(requestJson("GET", "/api/warp"))

    fun testWarp(): FireVpnWarpTest {
        val payload = requestJson("POST", "/api/warp/test", JSONObject(), readTimeoutMs = 120_000)
        return FireVpnWarpTest(
            ok = payload.optBoolean("ok"),
            elapsedMillis = payload.optLong("ms"),
            colo = payload.optString("colo"),
            coloCity = payload.optString("colo_city"),
            country = payload.optString("country"),
            error = payload.optString("error"),
        )
    }

    fun clearWarpDiagnostics() {
        requestJson("POST", "/api/warp/clear", JSONObject())
    }

    fun resetSettings() {
        requestJson("POST", "/api/settings/reset", JSONObject())
        ensureIranDirectRouting()
    }

    fun loadLogs(after: Long): List<FireVpnLogEntry> {
        val payload = requestJson("GET", "/api/logs?after=${after.coerceAtLeast(0)}")
        val entries = payload.optJSONArray("entries") ?: JSONArray()
        return buildList(entries.length()) {
            for (index in 0 until entries.length()) {
                val item = entries.optJSONObject(index) ?: continue
                add(
                    FireVpnLogEntry(
                        id = item.optLong("id"),
                        atMillis = parseFireVpnTimestampMillis(item.optString("time")),
                        level = item.optString("level").ifBlank { "INFO" }.uppercase(Locale.ROOT),
                        message = item.optString("message"),
                    ),
                )
            }
        }
    }

    fun loadUsage(): List<FireVpnUsageDay> {
        val days = requestJson("GET", "/api/usage").optJSONArray("days") ?: JSONArray()
        return buildList(days.length()) {
            for (index in 0 until days.length()) {
                val day = days.optJSONObject(index) ?: continue
                val vpn = day.optJSONObject("vpn") ?: JSONObject()
                val direct = day.optJSONObject("direct") ?: JSONObject()
                add(
                    FireVpnUsageDay(
                        date = day.optString("date"),
                        vpnUploadBytes = vpn.optLong("up"),
                        vpnDownloadBytes = vpn.optLong("down"),
                        directUploadBytes = direct.optLong("up"),
                        directDownloadBytes = direct.optLong("down"),
                    ),
                )
            }
        }
    }

    fun clearUsage() {
        requestJson("DELETE", "/api/usage")
    }

    fun testDns(servers: List<String>): List<FireVpnDnsResult> {
        val payload = requestJson(
            "POST",
            "/api/dns/test",
            JSONObject().put("servers", JSONArray(servers)),
            readTimeoutMs = 120_000,
        )
        val results = payload.optJSONArray("results") ?: JSONArray()
        return buildList(results.length()) {
            for (index in 0 until results.length()) {
                val item = results.optJSONObject(index) ?: continue
                add(
                    FireVpnDnsResult(
                        host = item.optString("host"),
                        elapsedMillis = item.optLong("ms"),
                        error = item.optString("error"),
                        filtered = item.optBoolean("filtered"),
                    ),
                )
            }
        }
    }

    suspend fun refreshLocationDelays(onEvent: suspend (FireVpnPingEvent) -> Unit): List<FireVpnLocation> =
        withContext(Dispatchers.IO) {
            val token = tokenFile.readText().trim()
            check(token.isNotBlank()) { "The local connection token is missing" }
            val connection = (URL("http://$address/api/locations/ping").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5_000
                readTimeout = 120_000
                useCaches = false
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Accept", "application/x-ndjson, application/json")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("X-Local-Token", token)
            }
            try {
                val requestBody = JSONObject()
                    .put("codes", JSONArray())
                    .put("fresh", true)
                    .put("stream", true)
                    .toString()
                connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    connection.errorStream?.use { it.readBytes() }
                    throw IOException("Server latency test request failed (HTTP $responseCode)")
                }
                if (connection.contentType.orEmpty().contains("ndjson", ignoreCase = true)) {
                    val observed = linkedMapOf<String, FireVpnLocation>()
                    var finalLocations: List<FireVpnLocation>? = null
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) continue
                            val event = parseFireVpnPingEvent(line) ?: continue
                            when (event) {
                                is FireVpnPingEvent.Started -> Unit
                                is FireVpnPingEvent.Location -> {
                                    observed[event.code.uppercase(Locale.ROOT)] = FireVpnLocation(
                                        code = event.code,
                                        name = event.code,
                                        city = "",
                                        recommended = false,
                                        pingMs = event.pingMs,
                                        pingError = event.pingError,
                                    )
                                }
                                is FireVpnPingEvent.Finished -> {
                                    finalLocations = event.locations
                                    event.locations.forEach { observed[it.code.uppercase(Locale.ROOT)] = it }
                                }
                                FireVpnPingEvent.Failed -> {
                                    onEvent(event)
                                    throw IOException("Server latency test failed")
                                }
                            }
                            onEvent(event)
                        }
                    }
                    finalLocations ?: observed.values.toList()
                } else {
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val payload = if (body.isBlank()) JSONObject() else JSONObject(body)
                    val locations = parseFireVpnLocations(payload)
                    onEvent(FireVpnPingEvent.Started(locations.map(FireVpnLocation::code)))
                    locations.forEach { location ->
                        onEvent(FireVpnPingEvent.Location(location.code, location.pingMs, location.pingError))
                    }
                    onEvent(
                        FireVpnPingEvent.Finished(
                            locations = locations,
                            pingedAtMillis = parseFireVpnTimestampMillis(payload.optString("pinged_at")),
                            pingedThroughWarp = payload.optBoolean("pinged_through_warp"),
                        ),
                    )
                    locations
                }
            } finally {
                connection.disconnect()
            }
        }

    fun exportAccountBackup(): ByteArray = requestBytes("GET", "/api/backup")

    fun inspectAccountBackup(zip: ByteArray): FireVpnBackupInspection {
        val payload = requestJson(
            "POST",
            "/api/backup/inspect",
            JSONObject().put("data", Base64.encodeToString(zip, Base64.NO_WRAP)),
            readTimeoutMs = 120_000,
        )
        val accounts = payload.optJSONArray("accounts") ?: JSONArray()
        val existingCount = (0 until accounts.length()).count { accounts.optJSONObject(it)?.optBoolean("exists") == true }
        return FireVpnBackupInspection(accounts.length(), existingCount)
    }

    fun importAccountBackup(zip: ByteArray): FireVpnBackupImportResult {
        val payload = requestJson(
            "POST",
            "/api/backup/import",
            JSONObject().put("data", Base64.encodeToString(zip, Base64.NO_WRAP)),
            readTimeoutMs = 120_000,
        )
        return FireVpnBackupImportResult(payload.optInt("added"), payload.optInt("updated"))
    }

    private fun parseAccounts(array: JSONArray): List<FireVpnAccount> = buildList(array.length()) {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            if (id.isBlank()) continue
            add(
                FireVpnAccount(
                    id = id,
                    email = item.optString("email"),
                    name = item.optString("name"),
                    enabled = item.optBoolean("enabled"),
                    active = item.optBoolean("active"),
                    status = item.optString("status"),
                    reasonCode = item.optString("reason_code"),
                    quotaUnlimited = item.optJSONObject("usage")?.optBoolean("unlimited") == true,
                    quotaLimitBytes = item.optJSONObject("usage")?.optLong("limit_bytes") ?: 0L,
                    quotaRemainingBytes = item.optJSONObject("usage")?.optLong("remaining_bytes") ?: 0L,
                    quotaResetAtMillis = item.optJSONObject("usage")?.optString("reset_at")?.let(::parseFireVpnTimestampMillis),
                ),
            )
        }
    }

    private fun parseSignInState(payload: JSONObject): FireVpnSignInState = parseFireVpnSignInState(payload)

    private fun pathSegment(value: String): String {
        require(value.matches(Regex("[A-Za-z0-9_-]{1,128}"))) { "The local service returned an invalid item identifier" }
        return value
    }

    private fun parseNativeSettings(config: JSONObject, threshold: Int, warpStatus: JSONObject): FireVpnNativeSettings {
        val proxy = config.optJSONObject("proxy") ?: JSONObject()
        val accounts = config.optJSONObject("accounts") ?: JSONObject()
        val routing = config.optJSONObject("routing") ?: JSONObject()
        val network = config.optJSONObject("network") ?: JSONObject()
        val dns = config.optJSONObject("dns") ?: JSONObject()
        val tun = config.optJSONObject("tun") ?: JSONObject()
        val logging = config.optJSONObject("logging") ?: JSONObject()
        fun strings(value: JSONArray?): List<String> = buildList(value?.length() ?: 0) {
            for (index in 0 until (value?.length() ?: 0)) value?.optString(index)?.let { add(it) }
        }
        return FireVpnNativeSettings(
            transport = proxy.optString("transport", "h2"),
            ipVersion = proxy.optString("ip_version", "auto"),
            tunMtu = tun.optInt("mtu"),
            accountThresholdPercent = accounts.optDouble("switch_threshold_percent", threshold.toDouble()).toInt().coerceIn(1, 100),
            proxyListen = proxy.optString("listen", "127.0.0.1:10810"),
            proxyUsername = proxy.optString("username"),
            proxyHasPassword = proxy.optString("password").isNotBlank(),
            routingEnabled = routing.optBoolean("enabled"),
            routingRegion = routing.optString("region"),
            routingGeoSiteUrl = routing.optString("geosite_url"),
            routingGeoIpUrl = routing.optString("geoip_url"),
            routingUpdateInterval = routing.optString("update_interval", "240h"),
            routingResolveDomains = routing.optBoolean("resolve_domains"),
            routingProxyRules = strings(routing.optJSONArray("proxy")),
            routingDirectRules = strings(routing.optJSONArray("direct")),
            routingBlockRules = strings(routing.optJSONArray("block")),
            routingWarpRules = strings(routing.optJSONArray("warp")),
            routingWarpServices = strings(routing.optJSONArray("warp_services")),
            routingWarpOtherPorts = routing.optBoolean("warp_other_ports", true),
            dnsServers = strings(dns.optJSONArray("servers")),
            dnsFallbackToSystem = dns.optBoolean("fallback_to_system"),
            sharedRelayEnabled = network.optBoolean("shared_relay_enabled"),
            apiRelay = network.optString("api_relay"),
            apiRelayEnabled = network.optBoolean("api_relay_enabled"),
            helloSplit = network.optString("hello_split"),
            warpAvailable = warpStatus.optBoolean("available"),
            warpWays = strings(warpStatus.optJSONArray("ways")),
            warpEnabled = network.optBoolean("warp_enabled", true),
            warpAlways = network.optBoolean("warp_always"),
            warpOnly = network.optBoolean("warp_only"),
            warpTransport = network.optString("warp_transport"),
            warpNoize = network.optString("warp_noize"),
            warpScan = network.optString("warp_scan"),
            warpFingerprint = network.optString("warp_fingerprint"),
            warpWay = network.optString("warp_way"),
            warpIp = network.optString("warp_ip"),
            warpSni = network.optString("warp_sni"),
            warpEndpoint = network.optString("warp_endpoint"),
            warpMtu = network.optInt("warp_mtu"),
            upstreamProxyEnabled = network.optBoolean("upstream_proxy_enabled"),
            upstreamProxyAddress = network.optString("upstream_proxy"),
            upstreamProxyUsername = network.optString("upstream_proxy_username"),
            upstreamProxyHasLogin = network.optString("upstream_proxy_username").isNotBlank() ||
                network.optString("upstream_proxy_password").isNotBlank(),
            verboseLogs = logging.optBoolean("verbose"),
        )
    }

    private fun parseRoutingStatus(payload: JSONObject): FireVpnRoutingStatus {
        val files = payload.optJSONArray("files") ?: JSONArray()
        val missing = payload.optJSONArray("missing_tags") ?: JSONArray()
        val direct = payload.optJSONArray("direct") ?: JSONArray()
        val regionRules = payload.optJSONArray("region_rules") ?: JSONArray()
        return FireVpnRoutingStatus(
            enabled = payload.optBoolean("enabled"),
            active = payload.optBoolean("active"),
            region = payload.optString("region"),
            directRules = buildList(direct.length()) { for (index in 0 until direct.length()) add(direct.optString(index)) },
            regionRules = buildList(regionRules.length()) { for (index in 0 until regionRules.length()) add(regionRules.optString(index)) },
            source = payload.optString("source"),
            summary = payload.optString("summary"),
            error = payload.optString("error"),
            missingTags = buildList(missing.length()) { for (index in 0 until missing.length()) add(missing.optString(index)) },
            files = buildList(files.length()) {
                for (index in 0 until files.length()) {
                    val file = files.optJSONObject(index) ?: continue
                    add(
                        FireVpnRoutingFile(
                            name = file.optString("name"),
                            sizeBytes = file.optLong("size"),
                            updatedAtMillis = parseFireVpnTimestampMillis(file.optString("updated_at")),
                        ),
                    )
                }
            },
            updating = payload.optBoolean("updating"),
            lastCheckMillis = parseFireVpnTimestampMillis(payload.optString("last_check")),
            lastError = payload.optString("last_error"),
        )
    }

    private fun parseWarpStatus(payload: JSONObject): FireVpnWarpStatus {
        val names = payload.optJSONArray("sni_names") ?: JSONArray()
        val lines = payload.optJSONArray("lines") ?: JSONArray()
        return FireVpnWarpStatus(
            available = payload.optBoolean("available"),
            on = payload.optBoolean("on"),
            only = payload.optBoolean("only"),
            chosen = payload.optBoolean("chosen"),
            active = payload.optBoolean("active"),
            ready = payload.optBoolean("ready"),
            gateway = payload.optString("gateway"),
            colo = payload.optString("colo"),
            coloCity = payload.optString("colo_city"),
            latencyMillis = payload.optLong("latency"),
            network = payload.optString("network"),
            networkCountry = payload.optString("network_country"),
            sni = payload.optString("sni"),
            sniNames = buildList(names.length()) { for (index in 0 until names.length()) add(names.optString(index)) },
            lines = buildList(lines.length()) { for (index in 0 until lines.length()) add(redactFireVpnLogMessage(lines.optString(index))) },
        )
    }

    private fun jsonValue(value: Any?): Any? = when (value) {
        is List<*> -> JSONArray().apply { value.forEach { put(jsonValue(it)) } }
        is Map<*, *> -> JSONObject().apply { value.forEach { (key, item) -> if (key is String) put(key, jsonValue(item)) } }
        else -> value
    }

    private fun requestBytes(method: String, path: String): ByteArray {
        val token = tokenFile.readText().trim()
        check(token.isNotBlank()) { "The local connection token is missing" }
        val connection = (URL("http://$address$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 120_000
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/zip, application/json")
            setRequestProperty("X-Local-Token", token)
        }
        try {
            val code = connection.responseCode
            val bytes = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.use { it.readBytes() } ?: byteArrayOf()
            check(code in 200..299) { "Local backup request failed (HTTP $code)" }
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    private fun requestJson(method: String, path: String, body: JSONObject? = null, readTimeoutMs: Int = 10_000): JSONObject {
        val token = tokenFile.readText().trim()
        check(token.isNotBlank()) { "The local connection token is missing" }
        val connection = (URL("http://$address$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = readTimeoutMs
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
            val responseStream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(responseBody).optString("error") }
                    .getOrNull()
                    ?.takeIf(String::isNotBlank)
                    ?: "Local service request failed (HTTP $code)"
                throw FireVpnHttpException(code, message)
            }
            return if (responseBody.isBlank()) JSONObject() else JSONObject(responseBody)
        } finally {
            connection.disconnect()
        }
    }
}
