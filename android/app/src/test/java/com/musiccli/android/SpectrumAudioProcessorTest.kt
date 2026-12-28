@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.musiccli.android

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.musiccli.android.playback.AudioSpectrum
import com.musiccli.android.playback.SpectrumAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class SpectrumAudioProcessorTest {
    @Test fun acceptsMedia3SharedEmptyBuffer() {
        val processor = SpectrumAudioProcessor()
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(processor.output.hasRemaining())
    }

    @Test fun flushAndInactiveInputPublishClearedSnapshot() {
        val processor = SpectrumAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        AudioSpectrum.visible = false
        AudioSpectrum.publishSnapshot(com.musiccli.android.art.FftSnapshot(bass = 0.9f, energy = 0.9f))
        try {
            val buffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder())
            repeat(32) { buffer.put(it.toByte()) }
            buffer.flip()
            processor.queueInput(buffer)
            val snap = AudioSpectrum.snapshot.value
            assertEquals(0f, snap.energy, 0f)
            assertEquals(0f, snap.bass, 0f)
        } finally {
            AudioSpectrum.reset()
        }
    }

    @Test fun visualizationDoesNotModifyOrDropTheAudio() {
        val processor = SpectrumAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val input = ByteArray(4096) { it.toByte() }
        val buffer = ByteBuffer.allocateDirect(input.size).order(ByteOrder.nativeOrder())
        buffer.put(input).flip()
        AudioSpectrum.visible = true
        try {
            processor.queueInput(buffer)
            val result = ByteArray(input.size)
            processor.output.get(result)
            assertFalse(buffer.hasRemaining())
            assertArrayEquals(input, result)
        } finally {
            AudioSpectrum.visible = false
            AudioSpectrum.reset()
        }
    }
}
