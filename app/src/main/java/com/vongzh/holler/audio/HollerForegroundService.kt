package com.vongzh.holler.audio

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 喊话保活与通知栏快捷控制服务。
 *
 * 核心职责：
 *   1. 前台保活：保持进程前台状态，防止车机休眠策略或省电机制冻结喊话通道；
 *   2. 通知栏快捷控制：车主无需打开应用或使用悬浮窗，从中控顶栏下拉通知中心即可：
 *      - 一键播报当前选中的交通快捷语（如“请关闭远光灯”、“车辆倒车请避让”）；
 *      - 一键点击录音，再次点击停止并发送至车外扬声器；
 *      - 实时感知录音/播报状态，实现零遮挡中控屏幕的原生级车机交互。
 */
class HollerForegroundService : Service(), HollerEngine.Listener {

    companion object {
        private const val TAG = "Holler/Fg"
        private const val CHANNEL_ID = "holler_service_v2"
        private const val NOTIFY_ID = 1001

        const val ACTION_UPDATE = "com.vongzh.holler.action.UPDATE_NOTIFICATION"
        const val ACTION_PLAY_PHRASE = "com.vongzh.holler.action.FG_PLAY_PHRASE"
        const val ACTION_START_TALK = "com.vongzh.holler.action.FG_START_TALK"
        const val ACTION_STOP_TALK = "com.vongzh.holler.action.FG_STOP_TALK"

        fun start(context: Context) {
            ServiceHelper.startForegroundServiceCompat(
                context,
                Intent(context, HollerForegroundService::class.java),
                TAG,
            )
        }

        /**
         * 当快捷语切换或设置修改时调用，即时刷新通知栏内容
         */
        fun update(context: Context) {
            val intent = Intent(context, HollerForegroundService::class.java).apply {
                action = ACTION_UPDATE
            }
            ServiceHelper.startForegroundServiceCompat(context, intent, TAG)
        }
    }

    private lateinit var engine: HollerEngine
    private lateinit var store: PhraseStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentStage = HollerEngine.Stage.IDLE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        engine = HollerEngine.get(this)
        store = PhraseStore(this)
        engine.ensureConfigured(store)
        scope.launch { PhraseSpeaker.get(this@HollerForegroundService).init() }
        engine.registerListener(this)

        createChannel()
        val notification = buildNotification()
        startForegroundCompat(notification, includeMic = false)
        Log.i(TAG, "喊话前台通知服务已启动")
    }

    private fun startForegroundCompat(notification: Notification, includeMic: Boolean) {
        val hasMic = includeMic && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val primary = if (hasMic) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        ServiceHelper.startForegroundWithFallback(
            service = this,
            notifyId = NOTIFY_ID,
            notification = notification,
            primaryType = primary,
            fallbackType = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            tag = TAG,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> refreshNotification()
            ACTION_PLAY_PHRASE -> {
                scope.launch {
                    engine.speakLaunchPhrase(
                        store = store,
                        speaker = PhraseSpeaker.get(this@HollerForegroundService),
                        fallbackBeepHz = 720.0,
                    )
                }
            }
            ACTION_START_TALK -> {
                engine.ensureConfigured(store)
                startForegroundCompat(buildNotification(), includeMic = true)
                engine.startRecording()
            }
            ACTION_STOP_TALK -> {
                if (engine.isRecording) {
                    scope.launch { engine.stopAndPlay() }
                }
            }
        }
        return START_STICKY
    }

    override fun onStageChanged(stage: HollerEngine.Stage) {
        currentStage = stage
        refreshNotification()
    }

    private fun refreshNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFY_ID, buildNotification())
    }

    private fun createChannel() {
        ServiceHelper.ensureNotificationChannel(
            context = this,
            channelId = CHANNEL_ID,
            name = "Holler 车外喊话控制",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
            description = "车外喊话快捷操作与前台保活",
            showBadge = true,
            silent = true,
            deleteLegacyId = "holler_service",
        )
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        ServiceHelper.launchMainPendingIntent(this, requestCode = 0)?.let {
            builder.setContentIntent(it)
        }

        builder.setSmallIcon(com.vongzh.holler.R.drawable.ic_stat_holler)
            .setColor(ServiceHelper.NOTIFY_ACCENT_COLOR)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)

        val currentPhrase = store.resolvePreferredPhrase()?.text ?: "前方施工，请减速慢行"

        if (!store.notifyQuickActions) {
            // 用户关闭了快捷控制，仅保留基础保活通知
            return builder
                .setContentTitle("Holler 车外喊话")
                .setContentText("服务待命中 · 点击打开控制台")
                .build()
        }

        when (currentStage) {
            HollerEngine.Stage.IDLE -> {
                builder.setContentTitle("Holler 车外喊话 · 待命")
                builder.setContentText("快捷语: $currentPhrase")

                val playPending = ServiceHelper.servicePendingIntent(this, 101, HollerForegroundService::class.java, ACTION_PLAY_PHRASE)
                val recordPending = ServiceHelper.servicePendingIntent(this, 102, HollerForegroundService::class.java, ACTION_START_TALK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    builder.addAction(
                        Notification.Action.Builder(
                            android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_play),
                            "播报快捷语",
                            playPending
                        ).build()
                    )
                    builder.addAction(
                        Notification.Action.Builder(
                            android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_btn_speak_now),
                            "开始录音",
                            recordPending
                        ).build()
                    )
                }
            }

            HollerEngine.Stage.RECORDING -> {
                builder.setContentTitle("Holler 车外喊话 · 正在录音")
                builder.setContentText("请对麦克风说话，点击下方按钮完成并发送")

                val stopPending = ServiceHelper.servicePendingIntent(this, 103, HollerForegroundService::class.java, ACTION_STOP_TALK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    builder.addAction(
                        Notification.Action.Builder(
                            android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                            "停止并对外发送",
                            stopPending
                        ).build()
                    )
                }
            }

            HollerEngine.Stage.PLAYING -> {
                builder.setContentTitle("Holler 车外喊话 · 正在车外播报")
                builder.setContentText("音频正定向输出至车外扬声器...")
            }
        }

        return builder.build()
    }

    override fun onDestroy() {
        engine.unregisterListener(this)
        scope.cancel()
        super.onDestroy()
        Log.i(TAG, "喊话前台通知服务已退出")
    }
}
