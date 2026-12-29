package io.github.pgodlews.wormhole

/** Main-thread only. A failed radio hint must not interrupt video or notification updates. */
internal class MirrorWifiLock(
    private val acquire: () -> (() -> Unit)?,
    private val onFailure: (RuntimeException) -> Unit
) {
    private var release: (() -> Unit)? = null

    fun setMirroring(active: Boolean) {
        try {
            if (active) {
                if (release == null) release = acquire()
            } else {
                release?.invoke()
                release = null
            }
        } catch (e: RuntimeException) {
            // Keep the handle if release failed so service teardown can retry.
            onFailure(e)
        }
    }
}
