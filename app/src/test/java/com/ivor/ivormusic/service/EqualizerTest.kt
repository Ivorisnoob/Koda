package com.ivor.ivormusic.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.ivor.ivormusic.data.equalizer.AutoEqText
import com.ivor.ivormusic.data.equalizer.EqConfig
import com.ivor.ivormusic.data.equalizer.EqFilterType
import com.ivor.ivormusic.data.equalizer.EqMath
import com.ivor.ivormusic.data.equalizer.EqPreset
import com.ivor.ivormusic.data.equalizer.EqSound
import com.ivor.ivormusic.data.equalizer.HeadphoneCatalog
import com.ivor.ivormusic.data.equalizer.SavedEqCurve
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** What is drawn is what is heard, nothing clips, and off is off. */
class EqualizerTest {
    private val rate = 48_000
    private val autoEq = """
        Preamp: -6.1 dB
        Filter 1: ON LSC Fc 105 Hz Gain -4.2 dB Q 0.70
        Filter 2: ON PK Fc 143 Hz Gain -5.2 dB Q 1.10
        Filter 3: ON PK Fc 2289 Hz Gain 6.1 dB Q 1.57
        Filter 4: ON HSC Fc 10000 Hz Gain -1.0 dB Q 0.70
    """.trimIndent()

    private fun tone(hz: Float, amplitude: Double, seconds: Double = 1.0) =
        ShortArray((rate * seconds).toInt()) { (sin(2 * PI * hz * it / rate) * amplitude * 32767).toInt().toShort() }

    private fun run(input: ShortArray, blockFrames: Int = 1024, program: (Int) -> EqProgram): ShortArray {
        var block = 0
        val processor = EqualizerAudioProcessor { program(block) }
        processor.configure(AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        val out = ArrayList<Short>(input.size)
        var at = 0
        while (at < input.size) {
            val n = minOf(blockFrames, input.size - at)
            val buffer = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
            repeat(n) { buffer.putShort(input[at + it]) }
            buffer.flip()
            processor.queueInput(buffer)
            val output = processor.output.order(ByteOrder.nativeOrder())
            while (output.hasRemaining()) out.add(output.short)
            at += n
            block++
        }
        return out.toShortArray()
    }

    private fun rms(samples: ShortArray, from: Int = samples.size / 2) =
        sqrt((from until samples.size).sumOf { samples[it].toDouble() * samples[it] } / (samples.size - from))

    @Test
    fun `the response passes through every band asked for`() {
        val shapes = EqPreset.entries.map { it.bands } + listOf(
            List(EqMath.BAND_COUNT) { 12f }, List(EqMath.BAND_COUNT) { -12f }, List(EqMath.BAND_COUNT) { if (it < 5) 12f else -12f },
        )
        shapes.forEach { wanted ->
            val got = EqMath.response(EqMath.bandFilters(EqMath.solve(wanted)), EqMath.FREQUENCIES)
            wanted.forEachIndexed { i, db -> assertEquals("band $i of $wanted", db, got[i], 0.4f) }
        }
    }

    @Test
    fun `a tone comes out as loud as the curve says`() {
        val sound = EqSound(enabled = true, bands = EqPreset.ELECTRONIC.bands, headphone = AutoEqText.parse(autoEq, "x", "y"))
        val program = EqualizerControl.programFor(sound)
        val filters = EqMath.bandFilters(program.bands) + program.headphone
        floatArrayOf(62.5f, 143f, 1000f, 2289f, 8000f).forEach { hz ->
            val input = tone(hz, 0.25)
            val heard = 20 * log10(rms(run(input) { program }) / rms(input))
            val drawn = EqMath.response(filters, floatArrayOf(hz))[0] + program.levelDb
            assertEquals("$hz Hz", drawn.toDouble(), heard, 0.15)
        }
    }

    @Test
    fun `with the automatic level no preset is louder than the recording`() {
        EqPreset.entries.forEach { preset ->
            val program = EqualizerControl.programFor(EqSound(enabled = true, bands = preset.bands))
            val peak = EqMath.peakDb(EqMath.bandFilters(program.bands)) + program.levelDb
            assertTrue("${preset.id} peaks at $peak dB", peak < 0.05f)
        }
    }

    @Test
    fun `a level set too high by hand is held under full scale`() {
        val loud = EqSound(enabled = true, bands = EqPreset.BASS.bands, autoLevel = false, level = 6f)
        val out = run(tone(62.5f, 1.0)) { EqualizerControl.programFor(loud) }
        assertTrue(out.maxOf { abs(it.toInt()) } <= (0.981 * 32768).toInt())
    }

    @Test
    fun `off is bit for bit the recording`() {
        val input = tone(440f, 0.9)
        assertArrayEquals(input, run(input) { EqualizerControl.programFor(EqSound(enabled = false, bands = EqPreset.ROCK.bands)) })
    }

    @Test
    fun `switching on, changing and switching off never jump`() {
        val input = tone(100f, 0.5, seconds = 2.0)
        val profile = AutoEqText.parse(autoEq, "x", "y")
        val steps = listOf(
            EqProgram.OFF,
            EqualizerControl.programFor(EqSound(enabled = true, bands = EqPreset.BASS.bands)),
            EqualizerControl.programFor(EqSound(enabled = true, bands = EqPreset.SPOKEN.bands, headphone = profile)),
            EqProgram.OFF,
        )
        val out = run(input) { steps[(it * steps.size / 94).coerceAtMost(steps.lastIndex)] }
        // A 100 Hz tone at half scale moves by about 215 between samples.
        val step = (1 until out.size).maxOf { abs(out[it] - out[it - 1]) }
        assertTrue("largest step $step", step < 320)
        assertEquals(rms(input, input.size - 4800), rms(out, out.size - 4800), 2.0)
    }

    @Test
    fun `reads an AutoEq profile and refuses one it cannot run whole`() {
        val profile = AutoEqText.parse(autoEq, "WH-1000XM4", "oratory1990")!!
        assertEquals(-6.1f, profile.preamp, 0.001f)
        assertEquals(
            listOf(EqFilterType.LOW_SHELF, EqFilterType.PEAK, EqFilterType.PEAK, EqFilterType.HIGH_SHELF),
            profile.filters.map { it.type }
        )
        assertEquals(1.57f, profile.filters[2].q, 0.001f)
        assertNull(AutoEqText.parse("hello", "x", ""))
        assertNull(AutoEqText.parse(autoEq + "\nFilter 5: ON NOTCH Fc 50 Hz Gain 0 dB Q 1", "x", ""))
    }

    @Test
    fun `settings survive being stored, and rubbish becomes the defaults`() {
        val config = EqConfig(
            shared = EqSound(true, EqPreset.WARM.bands, AutoEqText.parse(autoEq, "a", "b"), false, -3f),
            perOutput = true,
            outputs = mapOf("bluetooth:Buds" to EqSound(true, EqPreset.BASS.bands)),
            saved = listOf(SavedEqCurve("1", "Mine", EqPreset.ROCK.bands)),
            videos = true,
        )
        assertEquals(config, EqConfig.decode(config.encode()))
        assertEquals(EqConfig(), EqConfig.decode("{broken"))
        assertEquals(config.shared, config.soundFor("speaker"))
    }

    @Test
    fun `finds a headphone however its name is typed`() {
        val index = """
            # Index
            - [Sony WH-1000XM4](./crinacle/GRAS%2043AG-7%20over-ear/Sony%20WH-1000XM4) by crinacle on GRAS 43AG-7
            - [Sony WH-1000XM4](./oratory1990/over-ear/Sony%20WH-1000XM4) by oratory1990
            - [1MORE Aero (ANC On)](./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20On)) by HypetheSonics on GRAS RA0045
        """.trimIndent()
        val entries = HeadphoneCatalog.parseIndex(index)
        assertEquals(3, entries.size)
        assertEquals("oratory1990", HeadphoneCatalog.search(entries, "wh1000xm4").first().source)
        assertEquals("Sony WH-1000XM4", HeadphoneCatalog.suggestion(entries, "WH-1000XM4")?.name)
        assertEquals("HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20On)", HeadphoneCatalog.search(entries, "aero").single().path)
    }
}
