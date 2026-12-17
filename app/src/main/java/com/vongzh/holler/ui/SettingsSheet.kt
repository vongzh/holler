package com.vongzh.holler.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.EditText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.vongzh.holler.audio.AudioRouteResolver
import com.vongzh.holler.audio.FloatingTalkService
import com.vongzh.holler.audio.HollerEngine
import com.vongzh.holler.audio.HollerForegroundService
import com.vongzh.holler.audio.LogcatTriggerService
import com.vongzh.holler.audio.PhraseStore
import com.vongzh.holler.ui.theme.HollerShapes
import com.vongzh.holler.ui.theme.HollerSpacing
import com.vongzh.holler.ui.theme.HollerTheme
import com.vongzh.holler.ui.theme.HollerType

private enum class DialogKind { NONE, KEYWORD }

private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
) {
    GENERAL("外观与播报", Icons.Rounded.Tune),
    PHRASES("快捷语库", Icons.Rounded.Bolt),
    TRIGGERS("悬浮与联动", Icons.Rounded.AutoAwesome),
    AUDIO("音频与自检", Icons.AutoMirrored.Rounded.VolumeUp),
    ABOUT("关于与安全", Icons.Rounded.Info),
}

/** Flyme Auto 风格系统设置浮层面板（无黑遮罩、柔和分栏留白）。 */
@Composable
internal fun SettingsDialog(
    visible: Boolean,
    context: Context,
    store: PhraseStore,
    engine: HollerEngine,
    route: AudioRouteResolver.RouteInfo?,
    onReresolve: () -> AudioRouteResolver.RouteInfo,
    onPhrasesChanged: () -> Unit,
    onHint: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = HollerTheme.colors.BgBase.luminance() < 0.5f
    val sheetBg = if (isDark) Color(0xFF101822) else Color(0xFFF3F6FA)
    val sheetBorder = if (isDark) HollerTheme.colors.Stroke else Color.White.copy(alpha = 0.92f)

    HollerModalSheet(
        visible = visible,
        onDismiss = onDismiss,
        cornerRadius = 28.dp,
        shadowElevation = 28.dp,
        containerColor = sheetBg,
        borderColor = sheetBorder,
        scrimColor = Color.Transparent,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        cardModifier = Modifier
            .widthIn(max = 980.dp)
            .fillMaxWidth(0.90f)
            .heightIn(max = 640.dp)
            .fillMaxHeight(0.88f),
    ) {
        HollerSheetHeader(
            title = "系统设置",
            subtitle = "座舱喊话偏好 · 语音库 · 音频通道",
            onDismiss = onDismiss,
            icon = Icons.Rounded.Settings,
            titleSize = 19.sp,
            closeButtonSize = 34.dp,
        )
        Spacer(Modifier.height(18.dp))
        Box(Modifier.weight(1f)) {
            SettingsPage(
                context = context,
                store = store,
                engine = engine,
                route = route,
                onReresolve = onReresolve,
                onPhrasesChanged = onPhrasesChanged,
                onHint = onHint,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPage(
    context: Context,
    store: PhraseStore,
    engine: HollerEngine,
    route: AudioRouteResolver.RouteInfo?,
    onReresolve: () -> AudioRouteResolver.RouteInfo,
    onPhrasesChanged: () -> Unit,
    onHint: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var selectedCategory by remember { mutableStateOf(SettingsCategory.GENERAL) }

    var floating by remember { mutableStateOf(FloatingTalkService.running) }
    var logcat by remember { mutableStateOf(LogcatTriggerService.running) }
    var keyword by remember { mutableStateOf(store.logcatKeyword) }
    var cooldown by remember { mutableFloatStateOf(store.logcatCooldownSec.toFloat()) }
    var themeModeState by remember { mutableIntStateOf(store.themeMode) }

    var rate by remember { mutableFloatStateOf(store.speechRate) }
    var pitch by remember { mutableFloatStateOf(store.pitch) }
    var chime by remember { mutableStateOf(store.chimeEnabled) }
    var repeatCount by remember { mutableIntStateOf(store.repeatCount) }
    var phraseListItems by remember { mutableStateOf(store.items()) }

    var alpha by remember { mutableFloatStateOf(store.floatingAlpha) }
    var floatSize by remember { mutableFloatStateOf(store.floatingSize.toFloat()) }

    var notifyQuick by remember { mutableStateOf(store.notifyQuickActions) }
    var bootAuto by remember { mutableStateOf(store.bootAutoStart) }
    var launchAutoPlay by remember { mutableStateOf(store.launchAutoPlay) }
    var allowBroadcast by remember { mutableStateOf(store.allowExternalBroadcast) }
    var allowBroadcastText by remember { mutableStateOf(store.allowExternalTextBroadcast) }
    var selectedUsage by remember { mutableIntStateOf(store.usageOverride) }
    var hasLogPerm by remember { mutableStateOf(LogcatTriggerService.hasLogPermission(context)) }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                floating = FloatingTalkService.running
                logcat = LogcatTriggerService.running
                hasLogPerm = LogcatTriggerService.hasLogPermission(context)
                launchAutoPlay = store.launchAutoPlay
                allowBroadcast = store.allowExternalBroadcast
                allowBroadcastText = store.allowExternalTextBroadcast
                selectedUsage = store.usageOverride
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    var dialogKind by remember { mutableStateOf(DialogKind.NONE) }
    var editingPhraseItem by remember { mutableStateOf<PhraseStore.Item?>(null) }
    var isAddingPhrase by remember { mutableStateOf(false) }

    val notifyPhrasesUpdated = {
        phraseListItems = store.items()
        onPhrasesChanged()
        HollerForegroundService.update(context)
        FloatingTalkService.refreshAppearance(context)
    }

    val storagePerm = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val ok = Settings.canDrawOverlays(context)
        if (ok) {
            store.floatingEnabled = true
            FloatingTalkService.start(context)
            floating = true
            onHint("悬浮按钮已启动")
        } else {
            floating = false
            store.floatingEnabled = false
            onHint("未授予悬浮窗权限")
        }
    }

    val renderCategoryContent: @Composable (Modifier) -> Unit = { paneModifier ->
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 20 }) togetherWith
                    fadeOut(tween(120))
            },
            label = "settingsCategoryPane",
            modifier = paneModifier,
        ) { category ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(HollerSpacing.CardGap),
            ) {
                when (category) {
                    SettingsCategory.GENERAL -> {
                        item {
                            HollerCard(title = "外观与主题") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("界面模式", color = HollerTheme.colors.TextPrimary, fontSize = HollerType.Body)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("跟随系统", "浅色", "深色").forEachIndexed { index, label ->
                                            val selected = themeModeState == index
                                            Box(
                                                modifier = Modifier
                                                    .clip(HollerShapes.Control)
                                                    .background(if (selected) HollerTheme.colors.AccentSoft else Color.Transparent)
                                                    .border(
                                                        1.dp,
                                                        if (selected) HollerTheme.colors.Accent else HollerTheme.colors.Stroke,
                                                        HollerShapes.Control,
                                                    )
                                                    .clickable {
                                                        store.themeMode = index
                                                        themeModeState = index
                                                        onHint("界面模式已更改为：$label")
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    label,
                                                    color = if (selected) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
                                                    fontSize = HollerType.Caption,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            HollerCard(title = "快捷语播报参数", subtitle = "TTS 语音生成与防喧扰配置") {
                                HollerSlider(
                                    value = rate,
                                    onValueChange = {
                                        rate = it
                                        store.speechRate = it
                                    },
                                    range = 0.5f..2.0f,
                                    valueLabel = "语速 ${"%.1f".format(rate)}",
                                )
                                Spacer(Modifier.height(6.dp))
                                HollerSlider(
                                    value = pitch,
                                    onValueChange = {
                                        pitch = it
                                        store.pitch = it
                                    },
                                    range = 0.5f..2.0f,
                                    valueLabel = "音调 ${"%.1f".format(pitch)}",
                                )
                                Spacer(Modifier.height(14.dp))
                                ToggleRow(
                                    title = "优雅提示前导音（叮咚）",
                                    desc = "播报前先响一声轻柔和弦提示音，更显文明礼貌",
                                    checked = chime,
                                    onCheckedChange = {
                                        chime = it
                                        store.chimeEnabled = it
                                        onHint(if (it) "已开启前导提示音" else "已关闭前导提示音")
                                    },
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("自动连播次数", color = HollerTheme.colors.TextPrimary, fontSize = HollerType.Body)
                                        Text("在嘈杂路况下可自动重复 2 次或 3 次", color = HollerTheme.colors.TextSecondary, fontSize = HollerType.Caption)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1, 2, 3).forEach { count ->
                                            HollerChip(
                                                label = "${count}次",
                                                selected = repeatCount == count,
                                                onClick = {
                                                    repeatCount = count
                                                    store.repeatCount = count
                                                    onHint("已设置自动连播 ${count} 次")
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsCategory.PHRASES -> {
                        item {
                            HollerCard(title = "快捷语库管理", subtitle = "共 ${phraseListItems.size} 条") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    phraseListItems.forEach { item ->
                                        val isLaunch = store.launchIndex == item.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(HollerShapes.Control)
                                                .background(HollerTheme.colors.BgBase.copy(alpha = 0.5f))
                                                .border(BorderStroke(1.dp, HollerTheme.colors.Stroke), HollerShapes.Control)
                                                .clickable { editingPhraseItem = item }
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                item.text,
                                                color = HollerTheme.colors.TextPrimary,
                                                fontSize = HollerType.Body,
                                                fontWeight = FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp),
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                CircleIconButton(
                                                    icon = if (isLaunch) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = if (isLaunch) "取消常用快捷语" else "设为常用快捷语",
                                                    tint = if (isLaunch) Color(0xFFFFB300) else HollerTheme.colors.TextSecondary.copy(alpha = 0.45f),
                                                    iconSize = 20.dp,
                                                    onClick = {
                                                        store.launchIndex = if (isLaunch) -1L else item.id
                                                        notifyPhrasesUpdated()
                                                        onHint(if (isLaunch) "已取消常用快捷语" else "已设为常用快捷语：${item.text}")
                                                    },
                                                )
                                                CircleIconButton(
                                                    icon = Icons.Rounded.Edit,
                                                    contentDescription = "编辑快捷短语",
                                                    tint = HollerTheme.colors.TextSecondary,
                                                    onClick = { editingPhraseItem = item },
                                                )
                                                CircleIconButton(
                                                    icon = Icons.Rounded.Delete,
                                                    contentDescription = "删除",
                                                    tint = HollerTheme.colors.DangerText,
                                                    onClick = {
                                                        store.remove(item.id)
                                                        notifyPhrasesUpdated()
                                                        onHint("已删除快捷语")
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        HollerButton("添加快捷短语", primary = true, modifier = Modifier.weight(1f), onClick = {
                                            isAddingPhrase = true
                                        })
                                        HollerButton("恢复预置常用语料", primary = false, modifier = Modifier.weight(1f), onClick = {
                                            store.reset()
                                            notifyPhrasesUpdated()
                                            onHint("已恢复预置语料")
                                        })
                                    }
                                }
                            }
                        }
                    }

                    SettingsCategory.TRIGGERS -> {
                        item {
                            HollerCard(title = "快捷触发方式", subtitle = "通知栏快捷控制 / 桌面悬浮按钮") {
                                ToggleRow(
                                    title = "下拉通知中心快捷卡片",
                                    desc = "在中控顶栏下滑展开的通知中心常驻快捷控制面板，支持一键播报与录音（注：Android系统机制限制顶栏仅支持下拉抽屉展示通知）",
                                    checked = notifyQuick,
                                    onCheckedChange = { want ->
                                        store.notifyQuickActions = want
                                        notifyQuick = want
                                        HollerForegroundService.update(context)
                                        onHint(if (want) "已开启下拉通知中心快捷卡片" else "已关闭下拉通知中心卡片")
                                    },
                                )

                                Spacer(Modifier.height(12.dp))

                                ToggleRow(
                                    title = "车机常驻悬浮控制",
                                    desc = "Flyme Auto 2.0 旗舰车规级微晶控制岛：常驻顶栏/贴边收纳/一触即喊",
                                    checked = floating,
                                    onCheckedChange = { want ->
                                        if (!want) {
                                            store.floatingEnabled = false
                                            FloatingTalkService.stop(context)
                                            floating = false
                                            onHint("悬浮按钮已停止")
                                        } else if (Settings.canDrawOverlays(context)) {
                                            store.floatingEnabled = true
                                            FloatingTalkService.start(context)
                                            floating = true
                                            onHint("悬浮按钮已启动")
                                        } else {
                                            onHint("请先授予「显示在其他应用上层」权限")
                                            storagePerm.launch(
                                                Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}"),
                                                )
                                            )
                                        }
                                    },
                                )

                                if (floating) {
                                    Spacer(Modifier.height(14.dp))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = HollerTheme.colors.Brand,
                                        border = BorderStroke(1.dp, HollerTheme.colors.Stroke),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .background(HollerTheme.colors.Accent, CircleShape),
                                                )
                                                Text(
                                                    "贴边灵动悬浮图标",
                                                    color = HollerTheme.colors.TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                "支持全屏自由拖动，松手自动贴边收纳；轻触图标立即展开，支持按住快速喊话与快捷常用语播报，8 秒闲置自动收纳。",
                                                color = HollerTheme.colors.TextSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(14.dp))
                                    HollerSlider(
                                        value = alpha,
                                        onValueChange = {
                                            alpha = it
                                            store.floatingAlpha = it
                                            FloatingTalkService.refreshAppearance(context)
                                        },
                                        range = 0.3f..1f,
                                        valueLabel = "${(alpha * 100).toInt()}%",
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text("悬浮透明度", color = HollerTheme.colors.TextSecondary, fontSize = HollerType.Caption)
                                    Spacer(Modifier.height(10.dp))
                                    HollerSlider(
                                        value = floatSize,
                                        onValueChange = {
                                            floatSize = it
                                            store.floatingSize = it.toInt()
                                            FloatingTalkService.refreshAppearance(context)
                                        },
                                        range = 44f..80f,
                                        valueLabel = "${floatSize.toInt()}dp",
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text("悬浮图标基准尺寸", color = HollerTheme.colors.TextSecondary, fontSize = HollerType.Caption)
                                }
                            }
                        }

                        item {
                            HollerCard(title = "系统与启动行为", subtitle = "开机自启 / 启动自动播报") {
                                ToggleRow(
                                    title = "车机点火开机自启",
                                    desc = "车机通电点火或启动后自动常驻后台与通知栏，随时待命，无需手动点开 App",
                                    checked = bootAuto,
                                    onCheckedChange = {
                                        store.bootAutoStart = it
                                        bootAuto = it
                                        onHint(if (it) "已开启车机开机自启" else "已关闭开机自启")
                                    },
                                )

                                Spacer(Modifier.height(12.dp))

                                ToggleRow(
                                    title = "应用启动时自动播报",
                                    desc = "打开应用后自动播报「★ 标记」的那条快捷语。" +
                                        "车机上开机对外喊话容易打扰，默认关闭，请按需开启",
                                    checked = launchAutoPlay,
                                    onCheckedChange = {
                                        store.launchAutoPlay = it
                                        launchAutoPlay = it
                                        onHint(if (it) "已开启：启动后自动播报一次" else "已关闭自动播报")
                                    },
                                )
                            }
                        }

                        item {
                            HollerCard(title = "日志关键词触发", subtitle = "系统事件自动喊话") {
                                ToggleRow(
                                    title = "启用日志监听",
                                    desc = "命中关键词自动播报快捷语，冷却 ${cooldown.toInt()} 秒",
                                    checked = logcat,
                                    onCheckedChange = { want ->
                                        if (want) {
                                            store.logcatTriggerEnabled = true
                                            LogcatTriggerService.start(context)
                                            logcat = true
                                            onHint(
                                                if (LogcatTriggerService.hasLogPermission(context))
                                                    "日志监听已启动（全系统）"
                                                else "已启动，但仅能读本应用日志，请见下方授权命令"
                                            )
                                        } else {
                                            store.logcatTriggerEnabled = false
                                            LogcatTriggerService.stop(context)
                                            logcat = false
                                            onHint("日志监听已停止")
                                        }
                                    },
                                )
                                Spacer(Modifier.height(12.dp))
                                LabelValueRow("触发关键词", keyword)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf("请倒车", "碰撞", "行人", "车道偏离").forEach { k ->
                                        HollerChip(label = k, selected = keyword == k) {
                                            keyword = k
                                            store.logcatKeyword = k
                                            onHint("关键词已设为「$k」")
                                        }
                                    }
                                    HollerChip(label = "自定义…", selected = false) {
                                        dialogKind = DialogKind.KEYWORD
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                HollerSlider(
                                    value = cooldown,
                                    onValueChange = {
                                        cooldown = it
                                        store.logcatCooldownSec = it.toInt()
                                    },
                                    range = 3f..60f,
                                    valueLabel = "${cooldown.toInt()}s",
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "触发冷却（避免一次事件狂播）",
                                    color = HollerTheme.colors.TextSecondary,
                                    fontSize = HollerType.Caption,
                                )
                                Spacer(Modifier.height(12.dp))
                                val granted = hasLogPerm
                                LabelValueRow(
                                    label = "系统日志权限",
                                    value = if (granted) "已授予" else "未授予（需 adb 一次）",
                                    valueColor = if (granted) HollerTheme.colors.AccentText else HollerTheme.colors.DangerText,
                                )
                                if (!granted) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        LogcatTriggerService.grantCommand(context.packageName),
                                        color = HollerTheme.colors.TextSecondary,
                                        fontSize = HollerType.Caption,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(HollerShapes.Control)
                                            .background(HollerTheme.colors.BgBase.copy(alpha = 0.6f))
                                            .padding(10.dp),
                                    )
                                }
                            }
                        }

                        item {
                            ExternalTriggerSectionCard(
                                store = store,
                                allowBroadcast = allowBroadcast,
                                allowBroadcastText = allowBroadcastText,
                                onAllowBroadcastChange = { allowBroadcast = it },
                                onAllowBroadcastTextChange = { allowBroadcastText = it },
                                onHint = onHint,
                            )
                        }
                    }

                    SettingsCategory.AUDIO -> {
                        item {
                            AudioRouteSectionCard(
                                store = store,
                                engine = engine,
                                route = route,
                                selectedUsage = selectedUsage,
                                scope = scope,
                                onClearSelectedUsage = { selectedUsage = -1 },
                                onReresolve = onReresolve,
                                onHint = onHint,
                            )
                        }

                        item {
                            UsageSweepSectionCard(
                                store = store,
                                selectedUsage = selectedUsage,
                                scope = scope,
                                onSelectUsage = { selectedUsage = it },
                                onReresolve = onReresolve,
                                onHint = onHint,
                            )
                        }

                        item {
                            DeviceListSectionCard(
                                store = store,
                                route = route,
                                onReresolve = onReresolve,
                                onHint = onHint,
                            )
                        }
                    }

                    SettingsCategory.ABOUT -> {
                        item {
                            AboutSectionCard(
                                context = context,
                                engine = engine,
                                onHint = onHint,
                            )
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useTwoPane = maxWidth >= 620.dp
        val selectCategory: (SettingsCategory) -> Unit = { cat ->
            if (cat != selectedCategory) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                selectedCategory = cat
            }
        }

        if (useTwoPane) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                SettingsCategorySidebar(
                    selected = selectedCategory,
                    phraseCount = phraseListItems.size,
                    onSelect = selectCategory,
                    modifier = Modifier
                        .width(176.dp)
                        .fillMaxHeight(),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .background(HollerTheme.colors.Stroke.copy(alpha = 0.45f)),
                )
                renderCategoryContent(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettingsCategory.entries.forEach { cat ->
                        HollerChip(
                            label = cat.title,
                            selected = selectedCategory == cat,
                            onClick = { selectCategory(cat) },
                        )
                    }
                }
                renderCategoryContent(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    if (dialogKind == DialogKind.KEYWORD) {
        TextInputDialog(
            initial = keyword,
            title = "自定义触发关键词",
            hintText = "例如：请倒车、碰撞、行人",
            onDismiss = { dialogKind = DialogKind.NONE },
            onConfirm = { text ->
                val t = text.trim()
                dialogKind = DialogKind.NONE
                if (t.isEmpty()) {
                    onHint("关键词为空，已忽略")
                } else {
                    keyword = t
                    store.logcatKeyword = t
                    onHint("关键词已设为「$t」")
                }
            },
        )
    }

    editingPhraseItem?.let { item ->
        TextInputDialog(
            initial = item.text,
            title = "编辑快捷短语",
            hintText = "输入车外喊话内容",
            onDismiss = { editingPhraseItem = null },
            onConfirm = { text ->
                val t = text.trim()
                editingPhraseItem = null
                if (t.isNotEmpty() && t != item.text) {
                    store.rename(item.id, t)
                    notifyPhrasesUpdated()
                    onHint("快捷短语已更新")
                }
            },
        )
    }

    if (isAddingPhrase) {
        TextInputDialog(
            initial = "",
            title = "新增快捷短语",
            hintText = "输入车外喊话内容",
            onDismiss = { isAddingPhrase = false },
            onConfirm = { text ->
                val t = text.trim()
                isAddingPhrase = false
                if (t.isNotEmpty()) {
                    store.add(t)
                    notifyPhrasesUpdated()
                    onHint("已添加快捷短语：$t")
                }
            },
        )
    }
}

@Composable
private fun SettingsCategorySidebar(
    selected: SettingsCategory,
    phraseCount: Int,
    onSelect: (SettingsCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = HollerTheme.colors.BgBase.luminance() < 0.5f
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingsCategory.entries.forEach { cat ->
            val isSelected = cat == selected
            val targetBg = when {
                !isSelected -> Color.Transparent
                isDark -> HollerTheme.colors.BrandElevated
                else -> Color.White
            }
            val itemBg by animateColorAsState(
                targetValue = targetBg,
                animationSpec = tween(160),
                label = "settingsNavBg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
                animationSpec = tween(160),
                label = "settingsNavFg",
            )
            val titleColor by animateColorAsState(
                targetValue = if (isSelected) HollerTheme.colors.TextPrimary else HollerTheme.colors.TextSecondary,
                animationSpec = tween(160),
                label = "settingsNavTitle",
            )
            val itemShape = RoundedCornerShape(15.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .then(
                        if (isSelected && !isDark) {
                            Modifier.shadow(
                                elevation = 4.dp,
                                shape = itemShape,
                                ambientColor = Color(0x141C2C40),
                                spotColor = Color(0x1F1C2C40),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(itemShape)
                    .background(itemBg)
                    .then(
                        if (isSelected && isDark) {
                            Modifier.border(
                                BorderStroke(1.dp, HollerTheme.colors.Stroke),
                                itemShape,
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelect(cat) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = cat.icon,
                    contentDescription = cat.title,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = cat.title,
                    color = titleColor,
                    fontSize = 14.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (cat == SettingsCategory.PHRASES) {
                    Text(
                        text = "$phraseCount",
                        color = if (isSelected) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun MiniAction(
    label: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    active: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val bg = when {
        primary -> HollerTheme.colors.Accent
        active -> HollerTheme.colors.AccentSoft
        danger -> HollerTheme.colors.Danger.copy(alpha = 0.15f)
        else -> HollerTheme.colors.BgBase.copy(alpha = 0.5f)
    }
    val fg = when {
        primary -> HollerTheme.colors.OnAccent
        active -> HollerTheme.colors.AccentText
        danger -> HollerTheme.colors.DangerText
        else -> HollerTheme.colors.TextPrimary
    }
    val border = when {
        primary -> HollerTheme.colors.Accent
        active -> HollerTheme.colors.Accent
        danger -> HollerTheme.colors.Danger.copy(alpha = 0.4f)
        else -> HollerTheme.colors.Stroke
    }

    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(HollerShapes.Control)
            .background(bg)
            .border(BorderStroke(1.dp, border), HollerShapes.Control)
            .pointerInput(Unit) { detectTapGestures { currentOnClick() } }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                label,
                color = fg,
                fontSize = 12.sp,
                fontWeight = if (primary || active) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun LinkRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HollerShapes.Control)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = HollerTheme.colors.TextSecondary, fontSize = HollerType.Caption)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                value,
                color = HollerTheme.colors.AccentText,
                fontSize = HollerType.Caption,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = HollerTheme.colors.AccentText,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = HollerTheme.colors.TextPrimary, fontSize = HollerType.Body)
            Text(desc, color = HollerTheme.colors.TextSecondary, fontSize = HollerType.Caption)
        }
        Spacer(Modifier.width(12.dp))
        HollerSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TextInputDialog(
    initial: String,
    title: String = "快捷语内容",
    hintText: String = "输入喊话内容",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = HollerTheme.colors
    var editTextRef by remember { mutableStateOf<EditText?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 520.dp)
                .padding(horizontal = 24.dp)
                .clip(HollerShapes.Card)
                .background(colors.BrandElevated)
                .border(BorderStroke(1.dp, colors.Stroke), HollerShapes.Card)
                .padding(22.dp),
        ) {
            Text(
                text = title,
                color = colors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HollerShapes.Control)
                    .background(colors.BgBase.copy(alpha = 0.65f))
                    .border(BorderStroke(1.dp, colors.Stroke), HollerShapes.Control)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        EditText(ctx).apply {
                            background = null
                            setText(initial)
                            setSelection(initial.length)
                            hint = hintText
                            setSingleLine(false)
                            maxLines = 4
                            textSize = 15f
                            setTextColor(colors.TextPrimary.toArgb())
                            setHintTextColor(colors.TextSecondary.toArgb())
                            setPadding(0, 4, 0, 4)
                            editTextRef = this
                        }
                    },
                    update = { edit ->
                        edit.setTextColor(colors.TextPrimary.toArgb())
                        edit.setHintTextColor(colors.TextSecondary.toArgb())
                        edit.hint = hintText
                    },
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HollerButton(
                    text = "取消",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                HollerButton(
                    text = "确定",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onConfirm(editTextRef?.text?.toString().orEmpty()) },
                )
            }
        }
    }
}
