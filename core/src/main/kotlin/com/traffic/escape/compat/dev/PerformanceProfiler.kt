package com.traffic.escape.compat.dev

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.profiling.GLProfiler
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

private const val TAG = "PerformanceProfiler"
private const val MAX_FRAME_SAMPLES = 2048
private const val REPORT_INTERVAL_NANOS = 5_000_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000.0
private const val NANOS_PER_MILLISECOND = 1_000_000.0
private const val BYTES_PER_KILOBYTE = 1024L
private const val TARGET_FRAME_INTERVAL_NANOS = 16_670_000L
private const val LONG_FRAME_THRESHOLD_NANOS = 33_330_000L

data class PerformanceMemorySample(
    val javaHeapUsedBytes: Long,
    val javaHeapCommittedBytes: Long,
    val javaHeapMaxBytes: Long,
    val nativeHeapAllocatedBytes: Long,
    val nativeHeapSizeBytes: Long,
    val totalPssKilobytes: Int,
    val javaPssKilobytes: Int,
    val nativePssKilobytes: Int,
    val gcCount: Long?,
    val gcTimeMillis: Long?
)

internal data class FrameTimeSummary(
    val frames: Int,
    val averageFps: Double,
    val p95FrameMillis: Double,
    val p99FrameMillis: Double,
    val onePercentLowFps: Double,
    val withinTargetPercent: Double,
    val longFrameCount: Int,
    val maxFrameMillis: Double
)

internal fun summarizeFrameIntervals(intervalsNanos: LongArray): FrameTimeSummary {
    require(intervalsNanos.isNotEmpty()) { "At least one frame interval is required." }
    require(intervalsNanos.all { it > 0L }) { "Frame intervals must be positive." }

    val sorted = intervalsNanos.copyOf().apply { sort() }
    val totalNanos = intervalsNanos.sum()
    val p95Nanos = sorted[percentileIndex(sorted.size, 0.95)]
    val p99Nanos = sorted[percentileIndex(sorted.size, 0.99)]
    val targetFrames = intervalsNanos.count { it <= TARGET_FRAME_INTERVAL_NANOS }

    return FrameTimeSummary(
        frames = intervalsNanos.size,
        averageFps = intervalsNanos.size * NANOS_PER_SECOND / totalNanos,
        p95FrameMillis = p95Nanos / NANOS_PER_MILLISECOND,
        p99FrameMillis = p99Nanos / NANOS_PER_MILLISECOND,
        onePercentLowFps = NANOS_PER_SECOND / p99Nanos,
        withinTargetPercent = targetFrames * 100.0 / intervalsNanos.size,
        longFrameCount = intervalsNanos.count { it > LONG_FRAME_THRESHOLD_NANOS },
        maxFrameMillis = sorted.last() / NANOS_PER_MILLISECOND
    )
}

private fun percentileIndex(size: Int, percentile: Double): Int =
    (kotlin.math.ceil(size * percentile).toInt() - 1).coerceIn(0, size - 1)

class PerformanceProfiler(
    private val sampleMemory: () -> PerformanceMemorySample
) {
    private data class CompletedMemorySample(
        val sample: PerformanceMemorySample,
        val completedAtNanos: Long
    )

    private var glProfiler: GLProfiler? = null
    private val frameIntervalsNanos = LongArray(MAX_FRAME_SAMPLES)
    private val memorySamplerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "performance-memory-sampler").apply { isDaemon = true }
    }
    private var memorySampleFuture: Future<CompletedMemorySample>? = null
    private var latestMemorySample: PerformanceMemorySample? = null
    private var latestMemorySampleAtNanos = 0L
    private var frameSampleCount = 0
    private var frameCount = 0
    private var lastFrameStartNanos = 0L
    private var windowStartNanos = 0L
    private var gameCreateNanos = 0L
    private var renderCpuNanos = 0L
    private var drawCalls = 0L
    private var textureBindings = 0L
    private var glCalls = 0L
    private var maxDrawCalls = 0
    private var maxTextureBindings = 0
    private var activeRoute = "UNKNOWN"
    private var activeScreenName = "UNKNOWN"
    private var pendingRoute: String? = null
    private var pendingScreenName: String? = null
    private var pendingScreenStartNanos = 0L
    private var previousGcCount: Long? = null
    private var previousGcTimeMillis: Long? = null

    fun start() {
        if (glProfiler != null) return
        gameCreateNanos = System.nanoTime()
        windowStartNanos = gameCreateNanos
        enableGlProfiler()
        Gdx.app.log(TAG, "PERF_START profileable_render_instrumentation=enabled")
    }

    fun beginFrame(): Long = System.nanoTime()

    fun endFrame(screenName: String, frameStartNanos: Long) {
        val profiler = glProfiler ?: return
        val completedAtNanos = System.nanoTime()
        if (lastFrameStartNanos != 0L) {
            val intervalNanos = frameStartNanos - lastFrameStartNanos
            if (intervalNanos > 0L && frameSampleCount < frameIntervalsNanos.size) {
                frameIntervalsNanos[frameSampleCount++] = intervalNanos
            }
        }
        lastFrameStartNanos = frameStartNanos
        frameCount++
        renderCpuNanos += completedAtNanos - frameStartNanos
        drawCalls += profiler.drawCalls
        textureBindings += profiler.textureBindings
        glCalls += profiler.calls
        maxDrawCalls = maxOf(maxDrawCalls, profiler.drawCalls)
        maxTextureBindings = maxOf(maxTextureBindings, profiler.textureBindings)
        profiler.reset()

        completePendingScreenTransition(screenName, completedAtNanos)
        if (completedAtNanos - windowStartNanos >= REPORT_INTERVAL_NANOS) {
            reportWindow(screenName, completedAtNanos)
        }
    }

    fun screenRequested(route: String, screenName: String) {
        if (glProfiler != null && (route != activeRoute || screenName != activeScreenName)) {
            reportWindow(activeScreenName, System.nanoTime())
        }
        activeRoute = route
        activeScreenName = screenName
        pendingRoute = route
        pendingScreenName = screenName
        pendingScreenStartNanos = System.nanoTime()
    }

    fun pause() {
        if (glProfiler == null) return
        reportWindow("PAUSED", System.nanoTime())
        glProfiler?.disable()
        glProfiler = null
        lastFrameStartNanos = 0L
        Gdx.app.log(TAG, "PERF_LIFECYCLE event=pause")
    }

    fun resume() {
        if (glProfiler != null) return
        enableGlProfiler()
        resetWindow(System.nanoTime())
        Gdx.app.log(TAG, "PERF_LIFECYCLE event=resume")
    }

    fun dispose() {
        reportWindow("DISPOSED", System.nanoTime())
        glProfiler?.disable()
        glProfiler = null
        lastFrameStartNanos = 0L
        memorySamplerExecutor.shutdownNow()
    }

    private fun enableGlProfiler() {
        glProfiler = GLProfiler(Gdx.graphics).also(GLProfiler::enable)
    }

    private fun completePendingScreenTransition(screenName: String, completedAtNanos: Long) {
        val requestedScreen = pendingScreenName ?: return
        if (requestedScreen != screenName) return
        val route = pendingRoute ?: activeRoute
        val elapsedNanos = completedAtNanos - pendingScreenStartNanos
        val sinceCreateNanos = completedAtNanos - gameCreateNanos
        Gdx.app.log(
            TAG,
            "PERF_SCREEN_READY route=$route screen=$screenName " +
                "transition_ms=${milliseconds(elapsedNanos)} game_create_ms=${milliseconds(sinceCreateNanos)}"
        )
        if (route == "HOME" && screenName == "HomeScreen") {
            Gdx.app.log(TAG, "PERF_HOME_READY game_create_ms=${milliseconds(sinceCreateNanos)}")
        }
        pendingRoute = null
        pendingScreenName = null
    }

    private fun reportWindow(screenName: String, completedAtNanos: Long) {
        if (frameSampleCount == 0) {
            resetWindow(completedAtNanos)
            return
        }
        val summary = summarizeFrameIntervals(frameIntervalsNanos.copyOf(frameSampleCount))
        val memory = collectMemorySample()
        val gcCountDelta = memory?.gcCount?.let { current ->
            previousGcCount?.let { current - it }
        }
        val gcTimeDelta = memory?.gcTimeMillis?.let { current ->
            previousGcTimeMillis?.let { current - it }
        }
        Gdx.app.log(
            TAG,
            "PERF_WINDOW route=$activeRoute screen=$screenName " +
                "sampled_frames=${summary.frames} avg_fps=${decimal(summary.averageFps)} " +
                "fps_1pct_low=${decimal(summary.onePercentLowFps)} " +
                "avg_frame_ms=${decimal(1000.0 / summary.averageFps)} " +
                "p95_frame_ms=${decimal(summary.p95FrameMillis)} " +
                "p99_frame_ms=${decimal(summary.p99FrameMillis)} " +
                "within_16_67ms_pct=${decimal(summary.withinTargetPercent)} " +
                "spikes_over_33_3ms=${summary.longFrameCount} max_frame_ms=${decimal(summary.maxFrameMillis)} " +
                "avg_render_cpu_ms=${decimal(renderCpuNanos / frameCount / NANOS_PER_MILLISECOND)} " +
                "avg_gl_calls=${decimal(glCalls.toDouble() / frameCount)} " +
                "avg_draw_calls=${decimal(drawCalls.toDouble() / frameCount)} max_draw_calls=$maxDrawCalls " +
                "avg_texture_bindings=${decimal(textureBindings.toDouble() / frameCount)} " +
                "max_texture_bindings=$maxTextureBindings " +
                "memory_sample_age_ms=${memory?.let { milliseconds(completedAtNanos - latestMemorySampleAtNanos) } ?: "n/a"} " +
                "java_heap_used_kb=${memory?.let { kilobytes(it.javaHeapUsedBytes) } ?: "n/a"} " +
                "java_heap_committed_kb=${memory?.let { kilobytes(it.javaHeapCommittedBytes) } ?: "n/a"} " +
                "java_heap_max_kb=${memory?.let { kilobytes(it.javaHeapMaxBytes) } ?: "n/a"} " +
                "native_heap_allocated_kb=${memory?.let { kilobytes(it.nativeHeapAllocatedBytes) } ?: "n/a"} " +
                "native_heap_size_kb=${memory?.let { kilobytes(it.nativeHeapSizeBytes) } ?: "n/a"} " +
                "pss_total_kb=${memory?.totalPssKilobytes?.toString() ?: "n/a"} " +
                "java_pss_kb=${memory?.javaPssKilobytes?.toString() ?: "n/a"} " +
                "native_pss_kb=${memory?.nativePssKilobytes?.toString() ?: "n/a"} " +
                "gc_count=${memory?.gcCount?.toString() ?: "n/a"} " +
                "gc_time_ms=${memory?.gcTimeMillis?.toString() ?: "n/a"} " +
                "gc_count_delta=${gcCountDelta?.toString() ?: "n/a"} " +
                "gc_time_delta_ms=${gcTimeDelta?.toString() ?: "n/a"} " +
                "window_ms=${milliseconds(completedAtNanos - windowStartNanos)}"
        )
        if (memory != null) {
            previousGcCount = memory.gcCount
            previousGcTimeMillis = memory.gcTimeMillis
        }
        resetWindow(completedAtNanos)
    }

    private fun collectMemorySample(): PerformanceMemorySample? {
        val future = memorySampleFuture
        if (future != null && future.isDone) {
            val completed = future.get()
            latestMemorySample = completed.sample
            latestMemorySampleAtNanos = completed.completedAtNanos
            memorySampleFuture = null
        }
        if (memorySampleFuture == null && !memorySamplerExecutor.isShutdown) {
            memorySampleFuture = memorySamplerExecutor.submit<CompletedMemorySample> {
                CompletedMemorySample(sampleMemory(), System.nanoTime())
            }
        }
        return latestMemorySample
    }

    private fun resetWindow(nowNanos: Long) {
        frameSampleCount = 0
        frameCount = 0
        windowStartNanos = nowNanos
        renderCpuNanos = 0L
        drawCalls = 0L
        textureBindings = 0L
        glCalls = 0L
        maxDrawCalls = 0
        maxTextureBindings = 0
    }

    private fun milliseconds(nanos: Long): String = decimal(nanos / NANOS_PER_MILLISECOND)

    private fun kilobytes(bytes: Long): Long = bytes / BYTES_PER_KILOBYTE

    private fun decimal(value: Double): String = String.format(Locale.US, "%.2f", value)
}
