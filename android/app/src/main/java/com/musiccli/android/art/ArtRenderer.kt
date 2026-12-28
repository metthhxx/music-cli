package com.musiccli.android.art

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min

private const val TAU_F = (PI * 2.0).toFloat()

class ArtRenderer {
    var texture: CoverTexture = CoverTexture.procedural(42L)
        private set
    var revision: Long = 0
        private set
    var angle: Float = 0f
    var angularVel: Float = 0f
    var transitionT: Float = 1f
    var transitionSeed: Long = 1L
        private set
    var frame: AsciiFrame = AsciiFrame()
        private set

    fun setTexture(tex: CoverTexture?, animateParticles: Boolean) {
        val t = tex ?: CoverTexture.procedural(42L)
        transitionSeed = t.trackId * 0x9E3779B97F4A7C15uL.toLong() xor 0xA5A5L
        texture = t
        revision += 1
        transitionT = if (animateParticles) 0f else 1f
    }

    fun accentRgb(): Int = texture.accentRgb()

    fun accentSecondaryRgb(): Int = texture.accentSecondaryRgb()

    fun update(dtSeconds: Double, playing: Boolean, mode: CoverMode = CoverMode.Disc) {
        val targetVel = if (!playing) {
            0f
        } else when (mode) {
            CoverMode.Disc, CoverMode.Spin3D, CoverMode.Cassette -> 0.95f
            CoverMode.StaticGlow -> 0f
        }
        val tau = 0.32
        val decay = exp(-dtSeconds / tau).toFloat()
        angularVel = targetVel + (angularVel - targetVel) * decay
        angle = ((angle + angularVel * dtSeconds.toFloat()) % TAU_F + TAU_F) % TAU_F
        if (transitionT < 1f) {
            transitionT = min(1f, transitionT + (dtSeconds / 0.68).toFloat())
        }
    }

    /**
     * Renders one frame. Pixel palette returns an empty frame (UI draws the raster itself).
     * Orbit rays are drawn for Disc + Perimeter when [analysis] is present.
     */
    fun render(
        width: Int,
        height: Int,
        mode: CoverMode,
        palette: GlyphPalette,
        analysis: FftSnapshot? = null,
        visualizer: VisualizerMode = VisualizerMode.Off,
    ): AsciiFrame {
        frame.resize(width, height)
        if (width < 2 || height < 2) return frame
        if (palette == GlyphPalette.Ascii && (width < 6 || height < 4)) return frame
        if (palette == GlyphPalette.Pixel) return frame

        val orbit = analysis != null && visualizer == VisualizerMode.Perimeter && mode == CoverMode.Disc
        val margin = if (orbit) 0.64f else 0.95f
        when (palette) {
            GlyphPalette.Ascii -> renderShapeAscii(texture, frame, mode, angle, margin)
            GlyphPalette.HalfBlock -> renderHalfBlock(texture, frame, mode, angle, margin)
            GlyphPalette.Pixel -> return frame
        }

        if (transitionT < 0.999f) {
            val src = frame.copy()
            applyParticleTransition(src, frame, transitionT, transitionSeed)
        }

        if (orbit) {
            val cx = width * 0.5f
            val cy = height * 0.5f
            val projection = if (mode == CoverMode.Spin3D) spinProjectionExtent() else 1f
            val scale = min(height * 0.5f, width * 0.5f * ASPECT) * margin / projection
            overlayOrbitRays(frame, analysis!!.bands, accentRgb(), accentSecondaryRgb(), scale, cx, cy)
        }
        return frame
    }
}
