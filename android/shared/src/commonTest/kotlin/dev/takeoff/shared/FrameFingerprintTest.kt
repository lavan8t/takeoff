package dev.takeoff.shared

import dev.takeoff.shared.vision.FrameFingerprint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrameFingerprintTest {
    @Test
    fun identicalFramesReportZeroDiffAndNoChange() {
        val samples = IntArray(4 * 4) { 120 }
        val a = FrameFingerprint(4, 4, samples)
        val b = FrameFingerprint(4, 4, samples.copyOf())

        assertEquals(0f, a.diffRatio(b))
        assertFalse(FrameFingerprint.hasMeaningfulChange(a, b))
        assertTrue(FrameFingerprint.isSettled(a, b))
    }

    @Test
    fun topStatusBarRowChangesAreIgnored() {
        val aSamples = IntArray(4 * 4) { 80 }
        val bSamples = IntArray(4 * 4) { 80 }
        for (c in 0 until 4) {
            bSamples[c] = 240
        }
        val a = FrameFingerprint(4, 4, aSamples)
        val b = FrameFingerprint(4, 4, bSamples)

        assertEquals(0f, b.diffRatio(a, ignoreTopRows = 1))
        assertFalse(FrameFingerprint.hasMeaningfulChange(a, b))
    }

    @Test
    fun bodyMutationTriggersChangeAndUnsettled() {
        val aSamples = IntArray(8 * 8) { 40 }
        val bSamples = IntArray(8 * 8) { 40 }
        for (i in 16 until 24) {
            bSamples[i] = 200
        }
        val a = FrameFingerprint(8, 8, aSamples)
        val b = FrameFingerprint(8, 8, bSamples)

        assertTrue(FrameFingerprint.hasMeaningfulChange(a, b))
        assertFalse(FrameFingerprint.isSettled(a, b))
    }

    @Test
    fun nullPreviousAlwaysCountsAsChanged() {
        val a = FrameFingerprint(4, 4, IntArray(16) { 50 })
        assertTrue(FrameFingerprint.hasMeaningfulChange(null, a))
        assertFalse(FrameFingerprint.isSettled(null, a))
    }
}
