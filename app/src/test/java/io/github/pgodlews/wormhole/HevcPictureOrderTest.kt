package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class HevcPictureOrderTest {
    // x265 ultrafast, 1920x1080 at 60 Hz. trace_headers reports VPS/SPS reorder
    // limits 0/0 with bframes=0 and 2/2 with bframes=3. Only slice prefixes are needed.
    private val vps = "40010c01ffff01600000030090000003000003007bba0240"
    private val sps = "42010101600000030090000003000003007ba003c0801107cb96e92930bc05a020000003002000000781"
    private val pps = "4401c073c189"
    private val idr = "2801ac290445"
    private val p = "0201d0097881"
    private val b = "0201e0449560"
    private val reorderedVps = "40010c01ffff01600000030090000003000003007b959409"
    private val reorderedSps = "42010101600000030090000003000003007ba003c0801107cb965654a4c2f0168080000003008000001e04"
    private fun queue() = VideoFrameQueue().apply { beginPictureOrderCheck(true) }
    private fun VideoFrameQueue.send(vararg units: String) {
        val data = units.joinToString("") { "00000001$it" }.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        offer(data, 0, codec = VideoCodec.HEVC)
    }

    @Test fun `progressive Main accepts separate parameter packets and predicted frames`() {
        val q = queue()
        q.send(vps)
        q.send(sps, pps)
        q.send(idr)
        assertTrue(q.peek()!!.decodeOrder)
        assertTrue(q.selectPictureOrder(q.currentGeneration(), true))
        q.consumed(q.peek()!!)
        q.send(p)
        assertTrue(q.peek()!!.decodeOrder)
    }

    @Test fun `Main10 with zero reorder is eligible`() {
        val q = queue()
        q.send("40010c01ffff02200000030090000003000003007bba0240",
            "42010102200000030090000003000003007ba003c0801107cad96e92930bc05a020000030002000003007810", pps, idr)
        assertTrue(q.peek()!!.decodeOrder)
    }

    @Test fun `both limits must be zero and syntax supported`() {
        for (config in listOf(
            listOf(reorderedVps, sps, pps), listOf(vps, reorderedSps, pps),
            listOf(vps, sps.take(30), pps), listOf(vps, sps, "4401ff"),
            listOf(vps, sps.replaceFirst("420101", "420103"), pps),
            listOf(vps, sps.replaceFirst("009000", "006000"), pps)
        )) {
            val q = queue()
            q.send(*config.toTypedArray(), idr)
            assertFalse(q.peek()!!.decodeOrder)
        }
    }

    @Test fun `unexpected B slice resumes at IDR in normal order`() {
        val q = queue()
        q.send(vps, sps, pps, idr)
        val old = q.currentGeneration()
        assertTrue(q.selectPictureOrder(old, true))
        q.send(b)
        assertNull(q.peek())
        assertFalse(q.selectPictureOrder(old, true))
        q.send(idr)
        assertFalse(q.peek()!!.decodeOrder)
    }

    @Test fun `normal decoder and startup race preserve queued pictures`() {
        val q = queue()
        q.send(vps, sps, pps, idr)
        val generation = q.currentGeneration()
        q.send(b)
        assertFalse(q.selectPictureOrder(generation, true))
        assertEquals(generation, q.currentGeneration())
        assertEquals(2, q.stats(0).depth)
    }

    @Test fun `vendor hint is limited to the matching OMX decoder`() {
        assertTrue(DecoderLatency.supportsOrder("OMX.qcom.video.decoder.hevc", VideoCodec.HEVC, null))
        assertFalse(DecoderLatency.supportsOrder("c2.android.hevc.decoder", VideoCodec.HEVC, null))
        assertFalse(DecoderLatency.supportsOrder("OMX.qcom.video.decoder.avc", VideoCodec.HEVC, null))
    }
}
