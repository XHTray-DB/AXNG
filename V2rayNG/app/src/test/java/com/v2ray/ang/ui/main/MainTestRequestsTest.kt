package com.v2ray.ang.ui.main

import com.v2ray.ang.ui.mobile.main.MainTestRequests
import com.v2ray.ang.ui.mobile.main.ServerTestDelays
import com.v2ray.ang.ui.mobile.main.clearServerTestDelayForTarget
import com.v2ray.ang.ui.mobile.main.selectServerTestTargets
import com.v2ray.ang.ui.mobile.main.updateServerTestDelays
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainTestRequestsTest {
    @Test
    fun onlyTheLatestCurrentRequestCanFinishOnce() {
        val requests = MainTestRequests()
        assertFalse(requests.isTesting)
        assertFalse(requests.completeCurrent(""))
        val first = requests.beginCurrent()
        val second = requests.beginCurrent()
        assertNotEquals(first, second)
        assertFalse(requests.completeCurrent(first))
        assertTrue(requests.isTesting)
        assertTrue(requests.completeCurrent(second))
        assertFalse(requests.completeCurrent(second))
        assertFalse(requests.isTesting)
    }

    @Test
    fun stopAndRestartInvalidateThePreviousConnectionRequest() {
        val requests = MainTestRequests()
        val stopped = requests.beginCurrent()
        requests.invalidateCurrent()
        assertFalse(requests.completeCurrent(stopped))
        val restarted = requests.beginCurrent()
        assertFalse(requests.completeCurrent(stopped))
        assertTrue(requests.completeCurrent(restarted))
    }

    @Test
    fun onePingRequestCanPublishLatencyThenEnrichedEndpointData() {
        val requests = MainTestRequests()
        val current = requests.beginCurrent()
        assertTrue(requests.isCurrent(current))
        assertTrue(requests.isCurrent(current))
        val replacement = requests.beginCurrent()
        assertFalse(requests.isCurrent(current))
        assertTrue(requests.isCurrent(replacement))
        requests.invalidateCurrent()
        assertFalse(requests.isCurrent(replacement))
    }

    @Test
    fun bulkCancellationAndReplacementRejectLateCompletionEvenInTheSameGroup() {
        val requests = MainTestRequests()
        val cancelled = requests.beginBulk("group")
        requests.cancelBulk()
        assertNull(requests.completeBulk(cancelled.id))
        val replaced = requests.beginBulk("group")
        val current = requests.beginBulk("group")
        assertNull(requests.completeBulk(replaced.id))
        assertEquals(current, requests.bulk)
        assertEquals(current, requests.completeBulk(current.id))
        assertNull(requests.completeBulk(current.id))
        assertFalse(requests.isTesting)
    }

    @Test
    fun currentResultDoesNotFinishAnIndependentBulkTest() {
        val requests = MainTestRequests()
        val bulk = requests.beginBulk("") // All servers is a valid group ID.
        val current = requests.beginCurrent()
        assertTrue(requests.completeCurrent(current))
        assertTrue(requests.isTesting)
        assertEquals(bulk, requests.completeBulk(bulk.id))
        assertFalse(requests.isTesting)
    }

    @Test
    fun bulkRequestRetainsWhetherItIsTcpOnly() {
        val requests = MainTestRequests()
        assertFalse(requests.beginBulk("group", onlyTcp = false).onlyTcp)
        requests.cancelBulk()
        assertTrue(requests.beginBulk("group", onlyTcp = true).onlyTcp)
    }

    @Test
    fun tcpAndRealResultsUpdateIndependentFields() {
        val initial = ServerTestDelays(realPingMillis = 42, tcpPingMillis = 17)
        assertEquals(
            ServerTestDelays(realPingMillis = 42, tcpPingMillis = 88),
            updateServerTestDelays(initial, resultMillis = 88, onlyTcp = true),
        )
        assertEquals(
            ServerTestDelays(realPingMillis = 93, tcpPingMillis = 17),
            updateServerTestDelays(initial, resultMillis = 93, onlyTcp = false),
        )
    }

    @Test
    fun selectedTestClearsOnlyItsResultAndLeavesUnselectedResultsUntouched() {
        val initial = ServerTestDelays(realPingMillis = 42, tcpPingMillis = 17)
        assertEquals(
            initial,
            clearServerTestDelayForTarget(initial, isTarget = false, onlyTcp = true),
        )
        assertEquals(
            ServerTestDelays(realPingMillis = 42, tcpPingMillis = 0),
            clearServerTestDelayForTarget(initial, isTarget = true, onlyTcp = true),
        )
        assertEquals(
            ServerTestDelays(realPingMillis = 0, tcpPingMillis = 17),
            clearServerTestDelayForTarget(initial, isTarget = true, onlyTcp = false),
        )
    }

    @Test
    fun selectedPingTargetsExcludeUnselectedServersAndKeepListOrder() {
        assertEquals(
            listOf("b", "d"),
            selectServerTestTargets(listOf("a", "b", "c", "d"), setOf("d", "b")),
        )
    }
}
