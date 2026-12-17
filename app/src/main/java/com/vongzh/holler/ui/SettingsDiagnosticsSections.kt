package com.vongzh.holler.ui

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.audio.AudioRouteResolver
import com.vongzh.holler.audio.HollerCommandReceiver
import com.vongzh.holler.audio.HollerEngine
import com.vongzh.holler.audio.PhraseStore
import com.vongzh.holler.audio.UsageSweeper
import com.vongzh.holler.ui.theme.HollerShapes
import com.vongzh.holler.ui.theme.HollerTheme
import com.vongzh.holler.ui.theme.HollerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AudioRouteSectionCard(
    store: PhraseStore,
    engine: HollerEngine,
    route: AudioRouteResolver.RouteInfo?,
    selectedUsage: Int,
    scope: CoroutineScope,
    onClearSelectedUsage: () -> Unit,
    onReresolve: () -> AudioRouteResolver.RouteInfo,
    onHint: (String) -> Unit,
) {
    HollerCard(title = "音频路由", subtitle = route?.source ?: "未探测") {
        LabelValueRow("识别来源", route?.source ?: "-")
        Spacer(Modifier.height(6.dp))
        LabelValueRow("当前 usage", route?.usageName ?: AudioRouteResolver.defaultUsage().toString())
        Spacer(Modifier.height(6.dp))
        LabelValueRow(
            "目标设备",
            route?.device?.productName?.toString() ?: "未识别（走默认输出）",
            valueColor = if (route?.device != null) HollerTheme.colors.AccentText else HollerTheme.colors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        LabelValueRow(
            "手动指定输出",
            if (store.outputDeviceId >= 0) "id=${store.outputDeviceId}" else "未指定（自动）",
            valueColor = if (store.outputDeviceId >= 0) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HollerButton(
                "重新探测",
                primary = false,
                modifier = Modifier.weight(1f),
                onClick = {
                    scope.launch {
                        val resolved = withContext(Dispatchers.Default) { onReresolve() }
                        onHint(
                            if (resolved.device != null) "已定位车外扬声器"
                            else "仍未识别车外喇叭"
                        )
                    }
                },
            )
            HollerButton(
                "播放测试音",
                modifier = Modifier.weight(1f),
                onClick = {
                    onHint("播放测试音，请听声音从哪出")
                    scope.launch { engine.playTone() }
                },
            )
        }
        if (store.outputDeviceId >= 0 || store.inputDeviceId >= 0 || selectedUsage >= 0) {
            Spacer(Modifier.height(8.dp))
            HollerButton(
                "清除手动指定（恢复自动探测）",
                primary = false,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    store.outputDeviceId = -1
                    store.inputDeviceId = -1
                    store.usageOverride = -1
                    onClearSelectedUsage()
                    scope.launch {
                        val resolved = withContext(Dispatchers.Default) { onReresolve() }
                        onHint("已恢复自动探测：${resolved.source}")
                    }
                },
            )
        }
    }
}

@Composable
internal fun UsageSweepSectionCard(
    store: PhraseStore,
    selectedUsage: Int,
    scope: CoroutineScope,
    onSelectUsage: (Int) -> Unit,
    onReresolve: () -> AudioRouteResolver.RouteInfo,
    onHint: (String) -> Unit,
) {
    var sweepRunning by remember { mutableStateOf(false) }
    var sweepResults by remember { mutableStateOf<List<UsageSweeper.Result>>(emptyList()) }
    var sweepIndex by remember { mutableIntStateOf(0) }

    HollerCard(
        title = "Usage 遍历测试",
        subtitle = if (sweepRunning) "$sweepIndex / ${AudioRouteResolver.CANDIDATE_USAGES.size}" else "定位车外喇叭",
    ) {
        Text(
            "逐个音频用途播一个音高递增的短音，请听哪个从车外喇叭出来，" +
                "记下序号，即可锁定车外喇叭的真实 usage。",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(12.dp))
        HollerButton(
            if (sweepRunning) "遍历中…" else "开始遍历",
            enabled = !sweepRunning,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                sweepRunning = true
                sweepResults = emptyList()
                sweepIndex = 0
                onHint("开始遍历，注意听车外声音")
                scope.launch {
                    val results = UsageSweeper.sweep { idx, total, r ->
                        sweepIndex = idx + 1
                        sweepResults = sweepResults + r
                        if (r.routedDevice != "-") {
                            Log.i("Holler", "usage ${r.usageName} → ${r.routedDevice}")
                        }
                        if (idx == total - 1) sweepRunning = false
                    }
                    sweepRunning = false
                    onHint("遍历结束，共 ${results.size} 项")
                }
            },
        )
        if (sweepResults.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("结果 (${sweepResults.size} 项)", color = HollerTheme.colors.TextPrimary, fontSize = HollerType.Body)
            Spacer(Modifier.height(6.dp))
            sweepResults.forEach { r ->
                val isUsed = selectedUsage == r.usage
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${AudioRouteResolver.CANDIDATE_USAGES.indexOfFirst { it.first == r.usage } + 1}. ${r.usageName}",
                        color = if (isUsed) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
                        fontSize = HollerType.Caption,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (r.played) r.routedDevice else (r.error ?: "失败"),
                        color = if (r.played) HollerTheme.colors.TextPrimary else HollerTheme.colors.DangerText,
                        fontSize = HollerType.Caption,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (r.played) {
                        MiniAction(
                            label = if (isUsed) "已用" else "选用",
                            active = isUsed,
                            onClick = {
                                store.usageOverride = r.usage
                                onSelectUsage(r.usage)
                                scope.launch {
                                    withContext(Dispatchers.Default) { onReresolve() }
                                    onHint("已锁定音频用途：${r.usageName}")
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExternalTriggerSectionCard(
    store: PhraseStore,
    allowBroadcast: Boolean,
    allowBroadcastText: Boolean,
    onAllowBroadcastChange: (Boolean) -> Unit,
    onAllowBroadcastTextChange: (Boolean) -> Unit,
    onHint: (String) -> Unit,
) {
    HollerCard(title = "外部触发命令", subtitle = "方控 / 自动化联动") {
        ToggleRow(
            title = "允许外部广播触发",
            desc = "关闭后可防止其他应用恶意发送广播触发车外喊话；通知栏快捷控制不受影响",
            checked = allowBroadcast,
            onCheckedChange = {
                store.allowExternalBroadcast = it
                onAllowBroadcastChange(it)
                if (!it && allowBroadcastText) {
                    store.allowExternalTextBroadcast = false
                    onAllowBroadcastTextChange(false)
                }
                onHint(if (it) "已允许外部广播触发" else "已禁止外部广播触发")
            },
        )
        Spacer(Modifier.height(10.dp))
        ToggleRow(
            title = "允许外部任意文本播报",
            desc = "仅当需要第三方工具通过 EXTRA_TEXT 传入自定义语音时开启（需先允许外部广播）",
            checked = allowBroadcastText && allowBroadcast,
            onCheckedChange = { want ->
                if (want && !allowBroadcast) {
                    store.allowExternalBroadcast = true
                    onAllowBroadcastChange(true)
                }
                store.allowExternalTextBroadcast = want
                onAllowBroadcastTextChange(want)
                onHint(if (want) "已允许外部任意文本播报" else "已关闭外部任意文本播报")
            },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "可通过广播触发喊话，便于方向盘按键映射或 Tasker 等自动化工具调用：",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
        )
        Spacer(Modifier.height(8.dp))
        listOf(
            HollerCommandReceiver.ACTION_START,
            HollerCommandReceiver.ACTION_STOP,
            HollerCommandReceiver.ACTION_TOGGLE,
        ).forEach { a ->
            Text(
                a,
                color = HollerTheme.colors.TextPrimary,
                fontSize = HollerType.Caption,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "adb shell am broadcast -a ${HollerCommandReceiver.ACTION_TOGGLE}",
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

@Composable
internal fun DeviceListSectionCard(
    store: PhraseStore,
    route: AudioRouteResolver.RouteInfo?,
    onReresolve: () -> AudioRouteResolver.RouteInfo,
    onHint: (String) -> Unit,
) {
    var deviceTab by remember { mutableIntStateOf(0) }
    var deviceFilter by remember { mutableStateOf("") }
    var isDeviceListExpanded by remember { mutableStateOf(false) }

    val outputs = route?.outputDevices.orEmpty()
    val inputs = route?.inputDevices.orEmpty()
    val cfgDevices = route?.configDevices

    HollerCard(
        title = "音频设备清单",
        subtitle = "输出 ${outputs.size} / 输入 ${inputs.size}",
    ) {
        Text(
            "车外喇叭自动识别失败时，点「选用」把设备 id 固定下来，作为兜底。" +
                "若列表为空或看不到车外设备，说明需要提权（普通 App 枚举不到）。",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(10.dp))

        val fixedOutput = outputs.firstOrNull { it.id == store.outputDeviceId }
        val fixedInput = inputs.firstOrNull { it.id == store.inputDeviceId }
        val hasFixed = store.outputDeviceId >= 0 || store.inputDeviceId >= 0

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(HollerShapes.Control)
                .background(if (hasFixed) HollerTheme.colors.AccentSoft.copy(alpha = 0.5f) else HollerTheme.colors.BgBase.copy(alpha = 0.45f))
                .border(
                    BorderStroke(1.dp, if (hasFixed) HollerTheme.colors.Accent.copy(alpha = 0.5f) else HollerTheme.colors.Stroke.copy(alpha = 0.6f)),
                    HollerShapes.Control,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (fixedOutput != null) "固定输出: ${fixedOutput.productName} (id=${fixedOutput.id})" else "输出路由: 智能自动匹配通道 (推荐)",
                    color = if (fixedOutput != null) HollerTheme.colors.AccentText else HollerTheme.colors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (fixedInput != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "固定录音: ${fixedInput.productName} (id=${fixedInput.id})",
                        color = HollerTheme.colors.AccentText,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasFixed) {
                MiniAction(
                    label = "恢复自动",
                    onClick = {
                        store.outputDeviceId = -1
                        store.inputDeviceId = -1
                        onReresolve()
                        onHint("已恢复智能自动匹配")
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        val tabs = buildList {
            add("输出通道 (${outputs.size})")
            add("输入通道 (${inputs.size})")
            if (!cfgDevices.isNullOrEmpty()) {
                add("车机拓扑 (${cfgDevices.size})")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(HollerTheme.colors.BgBase.copy(alpha = 0.6f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEachIndexed { index, tabTitle ->
                val isSelected = deviceTab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (isSelected) HollerTheme.colors.BrandElevated else Color.Transparent)
                        .clickable {
                            deviceTab = index
                            deviceFilter = ""
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tabTitle,
                        color = if (isSelected) HollerTheme.colors.TextPrimary else HollerTheme.colors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        when (deviceTab) {
            0, 1 -> {
                val isOutput = deviceTab == 0
                val currentList = if (isOutput) outputs else inputs
                val selectedId = if (isOutput) store.outputDeviceId else store.inputDeviceId

                if (currentList.size > 4) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(HollerShapes.Control)
                            .background(HollerTheme.colors.BgBase.copy(alpha = 0.45f))
                            .border(BorderStroke(1.dp, HollerTheme.colors.Stroke.copy(alpha = 0.5f)), HollerShapes.Control)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BasicTextField(
                            value = deviceFilter,
                            onValueChange = { deviceFilter = it },
                            singleLine = true,
                            textStyle = TextStyle(color = HollerTheme.colors.TextPrimary, fontSize = 12.sp),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (deviceFilter.isEmpty()) {
                                    Text(
                                        "快速筛选设备名或 ID (如: 50, BUS)...",
                                        color = HollerTheme.colors.TextSecondary.copy(alpha = 0.65f),
                                        fontSize = 12.sp,
                                    )
                                }
                                innerTextField()
                            },
                        )
                        if (deviceFilter.isNotEmpty()) {
                            Text(
                                text = "清除",
                                color = HollerTheme.colors.AccentText,
                                fontSize = 11.5.sp,
                                modifier = Modifier.clickable { deviceFilter = "" },
                            )
                        }
                    }
                }

                val filteredList = remember(currentList, deviceFilter) {
                    if (deviceFilter.isBlank()) currentList
                    else currentList.filter {
                        it.productName.toString().contains(deviceFilter, ignoreCase = true) ||
                            it.id.toString().contains(deviceFilter.trim()) ||
                            AudioRouteResolver.typeName(it.type).contains(deviceFilter, ignoreCase = true)
                    }
                }

                val sortedList = remember(filteredList, selectedId) {
                    filteredList.sortedByDescending { it.id == selectedId }
                }

                val displayList = if (!isDeviceListExpanded && deviceFilter.isBlank() && sortedList.size > 6) {
                    sortedList.take(6)
                } else {
                    sortedList
                }

                Spacer(Modifier.height(8.dp))

                if (displayList.isEmpty()) {
                    EmptyHint(if (deviceFilter.isNotEmpty()) "未找到符合条件的通道" else "未枚举到通道")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayList.chunked(3).forEach { rowTriplet ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowTriplet.forEach { dev ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        DevicePickCard(
                                            device = dev,
                                            selected = selectedId == dev.id,
                                            onPick = {
                                                val clearing = selectedId == dev.id
                                                if (isOutput) {
                                                    store.outputDeviceId = if (clearing) -1 else dev.id
                                                } else {
                                                    store.inputDeviceId = if (clearing) -1 else dev.id
                                                }
                                                onReresolve()
                                                onHint(
                                                    if (clearing) "已取消固定，恢复智能自动匹配"
                                                    else "${if (isOutput) "输出" else "录音"}设备已固定为 id=${dev.id}"
                                                )
                                            },
                                        )
                                    }
                                }
                                repeat(3 - rowTriplet.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (sortedList.size > 6 && deviceFilter.isBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(HollerShapes.Control)
                            .background(HollerTheme.colors.BgBase.copy(alpha = 0.5f))
                            .clickable { isDeviceListExpanded = !isDeviceListExpanded }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isDeviceListExpanded) "收起" else "展开全部 (${sortedList.size}) ▾",
                            color = HollerTheme.colors.AccentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            2 -> {
                Spacer(Modifier.height(8.dp))
                if (cfgDevices.isNullOrEmpty()) {
                    EmptyHint("未获取到车机音频拓扑配置")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        cfgDevices.forEach { (dev, ctx) ->
                            Text(
                                "· $dev → ${ctx.joinToString("/")}",
                                color = HollerTheme.colors.TextSecondary,
                                fontSize = HollerType.Caption,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(HollerShapes.Control)
                                    .background(HollerTheme.colors.BgBase.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePickCard(
    device: AudioDeviceInfo,
    selected: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(HollerShapes.Control)
            .background(
                if (selected) HollerTheme.colors.AccentSoft else HollerTheme.colors.BgBase.copy(alpha = 0.35f)
            )
            .border(
                BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) HollerTheme.colors.Accent else HollerTheme.colors.Stroke.copy(alpha = 0.6f),
                ),
                HollerShapes.Control,
            )
            .clickable { onPick() }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${device.productName}",
                color = HollerTheme.colors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "id=${device.id} · ${AudioRouteResolver.typeName(device.type)}",
                color = if (selected) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(HollerTheme.colors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已固定",
                    tint = HollerTheme.colors.OnAccent,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun AboutSectionCard(
    context: Context,
    engine: HollerEngine,
    onHint: (String) -> Unit,
) {
    HollerCard(title = "关于与技术支持") {
        val versionLabel = remember {
            runCatching {
                val pi = context.packageManager.getPackageInfo(context.packageName, 0)
                "v${pi.versionName} (build ${pi.longVersionCode})"
            }.getOrDefault("未知")
        }
        val openUrl: (String) -> Unit = { url ->
            val ok = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
            if (!ok) onHint("未找到可打开链接的应用")
        }

        LabelValueRow("应用", "Holler · 车外喊话")
        Spacer(Modifier.height(6.dp))
        LabelValueRow("版本", versionLabel)
        Spacer(Modifier.height(6.dp))
        LabelValueRow("作者", "vongzh")
        Spacer(Modifier.height(2.dp))
        LinkRow(
            label = "项目主页",
            value = "github.com/vongzh/holler",
            onClick = { openUrl("https://github.com/vongzh/holler") },
        )
        LinkRow(
            label = "开源协议",
            value = "Apache License 2.0",
            onClick = { openUrl("https://www.apache.org/licenses/LICENSE-2.0") },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Copyright 2026 vongzh，基于 Apache-2.0 协议开源。" +
                "转载、修改或再分发时，请保留本版权与许可声明，并在改动过的文件中注明修改。",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "第三方组件：AndroidX / Jetpack Compose、Kotlin 标准库、kotlinx.coroutines、" +
                "Material Icons Extended（均为 Apache License 2.0）。" +
                "界面语言参考 Flyme Auto，未包含其任何源码或专有素材。",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(12.dp))
        LabelValueRow("音频架构", "自研车规级低延迟实时音频管道", mono = false)
        Spacer(Modifier.height(6.dp))
        LabelValueRow("DSP 引擎", engine.dspDescription(), mono = false)
        Spacer(Modifier.height(6.dp))
        LabelValueRow(
            "变声核心",
            "纯 Kotlin 车规级实时数字信号处理 (DSP) 引擎",
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "免责声明与安全守则",
            color = HollerTheme.colors.TextPrimary,
            fontSize = HollerType.Body,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "1. 功能域边界：本软件严格限定于座舱信息娱乐域（车外定向扬声与语音广播），绝不涉及、不介入、亦不篡改任何车辆底层动力系统、转向机构、制动控制、安全气囊或车身网关控制指令。\n" +
                "2. 文明守则：使用车外外放与广播功能时，请严格遵守《中华人民共和国道路交通安全法》及所在地相关法律法规，文明用车，切勿在医院、学校等禁鸣区域或夜间扰民。\n" +
                "3. 责任承担：驾驶人须对行车过程及周边安全负全部责任。本软件按开源协议“原样”提供，开发者不对因使用本软件产生的任何交通违规、行车事故、人身财产损失或争议承担法律责任。",
            color = HollerTheme.colors.TextSecondary,
            fontSize = HollerType.Caption,
            lineHeight = 17.sp,
        )
    }
}
