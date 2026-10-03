package com.ronaldcolocho.guerrerobarbershop.facefilter

/** Bounded majority vote tolerates small category jitter without endlessly restarting. */
internal class StableMorphology {
    private val samples = ArrayDeque<Pair<Long, FaceMorphology>>()
    private var since = 0L
    private var lastTimestamp = -1L
    var confirmed = FaceMorphology.UNKNOWN
        private set
    var progress = 0f
        private set
    var ambiguous = false
        private set

    fun reset() {
        confirmed = FaceMorphology.UNKNOWN
        samples.clear()
        lastTimestamp = -1L
        progress = 0f
        ambiguous = false
    }

    fun observe(shape: FaceMorphology, timestamp: Long): FaceMorphology {
        if (shape == FaceMorphology.UNKNOWN) { reset(); return confirmed }
        if (lastTimestamp >= 0 && (timestamp <= lastTimestamp || timestamp - lastTimestamp > 600)) reset()
        if (confirmed != FaceMorphology.UNKNOWN || ambiguous) {
            lastTimestamp = timestamp
            return confirmed
        }
        if (samples.isEmpty()) since = timestamp
        lastTimestamp = timestamp
        samples.addLast(timestamp to shape)
        while (samples.isNotEmpty() && timestamp - samples.first().first > 2000) samples.removeFirst()
        progress = ((timestamp - since) / 1000f).coerceIn(0f, 1f)
        if (progress >= 1f && samples.size >= 5) {
            val winner = samples.groupingBy { it.second }.eachCount().maxBy { it.value }
            if (winner.value.toFloat() / samples.size >= .65f) confirmed = winner.key
            else if (timestamp - since >= 3000) ambiguous = true
        }
        return confirmed
    }
}
