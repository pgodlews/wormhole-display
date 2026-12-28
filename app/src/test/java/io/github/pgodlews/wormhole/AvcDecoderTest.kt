package io.github.pgodlews.wormhole

import org.junit.Assert.*
import org.junit.Test

class AvcDecoderTest {
    @Test fun `API 28 accepts only recognized platform implementations`() {
        assertTrue(isSoftwareAvc("OMX.google.h264.decoder", null))
        assertTrue(isSoftwareAvc("c2.android.avc.decoder", null))
        assertFalse(isSoftwareAvc("OMX.qcom.video.decoder.avc", null))
        assertFalse(isSoftwareAvc("unknown", null))
    }

    @Test fun `the platform software flag takes precedence over names`() {
        assertTrue(isSoftwareAvc("vendor.decoder", true))
        assertFalse(isSoftwareAvc("OMX.google.h264.decoder", false))
    }

    @Test fun `automatic selection skips codec enumeration`() {
        val name = startAvcDecoder(false, { error("unexpected lookup") }, { it }) { error(it) }
        assertNull(name)
    }

    @Test fun `software preference starts the selected decoder`() {
        val name = startAvcDecoder(true, { "software" }, { it }) { error(it) }
        assertEquals("software", name)
    }

    @Test fun `missing or failed lookup falls back to automatic selection`() {
        for (lookup in listOf<() -> String?>({ null }, { error("lookup failed") })) {
            var warnings = 0
            val name = startAvcDecoder(true, lookup, { it }) { warnings++ }
            assertNull(name)
            assertEquals(1, warnings)
        }
    }

    @Test fun `failed software startup retries once with the default decoder`() {
        val attempts = mutableListOf<String?>()
        val result = startAvcDecoder(true, { "software" }, { name ->
            attempts.add(name)
            if (name != null) error("configure failed")
            "automatic"
        }) { assertEquals("configure failed", it) }
        assertEquals(listOf("software", null), attempts)
        assertEquals("automatic", result)
    }

    @Test fun `automatic failure propagates to the renderer for backoff`() {
        val failure = IllegalStateException("automatic failed")
        val thrown = assertThrows(IllegalStateException::class.java) {
            startAvcDecoder<Unit>(true, { null }, { throw failure }) {}
        }
        assertSame(failure, thrown)
    }
}
