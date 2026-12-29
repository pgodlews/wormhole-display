package io.github.pgodlews.wormhole

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState

/** Keep sender names and mirrored content out of system media metadata. */
internal fun openMirrorSession(context: Context): AutoCloseable {
    val session = MediaSession(context, "WormholeMirror")
    try {
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Wormhole Display: Screen Mirroring")
            .build())
        session.setPlaybackState(PlaybackState.Builder()
            .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .setActions(0L).build())
        session.isActive = true
        return AutoCloseable { session.release() }
    } catch (e: Exception) {
        session.release()
        throw e
    }
}

/** Main-thread owner of the platform session. Idle and audio-only playback have no mirror session. */
internal class MirrorSession(private val open: () -> AutoCloseable) {
    private var current: AutoCloseable? = null

    fun update(mirroring: Boolean) {
        if (mirroring) {
            if (current == null) current = open()
        } else {
            val previous = current
            current = null
            previous?.close()
        }
    }
}
