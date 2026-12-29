package com.traffic.escape.compat

import com.traffic.escape.compat.dev.summarizeFrameIntervals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PerformanceProfilerTest {
    @Test
    fun `frame summary reports pacing percentiles and long spikes`() {
        val summary = summarizeFrameIntervals(
            longArrayOf(50_000_000L, 16_000_000L, 33_333_334L, 16_670_000L)
        )

        assertEquals(4, summary.frames)
        assertEquals(4_000_000_000.0 / 116_003_334.0, summary.averageFps)
        assertEquals(50.0, summary.p95FrameMillis)
        assertEquals(50.0, summary.p99FrameMillis)
        assertEquals(20.0, summary.onePercentLowFps)
        assertEquals(50.0, summary.withinTargetPercent)
        assertEquals(2, summary.longFrameCount)
        assertEquals(50.0, summary.maxFrameMillis)
    }

    @Test
    fun `frame summary rejects invalid intervals`() {
        assertFailsWith<IllegalArgumentException> {
            summarizeFrameIntervals(longArrayOf(16_000_000L, 0L))
        }
    }
}
