package io.github.pgodlews.wormhole

import org.junit.Assert.assertEquals
import org.junit.Test

class MirrorWifiLockTest {
    @Test fun `idle and repeated events never acquire or release twice`() {
        val events = mutableListOf<String>()
        val lock = MirrorWifiLock({
            events += "acquire"
            return@MirrorWifiLock { events += "release" }
        }, { throw it })
        listOf(false, true, true, false, false, true, false).forEach(lock::setMirroring)
        assertEquals(listOf("acquire", "release", "acquire", "release"), events)
    }

    @Test fun `unsupported or denied lock permits a later session`() {
        var attempts = 0
        var errors = 0
        var releases = 0
        val lock = MirrorWifiLock({
            when (++attempts) {
                1 -> null
                2 -> throw SecurityException()
                else -> { { releases++ } }
            }
        }, { errors++ })
        repeat(3) { lock.setMirroring(true); lock.setMirroring(false) }
        assertEquals(1, errors)
        assertEquals(1, releases)
    }

    @Test fun `teardown retries failed release`() {
        var attempts = 0
        val lock = MirrorWifiLock({ { if (++attempts == 1) throw IllegalStateException() } }, {})
        lock.setMirroring(true)
        lock.setMirroring(false)
        lock.setMirroring(false)
        assertEquals(2, attempts)
    }
}
