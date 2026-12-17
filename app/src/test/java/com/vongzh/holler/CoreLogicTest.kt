package com.vongzh.holler

import com.vongzh.holler.audio.AudioRouteResolver
import com.vongzh.holler.audio.PhraseCodec
import com.vongzh.holler.audio.PhraseStore
import com.vongzh.holler.audio.WavReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 纯 Kotlin 核心工具逻辑单元测试：
 *   - PhraseCodec 多行/分隔符/反斜杠无损编解码与旧数据兼容
 *   - AudioRouteResolver.parseConfigXml 兼容 name/address 与自闭合标签
 *   - WavReader.readPcm16 16kHz PCM 解析与附加 Chunk 跳过
 */
class CoreLogicTest {

    @Test
    fun phraseCodec_roundTripsMultilineAndSpecialChars() {
        val items = listOf(
            PhraseStore.Item(1L, "普通单行快捷语"),
            PhraseStore.Item(2L, "第一行\n第二行\r\n第三行"),
            PhraseStore.Item(3L, "含分隔符\u0001与反斜杠\\n字面值\\\\结束"),
        )
        val encoded = PhraseCodec.encode(items)
        val decoded = PhraseCodec.decode(encoded)
        assertEquals(items, decoded)
    }

    @Test
    fun phraseCodec_decodesLegacyUnescapedEntries() {
        val legacy = "1\u0001请让行\n2\u0001谢谢配合"
        val decoded = PhraseCodec.decode(legacy)
        assertEquals(
            listOf(
                PhraseStore.Item(1L, "请让行"),
                PhraseStore.Item(2L, "谢谢配合"),
            ),
            decoded,
        )
    }

    @Test
    fun parseConfigXml_supportsLegacyAndAaosFormats() {
        val xml = """
            <carAudioConfiguration version="2">
              <zones>
                <zone name="primary zone">
                  <group>
                    <device address="bus0_media_out">
                      <context context="music"/>
                      <context context="navigation"/>
                    </device>
                  </group>
                </zone>
                <zone name="external">
                  <group>
                    <device name="external_speaker">
                      <context name="safety"/>
                      <context name="emergency"/>
                    </device>
                    <device address="bus_ext_chime"/>
                  </group>
                </zone>
              </zones>
            </carAudioConfiguration>
        """.trimIndent()

        val parsed = AudioRouteResolver.parseConfigXml(xml)
        assertEquals(listOf("music", "navigation"), parsed["bus0_media_out"])
        assertEquals(listOf("safety", "emergency"), parsed["external_speaker"])
        assertTrue(parsed.containsKey("bus_ext_chime"))
        assertEquals(emptyList<String>(), parsed["bus_ext_chime"])
    }

    @Test
    fun wavReader_extractsPcmAndSkipsMetadataChunk() {
        val pcm = byteArrayOf(0x01, 0x02, 0x34, 0x12, -10, 0x00, 0x55, 0x7F)
        val wavBytes = buildWav16kMono(pcm, extraChunk = "LIST" to byteArrayOf(1, 2, 3))
        val tmp = File.createTempFile("holler_wav_test_", ".wav")
        try {
            tmp.writeBytes(wavBytes)
            val actual = WavReader.readPcm16(tmp)
            assertEquals(pcm.toList(), actual.toList())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun usageName_mapsKnownAndUnknownUsages() {
        assertEquals("SAFETY", AudioRouteResolver.usageName(AudioRouteResolver.USAGE_SAFETY))
        assertEquals("EMERGENCY", AudioRouteResolver.usageName(AudioRouteResolver.USAGE_EMERGENCY))
        assertEquals("99999", AudioRouteResolver.usageName(99999))
    }

    private fun buildWav16kMono(pcm: ByteArray, extraChunk: Pair<String, ByteArray>? = null): ByteArray {
        val fmtBody = ByteArrayOutputStream().apply {
            write(le16(1))       // PCM
            write(le16(1))       // mono
            write(le32(16_000))  // 16kHz
            write(le32(32_000))  // byteRate
            write(le16(2))       // blockAlign
            write(le16(16))      // bitsPerSample
        }.toByteArray()

        val chunks = ByteArrayOutputStream().apply {
            write("fmt ".toByteArray(Charsets.US_ASCII))
            write(le32(fmtBody.size))
            write(fmtBody)
            if (extraChunk != null) {
                write(extraChunk.first.toByteArray(Charsets.US_ASCII))
                write(le32(extraChunk.second.size))
                write(extraChunk.second)
                if ((extraChunk.second.size and 1) == 1) write(0)
            }
            write("data".toByteArray(Charsets.US_ASCII))
            write(le32(pcm.size))
            write(pcm)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write("RIFF".toByteArray(Charsets.US_ASCII))
            write(le32(4 + chunks.size))
            write("WAVE".toByteArray(Charsets.US_ASCII))
            write(chunks)
        }.toByteArray()
    }

    private fun le16(v: Int) = byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())

    private fun le32(v: Int) = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte(),
    )
}
