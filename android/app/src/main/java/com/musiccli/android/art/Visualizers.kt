package com.musiccli.android.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

private const val VISIBLE = 0.1f
private const val GRID = 0.22f
private const val TAU_F = (PI * 2.0).toFloat()

val TOWER_BLOCKS: CharArray = charArrayOf(' ', '▁', '▂', '▃', '▄', '▅', '▆', '▇', '█')

fun lerpRgb(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    val ar = (a shr 16) and 0xFF
    val ag = (a shr 8) and 0xFF
    val ab = a and 0xFF
    val br = (b shr 16) and 0xFF
    val bg = (b shr 8) and 0xFF
    val bb = b and 0xFF
    val r = (ar * (1f - k) + br * k).roundToInt().coerceIn(0, 255)
    val g = (ag * (1f - k) + bg * k).roundToInt().coerceIn(0, 255)
    val bl = (ab * (1f - k) + bb * k).roundToInt().coerceIn(0, 255)
    return rgb(r, g, bl)
}

fun drawTowers(frame: AsciiFrame, analysis: FftSnapshot, accent1: Int, accent2: Int) {
    val w = frame.width
    val h = frame.height
    if (w == 0 || h == 0) return

    val barW: Int
    val gap: Int
    when {
        w >= NUM_BANDS * 4 -> { barW = 3; gap = 1 }
        w >= NUM_BANDS * 3 -> { barW = 2; gap = 1 }
        w >= NUM_BANDS * 2 -> { barW = 1; gap = 1 }
        else -> { barW = 1; gap = 0 }
    }
    val stride = barW + gap
    val count = (w / stride).coerceIn(1, NUM_BANDS)
    val usedW = count * stride - gap
    val startX = (w - usedW) / 2

    for (i in 0 until count) {
        val from = i * NUM_BANDS / count
        val to = (i + 1) * NUM_BANDS / count
        var level = 0f
        var peak = 0f
        for (b in from until to) {
            val lv = analysis.bands.getOrElse(b) { 0f }
            if (lv > level) level = lv
            val pk = analysis.peaks.getOrElse(b) { 0f }
            if (pk > peak) peak = pk
        }
        level = level.coerceAtMost(1f)
        peak = peak.coerceAtMost(1f)

        val x0 = startX + i * stride
        val totalEighths = (level * (h * 8).toFloat()).roundToInt()
        val peakRowFromBottom = min(floor(peak * h).toInt(), h - 1)
        val base = lerpRgb(accent1, accent2, i / count.toFloat())

        for (r in 0 until h) {
            val fromBottom = h - 1 - r
            val rowEighths = (totalEighths - fromBottom * 8).coerceIn(0, 8)
            if (rowEighths > 0) {
                val tY = fromBottom / h.toFloat()
                val bright = 0.45f + 0.65f * tY
                val br = (((base shr 16) and 0xFF) * bright + 35f * tY).coerceIn(0f, 255f).toInt()
                val bg = (((base shr 8) and 0xFF) * bright + 35f * tY).coerceIn(0f, 255f).toInt()
                val bb = ((base and 0xFF) * bright + 35f * tY).coerceIn(0f, 255f).toInt()
                val fg = rgb(br, bg, bb)
                val ch = TOWER_BLOCKS[rowEighths]
                for (dx in 0 until barW) {
                    putPreserve(frame, x0 + dx, r, ch, fg)
                }
            } else if (peak > 0.05f && fromBottom == peakRowFromBottom) {
                for (dx in 0 until barW) {
                    putPreserve(frame, x0 + dx, r, '▔', rgb(235, 242, 255))
                }
            }
        }
    }
}

fun drawPerimeter(
    frame: AsciiFrame,
    coverX: Int,
    coverY: Int,
    coverW: Int,
    coverH: Int,
    depth: Int,
    analysis: FftSnapshot,
    accent1: Int,
    accent2: Int,
) {
    val bandsPerSide = NUM_BANDS / 4
    for (index in 0 until NUM_BANDS) {
        val side = index / bandsPerSide
        val band = index % bandsPerSide
        val slot = if (side >= 2) bandsPerSide - 1 - band else band
        val horizontal = side % 2 == 0
        val span = if (horizontal) coverW else coverH
        val maxThickness = if (horizontal) 4 else 2
        val thickness = (span / bandsPerSide - 1).coerceIn(1, maxThickness)
        fun boundary(b: Int): Int = b * span / bandsPerSide
        val start = boundary(slot)
        val nextStart = boundary(slot + 1)
        val offset = start + (nextStart - start - thickness) / 2
        val x = coverX + offset
        val y = coverY + offset

        val originX: Int
        val originY: Int
        val normX: Int
        val normY: Int
        val bandDepth: Int
        when (side) {
            0 -> { originX = x; originY = coverY; normX = 0; normY = -1; bandDepth = depth }
            1 -> { originX = coverX + coverW - 1; originY = y; normX = 1; normY = 0; bandDepth = depth * 2 }
            2 -> { originX = x; originY = coverY + coverH - 1; normX = 0; normY = 1; bandDepth = depth }
            else -> { originX = coverX; originY = y; normX = -1; normY = 0; bandDepth = depth * 2 }
        }

        val level = analysis.bands.getOrElse(index) { 0f }
        if (level <= 0.01f || level.isNaN()) continue
        val boosted = ((min(level, 1f) - 0.01f) / 0.99f).pow(0.75f)
        val eighths = max((boosted * (bandDepth * 8).toFloat()).roundToInt(), 1)
        val length = (eighths + 7) / 8
        for (step in 0 until length) {
            val fill = min(eighths - step * 8, 8)
            val glyph = when {
                fill == 8 -> '█'
                normX == 0 && normY == -1 -> "▁▂▃▄▅▆▇"[fill - 1]
                normX == 1 && normY == 0 -> "▏▎▍▌▋▊▉"[fill - 1]
                normX == 0 && normY == 1 -> '▀'
                else -> '▐'
            }
            val progress = if (length == 1) fill / 8f else step / (length - 1).toFloat()
            var color = lerpRgb(accent1, accent2, progress)
            if (fill < 4 && ((normX == 0 && normY == 1) || (normX == -1 && normY == 0))) {
                color = lerpRgb(0x000000, color, fill / 4f)
            }
            val distance = step + 1
            val px = originX + normX * distance
            val py = originY + normY * distance
            for (offset2 in 0 until thickness) {
                val cellX = if (normX == 0) px + offset2 else px
                val cellY = if (normX == 0) py else py + offset2
                putPreserve(frame, cellX, cellY, glyph, color)
            }
        }
    }
}

class DotGlow(val width: Int, val height: Int) {
    val dotWidth: Int = width * 2
    val dotHeight: Int = height * 4
    private val level = FloatArray(dotWidth * dotHeight)
    private var key: String? = null
    private var lastTimeNs: Long? = null

    fun clear() {
        level.fill(0f)
        key = null
        lastTimeNs = null
    }

    fun advance(dtSeconds: Float, persistence: Float) {
        if (dtSeconds <= 0f || persistence <= 0f) return
        val fade = exp(-dtSeconds / persistence)
        for (i in level.indices) level[i] *= fade
    }

    fun advance(nowNanos: Long, persistence: Float) {
        val last = lastTimeNs
        if (last != null && persistence > 0f) {
            val elapsed = ((nowNanos - last) / 1e9f).coerceIn(0f, 0.5f)
            if (elapsed > 0f) {
                val fade = exp(-elapsed / persistence)
                for (i in level.indices) level[i] *= fade
            }
        }
        lastTimeNs = nowNanos
    }

    internal fun begin(kind: String, persistence: Float) {
        if (key != kind) {
            key = kind
            level.fill(0f)
            lastTimeNs = null
        }
        advance(System.nanoTime(), persistence)
    }

    fun plot(x: Int, y: Int, value: Float) {
        if (x < 0 || y < 0 || x >= dotWidth || y >= dotHeight) return
        val idx = y * dotWidth + x
        if (value > level[idx]) level[idx] = value
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, value: Float) {
        val steps = max(abs(x1 - x0), abs(y1 - y0)).let { ceil(it).coerceAtLeast(1f).toInt() }
        for (step in 0..steps) {
            val t = step / steps.toFloat()
            plot(
                (x0 + (x1 - x0) * t).roundToInt(),
                (y0 + (y1 - y0) * t).roundToInt(),
                value,
            )
        }
    }

    fun blit(frame: AsciiFrame) = blit(frame) { _, _ -> 0xFFFFFF }

    fun blit(frame: AsciiFrame, color: (Float, Float) -> Int) {
        val bits = arrayOf(
            intArrayOf(0x01, 0x02, 0x04, 0x40),
            intArrayOf(0x08, 0x10, 0x20, 0x80),
        )
        val rows = min(height, frame.height)
        val cols = min(width, frame.width)
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                var mask = 0
                var bright = 0f
                for (dx in 0..1) {
                    for (dy in 0..3) {
                        val lv = level[(row * 4 + dy) * dotWidth + col * 2 + dx]
                        if (lv >= VISIBLE) {
                            mask = mask or bits[dx][dy]
                            if (lv > bright) bright = lv
                        }
                    }
                }
                if (mask == 0) continue
                val base = color((col + 0.5f) / width, (row + 0.5f) / height)
                val fg = phosphor(base, bright)
                val existingBg = frame.get(col, row).bg
                frame.set(col, row, AsciiCell((0x2800 + mask).toChar(), fg, existingBg))
            }
        }
    }
}

fun phosphor(base: Int, level: Float): Int {
    val r = (base shr 16) and 0xFF
    val g = (base shr 8) and 0xFF
    val b = base and 0xFF
    val mx = max(1, max(r, max(g, b)))
    val lifted = if (mx < 170) {
        val k = 170f / mx
        rgb(
            min(r * k, 255f).toInt(),
            min(g * k, 255f).toInt(),
            min(b * k, 255f).toInt(),
        )
    } else {
        base
    }
    return if (level > 0.85f) {
        lerpRgb(lifted, 0xF5F8FF, (level - 0.85f) / 0.15f * 0.45f)
    } else {
        lerpRgb(0x101218, lifted, (level / 0.85f).pow(0.7f))
    }
}

fun drawScope(frame: AsciiFrame, glow: DotGlow, analysis: FftSnapshot, accent1: Int, accent2: Int) {
    if (frame.width < 2 || frame.height < 1) return
    glow.begin("scope", 0.09f)
    val w = glow.dotWidth.toFloat()
    val h = glow.dotHeight.toFloat()
    val mid = (h - 1f) * 0.5f
    val amp = mid
    var gx = 0
    while (gx < glow.dotWidth) {
        glow.plot(gx, mid.roundToInt(), GRID)
        gx += 6
    }
    val points = analysis.scope
    val last = points.size - 1
    if (last > 0) {
        fun px(i: Int): Float = i * (w - 1f) / last
        fun py(i: Int): Float = mid - points[i] * amp
        for (i in 0 until last) {
            glow.line(px(i), py(i), px(i + 1), py(i + 1), 1f)
        }
    }
    glow.blit(frame) { x, _ -> lerpRgb(accent1, accent2, x) }
}

fun drawVectorscope(frame: AsciiFrame, glow: DotGlow, analysis: FftSnapshot, accent1: Int, accent2: Int) {
    if (frame.width < 2 || frame.height < 1) return
    glow.begin("vector", 0.16f)
    val w = glow.dotWidth.toFloat()
    val h = glow.dotHeight.toFloat()
    val cx = (w - 1f) * 0.5f
    val cy = (h - 1f) * 0.5f
    val ry = (h - 1f) * 0.5f
    val rx = min(ry * 2f, (w - 1f) * 0.5f)
    val ryI = ry.toInt()
    var step = 0
    while (step <= ryI * 2) {
        glow.plot(cx.roundToInt(), step, GRID)
        step += 4
    }
    val rxI = rx.toInt()
    step = 0
    while (step <= rxI * 2) {
        glow.plot((cx - rx).roundToInt() + step, cy.roundToInt(), GRID)
        step += 6
    }
    val invSqrt2 = 0.70710678f
    fun atX(i: Int): Float {
        val l = analysis.xyX.getOrElse(i) { 0f }
        val r = analysis.xyY.getOrElse(i) { 0f }
        val side = (r - l) * invSqrt2
        return cx + side * 0.75f * rx
    }
    fun atY(i: Int): Float {
        val l = analysis.xyX.getOrElse(i) { 0f }
        val r = analysis.xyY.getOrElse(i) { 0f }
        val mid = (l + r) * invSqrt2
        return cy - mid * 0.75f * ry
    }
    val n = min(analysis.xyX.size, analysis.xyY.size)
    for (i in 0 until n - 1) {
        glow.line(atX(i), atY(i), atX(i + 1), atY(i + 1), 1f)
    }
    glow.blit(frame) { x, y ->
        val dx = (x - 0.5f) * 2f
        val dy = (y - 0.5f) * 2f
        lerpRgb(accent1, accent2, hypot(dx, dy).coerceAtMost(1f))
    }
}

fun drawRing(
    frame: AsciiFrame,
    glow: DotGlow,
    coverX: Int,
    coverY: Int,
    coverW: Int,
    coverH: Int,
    round: Boolean,
    analysis: FftSnapshot,
    accent1: Int,
    accent2: Int,
) {
    if (frame.width < 4 || frame.height < 2) return
    glow.begin(if (round) "ring-round" else "ring-square", 0.11f)
    val w = glow.dotWidth.toFloat()
    val h = glow.dotHeight.toFloat()
    val cx = coverX * 2f + coverW
    val cy = coverY * 4f + coverH * 2f
    val baseRx = min(coverW * 1.08f, w * 0.45f)
    val baseRy = min(coverH * 2.16f, h * 0.45f)
    val bassPush = 1f + analysis.bass * 0.14f
    val n = analysis.scope.size
    val total = n * 2
    if (total <= 0) return

    fun ptX(i: Int): Float {
        val theta = (i / total.toFloat()) * TAU_F - (PI / 2.0).toFloat()
        val waveIdx = if (i < n) i else total - 1 - i
        val disp = 1f + analysis.scope[waveIdx] * 0.22f
        val c = cos(theta)
        val s = sin(theta)
        val dx = if (round) c else {
            val m = max(max(abs(c), abs(s)), 0.001f)
            c * 0.3f + (c / m) * 0.7f
        }
        return cx + dx * baseRx * bassPush * disp
    }
    fun ptY(i: Int): Float {
        val theta = (i / total.toFloat()) * TAU_F - (PI / 2.0).toFloat()
        val waveIdx = if (i < n) i else total - 1 - i
        val disp = 1f + analysis.scope[waveIdx] * 0.22f
        val c = cos(theta)
        val s = sin(theta)
        val dy = if (round) s else {
            val m = max(max(abs(c), abs(s)), 0.001f)
            s * 0.3f + (s / m) * 0.7f
        }
        return cy + dy * baseRy * bassPush * disp
    }
    for (i in 0 until total) {
        val j = (i + 1) % total
        glow.line(ptX(i), ptY(i), ptX(j), ptY(j), 1f)
    }
    glow.blit(frame) { x, y ->
        val angle = atan2(y - 0.5f, x - 0.5f) / TAU_F + 0.5f
        lerpRgb(accent1, accent2, angle.coerceIn(0f, 1f))
    }
}

fun drawCassette(
    frame: AsciiFrame,
    accent1: Int,
    accent2: Int,
    title: String,
    artist: String,
    bass: Float,
    angle: Float,
) {
    val areaW = frame.width
    val areaH = frame.height
    if (areaW < 18 || areaH < 7) return
    val w = min(areaW, 44)
    val h = min(areaH, 13).coerceIn(7, 13)
    val x0 = (areaW - w) / 2
    val y0 = (areaH - h) / 2

    val a1r = (accent1 shr 16) and 0xFF
    val a1g = (accent1 shr 8) and 0xFF
    val a1b = accent1 and 0xFF
    val a2r = (accent2 shr 16) and 0xFF
    val a2g = (accent2 shr 8) and 0xFF
    val a2b = accent2 and 0xFF
    val shellFg = rgb(max(a1r, 90), max(a1g, 90), max(a1b, 90))
    val labelFg = rgb(245, 240, 224)
    val labelBg = rgb(
        min(255, a1r / 4 + 28),
        min(255, a1g / 4 + 26),
        min(255, a1b / 4 + 32),
    )
    val accent2Fg = rgb(max(a2r, 100), max(a2g, 100), max(a2b, 100))
    val innerBg = rgb(18, 20, 26)
    val screwFg = rgb(110, 118, 132)
    val tapeFg = rgb(160, 140, 110)
    val vuOff = rgb(60, 68, 82)

    // Shell border
    putExplicit(frame, x0, y0, '╭', shellFg, null)
    putExplicit(frame, x0 + w - 1, y0, '╮', shellFg, null)
    putExplicit(frame, x0, y0 + h - 1, '╰', shellFg, null)
    putExplicit(frame, x0 + w - 1, y0 + h - 1, '╯', shellFg, null)
    for (x in (x0 + 1) until (x0 + w - 1)) {
        putExplicit(frame, x, y0, '─', shellFg, null)
        putExplicit(frame, x, y0 + h - 1, '─', shellFg, null)
    }
    for (y in (y0 + 1) until (y0 + h - 1)) {
        putExplicit(frame, x0, y, '│', shellFg, null)
        putExplicit(frame, x0 + w - 1, y, '│', shellFg, null)
        for (x in (x0 + 1) until (x0 + w - 1)) {
            putExplicit(frame, x, y, ' ', 0, innerBg)
        }
    }

    // Corner screws
    putPreserve(frame, x0 + 1, y0 + 1, '•', screwFg)
    putPreserve(frame, x0 + w - 2, y0 + 1, '•', screwFg)
    putPreserve(frame, x0 + 1, y0 + h - 2, '•', screwFg)
    putPreserve(frame, x0 + w - 2, y0 + h - 2, '•', screwFg)

    // Label strip
    val innerW = max(w - 4, 0)
    val labelY = y0 + 1
    val labelText = when {
        title.isEmpty() -> "MUSIC-CLI HI-RES C-90"
        artist.isEmpty() -> title
        else -> "$artist — $title"
    }
    val fitted = fitCells(labelText, max(innerW - 2, 0))
    for (x in (x0 + 2) until (x0 + w - 2)) {
        putExplicit(frame, x, labelY, ' ', labelFg, labelBg)
    }
    for ((i, ch) in fitted.withIndex()) {
        putExplicit(frame, x0 + 3 + i, labelY, ch, labelFg, labelBg)
    }

    // Tape window and reels
    val winY = y0 + h / 2
    val phase = (((angle * 2.4f) % 4f + 4f) % 4f).toInt().coerceIn(0, 3)
    val spokes = charArrayOf('┼', '✕', '┼', '✕')
    val wheel = charArrayOf('◐', '◓', '◑', '◒')
    val leftX = x0 + w / 3
    val rightX = x0 + (w * 2) / 3
    for (x in (leftX + 2) until (rightX - 1)) {
        putPreserve(frame, x, winY, '═', tapeFg)
    }
    val leftReel = "(${wheel[phase]}${spokes[phase]})"
    val rightReel = "(${wheel[(phase + 2) % 4]}${spokes[(phase + 1) % 4]})"
    for ((i, ch) in leftReel.withIndex()) {
        putPreserve(frame, leftX - 1 + i, winY, ch, accent2Fg)
    }
    for ((i, ch) in rightReel.withIndex()) {
        putPreserve(frame, rightX - 1 + i, winY, ch, accent2Fg)
    }

    // VU meter
    val vuY = y0 + h - 2
    val meterW = innerW - 6
    if (meterW >= 4) {
        val lit = (bass.coerceIn(0f, 1f) * meterW).roundToInt().coerceIn(0, meterW)
        val mx = x0 + (w - meterW) / 2
        for (i in 0 until meterW) {
            if (i < lit) {
                putPreserve(frame, mx + i, vuY, '▪', accent2Fg)
            } else {
                putPreserve(frame, mx + i, vuY, '·', vuOff)
            }
        }
    }
}

private fun putExplicit(frame: AsciiFrame, x: Int, y: Int, ch: Char, fg: Int, bg: Int?) {
    if (frame.inBounds(x, y)) frame.set(x, y, AsciiCell(ch, fg, bg))
}

private fun putPreserve(frame: AsciiFrame, x: Int, y: Int, ch: Char, fg: Int) {
    if (!frame.inBounds(x, y)) return
    val bg = frame.get(x, y).bg
    frame.set(x, y, AsciiCell(ch, fg, bg))
}

private fun fitCells(s: String, width: Int): String {
    if (width <= 0) return ""
    val out = StringBuilder()
    var used = 0
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        val chars = Character.charCount(cp)
        val cw = cellWidth(cp)
        if (used + cw > width) break
        out.appendCodePoint(cp)
        used += cw
        i += chars
    }
    return out.toString()
}

private fun cellWidth(cp: Int): Int = when {
    cp == 0x200D || cp in 0x0300..0x036F || cp in 0xFE00..0xFE0F -> 0
    cp in 0x1100..0x115F || cp in 0x2E80..0xA4CF || cp in 0xAC00..0xD7A3 ||
        cp in 0xF900..0xFAFF || cp in 0xFE30..0xFE4F || cp in 0xFF00..0xFF60 ||
        cp in 0xFFE0..0xFFE6 || cp in 0x1F300..0x1FAFF -> 2
    else -> 1
}
