package com.musiccli.android.ui.term

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekRatioTest {
    @Test
    fun mapsXToClampedRatio() {
        assertEquals(0f, seekRatio(0f, 200f))
        assertEquals(0.25f, seekRatio(50f, 200f))
        assertEquals(0.5f, seekRatio(100f, 200f))
        assertEquals(1f, seekRatio(200f, 200f))
    }

    @Test
    fun clampsOutOfBoundsAndHandlesZeroWidth() {
        assertEquals(0f, seekRatio(-20f, 200f))
        assertEquals(1f, seekRatio(500f, 200f))
        assertEquals(0f, seekRatio(50f, 0f))
        assertEquals(0f, seekRatio(50f, -10f))
    }
}
