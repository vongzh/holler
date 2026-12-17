package com.vongzh.holler.audio

import java.io.File

/**
 * 极简 WAV 解析：只处理 16bit PCM。
 *
 * 为什么要自己写：车机环境不想引第三方音频库；
 * TTS 输出的 wav 结构固定（RIFF + fmt + data），扫块头即可。
 */
object WavReader {

    /**
     * 读取 16bit PCM 数据段。
     * 若采样率不是 16kHz，会做线性重采样到 16kHz（HollerEngine 固定 16k 播放）。
     */
    fun readPcm16(file: File): ByteArray {
        val bytes = file.readBytes()
        if (bytes.size < 44) return ByteArray(0)

        var pos = 12
        var sampleRate = 16_000
        var channels = 1
        var bitsPerSample = 16
        var dataOff = -1
        var dataLen = 0

        // 遍历 RIFF 块，找到 fmt 与 data
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = le32(bytes, pos + 4)
            if (size < 0) break
            when (id) {
                "fmt " -> {
                    if (pos + 8 + 16 <= bytes.size) {
                        channels = le16(bytes, pos + 10)
                        sampleRate = le32(bytes, pos + 12)
                        bitsPerSample = le16(bytes, pos + 22)
                    }
                }
                "data" -> {
                    dataOff = pos + 8
                    dataLen = size
                    break
                }
            }
            pos += 8 + size + (size and 1)   // 块按偶数字节对齐
        }

        if (dataOff < 0 || dataLen <= 0) return ByteArray(0)
        val end = minOf(dataOff + dataLen, bytes.size)
        var pcm = bytes.copyOfRange(dataOff, end)

        if (bitsPerSample != 16) return ByteArray(0)

        if (channels > 1) pcm = downmix(pcm, channels)
        if (sampleRate != 16_000 && sampleRate > 0) {
            pcm = resample(pcm, sampleRate, 16_000)
        }
        return pcm
    }

    private fun downmix(pcm: ByteArray, channels: Int): ByteArray {
        val frames = pcm.size / 2 / channels
        val out = ByteArray(frames * 2)
        for (i in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                sum += readSample16(pcm, (i * channels + c) * 2)
            }
            writeSample16(out, i * 2, sum / channels)
        }
        return out
    }

    private fun resample(pcm: ByteArray, from: Int, to: Int): ByteArray {
        val inFrames = pcm.size / 2
        if (inFrames == 0) return pcm
        val outFrames = (inFrames.toLong() * to / from).toInt()
        val out = ByteArray(outFrames * 2)
        val ratio = from.toDouble() / to
        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val i0 = srcPos.toInt().coerceIn(0, inFrames - 1)
            val i1 = (i0 + 1).coerceAtMost(inFrames - 1)
            val f = (srcPos - i0).toFloat()
            val a = readSample16(pcm, i0 * 2)
            val b = readSample16(pcm, i1 * 2)
            writeSample16(out, i * 2, (a * (1f - f) + b * f).toInt())
        }
        return out
    }

    private fun readSample16(pcm: ByteArray, byteOffset: Int): Int =
        ((pcm[byteOffset + 1].toInt() shl 8) or (pcm[byteOffset].toInt() and 0xFF)).toShort().toInt()

    private fun writeSample16(out: ByteArray, byteOffset: Int, value: Int) {
        val clamped = value.coerceIn(-32768, 32767)
        out[byteOffset] = (clamped and 0xFF).toByte()
        out[byteOffset + 1] = ((clamped shr 8) and 0xFF).toByte()
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)
}
