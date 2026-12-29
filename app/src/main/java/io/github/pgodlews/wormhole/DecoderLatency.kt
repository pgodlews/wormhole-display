package io.github.pgodlews.wormhole

internal object DecoderLatency {
    const val QCOM_LOW_LATENCY = "vendor.qti-ext-dec-low-latency.enable"
    const val QCOM_PICTURE_ORDER = "vendor.qti-ext-dec-picture-order.enable"

    fun eligible(rate: Int, name: String): Boolean =
        rate > 0 && name in setOf("OMX.qcom.video.decoder.avc", "OMX.qcom.video.decoder.hevc")

    // Retry only rejected hints. An ordinary failure belongs to the renderer's recovery path.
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
