package com.v2ray.ang.firevpn

import com.v2ray.ang.AppConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FireVpnAppBypassTest {
    @Test
    fun keepsValidDistinctPackagesAndNeverIncludesTheVpnAppItself() {
        assertEquals(
            listOf("com.example.browser", "org.chat.app"),
            fireVpnBypassPackageNames(
                listOf(" com.example.browser ", "org.chat.app", "com.example.browser", "", "invalid/name", "com.axng.app"),
                ownPackageName = "com.axng.app",
            ),
        )
    }

    @Test
    fun proxyModeUsesTheAppWideAllowlist() {
        assertEquals(
            FireVpnAppSelectionPolicy(
                allowedPackages = listOf("com.example.browser", "org.chat.app"),
                disallowedPackages = emptyList(),
            ),
            fireVpnAppSelectionPolicy(
                perAppProxyEnabled = true,
                bypassMode = false,
                selectedPackages = listOf("com.example.browser", "org.chat.app", "com.axng.app"),
                ownPackageName = "com.axng.app",
                fireVpnDirectPackages = listOf("net.firevpn.direct"),
            ),
        )
    }

    @Test
    fun bypassModeExcludesSelectedAndFireVpnDirectAppsAndTheVpnItself() {
        assertEquals(
            FireVpnAppSelectionPolicy(
                allowedPackages = emptyList(),
                disallowedPackages = listOf("com.example.browser", "net.firevpn.direct", "com.axng.app"),
            ),
            fireVpnAppSelectionPolicy(
                perAppProxyEnabled = true,
                bypassMode = true,
                selectedPackages = listOf("com.example.browser"),
                ownPackageName = "com.axng.app",
                fireVpnDirectPackages = listOf("net.firevpn.direct"),
            ),
        )
    }

    @Test
    fun disabledOrEmptyGlobalSelectionKeepsFullTunnelAndFireVpnDirectExclusions() {
        val expected = FireVpnAppSelectionPolicy(
            allowedPackages = emptyList(),
            disallowedPackages = listOf("net.firevpn.direct", "com.axng.app"),
        )
        assertEquals(
            expected,
            fireVpnAppSelectionPolicy(
                perAppProxyEnabled = false,
                bypassMode = false,
                selectedPackages = listOf("com.example.browser"),
                ownPackageName = "com.axng.app",
                fireVpnDirectPackages = listOf("net.firevpn.direct"),
            ),
        )
        assertEquals(
            expected,
            fireVpnAppSelectionPolicy(
                perAppProxyEnabled = true,
                bypassMode = false,
                selectedPackages = emptyList(),
                ownPackageName = "com.axng.app",
                fireVpnDirectPackages = listOf("net.firevpn.direct"),
            ),
        )
    }

    @Test
    fun tunnelRoutesFollowIpv6AndLanBypassPreferences() {
        assertEquals(listOf("0.0.0.0/0"), fireVpnTunnelRoutePolicy(ipv6Enabled = false, bypassLan = false).ipv4Routes)
        assertEquals(emptyList<String>(), fireVpnTunnelRoutePolicy(ipv6Enabled = false, bypassLan = false).ipv6Routes)
        assertEquals(listOf("::/0"), fireVpnTunnelRoutePolicy(ipv6Enabled = true, bypassLan = false).ipv6Routes)
        assertEquals(listOf("2000::/3", "fc00::/18"), fireVpnTunnelRoutePolicy(ipv6Enabled = true, bypassLan = true).ipv6Routes)
        assertEquals(AppConfig.ROUTED_IP_LIST, fireVpnTunnelRoutePolicy(ipv6Enabled = true, bypassLan = true).ipv4Routes)
    }

    @Test
    fun bypassDisabledAndEmptySelectionModesDoNotRequireAnAllowedApplication() {
        val modes = listOf(
            fireVpnAppSelectionPolicy(false, false, listOf("com.example.browser"), "com.axng.app", emptyList()),
            fireVpnAppSelectionPolicy(true, false, emptyList(), "com.axng.app", emptyList()),
            fireVpnAppSelectionPolicy(true, true, listOf("com.example.browser"), "com.axng.app", emptyList()),
        )

        modes.forEach { policy ->
            assertEquals(emptyList<String>(), policy.allowedPackages)
            assertEquals(
                0,
                fireVpnApplyAllowedApplications(
                    policy.allowedPackages,
                    addAllowedApplication = { error("This mode must not add proxy-allowlist apps") },
                ),
            )
        }
    }

    @Test
    fun partiallyAvailableProxyAllowlistKeepsAcceptedAppsAndIgnoresIndividualFailures() {
        val attempted = mutableListOf<String>()
        val failures = mutableListOf<String>()
        val accepted = fireVpnApplyAllowedApplications(
            listOf("com.example.installed", "com.example.stale"),
            addAllowedApplication = { packageName ->
                attempted += packageName
                if (packageName == "com.example.stale") throw IllegalArgumentException("Package not installed")
            },
            onFailure = { packageName, _ -> failures += packageName },
        )

        assertEquals(listOf("com.example.installed", "com.example.stale"), attempted)
        assertEquals(listOf("com.example.stale"), failures)
        assertEquals(1, accepted)
    }

    @Test
    fun entirelyUnavailableNonemptyProxyAllowlistFailsClosed() {
        val attempted = mutableListOf<String>()

        assertThrows(IllegalStateException::class.java) {
            fireVpnApplyAllowedApplications(
                listOf("com.example.stale.one", "com.example.stale.two"),
                addAllowedApplication = { packageName ->
                    attempted += packageName
                    throw IllegalArgumentException("Package not installed")
                },
            )
        }

        assertEquals(listOf("com.example.stale.one", "com.example.stale.two"), attempted)
    }
}
