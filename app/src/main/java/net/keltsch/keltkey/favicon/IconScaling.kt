package net.keltsch.keltkey.favicon

/** The size arithmetic of the favicon decoder (favicon-display-name D12, T15, design §6.7). Pure. */
internal object IconScaling {
    const val MAX_STORED = 128
    const val MIN_LONGEST = 16
    const val MAX_SOURCE = 4096

    fun acceptable(w: Int, h: Int): Boolean =
        w > 0 && h > 0 && maxOf(w, h) >= MIN_LONGEST && w <= MAX_SOURCE && h <= MAX_SOURCE

    /** Largest power of two s with maxOf(w, h) / s ≥ MAX_STORED (1 if the image is smaller), so the decoded longest side is in [128, 256). */
    fun sampleSize(w: Int, h: Int): Int {
        val longest = maxOf(w, h)
        var s = 1
        while (longest / (s * 2) >= MAX_STORED) s *= 2
        return s
    }

    /** Fit within 128×128, aspect kept, never upscaled; each side ≥ 1, rounded half-up. */
    fun targetSize(w: Int, h: Int): Pair<Int, Int> {
        val longest = maxOf(w, h)
        if (longest <= MAX_STORED) return w to h
        fun scale(side: Int): Int = ((2L * side * MAX_STORED + longest) / (2L * longest)).toInt().coerceAtLeast(1)
        return scale(w) to scale(h)
    }
}
