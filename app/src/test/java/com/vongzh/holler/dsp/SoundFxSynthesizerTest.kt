package com.vongzh.holler.dsp

import com.vongzh.holler.audio.dsp.SoundFxSynthesizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 车外音效合成器单元测试：校验时长字节长度、淡入淡出防爆音与多音节组合输出。
 */
class SoundFxSynthesizerTest {

    @Test
    fun testAllSynthesizedEffectsHaveExpectedSizesAndNonZeroSignal() {
        val tone = SoundFxSynthesizer.tonePcm(freqHz = 440.0, seconds = 0.5)
        assertEquals(SoundFxSynthesizer.SAMPLE_RATE * 2 / 2, tone.size)
        assertHasSignal(tone)

        val chime = SoundFxSynthesizer.chimePcm()
        assertTrue(chime.isNotEmpty() && chime.size % 2 == 0)
        assertHasSignal(chime)

        val horn = SoundFxSynthesizer.hornPcm(seconds = 0.35)
        assertEquals((SoundFxSynthesizer.SAMPLE_RATE * 0.35).toInt() * 2, horn.size)
        assertHasSignal(horn)

        val siren = SoundFxSynthesizer.sirenPcm(cycles = 2)
        assertTrue(siren.isNotEmpty() && siren.size % 2 == 0)
        assertHasSignal(siren)

        val reverse = SoundFxSynthesizer.reverseWarningPcm(beeps = 3)
        assertTrue(reverse.isNotEmpty() && reverse.size % 2 == 0)
        assertHasSignal(reverse)

        val whistle = SoundFxSynthesizer.whistlePcm(seconds = 0.4)
        assertEquals((SoundFxSynthesizer.SAMPLE_RATE * 0.4).toInt() * 2, whistle.size)
        assertHasSignal(whistle)

        val duck = SoundFxSynthesizer.duckPcm(seconds = 0.42)
        assertEquals((SoundFxSynthesizer.SAMPLE_RATE * 0.42).toInt() * 2, duck.size)
        assertHasSignal(duck)
    }

    @Test
    fun testFadeInAndZeroDurationEdgeCases() {
        assertEquals(0, SoundFxSynthesizer.beep(seconds = 0.0).size)
        assertEquals(0, SoundFxSynthesizer.sirenPcm(cycles = 0).size)
        assertEquals(0, SoundFxSynthesizer.reverseWarningPcm(beeps = 0).size)

        val horn = SoundFxSynthesizer.hornPcm(seconds = 0.2)
        val firstSample = ((horn[1].toInt() shl 8) or (horn[0].toInt() and 0xFF)).toShort().toInt()
        assertEquals("首样本经线性淡入包络应为 0", 0, firstSample)
    }

    private fun assertHasSignal(pcm: ByteArray) {
        var maxAbs = 0
        var i = 0
        while (i + 1 < pcm.size) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
            maxAbs = maxOf(maxAbs, abs(s))
            i += 2
        }
        assertTrue("合成波形应包含有效音频信号", maxAbs > 1000)
    }
}
