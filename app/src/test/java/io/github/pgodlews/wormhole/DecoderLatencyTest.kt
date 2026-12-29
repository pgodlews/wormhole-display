package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class DecoderLatencyTest {
    @Test fun `only supported Qualcomm decoders with a valid display rate get hints`() {
        assertFalse(DecoderLatency.eligible(0, "OMX.qcom.video.decoder.avc"))
        assertFalse(DecoderLatency.eligible(60, "c2.android.avc.decoder"))
        assertTrue(DecoderLatency.eligible(60, "OMX.qcom.video.decoder.avc"))
        assertTrue(DecoderLatency.eligible(60, "OMX.qcom.video.decoder.hevc"))
    }

    @Test fun `rejected configuration retries once without hints`() {
        val calls = mutableListOf<Boolean>()
        var rejected = 0
        DecoderLatency.start(true, { rejected++ }) { tune ->
            calls += tune
            if (tune) error("unsupported")
        }
        assertEquals(1, rejected)
        assertEquals(listOf(true, false), calls)
    }

    @Test fun `successful startup uses one attempt`() {
        for (enabled in listOf(false, true)) {
            val calls = mutableListOf<Boolean>()
            DecoderLatency.start(enabled, { fail() }) { calls.add(it) }
            assertEquals(listOf(enabled), calls)
        }
    }

    @Test(expected = IllegalStateException::class)
    fun `ordinary startup failures propagate`() {
        DecoderLatency.start<Unit>(false, { fail() }) { error("failed") }
    }
}
