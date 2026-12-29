package io.github.pgodlews.wormhole

/** Called only by the renderer worker; kept independent of Android for timing regression tests. */
internal class DecoderPump(private val input: VideoFrameQueue) {
    interface Decoder {
        fun drain(render: Boolean)
        /** false means input pressure: caller keeps the access unit and retries. */
        fun submit(frame: VideoFrameQueue.Frame): Boolean
        fun close()
    }
    private var decoder: Decoder? = null
    private var generation = -1L

    /** [ready] holds the head frame back (false) until it is due for decoding; the decoder is created first. */
    fun tick(
        expectedGeneration: Long = input.currentGeneration(),
        desktopMode: Boolean = false,
        ready: (VideoFrameQueue.Frame) -> Boolean = { true },
        create: () -> Decoder?
    ): Boolean {
        val current = expectedGeneration
        if (input.currentGeneration() != current) return false
        if (current != generation) { close(); generation = current }
        decoder?.drain(input.currentGeneration() == current)
        if (input.peek()?.generation != current) return false
        val target = decoder ?: create()?.also { decoder = it } ?: return false
        if (input.currentGeneration() != current) { close(); return false }
        // Avoid a fixed-delay wait between already-due frames, but yield to lifecycle work
        // even when the sender is continuously filling the queue. Never skip reference frames.
        var submitted = 0
        val budget = if (desktopMode) 4 else 1
        while (submitted < budget) {
            val frame = input.peek() ?: break
            if (frame.generation != current || !ready(frame)) break
            if (input.currentGeneration() != current || !target.submit(frame)) break
            input.consumed(frame)
            submitted++
            target.drain(input.currentGeneration() == current)
        }
        return submitted > 0
    }

    fun close() {
        val old = decoder
        decoder = null
        old?.close()
    }
}
