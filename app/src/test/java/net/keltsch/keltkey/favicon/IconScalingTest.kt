package net.keltsch.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scaling arithmetic (favicon-display-name D12, T15, design §6.7, AC 14). */
class IconScalingTest {

    @Test
    fun aSquare256IsSampledByTwoTo128() {
        assertEquals(2, IconScaling.sampleSize(256, 256))
        assertEquals(128 to 128, IconScaling.targetSize(128, 128))
        assertEquals(128 to 128, IconScaling.targetSize(256, 256))
    }

    @Test
    fun aWideImageKeepsItsAspect() {
        assertEquals(1, IconScaling.sampleSize(200, 100))
        assertEquals(128 to 64, IconScaling.targetSize(200, 100))
    }

    @Test
    fun aSmallImageIsNeverUpscaled() {
        assertEquals(1, IconScaling.sampleSize(16, 16))
        assertEquals(16 to 16, IconScaling.targetSize(16, 16))
    }

    @Test
    fun theLargestAcceptableSourceIsSampledBy32() {
        assertEquals(32, IconScaling.sampleSize(4096, 4096))
        assertEquals(128 to 128, IconScaling.targetSize(4096 / 32, 4096 / 32))
    }

    @Test
    fun anExtremeAspectRoundsHalfUpAndKeepsOnePixel() {
        assertEquals(128 to 3, IconScaling.targetSize(300, 7))
        assertEquals(128 to 1, IconScaling.targetSize(4000, 1))
    }

    @Test
    fun theDecodedLongestSideStaysBelow256() {
        for (side in listOf(128, 255, 256, 511, 1000, 4096)) {
            val decoded = side / IconScaling.sampleSize(side, side)
            assertTrue("side $side → $decoded", decoded in 128 until 256)
        }
    }

    @Test
    fun acceptableBounds() {
        assertTrue(IconScaling.acceptable(16, 16))
        assertTrue(IconScaling.acceptable(4096, 1))
        assertFalse(IconScaling.acceptable(4097, 16))
        assertFalse(IconScaling.acceptable(16, 4097))
        assertFalse(IconScaling.acceptable(15, 15))
        assertFalse(IconScaling.acceptable(0, 32))
    }
}
