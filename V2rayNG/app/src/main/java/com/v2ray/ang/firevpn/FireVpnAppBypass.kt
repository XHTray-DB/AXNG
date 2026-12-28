package com.v2ray.ang.firevpn

import com.v2ray.ang.AppConfig

private val FIREVPN_PACKAGE_NAME = Regex("^[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+$")

private fun validFireVpnPackageNames(candidates: Collection<String>): List<String> =
    candidates.asSequence()
        .map(String::trim)
        .filter { it.isNotEmpty() && FIREVPN_PACKAGE_NAME.matches(it) }
        .distinct()
        .toList()

/** Return valid Android package names while excluding this app from its own VPN tunnel. */
internal fun fireVpnBypassPackageNames(candidates: Collection<String>, ownPackageName: String): List<String> =
    validFireVpnPackageNames(candidates).filter { it != ownPackageName }

/** Add proxy-allowlist apps and reject a nonempty allowlist if Android accepts none of them. */
internal fun fireVpnApplyAllowedApplications(
    requestedPackages: Collection<String>,
    addAllowedApplication: (String) -> Unit,
    onFailure: (String, Exception) -> Unit = { _, _ -> },
): Int {
    var acceptedCount = 0
    requestedPackages.forEach { packageName ->
        try {
            addAllowedApplication(packageName)
            acceptedCount++
        } catch (error: Exception) {
            onFailure(packageName, error)
        }
    }
    if (requestedPackages.isNotEmpty() && acceptedCount == 0) {
        throw IllegalStateException("Android could not apply any selected FireVPN proxy-allowlist apps")
    }
    return acceptedCount
}

internal data class FireVpnAppSelectionPolicy(
    val allowedPackages: List<String>,
    val disallowedPackages: List<String>,
)

internal data class FireVpnTunnelRoutePolicy(
    val ipv6Enabled: Boolean,
    val ipv4Routes: List<String>,
    val ipv6Routes: List<String>,
)

internal fun fireVpnTunnelRoutePolicy(ipv6Enabled: Boolean, bypassLan: Boolean): FireVpnTunnelRoutePolicy =
    FireVpnTunnelRoutePolicy(
        ipv6Enabled = ipv6Enabled,
        ipv4Routes = if (bypassLan) AppConfig.ROUTED_IP_LIST.toList() else listOf("0.0.0.0/0"),
        ipv6Routes = when {
            !ipv6Enabled -> emptyList()
            bypassLan -> listOf("2000::/3", "fc00::/18")
            else -> listOf("::/0")
        },
    )

/**
 * Mirror CoreVpnService's global per-app proxy/bypass modes. FireVPN-specific direct apps remain
 * excluded when all-app or bypass behavior is active; proxy mode is controlled by the global allowlist.
 */
internal fun fireVpnAppSelectionPolicy(
    perAppProxyEnabled: Boolean,
    bypassMode: Boolean,
    selectedPackages: Collection<String>?,
    ownPackageName: String,
    fireVpnDirectPackages: Collection<String>,
): FireVpnAppSelectionPolicy {
    val selected = fireVpnBypassPackageNames(selectedPackages.orEmpty(), ownPackageName)
    val direct = fireVpnBypassPackageNames(fireVpnDirectPackages, ownPackageName)
    val own = validFireVpnPackageNames(listOf(ownPackageName))
    if (perAppProxyEnabled && selected.isNotEmpty()) {
        if (!bypassMode) {
            return FireVpnAppSelectionPolicy(allowedPackages = selected, disallowedPackages = emptyList())
        }
        return FireVpnAppSelectionPolicy(
            allowedPackages = emptyList(),
            disallowedPackages = validFireVpnPackageNames(selected + direct + own),
        )
    }
    return FireVpnAppSelectionPolicy(
        allowedPackages = emptyList(),
        disallowedPackages = validFireVpnPackageNames(direct + own),
    )
}
