package io.github.pgodlews.wormhole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrivalTimingTest {
    @Test fun `independent clocks and bunched arrivals`() {
        val timing = ArrivalTiming()
        timing.received(0, 5_000_000_000)
        timing.received(16_000_000, 5_016_000_000)
        timing.received(16_000_000, 5_032_000_000)
        assertEquals("excluded=0 senderSpacingUs=2,16000.0,16000.0 " +
            "arrivalSpacingUs=2,0.0,16000.0 arrivalJitterUs=2,0.0,16000.0", timing.snapshot().format())
    }

    @Test fun `missing timestamps pauses and backwards steps rebase the next interval`() {
        val timing = ArrivalTiming()
        timing.received(10, 0)
        timing.received(20, 1000)
        timing.received(30, 900)
        timing.received(25, 1000)
        timing.received(300_000_000, 2000)
        timing.received(300_001_000, 3000)
        val line = timing.snapshot().format()
        assertTrue(line.startsWith("excluded=4 "))
        assertTrue(line.endsWith("arrivalJitterUs=1,0.0,0.0"))
    }

    @Test fun `bounded samples and immutable snapshots`() {
        val timing = ArrivalTiming(1)
        timing.received(0, 1000)
        timing.received(2000, 2000)
        val first = timing.snapshot()
        timing.received(3000, 3000)
        assertTrue(first.format().endsWith("arrivalJitterUs=1,1.0,1.0"))
        assertTrue(timing.snapshot().format().endsWith("arrivalJitterUs=1,0.0,0.0"))
    }
}
