@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.musiccli.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln1p
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.musiccli.android.art.FftAnalyzer
import com.musiccli.android.art.FftSnapshot

internal object AudioSpectrum {
    @Volatile var visible = false
    private val levels = MutableStateFlow(FloatArray(24))
    val bands = levels.asStateFlow()

    private val _snapshot = MutableStateFlow(FftSnapshot())
    val snapshot: StateFlow<FftSnapshot> = _snapshot.asStateFlow()

    fun publish(bands: FloatArray) { levels.value = bands }
    fun publishSnapshot(s: FftSnapshot) { _snapshot.value = s }
    fun reset() {
        levels.value = FloatArray(24)
        _snapshot.value = FftSnapshot()
    }
}

/** Measures decoded PCM in the playback pipeline and forwards exactly the original bytes. */
internal class SpectrumAudioProcessor : BaseAudioProcessor() {
    private val window = DoubleArray(512)
    private var count = 0
    private var skip = 0
    private var coefficients = DoubleArray(24)
    private val hann = DoubleArray(window.size) { 0.5 - 0.5 * cos(2 * PI * it / (window.size - 1)) }
    private var analyzer: FftAnalyzer? = null
    private var analyzerRate = 0
    private var lastFftNanos = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioProcessor.AudioFormat.NOT_SET
        val rate = inputAudioFormat.sampleRate
        if (rate > 0 && rate != analyzerRate) {
            analyzerRate = rate
            analyzer = FftAnalyzer(rate)
            analyzer?.reset()
            lastFftNanos = 0L
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        count = 0
        skip = 0
        lastFftNanos = 0L
        analyzer?.reset()
        val rate = inputAudioFormat.sampleRate.takeIf { it > 0 } ?: return
        coefficients = DoubleArray(24) { band ->
            val frequency = 90 * Math.pow(6300.0 / 90, band / 23.0)
            2 * cos(2 * PI * frequency.coerceAtMost(rate * 0.48) / rate)
        }
    }

    private fun publishFft(active: Boolean) {
        val fft = analyzer ?: return
        val now = System.nanoTime()
        val prev = lastFftNanos
        lastFftNanos = now
        if (prev == 0L) {
            AudioSpectrum.publishSnapshot(fft.update(0.016, active))
            return
        }
        val dt = ((now - prev) / 1_000_000_000.0).coerceIn(0.0, 0.25)
        if (dt >= 0.02 || !active) {
            AudioSpectrum.publishSnapshot(fft.update(if (dt > 0.0) dt else 0.016, active))
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        if (AudioSpectrum.visible) {
            val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
            val pcm = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val shorts = ShortArray(pcm.remaining() / 2) { pcm.short }
            analyzer?.push(shorts, channels)
            publishFft(true)

            val sample = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val frameBytes = channels * 2
            while (frameBytes > 0 && sample.remaining() >= frameBytes) {
                if (skip > 0) {
                    val frames = minOf(skip, sample.remaining() / frameBytes)
                    skip -= frames
                    sample.position(sample.position() + frames * frameBytes)
                    continue
                }
                var magnitude = 0
                repeat(channels) { magnitude += sample.short.toInt() }
                window[count] = magnitude.toDouble() / channels / 32768 * hann[count]
                if (++count == window.size) {
                    AudioSpectrum.publish(FloatArray(coefficients.size) { band ->
                        val coefficient = coefficients[band]
                        var prev = 0.0
                        var prev2 = 0.0
                        for (value in window) {
                            val current = value + coefficient * prev - prev2
                            prev2 = prev
                            prev = current
                        }
                        val power = prev * prev + prev2 * prev2 - coefficient * prev * prev2
                        (ln1p(sqrt(power.coerceAtLeast(0.0)) / 3) / 3).toFloat().coerceIn(0f, 1f)
                    })
                    count = 0
                    skip = (inputAudioFormat.sampleRate / 20 - window.size).coerceAtLeast(0)
                }
            }
        } else {
            count = 0
            skip = 0
            publishFft(false)
        }
        replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
    }
}
