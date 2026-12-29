package io.github.pgodlews.wormhole

import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Calls are serialized by the renderer's stateLock. Never interrupt a running codec operation. */
internal class RendererTicker(private val worker: ScheduledExecutorService, private val tick: () -> Unit) {
    private var task: ScheduledFuture<*>? = null
    private var periodMs = 0L

    fun start(ms: Long) {
        if (periodMs == ms) return
        stop()
        task = worker.scheduleWithFixedDelay(tick, 0, ms, TimeUnit.MILLISECONDS)
        periodMs = ms
    }

    fun stop() {
        task?.cancel(false)
        task = null
        periodMs = 0L
    }
}

/** Leave time for delayed decoder output after the last input. Keep draining even during a long pause. */
internal class VideoCadence {
    private var lastActivity = 0L

    fun active(now: Long): Long {
        lastActivity = now
        return 4L
    }

    fun periodMs(now: Long, queued: Boolean): Long {
        if (queued) return active(now)
        return if (now - lastActivity >= 500_000_000L) 50L else 4L
    }
}
