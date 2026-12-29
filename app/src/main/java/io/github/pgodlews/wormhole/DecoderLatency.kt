package io.github.pgodlews.wormhole

internal object DecoderLatency {
    const val QCOM_LOW_LATENCY = "vendor.qti-ext-dec-low-latency.enable"

    fun eligible(rate: Int, name: String): Boolean =
        rate > 0 && name in setOf("OMX.qcom.video.decoder.avc", "OMX.qcom.video.decoder.hevc")

    // Retry only a rejected experiment. An ordinary failure belongs to the renderer's recovery path.
    fun <T> start(tune: Boolean, rejected: (Exception) -> Unit, attempt: (Boolean) -> T): T {
        if (tune) {
            try {
                return attempt(true)
            } catch (e: Exception) {
                rejected(e)
            }
        }
        return attempt(false)
    }
}
