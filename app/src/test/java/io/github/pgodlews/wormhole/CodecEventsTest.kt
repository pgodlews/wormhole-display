package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class CodecEventsTest {
    @Test fun `callback startup failure retries once synchronously`() {
        val attempts = mutableListOf<Boolean>()
        val failure = IllegalStateException()
        val result = startVideoCodec(true, { assertSame(failure, it) }) { async ->
            attempts.add(async)
            if (async) throw failure
            "started"
        }
        assertEquals("started", result)
        assertEquals(listOf(true, false), attempts)
    }

    @Test fun `synchronous failures go straight to renderer recovery`() {
        val failure = IllegalStateException()
        assertSame(failure, assertThrows(IllegalStateException::class.java) {
            startVideoCodec<Unit>(false, { fail() }) { assertFalse(it); throw failure }
        })
    }

    @Test fun `only the first free input wakes the worker until the pool empties`() {
        val events = CodecEvents<Int>()
        assertFalse(events.hasInput())
        assertTrue(events.input(0))
        assertFalse(events.input(1))
        assertTrue(events.hasInput())
        assertEquals(0, events.takeInput())
        assertFalse(events.input(2))
        assertEquals(1, events.takeInput())
        assertEquals(2, events.takeInput())
        assertFalse(events.hasInput())
        assertTrue(events.input(3))
    }

    @Test fun `wait measures only overlapping frame and buffer starvation once`() {
        val events = CodecEvents<Int>()
        val d = VideoDiagnostics(1, 0)
        events.input(0, 1000)
        events.takeInput(2000, d, 3000)
        events.input(1, 9000)
        events.input(2, 10000)
        events.takeInput(5000, d, 11000)
        events.takeInput(6000, d, 12000)
        events.input(1, 20000)
        events.takeInput(7000, d, 21000)
        val log = d.report(25000, VideoFrameQueue().stats(25000), "test")
        assertTrue(log.contains("bufferWaits=2 "))
        assertTrue(log.contains("bufferWaitUs=2,4.0,8.0"))
        assertTrue(log.contains("inputRetries=0 "))
    }

    @Test fun `inputs remain available until consumed once`() {
        val events = CodecEvents<String>()
        assertEquals(-1, events.takeInput())
        events.input(0)
        events.input(7)
        assertEquals(0, events.takeInput())
        assertEquals(7, events.takeInput())
        assertEquals(-1, events.takeInput())
    }

    @Test fun `format changes stay in order with output`() {
        val events = CodecEvents<String>()
        val sequence = listOf("format1", "frame1", "format2", "frame2")
        sequence.forEach { events.output(it) }
        assertEquals(sequence, sequence.map { events.takeOutput() })
        assertNull(events.takeOutput())
    }

    @Test fun `closed codec discards queued and delayed callbacks`() {
        val events = CodecEvents<Int>()
        events.input(1)
        events.output(2)
        events.close()
        assertFalse(events.input(3))
        assertFalse(events.output(4))
        assertFalse(events.fail(IllegalStateException()))
        assertEquals(-1, events.takeInput())
        assertNull(events.takeOutput())
    }

    @Test fun `codec error reaches worker even without a new input frame`() {
        val events = CodecEvents<Int>()
        events.output(1)
        val error = IllegalStateException()
        assertTrue(events.fail(error))
        assertSame(error, assertThrows(IllegalStateException::class.java) { events.takeOutput() })
        assertSame(error, assertThrows(IllegalStateException::class.java) { events.takeInput() })
    }
}
