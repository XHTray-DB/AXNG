package com.v2ray.ang.dto.entities

import com.v2ray.ang.util.Utils

data class ServerAffiliationInfo(
    var testDelayMillis: Long = 0L,
    var tcpTestDelayMillis: Long = 0L,
    var lastTestWasTcp: Boolean = false,
    var lastXrayPingMillis: Long? = null,
    var lastXrayExitIpv4: String? = null,
    var lastXrayExitIpv6: String? = null,
    var lastXrayExitCountry: String? = null,
)

internal fun ServerAffiliationInfo.lastTestDelayMillis(): Long =
    if (lastTestWasTcp) tcpTestDelayMillis else testDelayMillis

internal fun ServerAffiliationInfo.isInvalidByLastTest(): Boolean =
    lastTestDelayMillis() < 0L

internal fun ServerAffiliationInfo.testResultSortKey(): Long =
    lastTestDelayMillis().takeIf { it > 0L } ?: Long.MAX_VALUE

internal fun mergeXrayConnectionInfo(
    current: ServerAffiliationInfo,
    pingMillis: Long? = null,
    ipv4: String? = null,
    ipv6: String? = null,
    country: String? = null,
): ServerAffiliationInfo {
    val validIpv4 = ipv4?.trim()?.takeIf { !it.contains(':') && Utils.isPureIpAddress(it) }
    val validIpv6 = ipv6?.trim()?.takeIf { it.contains(':') && Utils.isPureIpAddress(it) }
    val validCountry = country?.trim()?.takeIf { it.isNotEmpty() }

    return current.copy(
        lastXrayPingMillis = pingMillis?.takeIf { it >= 0L } ?: current.lastXrayPingMillis,
        lastXrayExitIpv4 = validIpv4 ?: current.lastXrayExitIpv4,
        lastXrayExitIpv6 = validIpv6 ?: current.lastXrayExitIpv6,
        lastXrayExitCountry = validCountry ?: current.lastXrayExitCountry,
    )
}

internal fun selectXrayServerGuid(
    selectedGuid: String?,
    lastSuccessfulGuid: String?,
    profileExists: (String) -> Boolean,
): String? = selectedGuid?.takeIf { it.isNotBlank() && profileExists(it) }
    ?: lastSuccessfulGuid?.takeIf { it.isNotBlank() && profileExists(it) }
