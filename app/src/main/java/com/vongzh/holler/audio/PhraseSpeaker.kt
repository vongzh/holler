package com.vongzh.holler.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

/**
 * 文字转语音播放器（线程安全进程级单例）。
 *
 * 实现要点：
 *   1. 用系统 TextToSpeech 合成，再由 HollerEngine 定向播到车外喇叭；
 *      这里采用「TTS → AudioTrack」的方式而非 TTS 直出，
 *      原因：TTS 直出走系统默认路由（车内），无法定向车外。
 *   2. 合成音调/语速可调（对齐 Hey! 的 tts_pitch / tts_speech_rate）。
 *   3. 使用 [synthMutex] 串行化合成并校验 utteranceId，避免并发覆写监听。
 *
 * 工作流：
 *   TextToSpeech.synthesizeToFile() → 得到 wav → 解码 PCM → engine.playPcm()
 */
class PhraseSpeaker private constructor(context: Context) {

    companion object {
        private const val TAG = "Holler/Speaker"

        @Volatile
        private var instance: PhraseSpeaker? = null

        fun get(context: Context): PhraseSpeaker =
            instance ?: synchronized(this) {
                instance ?: PhraseSpeaker(context.applicationContext).also { instance = it }
            }
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val synthMutex = Mutex()
    private val initLock = Any()
    private val initWaiters = mutableListOf<(Boolean) -> Unit>()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    @Volatile
    private var initializing = false

    /** 初始化 TTS 引擎；失败后允许重试，支持任意线程调用。 */
    fun init(onReady: (Boolean) -> Unit = {}) {
        var shouldStart = false
        synchronized(initLock) {
            if (ready && tts != null) {
                onReady(true)
                return
            }
            initWaiters.add(onReady)
            if (!initializing) {
                initializing = true
                shouldStart = true
            }
        }
        if (shouldStart) {
            val createTts = Runnable {
                runCatching {
                    val instanceTts = TextToSpeech(appContext) { status ->
                        val ok = status == TextToSpeech.SUCCESS
                        if (ok) {
                            val current = tts
                            if (current != null) {
                                val res = current.setLanguage(Locale.CHINESE)
                                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                                    current.setLanguage(Locale.getDefault())
                                }
                                val currentLocale = runCatching { current.voice?.locale }.getOrNull() ?: Locale.getDefault()
                                Log.i(TAG, "TTS 引擎就绪, locale=$currentLocale")
                            }
                            ready = true
                        } else {
                            ready = false
                            runCatching { tts?.shutdown() }
                            tts = null
                            Log.e(TAG, "TTS 初始化失败, status=$status")
                        }
                        finishInitWaiters(ok)
                    }
                    tts = instanceTts
                }.onFailure {
                    Log.e(TAG, "创建 TextToSpeech 失败: ${it.message}")
                    ready = false
                    tts = null
                    finishInitWaiters(false)
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) createTts.run()
            else mainHandler.post(createTts)
        }
    }

    private fun finishInitWaiters(ok: Boolean) {
        val waiters: List<(Boolean) -> Unit>
        synchronized(initLock) {
            initializing = false
            waiters = initWaiters.toList()
            initWaiters.clear()
        }
        waiters.forEach { it(ok) }
    }

    /** 挂起等待 TTS 就绪，用于后台服务/广播冷启动。 */
    suspend fun awaitInit(timeoutMs: Long = 3500L): Boolean {
        if (ready && tts != null) return true
        val deferred = CompletableDeferred<Boolean>()
        init { deferred.complete(it) }
        return withTimeoutOrNull(timeoutMs) { deferred.await() } ?: (ready && tts != null)
    }

    val isReady: Boolean get() = ready && tts != null

    /**
     * 把文本合成为 16kHz 单声道 PCM。
     * 通过互斥锁串行执行，避免多触发源互相覆写 UtteranceProgressListener。
     */
    suspend fun synthesize(text: String, rate: Float, pitch: Float): ByteArray =
        synthMutex.withLock {
            withContext(Dispatchers.IO) {
                val engine = tts ?: return@withContext ByteArray(0)
                if (!ready) return@withContext ByteArray(0)

                engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
                engine.setPitch(pitch.coerceIn(0.5f, 2.0f))

                val done = CompletableDeferred<ByteArray>()
                val targetId = "holler_${System.nanoTime()}"
                val file = File(appContext.cacheDir, "$targetId.wav")

                Log.i(TAG, "开始合成文本: $text, rate=$rate, pitch=$pitch")
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (utteranceId == targetId) {
                            Log.i(TAG, "TTS 合成开始: $utteranceId")
                        }
                    }

                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId != null && utteranceId != targetId) return
                        Log.e(TAG, "TTS 合成错误: $utteranceId")
                        runCatching { file.delete() }
                        done.complete(ByteArray(0))
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId != null && utteranceId != targetId) return
                        Log.e(TAG, "TTS 合成错误: $utteranceId, code=$errorCode")
                        runCatching { file.delete() }
                        done.complete(ByteArray(0))
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != targetId) return
                        val fileSize = file.length()
                        Log.i(TAG, "TTS 合成完成: $utteranceId, 文件大小=${fileSize}B")
                        val pcm = runCatching { WavReader.readPcm16(file) }
                            .onFailure { Log.e(TAG, "WAV 解析失败: ${it.message}") }
                            .getOrDefault(ByteArray(0))
                        Log.i(TAG, "PCM 提取完成: ${pcm.size} 字节")
                        runCatching { file.delete() }
                        done.complete(pcm)
                    }
                })

                try {
                    val params = android.os.Bundle()
                    val r = engine.synthesizeToFile(text, params, file, targetId)
                    if (r != TextToSpeech.SUCCESS) {
                        Log.e(TAG, "synthesizeToFile 调用失败: $r")
                        runCatching { file.delete() }
                        return@withContext ByteArray(0)
                    }

                    withTimeoutOrNull(6000) { done.await() } ?: run {
                        Log.w(TAG, "TTS 合成超时")
                        runCatching { file.delete() }
                        ByteArray(0)
                    }
                } finally {
                    engine.setOnUtteranceProgressListener(null)
                }
            }
        }

    fun shutdown() {
        synchronized(initLock) {
            ready = false
            initializing = false
            val waiters = initWaiters.toList()
            initWaiters.clear()
            waiters.forEach { it(false) }
        }
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
    }
}
