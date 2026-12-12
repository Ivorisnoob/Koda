package com.ivor.ivormusic.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class AutoMixFilterTest {
    @Test fun `closing the tail removes treble without leaking between channels and bypass restores PCM`() {
        val filter = TransitionFilterAudioProcessor()
        filter.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        filter.flush()
        fun render(): ShortArray {
            val pcm = ByteBuffer.allocateDirect(1024 * 4).order(ByteOrder.nativeOrder())
            repeat(1024) { frame ->
                pcm.putShort(if (frame % 2 == 0) 12_000 else -12_000)
                pcm.putShort(0)
            }
            pcm.flip()
            filter.queueInput(pcm)
            val samples = filter.output.order(ByteOrder.nativeOrder()).asShortBuffer()
            return ShortArray(samples.remaining()).also { samples.get(it) }
        }
        val dry = render()
        assertEquals(2048, dry.size)
        filter.setLowPass(1f)
        render() // ramp to the new cutoff
        val closed = render()
        for (i in closed.indices step 2) {
            assertTrue(abs(closed[i].toInt()) < 2_000)
            assertEquals(0, closed[i + 1].toInt())
        }
        filter.setLowPass(0f)
        assertArrayEquals(dry, render())
        filter.reset()
    }
}
