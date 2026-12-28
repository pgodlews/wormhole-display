package io.github.pgodlews.wormhole

// API 28 has no isSoftwareOnly flag. Recognize only the platform AVC implementations there.
internal fun isSoftwareAvc(name: String, softwareOnly: Boolean?): Boolean =
    softwareOnly ?: (name == "OMX.google.h264.decoder" || name == "c2.android.avc.decoder")

/** A null name requests Android's default decoder. Only fall back before submitting any frames. */
internal fun <T> startAvcDecoder(
    preferSoftware: Boolean,
    findSoftware: () -> String?,
    start: (String?) -> T,
    onFallback: (String) -> Unit
): T {
    if (preferSoftware) {
        try {
            val name = findSoftware()
            if (name != null) return start(name)
            onFallback("no software decoder available")
        } catch (e: Exception) {
            onFallback(e.message ?: e.javaClass.simpleName)
        }
    }
    // Let failures here reach the renderer's existing retry/backoff logic.
    return start(null)
}
