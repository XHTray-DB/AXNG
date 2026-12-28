package com.v2ray.ang.service

import com.v2ray.ang.dto.TestServiceMessage
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BulkTestMaintenanceTest {
    @Test
    fun onlyWholeGroupRelayRunsTriggerAutomaticMaintenance() {
        assertTrue(TestServiceMessage(key = 0, subscriptionId = "group").shouldRunAutomaticMaintenance())
        assertFalse(
            TestServiceMessage(
                key = 0,
                subscriptionId = "group",
                serverGuids = listOf("selected"),
            ).shouldRunAutomaticMaintenance()
        )
        assertFalse(
            TestServiceMessage(
                key = 0,
                subscriptionId = "group",
                onlyTcp = true,
            ).shouldRunAutomaticMaintenance()
        )
        assertFalse(
            TestServiceMessage(
                key = 0,
                subscriptionId = "group",
                serverGuids = listOf("selected"),
                onlyTcp = true,
            ).shouldRunAutomaticMaintenance()
        )
    }
}
