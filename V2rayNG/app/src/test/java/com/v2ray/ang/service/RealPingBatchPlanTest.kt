package com.v2ray.ang.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RealPingBatchPlanTest {
    @Test
    fun singleConcurrencyRemainsSequentialForTcpAndRealPings() {
        assertEquals(1, RealPingBatchPlan.workerCount(1, onlyTcp = false))
        assertEquals(1, RealPingBatchPlan.workerCount(1, onlyTcp = true))
    }

    @Test
    fun tcpTestingUsesAtMostTwiceTheConfiguredConcurrency() {
        assertEquals(8, RealPingBatchPlan.workerCount(4, onlyTcp = true))
        assertEquals(128, RealPingBatchPlan.workerCount(100, onlyTcp = true))
    }

    @Test
    fun deadlineStopsSchedulingAtItsExactBoundary() {
        assertTrue(RealPingBatchPlan.canStartProbe(stopAtEpochMillis = 100, nowEpochMillis = 99))
        assertFalse(RealPingBatchPlan.canStartProbe(stopAtEpochMillis = 100, nowEpochMillis = 100))
        assertTrue(RealPingBatchPlan.canStartProbe(stopAtEpochMillis = null, nowEpochMillis = 100))
    }
}
