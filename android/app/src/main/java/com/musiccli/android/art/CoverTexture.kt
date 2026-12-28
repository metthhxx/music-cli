package com.musiccli.android.art

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

const val TEX_SIZE = 192

class CoverTexture(
    val trackId: Long,
    val size: Int,
    /** Linear RGB pixels, 3 floats per pixel, 0..1. */
    val pixels: FloatArray,
    val accent: FloatArray,
    val accentSecondary: FloatArray,
) {
    fun sampleUv(u: Float, v: Float): FloatArray {
        val out = FloatArray(3)
        sampleUvInto(u, v, out)
        return out
    }

    internal fun sampleUvInto(u: Float, v: Float, out: FloatArray) {
        val s = size.toFloat()
        val cu = u.coerceIn(0f, 0.9999f)
        val cv = v.coerceIn(0f, 0.9999f)
        val fx = (cu * (s - 1f)).coerceIn(0f, s - 1.001f)
        val fy = (cv * (s - 1f)).coerceIn(0f, s - 1.001f)
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val x1 = min(x0 + 1, size - 1)
        val y1 = min(y0 + 1, size - 1)
        val tx = fx - x0
        val ty = fy - y0
        val i00 = (y0 * size + x0) * 3
        val i10 = (y0 * size + x1) * 3
        val i01 = (y1 * size + x0) * 3
        val i11 = (y1 * size + x1) * 3
        for (c in 0 until 3) {
            val top = pixels[i00 + c] * (1f - tx) + pixels[i10 + c] * tx
            val bot = pixels[i01 + c] * (1f - tx) + pixels[i11 + c] * tx
            out[c] = top * (1f - ty) + bot * ty
        }
    }

    fun accentRgb(): Int = linearToRgb(accent)

    fun accentSecondaryRgb(): Int = linearToRgb(accentSecondary)

    /** ARGB pixels (transparent pixels are 0) for the Pixel/HD mode raster. */
    fun raster(width: Int, height: Int, mode: CoverMode, angle: Float): IntArray {
        if (width <= 0 || height <= 0) return IntArray(0)
        val w = width * 0.5f
        val h = height * 0.5f
        val projection = if (mode == CoverMode.Spin3D) spinProjectionExtent() else 1f
        val scale = min(w, h) * 0.95f / projection
        val out = IntArray(width * height)
        val color = FloatArray(3)
        for (y in 0 until height) {
            val v = (h - y - 0.5f) / scale
            for (x in 0 until width) {
                val u = (x + 0.5f - w) / scale
                val cov = sampleModeInto(this, u, v, angle, mode, color)
                val alpha = round(cov * 255f).toInt().coerceIn(0, 255)
                out[y * width + x] = if (alpha == 0) {
                    0
                } else {
                    (alpha shl 24) or linearToRgb(color)
                }
            }
        }
        return out
    }

    companion object {
        /** Build a texture from ARGB pixels: center crop, bilinear downscale, sRGB→linear, etc. */
        fun fromArgb(pixels: IntArray, width: Int, height: Int, trackId: Long): CoverTexture {
            val side = max(min(width, height), 1)
            val cropX = (width - side) / 2
            val cropY = (height - side) / 2
            val raw = FloatArray(TEX_SIZE * TEX_SIZE * 3)
            val brightColors = ArrayList<FloatArray>()

            for (dy in 0 until TEX_SIZE) {
                val sy = ((dy + 0.5f) * side / TEX_SIZE - 0.5f)
                    .coerceIn(0f, (side - 1).toFloat())
                val y0 = sy.toInt()
                val y1 = min(y0 + 1, side - 1)
                val ty = sy - y0
                for (dx in 0 until TEX_SIZE) {
                    val sx = ((dx + 0.5f) * side / TEX_SIZE - 0.5f)
                        .coerceIn(0f, (side - 1).toFloat())
                    val x0 = sx.toInt()
                    val x1 = min(x0 + 1, side - 1)
                    val tx = sx - x0

                    val row0 = (cropY + y0) * width
                    val row1 = (cropY + y1) * width
                    val p00 = pixels[row0 + cropX + x0]
                    val p10 = pixels[row0 + cropX + x1]
                    val p01 = pixels[row1 + cropX + x0]
                    val p11 = pixels[row1 + cropX + x1]

                    val lin = FloatArray(3)
                    for (c in 0 until 3) {
                        val shift = 16 - c * 8
                        val c00 = (p00 ushr shift) and 0xFF
                        val c10 = (p10 ushr shift) and 0xFF
                        val c01 = (p01 ushr shift) and 0xFF
                        val c11 = (p11 ushr shift) and 0xFF
                        val top = c00 * (1f - tx) + c10 * tx
                        val bot = c01 * (1f - tx) + c11 * tx
                        val s = top * (1f - ty) + bot * ty
                        lin[c] = srgbToLinear(s / 255f)
                    }
                    val boosted = boostSaturation(lin, 1.22f)
                    val idx = (dy * TEX_SIZE + dx) * 3
                    raw[idx] = boosted[0]
                    raw[idx + 1] = boosted[1]
                    raw[idx + 2] = boosted[2]

                    val mx = max(boosted[0], max(boosted[1], boosted[2]))
                    val mn = min(boosted[0], min(boosted[1], boosted[2]))
                    val sat = if (mx > 0.05f) (mx - mn) / mx else 0f
                    if (mx > 0.18f && sat > 0.22f) {
                        brightColors.add(boosted)
                    }
                }
            }

            val sharpened = sharpenLinear(raw, TEX_SIZE, TEX_SIZE, 0.55f)
            val (accent, secondary) = extractAccents(brightColors, trackId)
            return CoverTexture(trackId, TEX_SIZE, sharpened, accent, secondary)
        }

        fun procedural(trackId: Long): CoverTexture {
            val hue1 = (posMod(trackId, 360L).toFloat()) / 360f
            val hue2 = (hue1 + 0.36f) % 1f
            val c1 = hsvToLinear(hue1, 0.78f, 0.85f)
            val c2 = hsvToLinear(hue2, 0.82f, 0.75f)
            val pixels = FloatArray(TEX_SIZE * TEX_SIZE * 3)
            val half = TEX_SIZE * 0.5f
            var idx = 0
            for (y in 0 until TEX_SIZE) {
                val ny = (y - half) / half
                for (x in 0 until TEX_SIZE) {
                    val nx = (x - half) / half
                    val r = sqrt(nx * nx + ny * ny)
                    val a = atan2(ny, nx)
                    val swirl = (sin(r * 7.5f - a * 2.0f) * 0.5f + 0.5f).pow(1.4f)
                    val ring = (cos(r * 14.0f) * 0.5f + 0.5f) * 0.35f
                    val t = (swirl * 0.75f + ring).coerceIn(0f, 1f)
                    val radial = (1.05f - r * 0.65f).coerceIn(0.15f, 1f)
                    pixels[idx++] = (c1[0] * (1f - t) + c2[0] * t) * radial
                    pixels[idx++] = (c1[1] * (1f - t) + c2[1] * t) * radial
                    pixels[idx++] = (c1[2] * (1f - t) + c2[2] * t) * radial
                }
            }
            return CoverTexture(trackId, TEX_SIZE, pixels, c1, c2)
        }
    }
}

internal fun posMod(a: Long, m: Long): Long = ((a % m) + m) % m

internal fun srgbToLinear(v: Int): Float {
    val x = v / 255f
    return if (x <= 0.04045f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)
}

private fun srgbToLinear(x: Float): Float =
    if (x <= 0.04045f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)

internal fun luma(c: FloatArray): Float = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2]

internal fun boostSaturation(c: FloatArray, factor: Float): FloatArray {
    val y = luma(c)
    return floatArrayOf(
        (y + (c[0] - y) * factor).coerceIn(0f, 1f),
        (y + (c[1] - y) * factor).coerceIn(0f, 1f),
        (y + (c[2] - y) * factor).coerceIn(0f, 1f),
    )
}

internal fun hsvToLinear(h: Float, s: Float, v: Float): FloatArray {
    val fract = h - floor(h)
    val h6 = ((fract % 1f + 1f) % 1f) * 6f
    val c = v * s
    val x = c * (1f - abs((h6 % 2f) - 1f))
    val m = v - c
    val r: Float
    val g: Float
    val b: Float
    when (h6.toInt().coerceIn(0, 5)) {
        0 -> { r = c; g = x; b = 0f }
        1 -> { r = x; g = c; b = 0f }
        2 -> { r = 0f; g = c; b = x }
        3 -> { r = 0f; g = x; b = c }
        4 -> { r = x; g = 0f; b = c }
        else -> { r = c; g = 0f; b = x }
    }
    return floatArrayOf((r + m).pow(2.2f), (g + m).pow(2.2f), (b + m).pow(2.2f))
}

private fun sharpenLinear(src: FloatArray, w: Int, h: Int, amount: Float): FloatArray {
    val out = src.copyOf()
    for (y in 1 until h - 1) {
        for (x in 1 until w - 1) {
            val ci = (y * w + x) * 3
            val li = (y * w + x - 1) * 3
            val ri = (y * w + x + 1) * 3
            val ui = ((y - 1) * w + x) * 3
            val di = ((y + 1) * w + x) * 3
            for (ch in 0 until 3) {
                val c = src[ci + ch]
                val avg = (src[li + ch] + src[ri + ch] + src[ui + ch] + src[di + ch]) * 0.25f
                out[ci + ch] = (c + (c - avg) * amount).coerceIn(0f, 1f)
            }
        }
    }
    return out
}

private fun extractAccents(colors: List<FloatArray>, seed: Long): Pair<FloatArray, FloatArray> {
    if (colors.isEmpty()) {
        val h = posMod(seed, 360L).toFloat() / 360f
        return Pair(
            hsvToLinear(h, 0.75f, 0.85f),
            hsvToLinear((h + 0.35f) % 1f, 0.75f, 0.8f),
        )
    }
    val avg = FloatArray(3)
    for (c in colors) {
        avg[0] += c[0]
        avg[1] += c[1]
        avg[2] += c[2]
    }
    val n = colors.size.toFloat()
    avg[0] /= n
    avg[1] /= n
    avg[2] /= n
    val c1 = boostSaturation(avg, 1.35f)

    var best = c1
    var bestD = -1f
    val step = max(colors.size / 64, 1)
    var i = 0
    while (i < colors.size) {
        val c = colors[i]
        val d = (c[0] - c1[0]).pow(2f) + (c[1] - c1[1]).pow(2f) + (c[2] - c1[2]).pow(2f)
        if (d > bestD) {
            bestD = d
            best = c
        }
        i += step
    }
    return Pair(c1, boostSaturation(best, 1.25f))
}
