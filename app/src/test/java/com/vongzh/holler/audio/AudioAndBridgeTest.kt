package com.vongzh.holler.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import com.vongzh.holler.audio.dsp.VoiceEffect
import com.vongzh.holler.audio.dsp.VoiceEffectBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AudioRouteResolver 与 VoiceEffectBridge 单元测试。
 */
class AudioAndBridgeTest {

    @Test
    fun audioRouteResolver_identifiesSystemUsagesAndDeviceTypes() {
        assertTrue(AudioRouteResolver.isSystemUsage(AudioRouteResolver.USAGE_EMERGENCY))
        assertTrue(AudioRouteResolver.isSystemUsage(AudioRouteResolver.USAGE_ANNOUNCEMENT))
        assertFalse(AudioRouteResolver.isSystemUsage(AudioAttributes.USAGE_MEDIA))
        assertFalse(AudioRouteResolver.isSystemUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION))

        assertEquals("BUS总线", AudioRouteResolver.typeName(AudioDeviceInfo.TYPE_BUS))
        assertEquals("内置扬声器", AudioRouteResolver.typeName(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals("type=9999", AudioRouteResolver.typeName(9999))

        val ids = AudioRouteResolver.CANDIDATE_USAGES.map { it.first }
        assertEquals("候选 usage 不应存在重复值", ids.distinct().size, ids.size)
    }

    @Test
    fun voiceEffectBridge_lifecycleAndProcessing() {
        val bridge = VoiceEffectBridge()
        assertFalse(bridge.ready)

        bridge.create()
        assertTrue(bridge.ready)

        bridge.setEffect(VoiceEffect.UNCLE)
        assertEquals(VoiceEffect.UNCLE, bridge.effect)

        val silence = ByteArray(1024)
        val processed = bridge.process(silence)
        assertEquals(silence.size, processed.size)

        bridge.destroy()
        assertFalse(bridge.ready)
    }
}
