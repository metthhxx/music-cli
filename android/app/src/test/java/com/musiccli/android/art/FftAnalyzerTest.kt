package com.musiccli.android.art

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FftAnalyzerTest {
    @Test fun sine1kPeaksInExpectedBandAndShapesAreValid() {
        val sr = 44_100
        val analyzer = FftAnalyzer(sr)
        val frames = sr
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 1000.0 * i / sr) * 0.8 * 32767.0).toInt().toShort()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        analyzer.push(pcm, 2)
        var snap = FftSnapshot()
        repeat(6) { snap = analyzer.update(1.0 / 60.0, true) }

        assertEquals(NUM_BANDS, snap.bands.size)
        assertEquals(NUM_BANDS, snap.peaks.size)
        assertEquals(WAVE_POINTS, snap.scope.size)
        assertEquals(WAVE_POINTS, snap.xyX.size)
        assertEquals(WAVE_POINTS, snap.xyY.size)
        assertEquals(WAVE_POINTS, snap.waveMin.size)
        assertEquals(WAVE_POINTS, snap.waveMax.size)

        val peakBand = snap.bands.indices.maxByOrNull { snap.bands[it] }!!
        assertTrue("expected 1 kHz near band 18, got $peakBand", peakBand in 17..19)
        assertTrue(snap.bands[peakBand] > 0.5f)
        assertTrue(snap.energy > 0f && snap.energy <= 1f)

        for (v in snap.bands) assertTrue(v in 0f..1f)
        for (v in snap.peaks) assertTrue(v in 0f..1f)
        assertTrue(snap.bass in 0f..1f)
        for (i in 0 until WAVE_POINTS) {
            assertTrue(snap.scope[i] in -1f..1f)
            assertTrue(snap.xyX[i] in -1f..1f)
            assertTrue(snap.xyY[i] in -1f..1f)
            assertTrue(snap.waveMin[i] in -1f..1f)
            assertTrue(snap.waveMax[i] in -1f..1f)
        }
    }

    @Test fun inactiveUpdateDecaysLevelsAndPeaks() {
        val sr = 44_100
        val analyzer = FftAnalyzer(sr)
        val frames = 2048
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 0.8 * 32767.0).toInt().toShort()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        analyzer.push(pcm, 2)
        val active = analyzer.update(0.05, true)
        assertTrue(active.energy > 0f)
        assertTrue(active.bands.any { it > 0.1f })

        val dt = 0.1
        val decayed = analyzer.update(dt, false)
        val factor = exp(-dt * 10.0).toFloat()
        for (i in 0 until NUM_BANDS) {
            assertEquals(active.bands[i] * factor, decayed.bands[i], 1e-4f)
            val expectedPeak = maxOf(active.peaks[i] - dt.toFloat() * 0.9f, 0f)
            assertEquals(expectedPeak, decayed.peaks[i], 1e-4f)
        }
        assertEquals(active.energy * factor, decayed.energy, 1e-4f)
        assertEquals(active.bass * factor, decayed.bass, 1e-4f)
        assertTrue(decayed.energy < active.energy)
    }

    @Test fun lowSineRaisesBass() {
        val sr = 48_000
        val analyzer = FftAnalyzer(sr)
        val frames = 2048
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 60.0 * i / sr) * 0.8 * 32767.0).toInt().toShort()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        analyzer.push(pcm, 2)
        val snap = analyzer.update(0.05, true)
        assertTrue("expected strong bass, got ${snap.bass}", snap.bass > 0.3f)
    }

    @Test fun resetClearsBuffersPendingAndSmoothedState() {
        val sr = 44_100
        val analyzer = FftAnalyzer(sr)
        val frames = 2048
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 0.8 * 32767.0).toInt().toShort()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        analyzer.push(pcm, 2)
        val active = analyzer.update(0.05, true)
        assertTrue(active.energy > 0f)
        analyzer.push(pcm, 2)
        analyzer.reset()
        val snap = analyzer.update(0.05, true)
        assertEquals(0f, snap.energy, 0f)
        assertEquals(0f, snap.bass, 0f)
        for (v in snap.bands) assertEquals(0f, v, 0f)
        for (v in snap.peaks) assertEquals(0f, v, 0f)
        for (v in snap.scope) assertEquals(0f, v, 0f)
    }

    @Test fun monoPushAndPendingCapDrain() {
        val analyzer = FftAnalyzer(44_100)
        val pcm = ShortArray(20_000) { i ->
            (sin(2.0 * PI * 220.0 * i / 44_100) * 0.5 * 32767.0).toInt().toShort()
        }
        analyzer.push(pcm, 1)
        // Each update consumes at most 8192 samples; after 3 updates all are processed.
        analyzer.update(0.05, true)
        analyzer.update(0.05, true)
        val snap = analyzer.update(0.05, true)
        assertTrue(snap.bands.any { it > 0.05f })
        assertTrue(snap.energy > 0f)
    }
}
