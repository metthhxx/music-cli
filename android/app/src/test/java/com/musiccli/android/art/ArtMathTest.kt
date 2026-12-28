package com.musiccli.android.art

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtMathTest {
    @Test fun dictionaryHas48GlyphsInOrder() {
        val expected = listOf(
            '.', ',', '`', '\'', '"', '^', '_', '-', '~', ':', ';', '=', '/', '\\', '|', '!',
            '(', ')', '[', ']', '<', '>', 'r', '7', 'L', 'J', 'T', 'Y', 'v', 'n', 'u', 'c',
            'o', 'd', 'b', 'p', 'q', 'P', 'F', '+', '*', 'X', 'H', '%', '#', 'M', 'W', '@',
        )
        assertEquals(48, SHAPE_GLYPHS.size)
        assertEquals(expected, SHAPE_GLYPHS.map { it.ch })
        assertEquals(6, SHAPE_GLYPHS.first().w.size)
        assertEquals(0.92f, SHAPE_GLYPHS.last().w[0], 0f)
        assertEquals(0.98f, SHAPE_GLYPHS.last().w[3], 0f)
    }

    @Test fun matchesEveryGlyphExactly() {
        for (glyph in SHAPE_GLYPHS) {
            assertEquals(glyph.ch, matchShapeGlyph(glyph.w.copyOf()))
        }
        assertEquals('.', matchShapeGlyph(FloatArray(6)))
        assertEquals('/', matchShapeGlyph(floatArrayOf(0.05f, 0.58f, 0.28f, 0.34f, 0.58f, 0.05f)))
        assertEquals('@', matchShapeGlyph(floatArrayOf(0.92f, 0.92f, 0.98f, 0.98f, 0.92f, 0.92f)))
    }

    @Test fun discSamplingHoleFaceAndOutside() {
        val tex = CoverTexture.procedural(7L)
        val hole = sampleMode(tex, 0f, 0f, 0f, CoverMode.Disc)
        assertEquals(0f, hole.second, 0f)
        val face = sampleMode(tex, 0.5f, 0f, 0f, CoverMode.Disc)
        assertEquals(1f, face.second, 0f)
        val outside = sampleMode(tex, 1.5f, 0f, 0f, CoverMode.Disc)
        assertEquals(0f, outside.second, 0f)
        val ring = sampleMode(tex, 0.17f, 0f, 0f, CoverMode.Disc)
        assertEquals(0.9f, ring.second, 1e-4f)
        val rim = sampleMode(tex, 0.98f, 0f, 0f, CoverMode.Disc)
        assertEquals(0.5f, rim.second, 1e-3f)
    }

    @Test fun spin3dCenterVisibleAndFarSampleMisses() {
        val tex = CoverTexture.procedural(7L)
        val center = sampleMode(tex, 0f, 0f, 0f, CoverMode.Spin3D)
        assertEquals(1f, center.second, 1e-3f)
        assertTrue(center.first.all { it in 0f..1f })
        val far = sampleMode(tex, 5f, 5f, 0f, CoverMode.Spin3D)
        assertEquals(0f, far.second, 0f)
        assertTrue(spinProjectionExtent() > 1f)
    }

    @Test fun shapeAsciiRendersGlyphsWithValidColors() {
        val tex = CoverTexture.procedural(7L)
        val frame = AsciiFrame(40, 20)
        renderShapeAscii(tex, frame, CoverMode.Disc, 0f)
        val nonEmpty = frame.cells.count { it.ch != ' ' }
        assertTrue("expected visible glyphs, got $nonEmpty", nonEmpty > 20)
        val allowed = SHAPE_GLYPHS.map { it.ch }.toSet()
        for (cell in frame.cells) {
            if (cell.ch != ' ') {
                assertTrue("unexpected glyph ${cell.ch}", cell.ch in allowed)
                assertTrue(cell.fg in 0x000000..0xFFFFFF)
                assertNull(cell.bg)
            }
        }
        assertEquals(' ', frame.get(0, 0).ch)
    }

    @Test fun halfBlockRendersFilledCells() {
        val tex = CoverTexture.procedural(7L)
        val frame = AsciiFrame(40, 20)
        renderHalfBlock(tex, frame, CoverMode.StaticGlow, 0f)
        val filled = frame.cells.filter { it.ch == '▀' }
        assertTrue("expected half-block cells, got ${filled.size}", filled.size > 50)
        for (cell in filled) {
            assertTrue(cell.fg in 0x000000..0xFFFFFF)
        }
        assertEquals(' ', frame.get(0, 0).ch)
        assertNull(frame.get(0, 0).bg)
    }

    @Test fun particleTransitionAtEndEqualsSource() {
        val tex = CoverTexture.procedural(11L)
        val src = AsciiFrame(32, 16)
        renderShapeAscii(tex, src, CoverMode.Disc, 0.4f)
        val dst = AsciiFrame(src.width, src.height)
        applyParticleTransition(src, dst, 1f, 0x1234L)
        for (i in src.cells.indices) {
            assertEquals(src.cells[i], dst.cells[i])
        }
        val empty = AsciiFrame(src.width, src.height)
        applyParticleTransition(src, empty, 0f, 0x1234L)
        assertTrue(empty.cells.all { it.ch == ' ' })
        assertEquals(cellHash(3, 4, 99L), cellHash(3, 4, 99L))
    }

    @Test fun rasterMatchesDiscAndSpinBounds() {
        val tex = CoverTexture.procedural(7L)
        for (mode in listOf(CoverMode.Disc, CoverMode.Spin3D)) {
            for (angle in listOf(0f, (PI / 4.0).toFloat())) {
                val raster = tex.raster(96, 72, mode, angle)
                assertEquals(96 * 72, raster.size)
                for ((x, y) in listOf(0 to 0, 95 to 0, 0 to 71, 95 to 71)) {
                    val px = raster[y * 96 + x]
                    assertEquals(0, px ushr 24)
                    assertEquals(0, px)
                }
                assertEquals(255, raster[24 * 96 + 48] ushr 24)
            }
        }
    }

    @Test fun proceduralTextureHasValidAccentsAndPixels() {
        val tex = CoverTexture.procedural(42L)
        assertEquals(TEX_SIZE, tex.size)
        assertEquals(TEX_SIZE * TEX_SIZE * 3, tex.pixels.size)
        assertTrue(tex.pixels.all { it in 0f..1f })
        assertEquals(linearToRgb(tex.accent), tex.accentRgb())
        assertEquals(linearToRgb(tex.accentSecondary), tex.accentSecondaryRgb())
        val sampled = tex.sampleUv(0.5f, 0.5f)
        assertNotNull(sampled)
        assertTrue(sampled.all { it in 0f..1f })
    }

    @Test fun fromArgbCropsToCenterOfNonSquareImage() {
        val w = 8
        val h = 4
        val red = rgb(255, 0, 0)
        val blue = rgb(0, 0, 255)
        val pixels = IntArray(w * h) { i -> if (i % w < 5) red else blue }
        val tex = CoverTexture.fromArgb(pixels, w, h, 7L)
        val midY = TEX_SIZE / 2
        val left = (midY * TEX_SIZE + 10) * 3
        val right = (midY * TEX_SIZE + TEX_SIZE - 11) * 3
        assertTrue("left should be red, got ${tex.pixels[left]}, ${tex.pixels[left + 2]}",
            tex.pixels[left] > tex.pixels[left + 2] + 0.5f)
        assertTrue("right should be blue, got ${tex.pixels[right]}, ${tex.pixels[right + 2]}",
            tex.pixels[right + 2] > tex.pixels[right] + 0.5f)
        assertTrue("accent should be red", tex.accent[0] > tex.accent[1] && tex.accent[0] > tex.accent[2])
    }

    @Test fun fromArgbProducesTextureWithFallbackAccents() {
        val w = 64
        val h = 32
        val pixels = IntArray(w * h) { i ->
            val g = (i % 16) * 10
            rgb(g, g, g)
        }
        val tex = CoverTexture.fromArgb(pixels, w, h, 123L)
        assertEquals(TEX_SIZE, tex.size)
        assertEquals(TEX_SIZE * TEX_SIZE * 3, tex.pixels.size)
        assertTrue(tex.pixels.all { it in 0f..1f })
        val expectedH = 123f / 360f
        val expectedAccent = hsvToLinear(expectedH, 0.75f, 0.85f)
        for (i in 0 until 3) assertEquals(expectedAccent[i], tex.accent[i], 1e-4f)
    }
}
