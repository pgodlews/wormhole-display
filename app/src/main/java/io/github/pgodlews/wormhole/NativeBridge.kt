package io.github.pgodlews.wormhole

object NativeBridge {
    interface Listener {
        /** ingressNanos is monotonic; core NTP nanoseconds are diagnostic metadata only. */
        fun onVideoFrame(data: ByteArray, ingressNanos: Long, ntpLocalNanos: Long, ntpRemoteNanos: Long, hevc: Boolean)
        /** Optional sender rates from a mirroring report. Missing values are -1. */
        fun onSenderReport(encoder: Int, submitted: Int, encoderDrop: Int, queueDrop: Int) {}
        fun onAudioFrame(data: ByteArray, ntpTimestamp: Long, ct: Int) {}
        fun onAudioVolume(volume: Float) {}
        fun onAudioFlush() {}
        fun onClientConnected(name: String)

        /** Any control socket closed — diagnostic only, not a mirror-stop signal. */
        fun onClientDisconnected()

        /** Verified mirror-stream lifetime; owns renderer state. */
        fun onMirrorRunning(running: Boolean)

        /**
         * Verified audio-stream lifetime (the audio RTP thread), for both the audio of a
         * mirroring session and audio-only sessions (Music / iTunes, iOS audio-only).
         * [ct] is the negotiated AirPlay codec: [CT_ALAC] or [CT_AAC_ELD]. ALAC is decoded
         * natively; its frames reach [onAudioFrame] as 16-bit stereo PCM tagged [CT_PCM].
         */
        fun onAudioRunning(running: Boolean, ct: Int) {}

        /**
         * Now-playing metadata (DMAP) for the current audio session; empty strings and a
         * zero [year] mean absent. Like the other audio callbacks it runs on the audio RTP
         * thread, between [onAudioRunning] true and false.
         */
        fun onNowPlaying(title: String, artist: String, album: String, year: Int) {}

        /** Cover art for the current track, as sent: PNG if [isPng], otherwise JPEG. */
        fun onCoverArt(data: ByteArray, isPng: Boolean) {}

        /** Playback position and track duration in seconds (0 when unknown). */
        fun onProgress(positionSec: Double, durationSec: Double) {}

        /** Unexpected mirror failure; the controller resets the server outside native callbacks. */
        fun onStreamError()

        /** A sender started PIN pairing: show [pin] (4 digits) until it is entered or times out. */
        fun onDisplayPin(pin: String) {}

        /** A sender completed PIN pairing; remember [publicKey] so it can reconnect without a PIN. */
        fun onClientPaired(publicKey: String, deviceId: String, name: String) {}

        /**
         * A returning sender skipped PIN entry while a PIN is required: true admits it.
         * Called synchronously on the core's HTTP thread; keep it a fast in-memory lookup.
         */
        fun isClientPaired(publicKey: String): Boolean = false
    }

    /** Audio codec tags shared with wormhole_jni.c (AirPlay "ct" values; 0 = decoded PCM). */
    const val CT_PCM = 0
    const val CT_ALAC = 2
    const val CT_AAC_ELD = 8

    init { System.loadLibrary("wormhole") }

    external fun nativeSetListener(listener: Listener?)

    /** Turns the shim's `[diag]` log lines on or off; takes effect at once and outlives server restarts. */
    external fun nativeSetDiagnostics(enabled: Boolean)

    /**
     * Starts the AirPlay server; returns the RTSP port (7000) or a negative error.
     * [requirePin] advertises pw=true and admits only senders that pair with an on-screen PIN.
     */
    external fun nativeStart(
        keyFile: String,
        deviceId: String,
        serviceName: String,
        width: Int,
        height: Int,
        maxFps: Int,
        allowHevc: Boolean,
        requirePin: Boolean
    ): Int

    /** Hex ed25519 public key owned by the server; advertise it as pk=. */
    external fun nativePublicKey(): String?

    external fun nativeStop()
}
