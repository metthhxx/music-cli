package com.musiccli.android.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

const val FFT_SIZE = 2048
const val NUM_BANDS = 32
const val WAVE_POINTS = 128

data class FftSnapshot(
    val bands: FloatArray = FloatArray(NUM_BANDS),
    val peaks: FloatArray = FloatArray(NUM_BANDS),
    val scope: FloatArray = FloatArray(WAVE_POINTS),
    val xyX: FloatArray = FloatArray(WAVE_POINTS),
    val xyY: FloatArray = FloatArray(WAVE_POINTS),
    val waveMin: FloatArray = FloatArray(WAVE_POINTS),
    val waveMax: FloatArray = FloatArray(WAVE_POINTS),
    val bass: Float = 0f,
    val energy: Float = 0f,
)

private class Radix2Fft(val n: Int) {
    private val rev = IntArray(n)
    private val cosT = FloatArray(n / 2)
    private val sinT = FloatArray(n / 2)

    init {
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) rev[i] = Integer.reverse(i) ushr (32 - bits)
        for (k in 0 until n / 2) {
            val a = 2.0 * PI * k / n
            cosT[k] = cos(a).toFloat()
            sinT[k] = -sin(a).toFloat()
        }
    }

    fun transform(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = rev[i]
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            val step = n / len
            var start = 0
            while (start < n) {
                var k = 0
                for (j in 0 until half) {
                    val wr = cosT[k]
                    val wi = sinT[k]
                    val i0 = start + j
                    val i1 = i0 + half
                    val xr = re[i1]
                    val xi = im[i1]
                    val vr = xr * wr - xi * wi
                    val vi = xr * wi + xi * wr
                    val ur = re[i0]
                    val ui = im[i0]
                    re[i0] = ur + vr
                    im[i0] = ui + vi
                    re[i1] = ur - vr
                    im[i1] = ui - vi
                    k += step
                }
                start += len
            }
            len = len shl 1
        }
    }
}

class FftAnalyzer(sampleRate: Int) {
    private val lock = Any()
    private val sampleRate: Float = max(sampleRate, 8000).toFloat()
    private val hann = FloatArray(FFT_SIZE)
    private val norm: Float
    private val bandRanges = arrayOfNulls<IntArray>(NUM_BANDS).also { arr ->
        for (i in arr.indices) arr[i] = IntArray(2)
    }
    private val rfft = Radix2Fft(FFT_SIZE)

    private val ringL = FloatArray(FFT_SIZE)
    private val ringR = FloatArray(FFT_SIZE)
    private var writePos = 0

    private val bufLRe = FloatArray(FFT_SIZE)
    private val bufLIm = FloatArray(FFT_SIZE)
    private val bufRRe = FloatArray(FFT_SIZE)
    private val bufRIm = FloatArray(FFT_SIZE)

    private val bands = FloatArray(NUM_BANDS)
    private val peaks = FloatArray(NUM_BANDS)
    private val scope = FloatArray(WAVE_POINTS)
    private val xyX = FloatArray(WAVE_POINTS)
    private val xyY = FloatArray(WAVE_POINTS)
    private val waveMin = FloatArray(WAVE_POINTS)
    private val waveMax = FloatArray(WAVE_POINTS)
    private var bass = 0f
    private var bassAvg = 0.05f
    private var energy = 0f

    private val pendingCap = 65536
    private val pendingL = FloatArray(pendingCap)
    private val pendingR = FloatArray(pendingCap)
    private var pendingHead = 0
    private var pendingCount = 0

    init {
        var sum = 0f
        for (i in 0 until FFT_SIZE) {
            val w = 0.5f * (1f - cos(2f * PI.toFloat() * i / (FFT_SIZE - 1)))
            hann[i] = w
            sum += w
        }
        norm = 2f / sum
        computeLogBands()
    }

    private fun computeLogBands() {
        val minHz = 28f
        val maxHz = min(sampleRate * 0.45f, 16000f)
        val binHz = sampleRate / FFT_SIZE
        val maxBin = FFT_SIZE / 2
        val logMin = ln(minHz)
        val logMax = ln(maxHz)
        var prevHi = 1
        for (b in 0 until NUM_BANDS) {
            val t0 = b / NUM_BANDS.toFloat()
            val t1 = (b + 1) / NUM_BANDS.toFloat()
            val f0 = exp((logMin + (logMax - logMin) * t0).toDouble()).toFloat()
            val f1 = exp((logMin + (logMax - logMin) * t1).toDouble()).toFloat()
            val lo = floor(f0 / binHz).toInt().coerceAtLeast(prevHi).coerceAtMost(maxBin - 1)
            val hi = ceil(f1 / binHz).toInt().coerceAtLeast(lo + 1).coerceAtMost(maxBin)
            bandRanges[b]!![0] = lo
            bandRanges[b]!![1] = hi
            prevHi = max(lo, 1)
        }
    }

    /** Clears buffers, pending samples and smoothed state. */
    fun reset() {
        synchronized(lock) {
            ringL.fill(0f)
            ringR.fill(0f)
            writePos = 0
            pendingHead = 0
            pendingCount = 0
            bands.fill(0f)
            peaks.fill(0f)
            scope.fill(0f)
            xyX.fill(0f)
            xyY.fill(0f)
            waveMin.fill(0f)
            waveMax.fill(0f)
            bass = 0f
            bassAvg = 0.05f
            energy = 0f
        }
    }

    /** Feed interleaved 16-bit PCM (mono or stereo). */
    fun push(pcm: ShortArray, channels: Int) {
        if (channels <= 0) return
        val frames = pcm.size / channels
        if (frames <= 0) return
        synchronized(lock) {
            var offset = 0
            for (f in 0 until frames) {
                val l = pcm[offset] / 32768f
                val r = if (channels >= 2) pcm[offset + 1] / 32768f else l
                offset += channels
                if (pendingCount == pendingCap) {
                    pendingHead = (pendingHead + 1) % pendingCap
                    pendingCount--
                }
                val tail = (pendingHead + pendingCount) % pendingCap
                pendingL[tail] = l
                pendingR[tail] = r
                pendingCount++
            }
        }
    }

    fun update(dtSeconds: Double, active: Boolean): FftSnapshot {
        val dt = dtSeconds.toFloat()
        var received = 0
        synchronized(lock) {
            while (received < 8192 && pendingCount > 0) {
                ringL[writePos] = pendingL[pendingHead]
                ringR[writePos] = pendingR[pendingHead]
                pendingHead = (pendingHead + 1) % pendingCap
                pendingCount--
                writePos = (writePos + 1) % FFT_SIZE
                received++
            }
        }

        if (!active || received == 0) {
            if (!active) {
                ringL.fill(0f)
                ringR.fill(0f)
            }
            val decay = exp((-dtSeconds * 10.0)).toFloat()
            for (i in 0 until NUM_BANDS) {
                bands[i] *= decay
                peaks[i] = max(peaks[i] - dt * 0.9f, 0f)
            }
            bass *= decay
            energy *= decay
            for (i in 0 until WAVE_POINTS) {
                waveMin[i] *= decay
                waveMax[i] *= decay
                scope[i] *= decay
                xyX[i] *= decay
                xyY[i] *= decay
            }
            return snapshot()
        }

        for (i in 0 until FFT_SIZE) {
            val idx = (writePos + i) % FFT_SIZE
            val w = hann[i]
            bufLRe[i] = ringL[idx] * w
            bufLIm[i] = 0f
            bufRRe[i] = ringR[idx] * w
            bufRIm[i] = 0f
        }
        rfft.transform(bufLRe, bufLIm)
        rfft.transform(bufRRe, bufRIm)

        val attack = 1f - exp((-dtSeconds / 0.025)).toFloat()
        val release = 1f - exp((-dtSeconds / 0.16)).toFloat()
        val peakDrop = dt * 0.65f

        var totalEnergy = 0f
        for (b in 0 until NUM_BANDS) {
            val lo = bandRanges[b]!![0]
            val hi = bandRanges[b]!![1]
            var sumPow = 0f
            val count = max(hi - lo, 1).toFloat()
            for (k in lo until hi) {
                val pl = bufLRe[k] * bufLRe[k] + bufLIm[k] * bufLIm[k]
                val pr = bufRRe[k] * bufRRe[k] + bufRIm[k] * bufRIm[k]
                sumPow += (pl + pr) * 0.5f
            }
            val mag = sqrt(sumPow / count) * norm
            val tilt = 1f + (b / NUM_BANDS.toFloat()) * 1.4f
            val db = 20f * log10(mag * tilt + 1e-6f)
            val level = ((db + 60f) / 56f).coerceIn(0f, 1f)

            val prev = bands[b]
            val alpha = if (level > prev) attack else release
            val next = prev + (level - prev) * alpha
            bands[b] = next
            if (next >= peaks[b]) {
                peaks[b] = next
            } else {
                peaks[b] = max(peaks[b] - peakDrop, next)
            }
            totalEnergy += next
        }
        energy = totalEnergy / NUM_BANDS

        val binHz = sampleRate / FFT_SIZE
        val bassLo = max(floor(45f / binHz).toInt(), 1)
        val bassHi = ceil(150f / binHz).toInt().coerceIn(bassLo + 1, FFT_SIZE / 2)
        var bassPow = 0f
        for (k in bassLo until bassHi) {
            val pl = bufLRe[k] * bufLRe[k] + bufLIm[k] * bufLIm[k]
            val pr = bufRRe[k] * bufRRe[k] + bufRIm[k] * bufRIm[k]
            bassPow += (pl + pr) * 0.5f
        }
        val bassMag = sqrt(bassPow / max(bassHi - bassLo, 1).toFloat()) * norm
        val bassDb = 20f * log10(bassMag + 1e-6f)
        val rawBass = ((bassDb + 48f) / 40f).coerceIn(0f, 1f)
        bassAvg += (rawBass - bassAvg) * (1f - exp((-dtSeconds * 1.5)).toFloat())
        val boosted = ((rawBass - bassAvg * 0.35f) * 1.35f).coerceIn(0f, 1f)
        val bassAlpha = if (boosted > bass) {
            1f - exp((-dtSeconds / 0.025)).toFloat()
        } else {
            1f - exp((-dtSeconds / 0.21)).toFloat()
        }
        bass += (boosted - bass) * bassAlpha

        val waveSpan = 1024
        val step = waveSpan / WAVE_POINTS
        val start = (writePos + FFT_SIZE - waveSpan) % FFT_SIZE
        for (c in 0 until WAVE_POINTS) {
            var mn = 1f
            var mx = -1f
            for (s in 0 until step) {
                val idx = (start + c * step + s) % FFT_SIZE
                val v = (ringL[idx] + ringR[idx]) * 0.5f
                if (v < mn) mn = v
                if (v > mx) mx = v
            }
            waveMin[c] = mn.coerceIn(-1f, 1f)
            waveMax[c] = mx.coerceIn(-1f, 1f)
            val midIdx = (start + c * step + step / 2) % FFT_SIZE
            val l = ringL[midIdx].coerceIn(-1f, 1f)
            val r = ringR[midIdx].coerceIn(-1f, 1f)
            scope[c] = ((l + r) * 0.5f).coerceIn(-1f, 1f)
            xyX[c] = l
            xyY[c] = r
        }
        return snapshot()
    }

    private fun snapshot(): FftSnapshot = FftSnapshot(
        bands = bands.copyOf(),
        peaks = peaks.copyOf(),
        scope = scope.copyOf(),
        xyX = xyX.copyOf(),
        xyY = xyY.copyOf(),
        waveMin = waveMin.copyOf(),
        waveMax = waveMax.copyOf(),
        bass = bass,
        energy = energy,
    )
}
