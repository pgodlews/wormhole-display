package io.github.pgodlews.wormhole

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import java.util.ArrayDeque

internal fun <T> startVideoCodec(callbacks: Boolean, failed: (Exception) -> Unit, start: (Boolean) -> T): T {
    if (callbacks) {
        try {
            return start(true)
        } catch (e: Exception) {
            failed(e)
        }
    }
    return start(false)
}

/** One queue per codec instance. Never pass old buffer indices to a replacement codec. */
internal class CodecEvents<T> {
    private val inputs = ArrayDeque<Int>()
    private val outputs = ArrayDeque<T>()
    private var closed = false
    private var failure: Exception? = null

    private var emptySince = System.nanoTime()
    private var availableSince = 0L

    /** Only the empty-to-ready transition needs to notify the worker. */
    @Synchronized fun input(index: Int, now: Long = System.nanoTime()): Boolean {
        if (closed) return false
        inputs.addLast(index)
        if (inputs.size != 1) return false
        availableSince = now
        return true
    }
    @Synchronized fun hasInput() = inputs.isNotEmpty()
    @Synchronized fun output(event: T): Boolean = !closed && outputs.add(event)
    @Synchronized fun fail(error: Exception): Boolean {
        if (closed) return false
        failure = error
        return true
    }
    @Synchronized fun takeInput(frameArrival: Long = Long.MAX_VALUE, measurements: VideoDiagnostics? = null,
                                now: Long = System.nanoTime()): Int {
        failure?.let { throw it }
        val index = inputs.pollFirst() ?: return -1
        // Count a depleted buffer pool once, only while a network frame was waiting.
        val start = maxOf(emptySince, frameArrival)
        if (availableSince > start) measurements?.bufferWait(availableSince - start)
        availableSince = Long.MIN_VALUE
        if (inputs.isEmpty()) emptySince = now
        return index
    }
    @Synchronized fun takeOutput(): T? {
        failure?.let { throw it }
        return outputs.pollFirst()
    }
    @Synchronized fun close() {
        closed = true
        inputs.clear()
        outputs.clear()
        failure = null
    }
}

/** The callback thread only publishes events. The renderer worker still owns all codec calls. */
internal class CodecCallbacks(val generation: Long, private val wake: (Boolean) -> Unit) : MediaCodec.Callback() {
    private data class Output(val index: Int, val pts: Long = 0, val size: Int = 0,
                              val flags: Int = 0, val format: MediaFormat? = null)
    private val events = CodecEvents<Output>()
    private val thread = HandlerThread("Wormhole codec events")
    var format: MediaFormat? = null
        private set

    fun attach(codec: MediaCodec) {
        thread.start()
        codec.setCallback(this, Handler(thread.looper))
    }

    override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
        if (events.input(index)) wake(true)
    }
    override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
        if (events.output(Output(index, info.presentationTimeUs, info.size, info.flags))) wake(false)
    }
    override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
        if (events.output(Output(MediaCodec.INFO_OUTPUT_FORMAT_CHANGED, format = format))) wake(false)
    }
    override fun onError(codec: MediaCodec, error: MediaCodec.CodecException) {
        if (events.fail(error)) wake(false)
    }

    fun hasInput() = events.hasInput()
    fun inputIndex(arrival: Long, measurements: VideoDiagnostics) = events.takeInput(arrival, measurements)
    fun outputIndex(info: MediaCodec.BufferInfo): Int {
        val event = events.takeOutput() ?: return MediaCodec.INFO_TRY_AGAIN_LATER
        if (event.format != null) format = event.format
        else info.set(0, event.size, event.pts, event.flags)
        return event.index
    }
    fun close() {
        events.close()
        thread.quit()
    }
}
