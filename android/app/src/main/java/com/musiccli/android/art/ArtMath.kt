package com.musiccli.android.art

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class CoverMode {
    Disc,
    Spin3D,
    StaticGlow,
    Cassette;

    fun next(): CoverMode = entries[(ordinal + 1) % entries.size]
}

enum class GlyphPalette {
    Ascii,
    HalfBlock,
    Pixel;

    fun next(): GlyphPalette = entries[(ordinal + 1) % entries.size]
}

enum class VisualizerMode {
    Bars,
    Scope,
    Vectorscope,
    Ring,
    Off,
    Perimeter;

    fun next(): VisualizerMode = entries[(ordinal + 1) % entries.size]
}

class ShapeGlyph(val ch: Char, val w: FloatArray)

/** 6-region dictionary: [top-L, top-R, mid-L, mid-R, bot-L, bot-R]. */
val SHAPE_GLYPHS: List<ShapeGlyph> = listOf(
    ShapeGlyph('.', floatArrayOf(0.00f, 0.00f, 0.00f, 0.00f, 0.18f, 0.18f)),
    ShapeGlyph(',', floatArrayOf(0.00f, 0.00f, 0.00f, 0.00f, 0.12f, 0.30f)),
    ShapeGlyph('`', floatArrayOf(0.28f, 0.04f, 0.00f, 0.00f, 0.00f, 0.00f)),
    ShapeGlyph('\'', floatArrayOf(0.16f, 0.24f, 0.00f, 0.00f, 0.00f, 0.00f)),
    ShapeGlyph('"', floatArrayOf(0.34f, 0.34f, 0.00f, 0.00f, 0.00f, 0.00f)),
    ShapeGlyph('^', floatArrayOf(0.36f, 0.36f, 0.10f, 0.10f, 0.00f, 0.00f)),
    ShapeGlyph('_', floatArrayOf(0.00f, 0.00f, 0.00f, 0.00f, 0.48f, 0.48f)),
    ShapeGlyph('-', floatArrayOf(0.00f, 0.00f, 0.34f, 0.34f, 0.00f, 0.00f)),
    ShapeGlyph('~', floatArrayOf(0.08f, 0.08f, 0.36f, 0.36f, 0.04f, 0.04f)),
    ShapeGlyph(':', floatArrayOf(0.06f, 0.06f, 0.28f, 0.28f, 0.22f, 0.22f)),
    ShapeGlyph(';', floatArrayOf(0.04f, 0.04f, 0.26f, 0.26f, 0.24f, 0.36f)),
    ShapeGlyph('=', floatArrayOf(0.06f, 0.06f, 0.52f, 0.52f, 0.14f, 0.14f)),
    ShapeGlyph('/', floatArrayOf(0.05f, 0.58f, 0.28f, 0.34f, 0.58f, 0.05f)),
    ShapeGlyph('\\', floatArrayOf(0.58f, 0.05f, 0.34f, 0.28f, 0.05f, 0.58f)),
    ShapeGlyph('|', floatArrayOf(0.28f, 0.28f, 0.42f, 0.42f, 0.28f, 0.28f)),
    ShapeGlyph('!', floatArrayOf(0.34f, 0.34f, 0.36f, 0.36f, 0.24f, 0.24f)),
    ShapeGlyph('(', floatArrayOf(0.12f, 0.42f, 0.46f, 0.10f, 0.12f, 0.42f)),
    ShapeGlyph(')', floatArrayOf(0.42f, 0.12f, 0.10f, 0.46f, 0.42f, 0.12f)),
    ShapeGlyph('[', floatArrayOf(0.58f, 0.22f, 0.56f, 0.06f, 0.58f, 0.22f)),
    ShapeGlyph(']', floatArrayOf(0.22f, 0.58f, 0.06f, 0.56f, 0.22f, 0.58f)),
    ShapeGlyph('<', floatArrayOf(0.08f, 0.46f, 0.52f, 0.12f, 0.08f, 0.46f)),
    ShapeGlyph('>', floatArrayOf(0.46f, 0.08f, 0.12f, 0.52f, 0.46f, 0.08f)),
    ShapeGlyph('r', floatArrayOf(0.06f, 0.08f, 0.58f, 0.42f, 0.48f, 0.06f)),
    ShapeGlyph('7', floatArrayOf(0.64f, 0.68f, 0.14f, 0.52f, 0.36f, 0.14f)),
    ShapeGlyph('L', floatArrayOf(0.56f, 0.04f, 0.56f, 0.06f, 0.68f, 0.58f)),
    ShapeGlyph('J', floatArrayOf(0.06f, 0.56f, 0.08f, 0.56f, 0.54f, 0.64f)),
    ShapeGlyph('T', floatArrayOf(0.68f, 0.68f, 0.32f, 0.32f, 0.28f, 0.28f)),
    ShapeGlyph('Y', floatArrayOf(0.62f, 0.62f, 0.44f, 0.44f, 0.26f, 0.26f)),
    ShapeGlyph('v', floatArrayOf(0.06f, 0.06f, 0.54f, 0.54f, 0.38f, 0.38f)),
    ShapeGlyph('n', floatArrayOf(0.06f, 0.06f, 0.62f, 0.62f, 0.52f, 0.52f)),
    ShapeGlyph('u', floatArrayOf(0.04f, 0.04f, 0.52f, 0.52f, 0.64f, 0.64f)),
    ShapeGlyph('c', floatArrayOf(0.06f, 0.06f, 0.62f, 0.34f, 0.58f, 0.38f)),
    ShapeGlyph('o', floatArrayOf(0.08f, 0.08f, 0.62f, 0.62f, 0.60f, 0.60f)),
    ShapeGlyph('d', floatArrayOf(0.08f, 0.62f, 0.58f, 0.68f, 0.62f, 0.68f)),
    ShapeGlyph('b', floatArrayOf(0.62f, 0.08f, 0.68f, 0.58f, 0.68f, 0.62f)),
    ShapeGlyph('p', floatArrayOf(0.10f, 0.08f, 0.68f, 0.58f, 0.66f, 0.24f)),
    ShapeGlyph('q', floatArrayOf(0.08f, 0.10f, 0.58f, 0.68f, 0.24f, 0.66f)),
    ShapeGlyph('P', floatArrayOf(0.76f, 0.64f, 0.74f, 0.54f, 0.58f, 0.08f)),
    ShapeGlyph('F', floatArrayOf(0.76f, 0.68f, 0.72f, 0.48f, 0.56f, 0.06f)),
    ShapeGlyph('+', floatArrayOf(0.16f, 0.16f, 0.62f, 0.62f, 0.20f, 0.20f)),
    ShapeGlyph('*', floatArrayOf(0.56f, 0.56f, 0.58f, 0.58f, 0.14f, 0.14f)),
    ShapeGlyph('X', floatArrayOf(0.68f, 0.68f, 0.66f, 0.66f, 0.68f, 0.68f)),
    ShapeGlyph('H', floatArrayOf(0.70f, 0.70f, 0.80f, 0.80f, 0.70f, 0.70f)),
    ShapeGlyph('%', floatArrayOf(0.78f, 0.42f, 0.56f, 0.56f, 0.42f, 0.78f)),
    ShapeGlyph('#', floatArrayOf(0.80f, 0.80f, 0.88f, 0.88f, 0.80f, 0.80f)),
    ShapeGlyph('M', floatArrayOf(0.88f, 0.88f, 0.86f, 0.86f, 0.74f, 0.74f)),
    ShapeGlyph('W', floatArrayOf(0.74f, 0.74f, 0.86f, 0.86f, 0.88f, 0.88f)),
    ShapeGlyph('@', floatArrayOf(0.92f, 0.92f, 0.98f, 0.98f, 0.92f, 0.92f)),
)

fun matchShapeGlyph(v: FloatArray): Char {
    var bestCh = '.'
    var bestDist = Float.POSITIVE_INFINITY
    for (g in SHAPE_GLYPHS) {
        val d0 = v[0] - g.w[0]
        val d1 = v[1] - g.w[1]
        val d2 = v[2] - g.w[2]
        val d3 = v[3] - g.w[3]
        val d4 = v[4] - g.w[4]
        val d5 = v[5] - g.w[5]
        val dist = d0 * d0 + d1 * d1 + d2 * d2 + d3 * d3 + d4 * d4 + d5 * d5
        if (dist < bestDist) {
            bestDist = dist
            bestCh = g.ch
        }
    }
    return bestCh
}

const val SPIN_CAMERA_Z = 3.35f
const val SPIN_HALF_FACE = 0.94f
const val SPIN_HALF_DEPTH = 0.065f
private const val SPIN_EPS = 0.004f
internal const val ASPECT = 0.5f

fun spinProjectionExtent(): Float {
    val radius = hypot(SPIN_HALF_FACE, SPIN_HALF_DEPTH)
    return radius * SPIN_CAMERA_Z / (SPIN_CAMERA_Z - radius)
}

fun sampleMode(
    tex: CoverTexture,
    x: Float,
    y: Float,
    angle: Float,
    mode: CoverMode,
): Pair<FloatArray, Float> {
    val out = FloatArray(3)
    val cov = sampleModeInto(tex, x, y, angle, mode, out)
    return Pair(out, cov)
}

internal fun sampleModeInto(
    tex: CoverTexture,
    x: Float,
    y: Float,
    angle: Float,
    mode: CoverMode,
    out: FloatArray,
): Float = when (mode) {
    CoverMode.Disc -> sampleDiscInto(tex, x, y, angle, out)
    CoverMode.Spin3D -> sampleSpin3dInto(tex, x, y, angle, out)
    CoverMode.StaticGlow, CoverMode.Cassette -> sampleStaticInto(tex, x, y, out)
}

private fun sampleDiscInto(tex: CoverTexture, x: Float, y: Float, angle: Float, out: FloatArray): Float {
    out[0] = 0f
    out[1] = 0f
    out[2] = 0f
    val r2 = x * x + y * y
    if (r2 > 1f) return 0f
    val r = sqrt(r2)
    if (r < 0.14f) return 0f
    if (r < 0.19f) {
        out[0] = 0.28f
        out[1] = 0.30f
        out[2] = 0.34f
        return 0.9f
    }
    if (r > 0.96f) {
        val rim = ((1f - r) / 0.04f).coerceIn(0f, 1f)
        out[0] = 0.25f * rim
        out[1] = 0.28f * rim
        out[2] = 0.33f * rim
        return rim
    }
    val ca = cos(-angle)
    val sa = sin(-angle)
    val rx = x * ca - y * sa
    val ry = x * sa + y * ca
    val u = rx * 0.5f + 0.5f
    val v = 0.5f - ry * 0.5f
    tex.sampleUvInto(u, v, out)
    val groove = 0.92f + 0.08f * sin(r * 38f)
    val lightAngle = atan2(y, x) - 0.65f
    val spec = abs(cos(lightAngle)).pow(8f) * 0.18f * (1f - abs(r - 0.55f))
    for (c in 0 until 3) {
        out[c] = (out[c] * groove + spec).coerceIn(0f, 1f)
    }
    return 1f
}

private inline fun slab(
    origin: Float,
    dir: Float,
    mn: Float,
    mx: Float,
    emit: (Float, Float) -> Unit,
) {
    if (abs(dir) < 1e-6f) {
        if (origin >= mn && origin <= mx) {
            emit(Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY)
        } else {
            emit(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        }
    } else {
        val inv = 1f / dir
        val t0 = (mn - origin) * inv
        val t1 = (mx - origin) * inv
        if (t0 < t1) emit(t0, t1) else emit(t1, t0)
    }
}

private fun sampleSpin3dInto(tex: CoverTexture, x: Float, y: Float, angle: Float, out: FloatArray): Float {
    val camZ = SPIN_CAMERA_Z
    val halfXy = SPIN_HALF_FACE
    val halfZ = SPIN_HALF_DEPTH

    val invLen = 1f / sqrt(x * x + y * y + camZ * camZ)
    val dx = x * invLen
    val dy = y * invLen
    val dz = -camZ * invLen

    val c = cos(-angle)
    val s = sin(-angle)
    val ox = camZ * s
    val oy = 0f
    val oz = camZ * c

    val rdx = dx * c + dz * s
    val rdy = dy
    val rdz = -dx * s + dz * c

    var tx0 = 0f
    var tx1 = 0f
    var ty0 = 0f
    var ty1 = 0f
    var tz0 = 0f
    var tz1 = 0f
    slab(ox, rdx, -halfXy, halfXy) { a, b -> tx0 = a; tx1 = b }
    slab(oy, rdy, -halfXy, halfXy) { a, b -> ty0 = a; ty1 = b }
    slab(oz, rdz, -halfZ, halfZ) { a, b -> tz0 = a; tz1 = b }

    val tEnter = max(tx0, max(ty0, tz0))
    val tExit = min(tx1, min(ty1, tz1))
    if (tEnter > tExit || tExit < 0f) {
        out[0] = 0f
        out[1] = 0f
        out[2] = 0f
        return 0f
    }
    val t = max(tEnter, 0f)
    val hx = ox + rdx * t
    val hy = oy + rdy * t
    val hz = oz + rdz * t

    if (abs(hz - halfZ) < SPIN_EPS) {
        val u = (hx / halfXy) * 0.5f + 0.5f
        val v = 0.5f - (hy / halfXy) * 0.5f
        tex.sampleUvInto(u, v, out)
        val light = 0.35f + 0.72f * abs(cos(angle))
        for (i in 0 until 3) out[i] = min(out[i] * light, 1f)
        return 1f
    }
    if (abs(hz + halfZ) < SPIN_EPS) {
        val u = 0.5f - (hx / halfXy) * 0.5f
        val v = 0.5f - (hy / halfXy) * 0.5f
        tex.sampleUvInto(u, v, out)
        val light = 0.28f + 0.58f * abs(cos(angle))
        for (i in 0 until 3) out[i] = min(out[i] * light * 0.85f, 1f)
        return 1f
    }
    val a = tex.accent
    for (i in 0 until 3) out[i] = min(a[i] * 0.85f + 0.25f, 1f)
    return 1f
}

private fun sampleStaticInto(tex: CoverTexture, x: Float, y: Float, out: FloatArray): Float {
    if (abs(x) > 0.96f || abs(y) > 0.96f) {
        out[0] = 0f
        out[1] = 0f
        out[2] = 0f
        return 0f
    }
    val u = (x / 0.96f) * 0.5f + 0.5f
    val v = 0.5f - (y / 0.96f) * 0.5f
    tex.sampleUvInto(u, v, out)
    return 1f
}

private val SUB_OFFSETS_X = floatArrayOf(-0.25f, 0.25f, -0.25f, 0.25f, -0.25f, 0.25f)
private val SUB_OFFSETS_Y = floatArrayOf(0.33f, 0.33f, 0.00f, 0.00f, -0.33f, -0.33f)

private fun lumaLin(c: FloatArray): Float = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2]

/** 6-region shape-matching pure ASCII renderer. Margin is 0.95 or 0.64 with orbit bands. */
fun renderShapeAscii(
    tex: CoverTexture,
    frame: AsciiFrame,
    mode: CoverMode,
    angle: Float,
    margin: Float = 0.95f,
) {
    val width = frame.width
    val height = frame.height
    if (width <= 0 || height <= 0) return
    val cx = width * 0.5f
    val cy = height * 0.5f
    val projection = if (mode == CoverMode.Spin3D) spinProjectionExtent() else 1f
    val scale = min(height * 0.5f, width * 0.5f * ASPECT) * margin / projection
    val stepX = ASPECT / scale
    val stepY = 1f / scale
    val sampleCol = FloatArray(3)
    val weightedCol = FloatArray(3)
    val subLuma = FloatArray(6)
    val shaped = FloatArray(6)
    val fgLin = FloatArray(3)

    for (row in 0 until height) {
        for (col in 0 until width) {
            val bx = (col + 0.5f - cx) * stepX
            val by = (cy - (row + 0.5f)) * stepY
            weightedCol.fill(0f)
            subLuma.fill(0f)
            var totalW = 0f
            var maxSub = 0f
            var covSum = 0f

            for (k in 0 until 6) {
                val sx = bx + SUB_OFFSETS_X[k] * stepX
                val sy = by + SUB_OFFSETS_Y[k] * stepY
                val cov = sampleModeInto(tex, sx, sy, angle, mode, sampleCol)
                covSum += cov
                if (cov > 0.01f) {
                    val y = (lumaLin(sampleCol).pow(0.54f) * cov).coerceIn(0f, 1f)
                    subLuma[k] = y
                    if (y > maxSub) maxSub = y
                    val cw = (y + 0.12f) * cov
                    weightedCol[0] += sampleCol[0] * cw
                    weightedCol[1] += sampleCol[1] * cw
                    weightedCol[2] += sampleCol[2] * cw
                    totalW += cw
                }
            }

            if (covSum < 0.35f || maxSub < 0.03f) continue

            if (maxSub > 0.08f) {
                val invMax = 1f / maxSub
                for (k in 0 until 6) {
                    val rel = subLuma[k] * invMax
                    shaped[k] = (rel.pow(1.55f) * maxSub).coerceIn(0f, 1f)
                }
            } else {
                subLuma.copyInto(shaped)
            }
            val ch = matchShapeGlyph(shaped)

            val invW = 1f / max(totalW, 1e-5f)
            for (i in 0 until 3) {
                fgLin[i] = min(weightedCol[i] * invW * 1.28f, 1f)
            }
            frame.cells[row * width + col] = AsciiCell(ch, linearToRgb(fgLin), null)
        }
    }
}

/** Half-block `▀` renderer; top half in fg, bottom half in bg. */
fun renderHalfBlock(
    tex: CoverTexture,
    frame: AsciiFrame,
    mode: CoverMode,
    angle: Float,
    margin: Float = 0.95f,
) {
    val width = frame.width
    val height = frame.height
    if (width <= 0 || height <= 0) return
    val cx = width * 0.5f
    val cy = height * 0.5f
    val projection = if (mode == CoverMode.Spin3D) spinProjectionExtent() else 1f
    val scale = min(height * 0.5f, width * 0.5f * ASPECT) * margin / projection
    val stepX = ASPECT / scale
    val stepY = 1f / scale
    val cTop = FloatArray(3)
    val cBot = FloatArray(3)

    for (row in 0 until height) {
        for (col in 0 until width) {
            val x = (col + 0.5f - cx) * stepX
            val yTop = (cy - (row + 0.25f)) * stepY
            val yBot = (cy - (row + 0.75f)) * stepY
            val covTop = sampleModeInto(tex, x, yTop, angle, mode, cTop)
            val covBot = sampleModeInto(tex, x, yBot, angle, mode, cBot)
            if (covTop <= 0.04f && covBot <= 0.04f) continue
            val fg = if (covTop > 0.04f) linearToRgb(cTop) else 0
            val bg = if (covBot > 0.04f) linearToRgb(cBot) else null
            frame.cells[row * width + col] = AsciiCell('▀', fg, bg)
        }
    }
}
