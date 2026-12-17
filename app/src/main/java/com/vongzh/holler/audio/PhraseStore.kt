package com.vongzh.holler.audio

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.vongzh.holler.audio.dsp.VoiceEffect

/**
 * 喊话条目的持久化存储。
 *
 * 对齐 Hey! 的 tts_items 能力：
 *   - 预置交通场景语料（直接借用 Hey! 的 7 条）
 *   - 支持添加 / 重命名 / 删除
 *   - 音调、语速可调
 *   - 可设置「启动时自动播放」的条目
 *
 * 用 SharedPreferences 存（简单键值，不引 Room，控制包体）。
 * 数据格式：每个条目一行 "id\u0001文本"，避免 JSON 依赖。
 */
class PhraseStore(private val context: Context) {

    companion object {
        private const val TAG = "Holler/Phrase"
        const val PREF = "holler_phrases"
        const val KEY_ITEMS = "tts_items"
        private const val KEY_RATE = "tts_speech_rate"
        private const val KEY_PITCH = "tts_pitch"
        const val KEY_LAUNCH_INDEX = "launch_tts_index"
        private const val KEY_REPEAT_COUNT = "tts_repeat_count"
        private const val KEY_CHIME_ENABLED = "tts_chime_enabled"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_VOICE_EFFECT = "voice_effect_type"
        const val KEY_OUTPUT_VOLUME = "output_volume"
        const val KEY_LOGCAT_KEYWORD = "logcat_keyword"
        const val KEY_LOGCAT_COOLDOWN = "logcat_cooldown_sec"
        const val KEY_ALLOW_EXT_BROADCAST = "allow_external_broadcast"
        const val KEY_ALLOW_EXT_TEXT_BROADCAST = "allow_external_text_broadcast"
        private const val SEP = "\u0001"

        /**
         * 预置车规语料（按交通出行、文明礼让、警示避险场景精心扩充）
         */
        val DEFAULT_PHRASES = listOf(
            "路口礼让行人，请您先过，谢谢！",
            "文明行车，跟车行驶，请关闭远光灯，谢谢！",
            "窄路会车，请减速慢行，保持安全车距",
            "前方施工拥堵，请减速慢行",
            "时速低于100请勿长时间占用快车道，谢谢！",
            "车辆正在倒车中，请注意避让！",
            "临时停靠下客，马上驶离，抱歉耽误您时间",
            "请注意车辆盲区，注意行车安全",
        )
    }

    data class Item(val id: Long, val text: String)

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    // ------------------------------------------------------------------
    // 条目 CRUD
    // ------------------------------------------------------------------

    /** 读取全部条目。首次使用时写入预置语料。 */
    fun items(): MutableList<Item> {
        val raw = prefs.getString(KEY_ITEMS, null)
        if (raw.isNullOrBlank()) {
            val seeded = DEFAULT_PHRASES.mapIndexed { i, s -> Item(i + 1L, s) }
            save(seeded)
            Log.i(TAG, "首次使用，写入 ${seeded.size} 条预置语料")
            return seeded.toMutableList()
        }
        return PhraseCodec.decode(raw, SEP).toMutableList()
    }

    fun save(list: List<Item>) {
        prefs.edit().putString(KEY_ITEMS, PhraseCodec.encode(list, SEP)).apply()
    }

    fun add(text: String): Item? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val list = items()
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1L
        val item = Item(id, t)
        list.add(item)
        save(list)
        Log.i(TAG, "已添加: $t")
        return item
    }

    fun rename(id: Long, newText: String): Boolean {
        val t = newText.trim()
        if (t.isEmpty()) return false
        val list = items()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return false
        list[idx] = list[idx].copy(text = t)
        save(list)
        return true
    }

    fun remove(id: Long): Boolean {
        val list = items()
        val removed = list.removeAll { it.id == id }
        if (removed) {
            if (launchIndex == id) launchIndex = -1L
            save(list)
        }
        return removed
    }

    fun reset(): MutableList<Item> {
        val seeded = DEFAULT_PHRASES.mapIndexed { i, s -> Item(i + 1L, s) }
        save(seeded)
        return seeded.toMutableList()
    }

    /** 按 [launchIndex] 取优先快捷语，未指定或不存在时回退第一条。 */
    fun resolvePreferredPhrase(): Item? {
        val list = items()
        return list.firstOrNull { it.id == launchIndex } ?: list.firstOrNull()
    }

    // ------------------------------------------------------------------
    // TTS 参数
    // ------------------------------------------------------------------

    /** 语速：0.5 ~ 2.0，默认 1.0 */
    var speechRate: Float
        get() = prefs.getFloat(KEY_RATE, 1.0f)
        set(v) = prefs.edit().putFloat(KEY_RATE, v.coerceIn(0.5f, 2.0f)).apply()

    /** 音调：0.5 ~ 2.0，默认 1.0 */
    var pitch: Float
        get() = prefs.getFloat(KEY_PITCH, 1.0f)
        set(v) = prefs.edit().putFloat(KEY_PITCH, v.coerceIn(0.5f, 2.0f)).apply()

    /** 启动时自动播放的条目 id，-1 表示不自动播 */
    var launchIndex: Long
        get() = prefs.getLong(KEY_LAUNCH_INDEX, -1L)
        set(v) = prefs.edit().putLong(KEY_LAUNCH_INDEX, v).apply()

    /** 快捷语音播报重复次数：1 ~ 3 次，默认 1 次 */
    var repeatCount: Int
        get() = prefs.getInt(KEY_REPEAT_COUNT, 1)
        set(v) = prefs.edit().putInt(KEY_REPEAT_COUNT, v.coerceIn(1, 3)).apply()

    /** 播报前是否先播放一声文明提示音（叮咚），默认开启 */
    var chimeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CHIME_ENABLED, true)
        set(v) = prefs.edit().putBoolean(KEY_CHIME_ENABLED, v).apply()

    // ------------------------------------------------------------------
    // 悬浮窗设置
    // ------------------------------------------------------------------

    var floatingEnabled: Boolean
        get() = prefs.getBoolean("enable_floating", true)
        set(v) = prefs.edit().putBoolean("enable_floating", v).apply()

    var logcatTriggerEnabled: Boolean
        get() = prefs.getBoolean("enable_logcat_trigger", false)
        set(v) = prefs.edit().putBoolean("enable_logcat_trigger", v).apply()

    var logcatKeyword: String
        get() = prefs.getString("logcat_trigger_keyword", "请倒车") ?: "请倒车"
        set(v) = prefs.edit().putString("logcat_trigger_keyword", v).apply()

    var floatingX: Int
        get() = prefs.getInt("floating_x", 60)
        set(v) = prefs.edit().putInt("floating_x", v).apply()

    var floatingY: Int
        get() = prefs.getInt("floating_y", 320)
        set(v) = prefs.edit().putInt("floating_y", v).apply()

    var floatingAlpha: Float
        get() = prefs.getFloat("floating_alpha", 0.85f)
        set(v) = prefs.edit().putFloat("floating_alpha", v.coerceIn(0.3f, 1f)).apply()

    var floatingSize: Int
        get() = prefs.getInt("floating_size", 48).let { if (it !in 44..80) 48 else it }
        set(v) = prefs.edit().putInt("floating_size", v.coerceIn(44, 80)).apply()

    /** 变声效果选择 */
    var voiceEffect: VoiceEffect
        get() = runCatching {
            VoiceEffect.valueOf(prefs.getString(KEY_VOICE_EFFECT, VoiceEffect.NATIVE.name)!!)
        }.getOrDefault(VoiceEffect.NATIVE)
        set(v) = prefs.edit().putString(KEY_VOICE_EFFECT, v.name).apply()

    /** 车外总音量 (0.0f ~ 1.0f)，默认 75% 黄金车外音量 */
    var outputVolume: Float
        get() = prefs.getFloat(KEY_OUTPUT_VOLUME, 0.75f)
        set(v) = prefs.edit().putFloat(KEY_OUTPUT_VOLUME, v.coerceIn(0f, 1f)).apply()

    var volumeGain: Float
        get() = prefs.getFloat("volume_gain", 1.0f)
        set(v) = prefs.edit().putFloat("volume_gain", v.coerceIn(0.2f, 2.0f)).apply()

    var agcEnabled: Boolean
        get() = prefs.getBoolean("enable_agc", true)
        set(v) = prefs.edit().putBoolean("enable_agc", v).apply()

    /** 车外媒体播放时的音频闪避（避让）开关：麦克风喊话或播报时是否自动压低音乐音量 */
    var duckingEnabled: Boolean
        get() = prefs.getBoolean("media_ducking_enabled", true)
        set(v) = prefs.edit().putBoolean("media_ducking_enabled", v).apply()

    // ------------------------------------------------------------------
    // 手动指定音频设备（对齐 Hey! 的 output_device_id / input_device_id）
    // ------------------------------------------------------------------

    /**
     * 手动指定的输出设备 id，-1 表示自动探测。
     *
     * 这是车外喇叭定位的**最后兜底手段**：
     * 自动三路径（设备名 / 配置 / usage）都失败时，用户可遍历设备清单手动选定。
     * 与 app_process 提权绑定 —— 普通 App 的 getDevices() 在车机上
     * 未必能看到车外设备，需提权后才能枚举完整列表。
     */
    var outputDeviceId: Int
        get() = prefs.getInt("output_device_id", -1)
        set(v) = prefs.edit().putInt("output_device_id", v).apply()

    /** 手动指定的录音设备 id，-1 表示自动。 */
    var inputDeviceId: Int
        get() = prefs.getInt("input_device_id", -1)
        set(v) = prefs.edit().putInt("input_device_id", v).apply()

    /** 手动指定的音频 usage，-1 表示用默认优先级。 */
    var usageOverride: Int
        get() = prefs.getInt("usage_override", -1)
        set(v) = prefs.edit().putInt("usage_override", v).apply()

    // ------------------------------------------------------------------
    // 播报行为
    // ------------------------------------------------------------------

    /**
     * 应用启动时自动播报一次（对齐 Hey! 的 launch_auto_play）。
     *
     * ⚠ 默认关闭：车机上开机自动对外喊话容易造成打扰，
     * 应当由用户明确开启。
     */
    var launchAutoPlay: Boolean
        get() = prefs.getBoolean("launch_auto_play", false)
        set(v) = prefs.edit().putBoolean("launch_auto_play", v).apply()

    /** 日志触发冷却秒数（对齐 Hey! 的固定 8s，这里做成可调）。 */
    var logcatCooldownSec: Int
        get() = prefs.getInt(KEY_LOGCAT_COOLDOWN, 8)
        set(v) = prefs.edit().putInt(KEY_LOGCAT_COOLDOWN, v.coerceIn(3, 60)).apply()

    /** 是否允许外部广播触发喊话与快捷语播报（默认关闭，防第三方应用恶意触发） */
    var allowExternalBroadcast: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_EXT_BROADCAST, false)
        set(v) = prefs.edit().putBoolean(KEY_ALLOW_EXT_BROADCAST, v).apply()

    /** 是否允许外部广播携带任意 EXTRA_TEXT 文本直接 TTS 播报（默认关闭，需同时开启外部广播） */
    var allowExternalTextBroadcast: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_EXT_TEXT_BROADCAST, false)
        set(v) = prefs.edit().putBoolean(KEY_ALLOW_EXT_TEXT_BROADCAST, v).apply()

    /** 开机/系统启动后自动保活服务（默认开启，免去手动启动 App） */
    var bootAutoStart: Boolean
        get() = prefs.getBoolean("boot_auto_start", true)
        set(v) = prefs.edit().putBoolean("boot_auto_start", v).apply()

    /** 通知栏常驻快捷控制开关（下拉顶栏直接喊话/播报快捷语） */
    var notifyQuickActions: Boolean
        get() = prefs.getBoolean("notify_quick_actions", true)
        set(v) = prefs.edit().putBoolean("notify_quick_actions", v).apply()

    // ------------------------------------------------------------------
    // 外观设置
    // ------------------------------------------------------------------

    /**
     * 主题模式：0=跟随系统，1=浅色模式，2=深色模式
     */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE, 0)
        set(v) = prefs.edit().putInt(KEY_THEME_MODE, v.coerceIn(0, 2)).apply()
}

/** 快捷语编码/解码，转义换行与分隔符以保证多行文本持久化无损。 */
internal object PhraseCodec {
    fun encode(items: List<PhraseStore.Item>, sep: String = "\u0001"): String =
        items.joinToString("\n") { "${it.id}$sep${escape(it.text)}" }

    fun decode(raw: String, sep: String = "\u0001"): List<PhraseStore.Item> {
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val p = line.split(sep, limit = 2)
            if (p.size == 2) {
                runCatching { PhraseStore.Item(p[0].toLong(), unescape(p[1])) }.getOrNull()
            } else null
        }
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\r", "\\r")
            .replace("\n", "\\n")
            .replace("\u0001", "\\1")

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> sb.append('\\')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    '1' -> sb.append('\u0001')
                    else -> {
                        sb.append('\\')
                        sb.append(s[i + 1])
                    }
                }
                i += 2
            } else {
                sb.append(c)
                i += 1
            }
        }
        return sb.toString()
    }
}
