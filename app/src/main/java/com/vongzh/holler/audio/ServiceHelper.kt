package com.vongzh.holler.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.util.Log

/**
 * 后台服务与接收器的公共基础设施：
 *   - 兼容 API 26+ 前台服务启动与 API 34+ ForegroundServiceType 回退
 *   - 通知渠道幂等创建与 PendingIntent 构造
 *   - 通过 LaunchIntent 打开主界面，消除 audio 包对 ui.MainActivity 的直接编译期依赖
 *   - 深浅色主题判定收敛为单一事实源
 */
internal object ServiceHelper {

    const val NOTIFY_ACCENT_COLOR = 0xFF1AE5A3.toInt()

    fun startForegroundServiceCompat(context: Context, intent: Intent, tag: String) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }.onFailure { Log.w(tag, "启动服务失败: ${it.message}") }
    }

    fun startForegroundWithFallback(
        service: Service,
        notifyId: Int,
        notification: Notification,
        primaryType: Int,
        fallbackType: Int? = null,
        tag: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                service.startForeground(notifyId, notification, primaryType)
            }.onFailure {
                Log.w(tag, "前台类型 $primaryType 启动受限，尝试回退: ${it.message}")
                if (fallbackType != null && fallbackType != primaryType) {
                    runCatching {
                        service.startForeground(notifyId, notification, fallbackType)
                    }.onFailure {
                        runCatching { service.startForeground(notifyId, notification) }
                    }
                } else {
                    runCatching { service.startForeground(notifyId, notification) }
                }
            }
        } else {
            runCatching { service.startForeground(notifyId, notification) }
                .onFailure { Log.e(tag, "startForeground 失败: ${it.message}") }
        }
    }

    fun ensureNotificationChannel(
        context: Context,
        channelId: String,
        name: String,
        importance: Int = NotificationManager.IMPORTANCE_LOW,
        description: String? = null,
        showBadge: Boolean = false,
        silent: Boolean = false,
        deleteLegacyId: String? = null,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (deleteLegacyId != null) {
            runCatching { nm.deleteNotificationChannel(deleteLegacyId) }
        }
        if (nm.getNotificationChannel(channelId) == null) {
            val ch = NotificationChannel(channelId, name, importance).apply {
                if (description != null) this.description = description
                setShowBadge(showBadge)
                if (silent) {
                    setSound(null, null)
                    enableVibration(false)
                }
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun servicePendingIntent(
        context: Context,
        requestCode: Int,
        serviceClass: Class<out Service>,
        action: String,
    ): PendingIntent {
        val intent = Intent(context, serviceClass).setAction(action)
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun launchMainPendingIntent(context: Context, requestCode: Int = 0): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        } ?: return null
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun resolveIsDarkTheme(context: Context, themeMode: Int): Boolean {
        val isSystemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return when (themeMode) {
            1 -> false
            2 -> true
            else -> isSystemDark
        }
    }
}
