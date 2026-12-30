package com.v2ray.ang.handler

import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SpeedtestManagerTest {
    @Test
    fun socketConnectTimeMeasuresAnOpenLoopbackPort() {
        ServerSocket(0).use { server ->
            val acceptExecutor = Executors.newSingleThreadExecutor()
            try {
                val accepted = acceptExecutor.submit<Unit> { server.accept().close() }
                val delay = SpeedtestManager.socketConnectTime("127.0.0.1", server.localPort, 1_000)

                assertTrue(delay > 0L, "expected a visible successful TCP measurement, got $delay")
                accepted.get(1, TimeUnit.SECONDS)
            } finally {
                acceptExecutor.shutdownNow()
            }
        }
    }

    @Test
    fun socketConnectTimeRejectsInvalidInputs() {
        assertEquals(-1L, SpeedtestManager.socketConnectTime("127.0.0.1", 0, 1_000))
        assertEquals(-1L, SpeedtestManager.socketConnectTime("127.0.0.1", 80, 0))
    }
}
