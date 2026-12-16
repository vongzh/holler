package com.vongzh.holler.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.vongzh.holler.ui.FloatingTalkView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 外部命令接收器。
 *
 * 对齐 Hey! 的 HeyCommandReceiver，三个 action 完全一致：
 *   com.vongzh.holler.action.START_TALK   开始喊话（按下）
 *   com.vongzh.holler.action.STOP_TALK    结束喊话（松开 → 定向外放）
 *   com.vongzh.holler.action.TOGGLE_TALK  切换（按一下开，再按一下关）
 *
 * 用途：
 *   - 方控按键映射（方向盘自定义键 → 发广播）
 *   - 第三方 App / 自动化工具（Tasker、MacroDroid）联动
 *   - adb 手动触发：adb shell am broadcast -a com.vongzh.holler.action.START_TALK
 *
 * 为什么用广播而不是 AIDL：
 *   广播是 Android 最松耦合的跨应用触发方式，
 *   不需要对方集成 SDK，车机上最实用。
 */
class HollerCommandReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "Holler/Cmd"

        const val ACTION_START = "com.vongzh.holler.action.START_TALK"
        const val ACTION_STOP = "com.vongzh.holler.action.STOP_TALK"
        const val ACTION_TOGGLE = "com.vongzh.holler.action.TOGGLE_TALK"
        const val ACTION_PLAY_PHRASE = "com.vongzh.holler.action.PLAY_PHRASE"
        const val ACTION_SHOW_FLOATING = "com.vongzh.holler.action.SHOW_FLOATING"
        const val ACTION_HIDE_FLOATING = "com.vongzh.holler.action.HIDE_FLOATING"
        const val ACTION_EXPAND_FLOATING = "com.vongzh.holler.action.EXPAND_FLOATING"
        const val ACTION_COLLAPSE_FLOATING = "com.vongzh.holler.action.COLLAPSE_FLOATING"
        const val ACTION_SET_THEME_MODE = "com.vongzh.holler.action.SET_THEME_MODE"
        const val ACTION_SET_DOCK_STYLE = "com.vongzh.holler.action.SET_DOCK_STYLE"

        /** 携带文本时直接 TTS 播放该文本（可扩展能力，需在设置中显式允许） */
        const val EXTRA_TEXT = "text"
        private const val MAX_EXTERNAL_TEXT_LEN = 200
        private const val BROADCAST_TIMEOUT_MS = 8500L
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val store = PhraseStore(context)
        if (!store.allowExternalBroadcast) {
            Log.w(TAG, "已拒绝外部广播（需在设置开启「允许外部广播触发」）: $action")
            return
        }
        Log.i(TAG, "收到外部命令: $action")

        val engine = HollerEngine.get(context)
        engine.ensureConfigured(store)

        when (action) {
            ACTION_START -> {
                if (!engine.startRecording()) {
                    Log.w(TAG, "START_TALK 失败（可能无权限或正在播放）")
                }
            }

            ACTION_STOP -> {
                if (engine.isRecording) {
                    // 广播接收器生命周期极短（约 10s），必须用 goAsync 保活并限制超时防 ANR
                    val pending = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                        try {
                            withTimeoutOrNull(BROADCAST_TIMEOUT_MS) { engine.stopAndPlay() }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }

            ACTION_TOGGLE -> {
                if (engine.isRecording) {
                    val pending = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                        try {
                            withTimeoutOrNull(BROADCAST_TIMEOUT_MS) { engine.stopAndPlay() }
                        } finally {
                            pending.finish()
                        }
                    }
                } else {
                    engine.startRecording()
                }
            }

            ACTION_PLAY_PHRASE -> {
                val items = store.items()
                val target = items.firstOrNull { it.id == store.launchIndex } ?: items.firstOrNull()
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                            if (target != null) {
                                val spoken = engine.speakText(target.text, store, PhraseSpeaker.get(context))
                                if (!spoken) engine.playHintBeep(720.0)
                            } else {
                                engine.playHintBeep(720.0)
                            }
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_SHOW_FLOATING -> {
                FloatingTalkService.start(context)
            }

            ACTION_HIDE_FLOATING -> {
                FloatingTalkService.stop(context)
            }

            ACTION_EXPAND_FLOATING -> {
                FloatingTalkService.expand(context)
            }

            ACTION_COLLAPSE_FLOATING -> {
                FloatingTalkService.collapse(context)
            }

            ACTION_SET_THEME_MODE -> {
                val mode = intent.getIntExtra("mode", 0).coerceIn(0, 2)
                store.themeMode = mode
                val isSystemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val dark = when (mode) {
                    1 -> false
                    2 -> true
                    else -> isSystemDark
                }
                FloatingTalkService.instance?.let { svc ->
                    Handler(Looper.getMainLooper()).post {
                        svc.view?.isDarkTheme = dark
                        svc.view?.invalidate()
                    }
                }
            }

            ACTION_SET_DOCK_STYLE -> {
                val styleStr = intent.getStringExtra("style") ?: "PEBBLE"
                val style: FloatingTalkView.DockStyle = runCatching {
                    FloatingTalkView.DockStyle.valueOf(styleStr)
                }.getOrDefault(FloatingTalkView.DockStyle.PEBBLE)
                FloatingTalkService.instance?.let { svc ->
                    Handler(Looper.getMainLooper()).post {
                        svc.view?.dockStyle = style
                        if (svc.view?.mode != FloatingTalkView.Mode.EXPANDED) {
                            svc.view?.collapseToDock()
                        } else {
                            svc.view?.invalidate()
                        }
                    }
                }
            }

            else -> {
                if (!store.allowExternalTextBroadcast) {
                    Log.w(TAG, "已拒绝任意文本外部广播（需在设置开启「允许外部任意文本播报」）: $action")
                    return
                }
                // 支持直接携带文本朗读（严格限长并用全局 TTS 单例）
                val text = intent.getStringExtra(EXTRA_TEXT)?.trim()?.take(MAX_EXTERNAL_TEXT_LEN)
                if (!text.isNullOrBlank()) {
                    val pending = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                        try {
                            withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                                val spoken = engine.speakText(text, store, PhraseSpeaker.get(context))
                                if (!spoken) engine.playHintBeep(720.0)
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
        }
    }
}
