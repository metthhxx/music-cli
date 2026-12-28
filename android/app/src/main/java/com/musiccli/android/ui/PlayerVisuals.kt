package com.musiccli.android.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.musiccli.android.art.ArtRenderer
import com.musiccli.android.art.AsciiFrame
import com.musiccli.android.art.CoverMode as ArtCoverMode
import com.musiccli.android.art.DotGlow
import com.musiccli.android.art.FftSnapshot
import com.musiccli.android.art.GlyphPalette
import com.musiccli.android.art.VisualizerMode
import com.musiccli.android.art.drawCassette
import com.musiccli.android.art.drawPerimeter
import com.musiccli.android.art.drawRing
import com.musiccli.android.art.drawScope
import com.musiccli.android.art.drawTowers
import com.musiccli.android.art.drawVectorscope
import com.musiccli.android.playback.AudioSpectrum
import com.musiccli.android.ui.term.AsciiFrameCanvas
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermMono
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Modifier.termClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    if (!enabled) return this
    val source = remember { MutableInteractionSource() }
    return clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
}

@Composable
internal fun TermText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: Int = 13,
    bold: Boolean = false,
    underline: Boolean = false,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontFamily = TermMono,
            fontSize = fontSize.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (underline) TextDecoration.Underline else null,
            textAlign = textAlign ?: TextAlign.Start,
        ),
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun TermAnnotatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    fontSize: Int = 14,
    textAlign: TextAlign = TextAlign.Center,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = Term.text,
            fontFamily = TermMono,
            fontSize = fontSize.sp,
            textAlign = textAlign,
        ),
        maxLines = 2,
        softWrap = true,
        overflow = TextOverflow.Ellipsis,
    )
}

private data class ArtLayout(
    val cols: Int,
    val rows: Int,
    val coverX: Int,
    val coverY: Int,
    val coverW: Int,
    val coverH: Int,
    val depth: Int,
    val perimeter: Boolean,
    val ring: Boolean,
    val towersY: Int,
    val towersH: Int,
    val towers: Boolean,
)

private fun computeLayout(cols: Int, rows: Int, visualizer: VisualizerMode): ArtLayout {
    val minSide = min(rows, cols / 2)
    if (visualizer == VisualizerMode.Perimeter && minSide >= 10) {
        val side = minSide
        val depth = (side / 4).coerceIn(2, 6).coerceAtMost(((side - 8) / 2).coerceAtLeast(0))
        val h = (side - 2 * depth).coerceAtLeast(1)
        val w = h * 2
        return ArtLayout(
            cols, rows, ((cols - w) / 2).coerceAtLeast(0), ((rows - h) / 2).coerceAtLeast(0),
            w, h, depth, perimeter = true, ring = false, towersY = rows, towersH = 0, towers = false,
        )
    }
    if (visualizer == VisualizerMode.Ring && minSide >= 10) {
        val side = minSide
        val depth = (side / 5).coerceIn(2, 5).coerceAtMost(((side - 8) / 2).coerceAtLeast(0))
        val h = (side - 2 * depth).coerceAtLeast(1)
        val w = h * 2
        return ArtLayout(
            cols, rows, ((cols - w) / 2).coerceAtLeast(0), ((rows - h) / 2).coerceAtLeast(0),
            w, h, depth, perimeter = false, ring = true, towersY = rows, towersH = 0, towers = false,
        )
    }
    val hasTowers = visualizer == VisualizerMode.Bars ||
        visualizer == VisualizerMode.Perimeter ||
        visualizer == VisualizerMode.Scope ||
        visualizer == VisualizerMode.Vectorscope ||
        visualizer == VisualizerMode.Ring
    if (hasTowers && rows >= 4) {
        val towerH = (rows / 4).coerceIn(1, 10)
        val coverRows = (rows - towerH).coerceAtLeast(1)
        return ArtLayout(
            cols, rows, 0, 0, cols, coverRows, 0,
            perimeter = false, ring = false, towersY = rows - towerH, towersH = towerH, towers = true,
        )
    }
    return ArtLayout(cols, rows, 0, 0, cols, rows, 0, false, false, rows, 0, false)
}

private fun blitFrame(dst: AsciiFrame, src: AsciiFrame, ox: Int, oy: Int) {
    for (y in 0 until src.height) {
        for (x in 0 until src.width) {
            val dx = ox + x
            val dy = oy + y
            if (dst.inBounds(dx, dy)) dst.set(dx, dy, src.get(x, y))
        }
    }
}

private fun buildFrame(
    cols: Int,
    rows: Int,
    layout: ArtLayout,
    renderer: ArtRenderer,
    analysis: FftSnapshot,
    mode: ArtCoverMode,
    palette: GlyphPalette,
    visualizer: VisualizerMode,
    title: String,
    artist: String,
    scopeGlow: DotGlow?,
    ringGlow: DotGlow?,
): AsciiFrame {
    val full = AsciiFrame(cols, rows)
    val accent1 = renderer.accentRgb()
    val accent2 = renderer.accentSecondaryRgb()
    if (mode == ArtCoverMode.Cassette) {
        val coverFrame = AsciiFrame(layout.coverW, layout.coverH)
        drawCassette(coverFrame, accent1, accent2, title, artist, analysis.bass, renderer.angle)
        blitFrame(full, coverFrame, layout.coverX, layout.coverY)
    } else if (palette != GlyphPalette.Pixel) {
        val cover = renderer.render(
            layout.coverW, layout.coverH, mode, palette, analysis, visualizer,
        ).copy()
        blitFrame(full, cover, layout.coverX, layout.coverY)
    }
    if (layout.perimeter) {
        drawPerimeter(
            full, layout.coverX, layout.coverY, layout.coverW, layout.coverH,
            layout.depth, analysis, accent1, accent2,
        )
    }
    if (layout.ring && ringGlow != null) {
        drawRing(
            full, ringGlow, layout.coverX, layout.coverY, layout.coverW, layout.coverH,
            mode == ArtCoverMode.Disc, analysis, accent1, accent2,
        )
    }
    if (layout.towers && layout.towersH > 0) {
        val towerFrame = AsciiFrame(cols, layout.towersH)
        when (visualizer) {
            VisualizerMode.Scope -> if (scopeGlow != null) {
                drawScope(towerFrame, scopeGlow, analysis, accent1, accent2)
            }
            VisualizerMode.Vectorscope -> if (scopeGlow != null) {
                drawVectorscope(towerFrame, scopeGlow, analysis, accent1, accent2)
            }
            else -> drawTowers(towerFrame, analysis, accent1, accent2)
        }
        blitFrame(full, towerFrame, 0, layout.towersY)
    }
    return full
}

private val SPECTRUM_VISUALIZERS = setOf(
    VisualizerMode.Bars,
    VisualizerMode.Perimeter,
    VisualizerMode.Scope,
    VisualizerMode.Vectorscope,
    VisualizerMode.Ring,
)

internal fun spectrumNeeded(playing: Boolean, visualizer: VisualizerMode, coverMode: ArtCoverMode): Boolean =
    playing && (coverMode == ArtCoverMode.Cassette || visualizer in SPECTRUM_VISUALIZERS)

internal fun artNeedsAnimation(
    transitionT: Float,
    angularVel: Float,
    playing: Boolean,
    mode: ArtCoverMode,
    visualizer: VisualizerMode,
): Boolean {
    if (transitionT < 0.999f) return true
    if (abs(angularVel) > 0.002f) return true
    if (playing && mode != ArtCoverMode.StaticGlow) return true
    return playing && (visualizer != VisualizerMode.Off || mode == ArtCoverMode.Cassette)
}

private const val FRAME_INTERVAL_NANOS = 33_000_000L
private const val PIXEL_RASTER_SIZE = 128

@Composable
internal fun CoverStage(
    renderer: ArtRenderer,
    mode: ArtCoverMode,
    palette: GlyphPalette,
    visualizer: VisualizerMode,
    playing: Boolean,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 10.sp,
    textureRevision: Long = 0L,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = remember(fontSize) {
        TextStyle(
            fontFamily = TermMono,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.15f).sp,
            color = Color.Black,
        )
    }
    val cellW = remember(measurer, style) {
        measurer.measure(AnnotatedString("M"), style).size.width.toFloat().coerceAtLeast(1f)
    }
    val fallbackH = with(density) { fontSize.toPx() * 1.15f }
    val cellH = remember(measurer, style, fallbackH) {
        val measured = measurer.measure(AnnotatedString("M"), style).size.height.toFloat()
        if (measured > 0f) measured else fallbackH
    }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val cols = if (boxSize.width > 0 && boxSize.height > 0) {
        (boxSize.width / cellW).toInt().coerceAtLeast(1)
    } else 0
    val rows = if (boxSize.width > 0 && boxSize.height > 0) {
        (boxSize.height / cellH).toInt().coerceAtLeast(1)
    } else 0
    val layout = remember(cols, rows, visualizer) {
        if (cols > 0 && rows > 0) computeLayout(cols, rows, visualizer) else null
    }
    val scopeGlow = remember(cols, rows, layout?.towersH, visualizer) {
        if (layout != null && (visualizer == VisualizerMode.Scope || visualizer == VisualizerMode.Vectorscope) &&
            layout.towersH > 0
        ) DotGlow(cols, layout.towersH) else null
    }
    val ringGlow = remember(cols, rows, layout?.ring) {
        if (layout != null && layout.ring) DotGlow(cols, rows) else null
    }

    var frame by remember { mutableStateOf<AsciiFrame?>(null) }
    var pixelBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(
        renderer, textureRevision, layout, mode, palette, visualizer, title, artist, playing,
        scopeGlow, ringGlow,
    ) {
        if (layout == null) {
            frame = null
            pixelBitmap = null
            return@LaunchedEffect
        }
        var last = 0L
        var lastRender = 0L
        var first = true
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0.0 else ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.1)
            last = now
            val animating = synchronized(renderer) {
                artNeedsAnimation(renderer.transitionT, renderer.angularVel, playing, mode, visualizer)
            }
            if (!first && !animating) break
            if (!first && now - lastRender < FRAME_INTERVAL_NANOS) {
                synchronized(renderer) { renderer.update(dt, playing, mode) }
                continue
            }
            val rendered = withContext(Dispatchers.Default) {
                synchronized(renderer) {
                    renderer.update(dt, playing, mode)
                    val analysis = AudioSpectrum.snapshot.value
                    val nextFrame = buildFrame(
                        cols, rows, layout, renderer, analysis, mode, palette, visualizer,
                        title, artist, scopeGlow, ringGlow,
                    )
                    val nextBitmap = if (palette == GlyphPalette.Pixel && mode != ArtCoverMode.Cassette) {
                        val px = PIXEL_RASTER_SIZE
                        val pixels = renderer.texture.raster(px, px, mode, renderer.angle)
                        if (pixels.isEmpty()) null
                        else Bitmap.createBitmap(pixels, px, px, Bitmap.Config.ARGB_8888).asImageBitmap()
                    } else null
                    nextFrame to nextBitmap
                }
            }
            frame = rendered.first
            pixelBitmap = rendered.second
            lastRender = now
            first = false
        }
    }

    val shownFrame = frame
    val shownBitmap = pixelBitmap
    Box(modifier.onSizeChanged { boxSize = it }) {
        if (layout != null) {
            if (shownBitmap != null) {
                val coverPxX = layout.coverX * cellW
                val coverPxY = layout.coverY * cellH
                val coverPxW = layout.coverW * cellW
                val coverPxH = layout.coverH * cellH
                val side = min(coverPxW, coverPxH).coerceAtLeast(1f)
                val dstX = coverPxX + (coverPxW - side) * 0.5f
                val dstY = coverPxY + (coverPxH - side) * 0.5f
                val xDp = with(density) { dstX.toDp() }
                val yDp = with(density) { dstY.toDp() }
                val sideDp = with(density) { side.toDp() }
                Image(
                    bitmap = shownBitmap,
                    contentDescription = null,
                    modifier = Modifier.offset(x = xDp, y = yDp).size(sideDp),
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                )
            }
            if (shownFrame != null) {
                AsciiFrameCanvas(shownFrame, Modifier.fillMaxSize(), fontSize)
            }
        }
    }
}

internal fun coverModeLabel(mode: ArtCoverMode): String = when (mode) {
    ArtCoverMode.Disc -> "диск"
    ArtCoverMode.Spin3D -> "3d ось"
    ArtCoverMode.StaticGlow -> "статика"
    ArtCoverMode.Cassette -> "кассета"
}

internal fun glyphPaletteLabel(palette: GlyphPalette): String = when (palette) {
    GlyphPalette.Ascii -> "ascii"
    GlyphPalette.HalfBlock -> "pixel"
    GlyphPalette.Pixel -> "hd"
}

internal fun visualizerLabel(mode: VisualizerMode): String = when (mode) {
    VisualizerMode.Bars -> "Столбики"
    VisualizerMode.Scope -> "Осциллограф"
    VisualizerMode.Vectorscope -> "Векторскоп"
    VisualizerMode.Ring -> "Кольцо"
    VisualizerMode.Off -> "Выкл"
    VisualizerMode.Perimeter -> "Вокруг обложки"
}

internal fun accentColorFromRgb(rgb: Int): Color {
    val r = max((rgb shr 16) and 0xFF, 135)
    val g = max((rgb shr 8) and 0xFF, 135)
    val b = max(rgb and 0xFF, 135)
    return Color(0xFF000000.toInt() or (r shl 16) or (g shl 8) or b)
}
