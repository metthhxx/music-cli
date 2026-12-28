package com.musiccli.android.ui.term

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil.imageLoader
import coil.request.ImageRequest
import com.musiccli.android.art.AsciiFrame
import com.musiccli.android.art.CoverTexture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LEFT_BITS = intArrayOf(0x01, 0x02, 0x04, 0x40)
private val RIGHT_BITS = intArrayOf(0x08, 0x10, 0x20, 0x80)

private fun argbColor(rgb: Int): Color = Color(0xFF000000.toInt() or rgb)

@Composable
fun AsciiFrameCanvas(
    frame: AsciiFrame,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 10.sp,
) {
    val measurer = rememberTextMeasurer()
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
    val measuredH = remember(measurer, style) {
        measurer.measure(AnnotatedString("M"), style).size.height.toFloat()
    }
    val density = LocalDensity.current
    val fallbackH = with(density) { fontSize.toPx() * 1.15f }
    val cellHeight = if (measuredH > 0f) measuredH else fallbackH
    val glyphs = remember(measurer, style) { HashMap<Char, TextLayoutResult>() }

    Canvas(modifier) {
        val cols = minOf(frame.width, (size.width / cellW).toInt() + 1)
        val rows = minOf(frame.height, (size.height / cellHeight).toInt() + 1)
        if (cols <= 0 || rows <= 0) return@Canvas

        fun glyph(ch: Char): TextLayoutResult =
            glyphs.getOrPut(ch) { measurer.measure(AnnotatedString(ch.toString()), style) }

        for (y in 0 until rows) {
            val oy = y * cellHeight
            for (x in 0 until cols) {
                val cell = frame.get(x, y)
                val ch = cell.ch
                val bg = cell.bg
                if (ch == ' ' && bg == null) continue
                val ox = x * cellW
                val fg = argbColor(cell.fg)

                if (bg != null) {
                    drawRect(argbColor(bg), Offset(ox, oy), Size(cellW, cellHeight))
                }
                if (ch == ' ') continue

                when {
                    ch == '▀' -> {
                        drawRect(fg, Offset(ox, oy), Size(cellW, cellHeight * 0.5f))
                    }
                    ch == '▔' -> {
                        drawRect(fg, Offset(ox, oy), Size(cellW, cellHeight / 8f))
                    }
                    ch in '▁'..'█' -> {
                        val fraction = (ch.code - 0x2580) / 8f
                        val h = cellHeight * fraction
                        drawRect(fg, Offset(ox, oy + cellHeight - h), Size(cellW, h))
                    }
                    ch in '▉'..'▏' -> {
                        val fraction = (0x2590 - ch.code) / 8f
                        drawRect(fg, Offset(ox, oy), Size(cellW * fraction, cellHeight))
                    }
                    ch == '▐' -> {
                        drawRect(fg, Offset(ox + cellW * 0.5f, oy), Size(cellW * 0.5f, cellHeight))
                    }
                    ch in '\u2800'..'\u28FF' -> {
                        val bits = ch.code - 0x2800
                        if (bits != 0) {
                            val radius = cellW * 0.13f
                            for (col in 0..1) {
                                val cx = ox + cellW * (if (col == 0) 0.28f else 0.72f)
                                for (row in 0..3) {
                                    val mask = if (col == 0) LEFT_BITS[row] else RIGHT_BITS[row]
                                    if ((bits and mask) != 0) {
                                        val cy = oy + cellHeight * (0.15f + row * 0.235f)
                                        drawCircle(fg, radius, Offset(cx, cy))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        drawText(glyph(ch), color = fg, topLeft = Offset(ox, oy))
                    }
                }
            }
        }
    }
}

@Composable
fun rememberCoverTexture(artwork: Any?, trackId: Long): CoverTexture? {
    val context = LocalContext.current
    val texture by produceState<CoverTexture?>(initialValue = null, artwork, trackId) {
        value = null
        if (artwork == null) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artwork)
                    .allowHardware(false)
                    .size(256)
                    .build()
                val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
                    ?: return@withContext null
                val w = bitmap.width
                val h = bitmap.height
                if (w <= 0 || h <= 0) return@withContext null
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                CoverTexture.fromArgb(pixels, w, h, trackId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    return texture
}
