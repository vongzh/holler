package com.vongzh.holler.audio

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.vongzh.holler.audio.dsp.VoiceEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * PhraseStore 持久化、CRUD 与参数边界钳位单元测试（基于内存 FakeSharedPreferences）。
 */
class PhraseStoreTest {

    private lateinit var store: PhraseStore
    private lateinit var context: Context

    @Before
    fun setUp() {
        val prefs = InMemorySharedPreferences()
        context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        store = PhraseStore(context)
    }

    @Test
    fun seedsDefaultPhrasesAndSupportsCrud() {
        val initial = store.items()
        assertEquals(PhraseStore.DEFAULT_PHRASES.size, initial.size)

        val added = store.add("  前方有积水请绕行  ")
        assertNotNull(added)
        assertEquals("前方有积水请绕行", added!!.text)
        assertEquals(initial.size + 1, store.items().size)

        assertNull(store.add("   "))

        assertTrue(store.rename(added.id, "  请减速避让积水  "))
        assertEquals("请减速避让积水", store.items().first { it.id == added.id }.text)
        assertFalse(store.rename(999999L, "不存在"))

        store.launchIndex = added.id
        assertEquals(added.id, store.resolvePreferredPhrase()?.id)

        assertTrue(store.remove(added.id))
        assertEquals(-1L, store.launchIndex)
        assertEquals(initial.first().id, store.resolvePreferredPhrase()?.id)

        val resetList = store.reset()
        assertEquals(PhraseStore.DEFAULT_PHRASES.size, resetList.size)
    }

    @Test
    fun clampsNumericSettingsAndDefaultsSafely() {
        store.speechRate = 5.0f
        assertEquals(2.0f, store.speechRate, 0.001f)
        store.speechRate = 0.1f
        assertEquals(0.5f, store.speechRate, 0.001f)

        store.pitch = 3.0f
        assertEquals(2.0f, store.pitch, 0.001f)

        store.repeatCount = 10
        assertEquals(3, store.repeatCount)
        store.repeatCount = 0
        assertEquals(1, store.repeatCount)

        store.floatingSize = 72
        assertEquals(72, store.floatingSize)
        store.floatingSize = 120
        assertEquals(80, store.floatingSize)
        store.floatingSize = 10
        assertEquals(44, store.floatingSize)

        store.floatingAlpha = 0.1f
        assertEquals(0.3f, store.floatingAlpha, 0.001f)

        store.outputVolume = 1.5f
        assertEquals(1.0f, store.outputVolume, 0.001f)

        store.logcatCooldownSec = 100
        assertEquals(60, store.logcatCooldownSec)
        store.logcatCooldownSec = 1
        assertEquals(3, store.logcatCooldownSec)

        store.themeMode = 9
        assertEquals(2, store.themeMode)

        store.voiceEffect = VoiceEffect.ROBOT
        assertEquals(VoiceEffect.ROBOT, store.voiceEffect)
    }
}

private class InMemorySharedPreferences : SharedPreferences {
    private val map = linkedMapOf<String, Any?>()
    private val listeners = linkedSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(map)
    override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (map[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners.add(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners.remove(listener)
    }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values?.toSet() }
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearAll = true }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearAll) map.clear()
            val changed = mutableListOf<String>()
            pending.forEach { (k, v) ->
                if (v == null) map.remove(k) else map[k] = v
                changed.add(k)
            }
            changed.forEach { k -> listeners.forEach { it.onSharedPreferenceChanged(this@InMemorySharedPreferences, k) } }
        }
    }
}
