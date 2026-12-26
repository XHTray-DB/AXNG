package com.v2ray.ang.firevpn

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
    fun locationSelectionMapsToTheUpstreamSupportedModes() {
        assertEquals(FireVpnSelectionMode.RECOMMENDED, fireVpnSelectionMode(""))
        assertEquals(FireVpnSelectionMode.FASTEST, fireVpnSelectionMode("fastest"))
        assertEquals(FireVpnSelectionMode.MANUAL, fireVpnSelectionMode("US"))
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
        assertTrue(needsCode.copy(step = "done").isFinished)
        assertTrue(needsCode.copy(step = "failed").isFinished)
        assertFalse(needsCode.copy(step = "done").needsAnswer)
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
