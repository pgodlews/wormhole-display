package io.github.pgodlews.wormhole

/** Called under the renderer state lock. Compare intervals, never timestamps across clocks. */
internal class ArrivalTiming(capacity: Int = 512) {
    private val sender = VideoDiagnostics.Samples(capacity)
    private val arrival = VideoDiagnostics.Samples(capacity)
    private val jitter = VideoDiagnostics.Samples(capacity)
    private var lastRemote = 0L
    private var lastIngress = 0L
    private var excluded = 0L
    private var started = false

    fun received(ingress: Long, remote: Long) {
        val spacing = remote - lastRemote
        val elapsed = ingress - lastIngress
        if (started) {
            if (lastRemote > 0 && remote > 0 && spacing in 1..200_000_000L && elapsed in 0..200_000_000L) {
                sender.add(spacing)
                arrival.add(elapsed)
                jitter.add(kotlin.math.abs(elapsed - spacing))
            } else {
                excluded++
            }
        }
        started = true
        lastIngress = ingress
        lastRemote = remote
    }

    // The worker sorts copies, leaving the receive path free to record the next frame.
    fun snapshot() = VideoDiagnostics.Report("excluded=$excluded ", listOf(
        "senderSpacingUs" to sender.snapshot(),
        "arrivalSpacingUs" to arrival.snapshot(),
        "arrivalJitterUs" to jitter.snapshot()
    ))
}
