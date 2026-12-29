package io.github.pgodlews.wormhole

import java.util.concurrent.CountDownLatch
import java.util.concurrent.ScheduledThreadPoolExecutor
import org.junit.Assert.*
import org.junit.Test

class RendererTickerTest {
    @Test fun `quiet video backs off and the next arrival restores the active period`() {
        val cadence = VideoCadence()
        assertEquals(4L, cadence.active(0))
        assertEquals(4L, cadence.periodMs(499_999_999, false))
        assertEquals(50L, cadence.periodMs(500_000_000, false))
        assertEquals(4L, cadence.active(501_000_000))
        assertEquals(4L, cadence.periodMs(502_000_000, false))
    }

    @Test fun `waiting input keeps normal cadence and gets a drain interval after submission`() {
        val cadence = VideoCadence()
        cadence.active(0)
        assertEquals(4L, cadence.periodMs(800_000_000, true))
        assertEquals(4L, cadence.periodMs(900_000_000, false))
        assertEquals(50L, cadence.periodMs(1_300_000_000, false))
    }

    @Test fun `one periodic task at most across pause resume stop and restart`() {
        val worker = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
        val gate = CountDownLatch(1)
        // Keep the worker occupied so the queue can be inspected without timing assertions.
        val entered = CountDownLatch(1)
        worker.execute { entered.countDown(); gate.await() }
        val ticker = RendererTicker(worker) {}
        try {
            entered.await()
            assertTrue(worker.queue.isEmpty())
            ticker.start(4)
            val original = worker.queue.single()
            ticker.start(4)
            assertSame(original, worker.queue.single())
            ticker.start(50)
            assertNotSame(original, worker.queue.single())
            ticker.start(4)
            assertEquals(1, worker.queue.size)
            ticker.stop()
            ticker.stop()
            assertTrue(worker.queue.isEmpty())
            ticker.start(5)
            assertEquals(1, worker.queue.size)
        } finally {
            ticker.stop()
            gate.countDown()
            worker.shutdown()
        }
    }
}
