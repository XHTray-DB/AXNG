package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.json.JSONObject

class FireVpnDashboardApiTest {
    @Test
    fun accountLinkOpensTheAccountsViewOnTheLocalDashboard() {
        assertEquals(
            "http://127.0.0.1:10820/app/login/abcDEF_123#accounts",
            buildFireVpnAccountsUrl("127.0.0.1:10820", "/app/login/abcDEF_123"),
        )
    }

    @Test
    fun accountLinkRejectsNonLoopbackAddressesAndUnexpectedPaths() {
        assertFalse(isValidFireVpnDashboardAddress("10.0.2.2:10820"))
        assertFalse(isValidFireVpnDashboardAddress("127.0.0.1:70000"))
        assertThrows(IllegalArgumentException::class.java) {
            buildFireVpnAccountsUrl("example.com:10820", "/app/login/code")
        }
        assertThrows(IllegalArgumentException::class.java) {
            buildFireVpnAccountsUrl("127.0.0.1:10820", "/app/login/../settings")
        }
    }

    @Test
    fun iranRoutingRulesAreDirectIdempotentAndPreserveUnrelatedSettings() {
        val config = JSONObject(
            """{"network":{"upstream_proxy":"socks5://local"},"routing":{"enabled":false,"region":"custom","direct":["example.org","GEOSITE:IR","geosite:ir"],"proxy":["geosite:ir","geosite:de"],"block":["geoip:private","192.168.0.0/16"],"note":"keep"}}""",
        )

        assertTrue(normalizeFireVpnIranDirectRouting(config))
        val routing = config.getJSONObject("routing")
        fun rules(name: String) = (0 until routing.getJSONArray(name).length()).map { routing.getJSONArray(name).getString(it) }

        assertTrue(routing.getBoolean("enabled"))
        assertEquals(listOf("geosite:ir", "ext:iran.dat:ir", "geoip:ir", "geoip:private", "example.org"), rules("direct"))
        assertEquals(listOf("geosite:de"), rules("proxy"))
        assertEquals(listOf("192.168.0.0/16"), rules("block"))
        assertEquals("custom", routing.getString("region"))
        assertEquals("keep", routing.getString("note"))
        assertEquals("socks5://local", config.getJSONObject("network").getString("upstream_proxy"))
        assertFalse(normalizeFireVpnIranDirectRouting(config))
    }

    @Test
    fun broadProxyRulesRemainIntactAndCanKeepTheirHigherPriority() {
        val config = JSONObject(
            """{"routing":{"proxy":["0.0.0.0/0","geosite:ir"],"block":["geoip:private"]}}""",
        )

        normalizeFireVpnIranDirectRouting(config)

        val routing = config.getJSONObject("routing")
        assertEquals(listOf("0.0.0.0/0"), (0 until routing.getJSONArray("proxy").length()).map { routing.getJSONArray("proxy").getString(it) })
        assertEquals(emptyList<String>(), (0 until routing.getJSONArray("block").length()).map { routing.getJSONArray("block").getString(it) })
    }

    @Test
    fun locationSelectionMapsToTheUpstreamSupportedModes() {
        assertEquals(FireVpnSelectionMode.RECOMMENDED, fireVpnSelectionMode(""))
        assertEquals(FireVpnSelectionMode.FASTEST, fireVpnSelectionMode("fastest"))
        assertEquals(FireVpnSelectionMode.MANUAL, fireVpnSelectionMode("US"))
    }

    @Test
    fun homeLocationUsesTheSelectedOrLiveExitCountryAndFlag() {
        val locations = listOf(FireVpnLocation("FI", "Finland", "Helsinki", false, 42, ""))
        val selected = fireVpnHomeLocationDisplay("fi", "", locations, "", "", connected = false)
        assertEquals("Finland · Helsinki", selected.name)
        assertEquals("FI", selected.countryCode)
        assertEquals("Manual selection", selected.selectionLabel)

        val connected = fireVpnHomeLocationDisplay("fastest", "", locations, "fi", "Finland, Helsinki", connected = true)
        assertEquals("Finland, Helsinki", connected.name)
        assertEquals("FI", connected.countryCode)
        assertEquals("🇫🇮", fireVpnCountryFlag(connected.countryCode))
    }

    @Test
    fun accountAllowanceStateDoesNotInventUnlimitedOrLimitedQuota() {
        fun account(unlimited: Boolean = false, limitBytes: Long = 0L) = FireVpnAccount(
            id = "account-id",
            email = "",
            name = "",
            enabled = true,
            active = true,
            status = "ready",
            reasonCode = "",
            quotaUnlimited = unlimited,
            quotaLimitBytes = limitBytes,
            quotaRemainingBytes = 0L,
            quotaResetAtMillis = null,
        )

        assertEquals(FireVpnAccountAllowanceState.UNKNOWN, fireVpnAccountAllowanceState(null))
        assertEquals(FireVpnAccountAllowanceState.UNKNOWN, fireVpnAccountAllowanceState(account()))
        assertEquals(FireVpnAccountAllowanceState.UNLIMITED, fireVpnAccountAllowanceState(account(unlimited = true)))
        assertEquals(FireVpnAccountAllowanceState.LIMITED, fireVpnAccountAllowanceState(account(limitBytes = 10_000L)))
    }

    @Test
    fun fireVpnConfigsGroupRequiresAnActiveEnabledReadyAccount() {
        fun account(active: Boolean = true, enabled: Boolean = true, status: String = "ready") = FireVpnAccount(
            id = "account-id",
            email = "",
            name = "",
            enabled = enabled,
            active = active,
            status = status,
            reasonCode = "",
            quotaUnlimited = false,
            quotaLimitBytes = 0L,
            quotaRemainingBytes = 0L,
            quotaResetAtMillis = null,
        )

        assertTrue(fireVpnHasActiveReadyAccount(listOf(account())))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(active = false))))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(enabled = false))))
        assertFalse(fireVpnHasActiveReadyAccount(listOf(account(status = "needs_sign_in"))))
        assertFalse(fireVpnHasActiveReadyAccount(emptyList()))
    }

    @Test
    fun switchThresholdUsesOnlyAValidValueReportedByTheApiOrSettings() {
        assertEquals(
            87,
            fireVpnReportedSwitchThreshold(
                JSONObject("""{"switch_threshold_percent":87}"""),
                JSONObject("""{"accounts":{"switch_threshold_percent":92}}"""),
            ),
        )
        assertEquals(
            92,
            fireVpnReportedSwitchThreshold(JSONObject(), JSONObject("""{"accounts":{"switch_threshold_percent":92}}""")),
        )
        assertNull(fireVpnReportedSwitchThreshold(JSONObject(), JSONObject()))
        assertNull(
            fireVpnReportedSwitchThreshold(
                JSONObject("""{"switch_threshold_percent":101}"""),
                JSONObject(),
            ),
        )
    }

    @Test
    fun accountReadyOrderNoticeRequiresANewAccountAtTheEndOfTheVerifiedOrder() {
        assertTrue(fireVpnAccountWasAddedAtEnd("new", setOf("old"), listOf("old", "new")))
        assertFalse(fireVpnAccountWasAddedAtEnd("old", setOf("old"), listOf("old", "new")))
        assertFalse(fireVpnAccountWasAddedAtEnd("new", setOf("old"), listOf("new", "old")))
        assertFalse(fireVpnAccountWasAddedAtEnd("", setOf("old"), listOf("old", "")))
    }

    @Test
    fun unknownAccountSnapshotDoesNotLookLikeAnEmptyAccountList() {
        assertEquals(FireVpnAccountListState.LOADING, fireVpnAccountListState(false, false, true))
        assertEquals(FireVpnAccountListState.UNAVAILABLE, fireVpnAccountListState(false, false, false))
        assertEquals(FireVpnAccountListState.EMPTY, fireVpnAccountListState(true, false, false))
        assertEquals(FireVpnAccountListState.AVAILABLE, fireVpnAccountListState(true, true, false))
    }

    @Test
    fun savedAccountSnapshotReloadsWhenDashboardBecomesReady() {
        val address = "127.0.0.1:10820"
        assertFalse(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_STOPPED))
        assertFalse(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_STARTING))
        assertFalse(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_STOPPING))
        assertFalse(fireVpnDashboardShouldLoadSnapshot("", FireVpnVpnService.STATE_READY))
        assertFalse(fireVpnDashboardShouldLoadSnapshot("10.0.2.2:10820", FireVpnVpnService.STATE_READY))
        assertTrue(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_READY))
        assertTrue(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_CONNECTING))
        assertTrue(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_CONNECTED))
        assertTrue(fireVpnDashboardShouldLoadSnapshot(address, FireVpnVpnService.STATE_ERROR))
    }

    @Test
    fun exitInfoUsesTheActualCountryAndAddressesFromConnectedStatus() {
        val exit = parseFireVpnExitInfo(
            JSONObject("""{"exit":{"ipv4":"203.0.113.25","ipv6":"2001:db8::25","country_code":"us","country_name":"United States"}}"""),
        )

        assertEquals("203.0.113.25", exit.ipv4)
        assertEquals("2001:db8::25", exit.ipv6)
        assertEquals("US", exit.countryCode)
        assertEquals("United States", exit.countryName)
        assertEquals("🇺🇸", fireVpnCountryFlag(exit.countryCode))
        assertEquals("", fireVpnCountryFlag("unknown"))

        val noCurrentExit = parseFireVpnExitInfo(
            JSONObject("""{"last_test":{"ok":true,"exit_ipv4":"192.0.2.44","exit_ipv6":"2001:db8::44"}}"""),
        )
        assertEquals("", noCurrentExit.ipv4)
        assertEquals("", noCurrentExit.ipv6)
    }

    @Test
    fun homeStatusParsesLiveTrafficRatesAndHttpsLatencyFromOneStatusPayload() {
        val home = parseFireVpnHomeStatus(
            JSONObject(
                """{"traffic":{"up_rate":1536,"down_rate":4096},"exit":{"ipv4":"203.0.113.25","ipv6":"2001:db8::25","country_code":"us","country_name":"United States"},"last_test":{"ok":true,"http_status":204,"tunnel_ms":210,"tls_ms":180,"response_ms":344,"total_ms":734}}""",
            ),
        )

        assertEquals(1536L, home.uploadRateBytesPerSecond)
        assertEquals(4096L, home.downloadRateBytesPerSecond)
        assertEquals("203.0.113.25", home.exitInfo.ipv4)
        assertEquals("US", home.exitInfo.countryCode)
        assertEquals(true, home.lastConnectionTest?.ok)
        assertEquals(734L, home.lastConnectionTest?.totalMs)
    }

    @Test
    fun missingOrInvalidHomeTrafficRatesStayAtZeroInsteadOfInventingValues() {
        val missing = parseFireVpnHomeStatus(JSONObject())
        assertEquals(0L, missing.uploadRateBytesPerSecond)
        assertEquals(0L, missing.downloadRateBytesPerSecond)

        val invalid = parseFireVpnHomeStatus(JSONObject("""{"traffic":{"up_rate":-10,"down_rate":-20}}"""))
        assertEquals(0L, invalid.uploadRateBytesPerSecond)
        assertEquals(0L, invalid.downloadRateBytesPerSecond)
    }

    @Test
    fun streamedPingEventsAndResultsAreParsedAndRankedByMeasuredLatency() {
        assertEquals(
            FireVpnPingEvent.Started(listOf("US", "DE")),
            parseFireVpnPingEvent("""{"type":"start","codes":["US","DE"]}"""),
        )
        assertEquals(
            FireVpnPingEvent.Location("DE", 42, ""),
            parseFireVpnPingEvent("""{"type":"location","location":{"code":"DE","ping_ms":42}}"""),
        )
        val locations = sortFireVpnLocationsByLatency(
            listOf(
                FireVpnLocation("US", "United States", "", false, 80, ""),
                FireVpnLocation("DE", "Germany", "", false, 42, ""),
                FireVpnLocation("JP", "Japan", "", false, 0, ""),
            ),
        )

        assertEquals(listOf("DE", "US", "JP"), locations.map(FireVpnLocation::code))
    }

    @Test
    fun signInStateRecognizesVerificationAndTerminalSteps() {
        val needsCode = FireVpnSignInState(
            id = "signin-1",
            email = "user@example.com",
            step = "need_email_code",
            message = "Enter the code",
            error = "",
            errorCode = "",
            captcha = "",
            accountId = "",
        )
        assertTrue(needsCode.needsAnswer)
        assertFalse(needsCode.isFinished)
        assertFalse(needsCode.copy(step = "need_email_link").needsAnswer)
        assertFalse(needsCode.copy(step = "need_email_link").isFinished)
        assertTrue(needsCode.copy(step = "done").isFinished)
        assertTrue(needsCode.copy(step = "failed").isFinished)
        assertTrue(needsCode.copy(step = "cancelled").isFinished)
        assertFalse(needsCode.copy(step = "done").needsAnswer)
        assertTrue(
            parseFireVpnSignInState(JSONObject("""{"step":"working","password_accepted":true}"""))
                .passwordAccepted,
        )
    }

    @Test
    fun directSignInAndReauthenticationUseThePinnedApiPayloads() {
        val direct = buildFireVpnSignInPayload(" person@example.com ", "secret pass ")
        assertEquals("person@example.com", direct.getString("email"))
        assertEquals("secret pass ", direct.getString("password"))
        assertFalse(direct.has("account_id"))

        val reauthentication = buildFireVpnSignInPayload(accountId = "account_123")
        assertEquals("account_123", reauthentication.getString("account_id"))
        assertFalse(reauthentication.has("email"))
        assertFalse(reauthentication.has("password"))
    }

    @Test
    fun directSignInDefaultsToApiAndOnlyHttp409TriggersPasswordFallback() {
        assertEquals(FireVpnSignInMethod.DIRECT, fireVpnSignInMethodFromPreference(null))
        assertEquals(FireVpnSignInMethod.DIRECT, fireVpnSignInMethodFromPreference("unknown"))
        assertEquals(FireVpnSignInMethod.BROWSER, fireVpnSignInMethodFromPreference("browser"))

        assertTrue(fireVpnShouldFallbackToPasswordEntry(FireVpnHttpException(409, "any message")))
        assertFalse(fireVpnShouldFallbackToPasswordEntry(FireVpnHttpException(400, "no stored password")))
    }

    @Test
    fun anAccountThatNeedsReauthenticationIsNotTreatedAsReady() {
        val snapshot = FireVpnDashboardSnapshot(
            accountCount = 1,
            enabledAccountCount = 1,
            accountsNeedingSignIn = 1,
            accountSwitchThresholdPercent = 95,
            accountStateCode = "no_usable_account",
            selectedCountry = "",
            selectedLocationName = "",
            locations = emptyList(),
            accounts = emptyList(),
            connectionPhase = "",
            proxyTransport = "",
            proxyStartedAtMillis = null,
            proxyIsSleeping = false,
            uploadRateBytesPerSecond = 0,
            downloadRateBytesPerSecond = 0,
            passSecondsUntilRenewal = 0,
            lastConnectionTest = null,
            exitIpv4 = "",
            exitIpv6 = "",
            settings = FireVpnNativeSettings(
                transport = "h2",
                ipVersion = "auto",
                tunMtu = 0,
                accountThresholdPercent = 95,
                proxyListen = "127.0.0.1:10810",
                proxyUsername = "",
                proxyHasPassword = false,
                routingEnabled = false,
                routingRegion = "",
                routingGeoSiteUrl = "",
                routingGeoIpUrl = "",
                routingUpdateInterval = "240h",
                routingResolveDomains = false,
                routingProxyRules = emptyList(),
                routingDirectRules = emptyList(),
                routingBlockRules = emptyList(),
                routingWarpRules = emptyList(),
                routingWarpServices = emptyList(),
                routingWarpOtherPorts = true,
                dnsServers = emptyList(),
                dnsFallbackToSystem = false,
                sharedRelayEnabled = false,
                apiRelay = "",
                apiRelayEnabled = false,
                helloSplit = "",
                warpAvailable = false,
                warpWays = emptyList(),
                warpEnabled = true,
                warpAlways = false,
                warpOnly = false,
                warpTransport = "",
                warpNoize = "",
                warpScan = "",
                warpFingerprint = "",
                warpWay = "",
                warpIp = "",
                warpSni = "",
                warpEndpoint = "",
                warpMtu = 0,
                upstreamProxyEnabled = false,
                upstreamProxyAddress = "",
                upstreamProxyUsername = "",
                upstreamProxyHasLogin = false,
                verboseLogs = false,
            ),
        )
        assertTrue(snapshot.needsAccountAttention)
    }

    @Test
    fun accountLogEventsHideMaskedEmailsAndPersistentIdentifiers() {
        assertEquals("<account event hidden>", redactFireVpnLogMessage("account refreshed id=abc123 email=ha****@example.com"))
        assertEquals("<account event hidden>", redactFireVpnLogMessage("signin failed account_id=7d8c"))
    }

    @Test
    fun logsHideStandaloneIdsIpsAndConnectionCredentials() {
        assertEquals("proxy id=<hidden> <ip> password=<hidden>", redactFireVpnLogMessage("proxy id=abc123 203.0.113.9 password=hunter2"))
        assertEquals("<account>", redactFireVpnLogMessage("ha****@example.com"))
        assertEquals("token=<hidden> secret=<hidden>", redactFireVpnLogMessage("token=abc123 secret=def456"))
    }
}
