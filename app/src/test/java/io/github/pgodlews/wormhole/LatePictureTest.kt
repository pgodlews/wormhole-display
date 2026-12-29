package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class LatePictureTest {
    @Test fun `unscheduled frames get time to decode`() {
        assertFalse(LatePicture.isLate(1000, 0, 50_999_999))
        assertTrue(LatePicture.isLate(1000, 0, 51_000_000))
    }

    @Test fun `a 60 ms burst permits replacement only by a newer unscheduled picture`() {
        val frame = LatePicture(0, 1000, 0, 61_000_000)
        assertTrue(LatePicture.isLate(frame.ptsUs, frame.deadline, frame.available))
        assertFalse(frame.supersededBy(1000, 0, frame.available))
        assertFalse(frame.supersededBy(2000, 62_000_000, frame.available))
        assertTrue(frame.supersededBy(2000, 0, frame.available))
    }

    @Test fun `audio deadline takes precedence over arrival time`() {
        assertFalse(LatePicture.isLate(1, 100_000_000, 133_999_999))
        assertTrue(LatePicture.isLate(1, 100_000_000, 134_000_000))
    }

    @Test fun `do not skip for future or out of order deadlines`() {
        val frame = LatePicture(0, 10, 100, 50_000_000)
        assertFalse(frame.supersededBy(11, 60_000_000, 50_000_000))
        assertFalse(frame.supersededBy(11, 99, 50_000_000))
        assertFalse(frame.supersededBy(11, 0, 50_000_000))
        assertTrue(frame.supersededBy(11, 200, 50_000_000))
    }

    @Test fun `duplicate and reordered outputs cannot replace the picture`() {
        val frame = LatePicture(0, 10, 0, 90_000_000)
        assertFalse(frame.supersededBy(10, 0, 90_000_000))
        assertFalse(frame.supersededBy(9, 0, 90_000_000))
        assertFalse(frame.supersededBy(11, 12, 90_000_000))
        assertTrue(frame.supersededBy(11, 0, 90_000_000))
    }

    @Test fun `stale generation and catch up skips stay distinguishable`() {
        val d = VideoDiagnostics(1, 0)
        d.output(1, false, 10, 12)
        d.output(2, false, 15, 16, catchUp = true)
        d.output(3, true, 17, 18)
        val log = d.report(20, VideoFrameQueue().stats(20), "test")
        assertTrue(log.contains("decoded=3 released=1 skipped=2"))
        assertTrue(log.contains("catchUpSkipped=1"))
    }
}
