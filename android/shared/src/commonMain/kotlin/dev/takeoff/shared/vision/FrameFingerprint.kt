package dev.takeoff.shared.vision

import kotlin.math.abs

/**
 * Compact grayscale grid signature sampled from a captured screen buffer.
 * Used to detect real visual mutations before paying JPEG/WebP compression or network round-trips.
 */
data class FrameFingerprint(
    val cols: Int,
    val rows: Int,
    val lumaSamples: IntArray,
) {
    /**
     * Returns the fraction of sampled cells (0f..1f) whose luma changed by more than [lumaDeltaFloor].
     * Skips [ignoreTopRows] rows so status-bar clock/signal changes do not trigger redundant uploads.
     */
    fun diffRatio(
        other: FrameFingerprint?,
        ignoreTopRows: Int = 1,
        lumaDeltaFloor: Int = DEFAULT_LUMA_DELTA_FLOOR,
    ): Float {
        if (other == null) return 1f
        if (cols <= 0 || rows <= 0 || other.cols != cols || other.rows != rows) return 1f
        val expectedSize = cols * rows
        if (lumaSamples.size != expectedSize || other.lumaSamples.size != expectedSize) return 1f

        val startRow = ignoreTopRows.coerceIn(0, (rows - 1).coerceAtLeast(0))
        val startIndex = startRow * cols
        val evaluated = expectedSize - startIndex
        if (evaluated <= 0) return 0f

        var changed = 0
        for (i in startIndex until expectedSize) {
            if (abs(lumaSamples[i] - other.lumaSamples[i]) > lumaDeltaFloor) {
                changed++
            }
        }
        return changed.toFloat() / evaluated.toFloat()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FrameFingerprint) return false
        return cols == other.cols && rows == other.rows && lumaSamples.contentEquals(other.lumaSamples)
    }

    override fun hashCode(): Int {
        var result = cols
        result = 31 * result + rows
        result = 31 * result + lumaSamples.contentHashCode()
        return result
    }

    companion object {
        const val DEFAULT_LUMA_DELTA_FLOOR = 12
        const val DEFAULT_STREAM_CHANGE_THRESHOLD = 0.018f
        const val DEFAULT_SETTLE_THRESHOLD = 0.008f

        fun hasMeaningfulChange(
            previous: FrameFingerprint?,
            current: FrameFingerprint,
            threshold: Float = DEFAULT_STREAM_CHANGE_THRESHOLD,
        ): Boolean = current.diffRatio(previous) >= threshold

        fun isSettled(
            previous: FrameFingerprint?,
            current: FrameFingerprint?,
            settleThreshold: Float = DEFAULT_SETTLE_THRESHOLD,
        ): Boolean {
            if (previous == null || current == null) return false
            return current.diffRatio(previous) < settleThreshold
        }
    }
}
