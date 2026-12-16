package com.vongzh.holler.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 日志关键词触发服务。
 *
 * 对齐 Hey! 的 LogcatTriggerService（Manifest 描述：
 * "Monitors system logcat for keyword to trigger talk"）。
 *
 * 场景：车机在倒车 / 碰撞预警 / 车道偏离时，系统会在 logcat 打特定日志。
 * 抓到关键词 → 自动播报对应喊话，实现「车自己会喊」。
 *
 * ⚠ 权限现实（必须诚实说明）：
 *   读系统 logcat 需要 android.permission.READ_LOGS，
 *   这是 signature|privileged 级权限，**普通 App 申请不生效**。
 *   Hey! 的解法是引导用户 adb 授权，Holler 同样：
 *
 *     1) 有 READ_LOGS 权限（adb 授权过）→ 读全系统日志 ✅
 *     2) 无权限 → 退化为读本应用日志（logcat -s Holler:*）⚠ 有限
 *
 *   adb 授权命令（用户需在 PC 上执行一次）：
 *     adb shell pm grant com.vongzh.holler android.permission.READ_LOGS
 *
 * 实现方式：
 *   用 Runtime.exec 起 `logcat` 子进程（对齐 Hey! 的子进程思路），
 *   逐行读，命中关键词就触发喊话。相比 Logcat.read 类库更轻。
 */
class LogcatTriggerService : Service() {

    companion object {
        private const val TAG = "Holler/Logcat"
        private const val CHANNEL_ID = "holler_logcat"
        private const val NOTIFY_ID = 1003

        @Volatile
        var running = false
            private set

        /**
         * 触发后的冷却时间（秒）。
         *
         * Hey! 固定 8 秒；Holler 做成可配置 —— 不同关键词的日志密度差异很大，
         * 「碰撞」这类事件一次就够，而某些系统日志可能刷屏。
         * 实际取值从 PhraseStore.logcatCooldownSec 读。
         */
        private const val DEFAULT_COOLDOWN_MS = 8000L

        fun start(context: android.content.Context) {
            val i = Intent(context, LogcatTriggerService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(i)
                } else {
                    context.startService(i)
                }
            }.onFailure { Log.w(TAG, "启动日志触发服务失败: ${it.message}") }
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, LogcatTriggerService::class.java))
        }

        /**
         * 检查是否具备系统日志读取权限。
         * 注意：即使返回 false，服务仍可运行（只是只能看到本应用日志）。
         */
        fun hasLogPermission(context: android.content.Context): Boolean =
            context.checkSelfPermission(android.Manifest.permission.READ_LOGS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED

        /** 给用户的授权引导命令（显示在设置页） */
        fun grantCommand(pkg: String) =
            "adb shell pm grant $pkg android.permission.READ_LOGS"
    }

    private lateinit var store: PhraseStore
    private lateinit var engine: HollerEngine
    private lateinit var speaker: PhraseSpeaker
    private lateinit var prefs: SharedPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null
    private var process: Process? = null

    @Volatile
    private var cachedKeyword: String = ""

    @Volatile
    private var cachedCooldownMs: Long = DEFAULT_COOLDOWN_MS

    @Volatile
    private var lastTriggerAt = 0L

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PhraseStore.KEY_LOGCAT_KEYWORD || key == PhraseStore.KEY_LOGCAT_COOLDOWN) {
            cachedKeyword = store.logcatKeyword
            cachedCooldownMs = (store.logcatCooldownSec * 1000L).coerceAtLeast(DEFAULT_COOLDOWN_MS / 2)
            if (key == PhraseStore.KEY_LOGCAT_KEYWORD) {
                updateNotification()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = PhraseStore(this)
        engine = HollerEngine.get(this)
        speaker = PhraseSpeaker.get(this)
        prefs = applicationContext.getSharedPreferences(PhraseStore.PREF, Context.MODE_PRIVATE)
        cachedKeyword = store.logcatKeyword
        cachedCooldownMs = (store.logcatCooldownSec * 1000L).coerceAtLeast(DEFAULT_COOLDOWN_MS / 2)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        engine.ensureConfigured(store)
        startForegroundSafely()
        startWatch()
        running = true
        Log.i(TAG, "日志关键词触发监听中（关键词=$cachedKeyword）")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    // ------------------------------------------------------------------
    // 日志监听
    // ------------------------------------------------------------------

    private fun startWatch() {
        watchJob?.cancel()
        watchJob = scope.launch {
            // TTS 引擎初始化需要时间，这里后台等待就绪（不阻塞日志监听）
            if (speaker.awaitInit(5000L)) {
                Log.i(TAG, "TTS 就绪，命中关键词可播报文本")
            } else {
                Log.w(TAG, "TTS 未就绪，命中关键词退化为提示音")
            }

            val allowed = hasLogPermission(this@LogcatTriggerService)
            if (!allowed) {
                Log.w(TAG, "无 READ_LOGS 权限，仅监听本应用日志。请执行: " +
                    grantCommand(packageName))
            }

            // -T 1 仅监听启动后的新日志，避免把启动前历史日志当成当前触发事件
            val cmd = if (allowed) {
                arrayOf("logcat", "-v", "brief", "-T", "1", "*:I", "*:W", "*:E")
            } else {
                arrayOf("logcat", "-v", "brief", "-T", "1", "-s", "Holler:*")
            }

            try {
                val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
                process = p
                var skippedBanner = false
                BufferedReader(InputStreamReader(p.inputStream)).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        // -T 1 会先吐出一条历史末尾行或分割线，跳过首条历史样本后再实时触发
                        if (!skippedBanner) {
                            skippedBanner = true
                            continue
                        }
                        onLogLine(line)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "日志监听异常: ${e.message}", e)
            } finally {
                runCatching { process?.destroy() }
                process = null
            }
        }
    }

    private fun onLogLine(line: String) {
        // 屏蔽自身触发日志与 TTS 合成日志，防止关键词自激循环
        if (line.contains(TAG) || line.contains("Holler/Speaker")) return
        val kw = cachedKeyword
        if (kw.isBlank()) return
        if (!line.contains(kw, ignoreCase = true)) return

        // 冷却时间可配置（对齐 Hey! 的 8s 默认值）
        val now = System.currentTimeMillis()
        if (now - lastTriggerAt < cachedCooldownMs) {
            Log.d(TAG, "命中但处于冷却期，忽略")
            return
        }
        lastTriggerAt = now

        Log.i(TAG, "命中关键词，准备触发播报: ${line.take(120)}")
        speakTriggered()
    }

    /**
     * 触发喊话：优先播 TTS 文本，其次播提示音。
     * 播报内容取自条目列表中「启动时播放」的那条；
     * 若是倒车类触发，用户通常会把它设成「车辆正在倒车，请保持安全距离」。
     */
    private fun speakTriggered() {
        val items = store.items()
        if (items.isEmpty()) {
            scope.launch {
                engine.ensureConfigured(store)
                engine.playHintBeep(760.0)
            }
            return
        }
        val target = items.firstOrNull { it.id == store.launchIndex } ?: items.first()

        // 用服务自身的 scope：onDestroy 时统一取消，不会泄漏
        scope.launch {
            val spoken = engine.speakText(target.text, store, speaker)
            if (spoken) {
                Log.i(TAG, "已播报触发语")
            } else {
                engine.playHintBeep(760.0)
            }
        }
    }

    // ------------------------------------------------------------------
    // 生命周期
    // ------------------------------------------------------------------

    override fun onDestroy() {
        running = false
        runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) }
        watchJob?.cancel()
        runCatching { process?.destroy() }
        process = null
        scope.cancel()
        Log.i(TAG, "日志触发服务已停止")
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID) else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder
            .setContentTitle("Holler 日志触发")
            .setContentText("监听「$cachedKeyword」以自动喊话")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFY_ID, buildNotification())
    }

    private fun startForegroundSafely() {
        createChannel()
        val n = buildNotification()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFY_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFY_ID, n)
            }
        }.onFailure { Log.e(TAG, "startForeground 失败: ${it.message}") }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "Holler 日志触发", NotificationManager.IMPORTANCE_LOW
                ).apply { description = "监听系统日志关键词自动喊话" }
            )
        }
    }
}
