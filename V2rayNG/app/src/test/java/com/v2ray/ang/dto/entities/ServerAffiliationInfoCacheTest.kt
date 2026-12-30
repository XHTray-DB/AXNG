package com.v2ray.ang.dto.entities

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ServerAffiliationInfoCacheTest {
    @Test
    fun validExplicitSelectionTakesPriorityOverLastSuccessfulServer() {
        val available = setOf("selected", "last-good")

        assertEquals(
            "selected",
            selectXrayServerGuid("selected", "last-good", available::contains),
        )
    }

    @Test
    fun missingOrInvalidSelectionFallsBackOnlyToAnExistingLastSuccess() {
        val available = setOf("last-good")

        assertEquals("last-good", selectXrayServerGuid(null, "last-good", available::contains))
        assertEquals("last-good", selectXrayServerGuid("deleted", "last-good", available::contains))
        assertEquals(null, selectXrayServerGuid("deleted", "also-deleted", available::contains))
    }

    @Test
    fun xrayCacheMergePreservesOtherDelaysAndRejectsInvalidNewValues() {
        val current = ServerAffiliationInfo(
            testDelayMillis = 42,
            tcpTestDelayMillis = 11,
            lastXrayPingMillis = 90,
            lastXrayExitIpv4 = "203.0.113.8",
            lastXrayExitIpv6 = "2001:db8::8",
            lastXrayExitCountry = "US",
        )

        val merged = mergeXrayConnectionInfo(
            current = current,
            pingMillis = -1,
            ipv4 = "not-an-ip",
            ipv6 = "2001:db8::/bad",
            country = "   ",
        )

        assertEquals(current, merged)
    }

    @Test
    fun validXrayCacheUpdateChangesOnlyXrayFields() {
        val current = ServerAffiliationInfo(testDelayMillis = 42, tcpTestDelayMillis = 11)

        val merged = mergeXrayConnectionInfo(
            current = current,
            pingMillis = 123,
            ipv4 = "203.0.113.9",
            ipv6 = "2001:db8::9",
            country = "US",
        )

        assertEquals(42, merged.testDelayMillis)
        assertEquals(11, merged.tcpTestDelayMillis)
        assertEquals(123, merged.lastXrayPingMillis)
        assertEquals("203.0.113.9", merged.lastXrayExitIpv4)
        assertEquals("2001:db8::9", merged.lastXrayExitIpv6)
        assertEquals("US", merged.lastXrayExitCountry)
    }

    @Test
    fun invalidnessAndSortingUseTheMostRecentTestType() {
        val failedRealAfterSuccessfulTcp = ServerAffiliationInfo(
            testDelayMillis = -1,
            tcpTestDelayMillis = 42,
            lastTestWasTcp = false,
        )
        val successfulTcpAfterFailedReal = ServerAffiliationInfo(
            testDelayMillis = -1,
            tcpTestDelayMillis = 17,
            lastTestWasTcp = true,
        )

        assertTrue(failedRealAfterSuccessfulTcp.isInvalidByLastTest())
        assertEquals(Long.MAX_VALUE, failedRealAfterSuccessfulTcp.testResultSortKey())
        assertFalse(successfulTcpAfterFailedReal.isInvalidByLastTest())
        assertEquals(17L, successfulTcpAfterFailedReal.testResultSortKey())
    }

    @Test
    fun missingOrFailedLatestResultsSortAfterSuccessfulResults() {
        assertEquals(
            Long.MAX_VALUE,
            ServerAffiliationInfo(testDelayMillis = 0, tcpTestDelayMillis = 0).testResultSortKey(),
        )
        assertEquals(
            Long.MAX_VALUE,
            ServerAffiliationInfo(testDelayMillis = 0, tcpTestDelayMillis = -1, lastTestWasTcp = true)
                .testResultSortKey(),
        )
    }
}
