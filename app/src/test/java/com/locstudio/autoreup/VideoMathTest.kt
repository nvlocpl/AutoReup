package com.locstudio.autoreup

import com.locstudio.autoreup.media.VideoMath
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoMathTest {

    @Test
    fun `swaps dimensions when rotation is 90 degrees and keeps even numbers`() {
        val (w, h) = VideoMath.computeEffectiveDisplaySize(1920, 1080, 90)
        assertEquals(1080, w)
        assertEquals(1920, h)
    }

    @Test
    fun `zoom 102 computes centered normalized crop extent`() {
        val half = VideoMath.computeZoomHalfExtent(102f)
        assertEquals(1f / 1.02f, half, 0.0001f)
    }
}
