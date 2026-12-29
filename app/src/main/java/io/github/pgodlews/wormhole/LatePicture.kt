package io.github.pgodlews.wormhole

/** Only held across one non-blocking dequeue, never across worker ticks. */
internal data class LatePicture(val index: Int, val ptsUs: Long, val deadline: Long, val available: Long) {
    fun supersededBy(nextPtsUs: Long, nextDeadline: Long, now: Long): Boolean =
        nextPtsUs > ptsUs && when {
            // Without an audio deadline, PTS is the receiver's monotonic arrival time.
            deadline == 0L -> nextDeadline == 0L
            else -> nextDeadline in deadline..now
        }

    companion object {
        // Three refresh periods at 60 Hz from receiver arrival. A synchronized
        // picture instead gets about two periods beyond its audio deadline.
        private const val UNSCHEDULED_AGE_US = 50_000L
        fun isLate(ptsUs: Long, deadline: Long, now: Long): Boolean =
            if (deadline != 0L) now - deadline >= 34_000_000L
            else now / 1000 - ptsUs >= UNSCHEDULED_AGE_US
    }
}
