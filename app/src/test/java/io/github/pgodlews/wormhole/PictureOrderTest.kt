package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class PictureOrderTest {
    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private val mac = "27640033ac568021c0b5a6e0202020da08042a"
    private val reordered = mac.dropLast(2) + "1280" // max_num_reorder_frames=1, max_dec_frame_buffering=1
    private fun key(sps: String) = bytes("00000001${sps}00000168c000000165b8")
    private val queue = VideoFrameQueue().apply { beginPictureOrderCheck(true) }

    @Test fun `Mac stream signals zero reordering`() {
        queue.offer(key(mac), 0)
        assertTrue(queue.peek()!!.decodeOrder)
        queue.consumed(queue.peek()!!)
        queue.offer(bytes("00000141e0"), 1)
        assertTrue(queue.peek()!!.decodeOrder)
    }

    @Test fun `unknown and reordered streams keep normal ordering`() {
        for (sps in listOf(reordered, mac.dropLast(2), "6701", "27ffffff")) {
            val q = VideoFrameQueue()
            q.beginPictureOrderCheck(true)
            q.offer(key(sps), 0)
            assertFalse(q.peek()!!.decodeOrder)
        }
    }

    @Test fun `without hardware tuning the stream keeps normal order`() {
        queue.beginPictureOrderCheck(false)
        queue.offer(key(mac), 0)
        assertFalse(queue.peek()!!.decodeOrder)
    }

    @Test fun `a new session rechecks eligibility after a previous fallback`() {
        queue.offer(key(reordered), 0)
        assertFalse(queue.peek()!!.decodeOrder)
        queue.reset()
        queue.beginPictureOrderCheck(true)
        queue.offer(key(mac), 1)
        assertTrue(queue.peek()!!.decodeOrder)
    }

    @Test fun `changed SPS switches generation at next keyframe`() {
        queue.offer(key(mac), 0)
        val old = queue.currentGeneration()
        assertTrue(queue.selectPictureOrder(old, true))
        queue.offer(key(reordered), 1)
        assertTrue(queue.currentGeneration() > old)
        assertFalse(queue.peek()!!.decodeOrder)
        assertEquals(1L, queue.peek()!!.receivedNanos)
    }

    @Test fun `unexpected B slice blocks the rest of the prediction chain`() {
        queue.offer(key(mac), 0)
        val old = queue.currentGeneration()
        assertTrue(queue.selectPictureOrder(old, true))
        queue.offer(bytes("00000141e000000101a8"), 1)
        assertTrue(queue.currentGeneration() > old)
        assertNull(queue.peek())
        queue.offer(bytes("00000141e0"), 2)
        assertNull(queue.peek())
        queue.offer(key(mac), 3)
        assertFalse(queue.peek()!!.decodeOrder)
    }
}
