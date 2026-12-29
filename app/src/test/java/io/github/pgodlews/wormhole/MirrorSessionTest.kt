package io.github.pgodlews.wormhole

import org.junit.Assert.assertEquals
import org.junit.Test

class MirrorSessionTest {
    @Test fun `only open while mirroring and release once on stop or teardown`() {
        val events = mutableListOf<String>()
        val session = MirrorSession {
            events.add("open")
            AutoCloseable { events.add("close") }
        }
        listOf(false, true, true, false, false, true, false).forEach(session::update)
        assertEquals(listOf("open", "close", "open", "close"), events)
    }

    @Test fun `failed start and release both allow a new session`() {
        var attempts = 0
        val session = MirrorSession {
            if (++attempts == 1) error("unavailable")
            AutoCloseable { error("already released") }
        }
        runCatching { session.update(true) }
        session.update(true)
        runCatching { session.update(false) }
        session.update(true)
        assertEquals(3, attempts)
    }
}
