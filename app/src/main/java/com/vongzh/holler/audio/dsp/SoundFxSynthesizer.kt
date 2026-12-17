package com.vongzh.holler.audio.dsp

import kotlin.math.PI
import kotlin.math.sin

/**
 * 车外音效与提示音 PCM 合成器（16kHz / 16-bit mono 小端序）。
 *
 * 将原本散落在 DspChain 与 HollerEngine 的波形生成与包络打包逻辑收拢为一处，
 * 避免重复的样本循环与字节位运算。
 */
object SoundFxSynthesizer {

    const val SAMPLE_RATE = 16_000

    /**
     * 通用单声道 16-bit PCM 波形合成模板：统一处理淡入/淡出线性包络与限幅字节打包。
     */
    private inline fun synthesizePcm(
        seconds: Double,
        sampleRate: Int = SAMPLE_RATE,
        fadeInFraction: Double = 0.05,
        fadeOutFraction: Double = 0.05,
        sampleGenerator: (index: Int, total: Int, t: Double) -> Double,
    ): ByteArray {
        val total = (sampleRate * seconds).toInt().coerceAtLeast(0)
        if (total == 0) return ByteArray(0)
        val out = ByteArray(total * 2)
        val fadeOutStart = 1.0 - fadeOutFraction
        for (i in 0 until total) {
            val t = i.toDouble() / total
            val env = when {
                fadeInFraction > 0.0 && t < fadeInFraction -> t / fadeInFraction
                fadeOutFraction > 0.0 && t > fadeOutStart -> (1.0 - t) / fadeOutFraction
                else -> 1.0
            }
            val raw = sampleGenerator(i, total, t) * env * Short.MAX_VALUE
            val s = raw.toInt().coerceIn(-32768, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    /** 生成提示音（状态提示「嘀」声，首尾各 10% 淡入淡出）。 */
    fun beep(seconds: Double = 0.12, freqHz: Double = 880.0, sampleRate: Int = SAMPLE_RATE): ByteArray =
        synthesizePcm(seconds = seconds, sampleRate = sampleRate, fadeInFraction = 0.10, fadeOutFraction = 0.10) { i, _, _ ->
            sin(2.0 * PI * freqHz * i / sampleRate) * 0.5
        }

    /** 生成测试音（正弦波），用于验证车外喇叭通路。 */
    fun tonePcm(freqHz: Double = 440.0, seconds: Double = 1.5): ByteArray =
        synthesizePcm(seconds = seconds, fadeInFraction = 0.05, fadeOutFraction = 0.05) { i, _, _ ->
            sin(2.0 * PI * freqHz * i / SAMPLE_RATE) * 0.6
        }

    /** 生成车规「叮咚」双音提示音（G5 + C6）。 */
    fun chimePcm(): ByteArray {
        val part1 = beep(seconds = 0.14, freqHz = 784.0)
        val silence = ByteArray((SAMPLE_RATE * 0.04 * 2).toInt())
        val part2 = beep(seconds = 0.22, freqHz = 1046.5)
        return part1 + silence + part2
    }

    /** 车外短鸣笛音效（双音频和弦鸣笛：400Hz + 500Hz），温和提示前车起步。 */
    fun hornPcm(seconds: Double = 0.35): ByteArray =
        synthesizePcm(seconds = seconds, fadeInFraction = 0.05, fadeOutFraction = 0.10) { i, _, _ ->
            val v1 = sin(2.0 * PI * 400.0 * i / SAMPLE_RATE)
            val v2 = sin(2.0 * PI * 500.0 * i / SAMPLE_RATE)
            (v1 * 0.5 + v2 * 0.5) * 0.65
        }

    /** 警示蜂鸣音效（高亢断续哔哔警示：1200Hz / 800Hz 切换）。 */
    fun sirenPcm(cycles: Int = 3): ByteArray {
        val high = beep(seconds = 0.12, freqHz = 1200.0)
        val silence = ByteArray((SAMPLE_RATE * 0.04 * 2).toInt())
        val low = beep(seconds = 0.12, freqHz = 800.0)
        val cycle = high + silence + low + silence
        return concatCopies(cycle, cycles)
    }

    /** 倒车提示蜂鸣（标准汽车倒车雷达节奏：连续叮叮声）。 */
    fun reverseWarningPcm(beeps: Int = 3): ByteArray {
        val b = beep(seconds = 0.15, freqHz = 950.0)
        val gap = ByteArray((SAMPLE_RATE * 0.15 * 2).toInt())
        return concatCopies(b + gap, beeps)
    }

    /** 口哨/呼哨音效（频率向上扫频，用于趣味互动）。 */
    fun whistlePcm(seconds: Double = 0.6): ByteArray {
        var phase = 0.0
        return synthesizePcm(seconds = seconds, fadeInFraction = 0.10, fadeOutFraction = 0.15) { _, _, t ->
            val freq = 800.0 + 1000.0 * (t * t)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            sin(phase) * 0.6
        }
    }

    /** 趣味鸭叫声（快速下滑扫频 + 鼻音谐波，用于互动与避让行人）。 */
    fun duckPcm(seconds: Double = 0.42): ByteArray {
        var phase = 0.0
        return synthesizePcm(seconds = seconds, fadeInFraction = 0.08, fadeOutFraction = 0.20) { _, _, t ->
            val freq = 430.0 - 150.0 * (t * 1.3).coerceAtMost(1.0)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val base = sin(phase)
            val harmonic1 = sin(phase * 2.2) * 0.45
            val harmonic2 = sin(phase * 3.6) * 0.25
            val nasal = sin(phase * 5.0) * 0.15
            (base + harmonic1 + harmonic2 + nasal) * 0.55
        }
    }

    private fun concatCopies(unit: ByteArray, count: Int): ByteArray {
        if (count <= 0 || unit.isEmpty()) return ByteArray(0)
        val out = ByteArray(unit.size * count)
        for (i in 0 until count) {
            unit.copyInto(out, destinationOffset = i * unit.size)
        }
        return out
    }
}
