package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PingReportManagerTest {
    @Test
    fun chunksAllResultsBelowTheServerRateLimit() {
        val rows = (0 until PingReportManager.MAX_ROWS + 1).map {
            PingReportManager.Row(linkId = it.toString(), ok = true, latencyMs = 1)
        }

        val batches = PingReportManager.chunkRows(rows)

        assertEquals(listOf(PingReportManager.MAX_ROWS, 1), batches.map { it.size })
        assertEquals(rows, batches.flatten())
    }

    @Test
    fun emptyResultsProduceNoUploadBatches() {
        assertEquals(emptyList<List<PingReportManager.Row>>(), PingReportManager.chunkRows(emptyList()))
    }

    @Test
    fun uploadBatchesAreNotStartedIfTheyMayOutlastTheCellularWindow() {
        assertEquals(true, PingReportManager.canStartBatch(100_000, 10_000, 0))
        assertEquals(false, PingReportManager.canStartBatch(100_000, 66_000, 0))
        assertEquals(false, PingReportManager.canStartBatch(100_000, 10_000, 60_000))
        assertEquals(true, PingReportManager.canStartBatch(null, 10_000, 60_000))
    }
}
