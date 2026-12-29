package com.traffic.escape.compat

import android.os.Debug
import com.traffic.escape.compat.dev.PerformanceMemorySample

internal object AndroidPerformanceSampler {
    fun sample(): PerformanceMemorySample {
        val runtime = Runtime.getRuntime()
        val memoryInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(memoryInfo)
        val runtimeStats = Debug.getRuntimeStats()

        return PerformanceMemorySample(
            javaHeapUsedBytes = runtime.totalMemory() - runtime.freeMemory(),
            javaHeapCommittedBytes = runtime.totalMemory(),
            javaHeapMaxBytes = runtime.maxMemory(),
            nativeHeapAllocatedBytes = Debug.getNativeHeapAllocatedSize(),
            nativeHeapSizeBytes = Debug.getNativeHeapSize(),
            totalPssKilobytes = memoryInfo.totalPss,
            javaPssKilobytes = memoryInfo.dalvikPss,
            nativePssKilobytes = memoryInfo.nativePss,
            gcCount = runtimeStats["art.gc.gc-count"]?.toLongOrNull(),
            gcTimeMillis = runtimeStats["art.gc.gc-time"]?.toLongOrNull()
        )
    }
}
