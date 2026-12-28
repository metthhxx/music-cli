package com.musiccli.android.art

import kotlin.math.pow
import kotlin.math.roundToInt

/** Terminal cell: rgb colors are 0xRRGGBB. */
data class AsciiCell(val ch: Char = ' ', val fg: Int = 0, val bg: Int? = null)

fun rgb(r: Int, g: Int, b: Int): Int =
    ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

/** Linear RGB [0..1] triplet -> 0xRRGGBB via the sRGB transfer curve. */
fun linearToRgb(f: FloatArray): Int {
    return rgb(linearToSrgbU8(f[0]), linearToSrgbU8(f[1]), linearToSrgbU8(f[2]))
}

private fun linearToSrgbU8(v: Float): Int {
    val x = v.coerceIn(0f, 1f)
    val s = if (x <= 0.0031308f) x * 12.92f else 1.055f * x.pow(1f / 2.4f) - 0.055f
    return (s * 255f).roundToInt().coerceIn(0, 255)
}

class AsciiFrame(w: Int = 0, h: Int = 0) {
    var width: Int = w.coerceAtLeast(0)
        private set
    var height: Int = h.coerceAtLeast(0)
        private set
    var cells: Array<AsciiCell> = Array(width * height) { AsciiCell() }
        private set

    fun resize(w: Int, h: Int) {
        val nw = w.coerceAtLeast(0)
        val nh = h.coerceAtLeast(0)
        if (nw == width && nh == height) {
            cells.fill(AsciiCell())
            return
        }
        width = nw
        height = nh
        cells = Array(nw * nh) { AsciiCell() }
    }

    fun get(x: Int, y: Int): AsciiCell = cells[y * width + x]

    fun set(x: Int, y: Int, cell: AsciiCell) {
        if (x in 0 until width && y in 0 until height) {
            cells[y * width + x] = cell
        }
    }

    fun set(x: Int, y: Int, ch: Char, fg: Int, bg: Int? = null) {
        set(x, y, AsciiCell(ch, fg, bg))
    }

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until width && y in 0 until height

    fun copy(): AsciiFrame {
        val out = AsciiFrame(width, height)
        cells.copyInto(out.cells)
        return out
    }
}
