package com.musiccli.android.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAU = (PI * 2.0).toFloat()

fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

/** Wrapping u64-style hash (Kotlin Long overflow is wrapping). */
fun cellHash(x: Int, y: Int, seed: Long): Long {
    var v = seed xor (x.toLong() shl 32) xor (y.toLong() and 0xFFFFFFFFL)
    v *= 0xBF58476D1CE4E5B9uL.toLong()
    v = v xor (v ushr 31)
    v *= 0x94D049BB133111EBuL.toLong()
    return v xor (v ushr 31)
}

/** Scatter-assemble transition: source particles from [old] land into [frame]. */
fun applyParticleTransition(old: AsciiFrame, frame: AsciiFrame, transitionT: Float, seed: Long) {
    val width = frame.width
    val height = frame.height
    if (width <= 0 || height <= 0) return
    val src = old.cells
    val srcW = old.width
    val srcH = old.height
    frame.cells.fill(AsciiCell())

    val cols = min(width, srcW)
    val rows = min(height, srcH)
    for (row in 0 until rows) {
        for (col in 0 until cols) {
            val cell = src[row * srcW + col]
            if (cell.ch == ' ') continue
            val h = cellHash(col, row, seed)
            val jitterDelay = (h and 0xFF).toFloat() / 255f * 0.35f
            val localT = ((transitionT - jitterDelay) / (1f - jitterDelay)).coerceIn(0f, 1f)
            val eased = smoothstep(localT)
            if (eased <= 0.02f) continue
            val scatterAng = ((h ushr 8) and 0xFFFF).toFloat() / 65535f * TAU
            val scatterRad = (0.28f + ((h ushr 24) and 0xFF).toFloat() / 255f * 0.85f) * (1f - eased)
            val dc = (col + cos(scatterAng) * scatterRad * width * 0.22f).roundToInt()
            val dr = (row + sin(scatterAng) * scatterRad * height * 0.22f).roundToInt()
            if (dc < 0 || dc >= width || dr < 0 || dr >= height) continue
            val fg = scaleRgb(cell.fg, eased)
            val bg = cell.bg?.let { scaleRgb(it, eased) }
            frame.cells[dr * width + dc] = AsciiCell(cell.ch, fg, bg)
        }
    }
}

private fun scaleRgb(color: Int, scale: Float): Int {
    val r = (((color shr 16) and 0xFF) * scale).toInt().coerceIn(0, 255)
    val g = (((color shr 8) and 0xFF) * scale).toInt().coerceIn(0, 255)
    val b = ((color and 0xFF) * scale).toInt().coerceIn(0, 255)
    return rgb(r, g, b)
}

/** Circular equalizer rays around a disc; only fills empty cells. */
fun overlayOrbitRays(
    frame: AsciiFrame,
    bands: FloatArray,
    accent1: Int,
    accent2: Int,
    scale: Float,
    cx: Float,
    cy: Float,
) {
    if (bands.size < NUM_BANDS || scale <= 0f) return
    val innerR = 1.08f
    val maxRay = 0.56f
    val c1 = floatArrayOf(
        srgbToLinear((accent1 shr 16) and 0xFF),
        srgbToLinear((accent1 shr 8) and 0xFF),
        srgbToLinear(accent1 and 0xFF),
    )
    val c2 = floatArrayOf(
        srgbToLinear((accent2 shr 16) and 0xFF),
        srgbToLinear((accent2 shr 8) and 0xFF),
        srgbToLinear(accent2 and 0xFF),
    )
    val width = frame.width
    val height = frame.height
    val out = FloatArray(3)
    val PI_F = PI.toFloat()
    for (row in 0 until height) {
        val y = (cy - (row + 0.5f)) / scale
        for (col in 0 until width) {
            val x = (col + 0.5f - cx) * ASPECT / scale
            val r = hypot(x, y)
            if (r < innerR || r > innerR + maxRay) continue
            val idx = row * width + col
            if (frame.cells[idx].ch != ' ') continue

            val ang = atan2(y, x)
            val normAng = (abs(ang) / PI_F).coerceIn(0f, 0.9999f)
            val bandF = normAng * (NUM_BANDS - 1)
            val b0 = floor(bandF).toInt().coerceIn(0, NUM_BANDS - 1)
            val b1 = min(b0 + 1, NUM_BANDS - 1)
            val frac = bandF - b0
            val amp = (bands[b0] * (1f - frac) + bands[b1] * frac).coerceIn(0f, 1f)

            val tip = innerR + 0.04f + amp * (maxRay - 0.04f)
            if (r <= tip) {
                val t = ((r - innerR) / maxRay).coerceIn(0f, 1f)
                val intensity = (0.45f + amp * 0.75f) * (1f - t * 0.35f)
                for (i in 0 until 3) {
                    out[i] = min((c1[i] * (1f - t) + c2[i] * t) * intensity, 1f)
                }
                val ch = when {
                    r > tip - 0.08f && amp > 0.12f -> '▪'
                    t < 0.25f -> '█'
                    t < 0.6f -> '▓'
                    else -> '▒'
                }
                frame.cells[idx] = AsciiCell(ch, linearToRgb(out), null)
            }
        }
    }
}
