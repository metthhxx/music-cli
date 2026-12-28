package com.musiccli.android.ui

import com.musiccli.android.art.CoverMode as ArtCoverMode
import com.musiccli.android.art.VisualizerMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerVisualsLogicTest {
    @Test fun spectrumRunsOnlyWhilePlayingAndNeeded() {
        assertTrue(spectrumNeeded(true, VisualizerMode.Bars, ArtCoverMode.Disc))
        assertTrue(spectrumNeeded(true, VisualizerMode.Perimeter, ArtCoverMode.StaticGlow))
        assertTrue(spectrumNeeded(true, VisualizerMode.Scope, ArtCoverMode.Disc))
        assertTrue(spectrumNeeded(true, VisualizerMode.Vectorscope, ArtCoverMode.Disc))
        assertTrue(spectrumNeeded(true, VisualizerMode.Ring, ArtCoverMode.Disc))
        assertTrue(spectrumNeeded(true, VisualizerMode.Off, ArtCoverMode.Cassette))
        assertFalse(spectrumNeeded(true, VisualizerMode.Off, ArtCoverMode.Disc))
        assertFalse(spectrumNeeded(false, VisualizerMode.Bars, ArtCoverMode.Disc))
        assertFalse(spectrumNeeded(false, VisualizerMode.Off, ArtCoverMode.Cassette))
    }

    @Test fun animationSkipsPausedStaticOffFrame() {
        assertFalse(artNeedsAnimation(1f, 0f, playing = false, ArtCoverMode.StaticGlow, VisualizerMode.Off))
        assertFalse(artNeedsAnimation(1f, 0f, playing = false, ArtCoverMode.Disc, VisualizerMode.Off))
        assertFalse(artNeedsAnimation(1f, 0f, playing = true, ArtCoverMode.StaticGlow, VisualizerMode.Off))
    }

    @Test fun animationRunsForTransitionSettlingAndActiveVisuals() {
        assertTrue(artNeedsAnimation(0.4f, 0f, playing = false, ArtCoverMode.StaticGlow, VisualizerMode.Off))
        assertTrue(artNeedsAnimation(1f, 0.5f, playing = false, ArtCoverMode.Disc, VisualizerMode.Off))
        assertTrue(artNeedsAnimation(1f, 0f, playing = true, ArtCoverMode.Disc, VisualizerMode.Off))
        assertTrue(artNeedsAnimation(1f, 0f, playing = true, ArtCoverMode.StaticGlow, VisualizerMode.Bars))
        assertTrue(artNeedsAnimation(1f, 0f, playing = true, ArtCoverMode.Cassette, VisualizerMode.Off))
    }
}
