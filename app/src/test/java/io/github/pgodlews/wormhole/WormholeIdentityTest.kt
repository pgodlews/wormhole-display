package io.github.pgodlews.wormhole

import org.junit.Assert.assertEquals
import org.junit.Test

class WormholeIdentityTest {

    @Test
    fun `sanitizeServiceName returns default name for null blank or default strings`() {
        assertEquals(WormholeIdentity.DEFAULT_SERVICE_NAME, WormholeIdentity.sanitizeServiceName(null))
        assertEquals(WormholeIdentity.DEFAULT_SERVICE_NAME, WormholeIdentity.sanitizeServiceName(""))
        assertEquals(WormholeIdentity.DEFAULT_SERVICE_NAME, WormholeIdentity.sanitizeServiceName("   "))
        assertEquals(WormholeIdentity.DEFAULT_SERVICE_NAME, WormholeIdentity.sanitizeServiceName("Wormhole Display"))
        assertEquals(WormholeIdentity.DEFAULT_SERVICE_NAME, WormholeIdentity.sanitizeServiceName("  Wormhole Display  "))
    }

    @Test
    fun `sanitizeServiceName trims custom names and limits length`() {
        assertEquals("Living Room Display", WormholeIdentity.sanitizeServiceName("  Living Room Display  "))
        val longName = "A".repeat(80)
        assertEquals("A".repeat(50), WormholeIdentity.sanitizeServiceName(longName))
        assertEquals("Portal 2.0", WormholeIdentity.sanitizeServiceName("Portal 2.0"))
    }

    @Test
    fun `sanitizeServiceName limits UTF-8 bytes without splitting a character`() {
        assertEquals("客".repeat(16), WormholeIdentity.sanitizeServiceName("客".repeat(22)))
        assertEquals("😀".repeat(12), WormholeIdentity.sanitizeServiceName("😀".repeat(20)))
        assertEquals("é".repeat(25), WormholeIdentity.sanitizeServiceName("é".repeat(40)))
        assertEquals("A".repeat(49), WormholeIdentity.sanitizeServiceName("A".repeat(49) + "é"))
        assertEquals("A".repeat(49), WormholeIdentity.sanitizeServiceName("A".repeat(49) + " B"))
    }
}
