package com.vongzh.holler.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.ui.theme.HollerTheme

enum class SoundFxKind(
    val title: String,
    val desc: String,
    val icon: ImageVector,
) {
    CHIME("优雅叮咚", "清脆双音节，温和礼让行人", Icons.Rounded.Notifications),
    DUCK("喊话鸭鸣", "逗趣鸭叫声，互动避让提示", Icons.Rounded.AutoAwesome),
    WHISTLE("呼哨互动", "欢快互动口哨，趣味友好打招呼", Icons.Rounded.MusicNote),
    HORN("短促鸣笛", "0.2s 柔和短按，提醒前车起步", Icons.Rounded.Campaign),
    REVERSE("倒车蜂鸣", "间歇低频蜂鸣，提示后方行人", Icons.Rounded.GraphicEq),
    SIREN("警示长鸣", "连续防险警报音，紧急避险提醒", Icons.Rounded.Warning),
    TONE("基准校音", "440Hz 纯正正弦波，声道快速测试", Icons.AutoMirrored.Rounded.VolumeUp),
}

/**
 * 趣味车外音效专属弹窗 (Sound Fx Sheet)。
 * 独立功能面板，大宽屏双列卡片布局，无黑遮罩，带弹性进出场。
 */
@Composable
fun SoundFxSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onPlayEffect: (SoundFxKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current

    HollerModalSheet(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
        cardModifier = Modifier
            .widthIn(max = 920.dp)
            .fillMaxWidth(0.90f)
            .heightIn(max = 620.dp)
            .fillMaxHeight(0.86f),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HollerSheetHeader(
                title = "趣味车外音效库",
                subtitle = "定向至车外高音扬声器广播 · 礼让行人与逗趣互动提醒",
                onDismiss = onDismiss,
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val cols = if (maxWidth < 520.dp) 1 else 2
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SoundFxKind.entries.chunked(cols)) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { fx ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(HollerTheme.colors.Brand)
                                        .border(
                                            BorderStroke(1.dp, HollerTheme.colors.Stroke.copy(alpha = 0.8f)),
                                            RoundedCornerShape(18.dp),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPlayEffect(fx)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(HollerTheme.colors.BrandElevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = fx.icon,
                                            contentDescription = fx.title,
                                            tint = HollerTheme.colors.TextPrimary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fx.title,
                                            color = HollerTheme.colors.TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = fx.desc,
                                            color = HollerTheme.colors.TextSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "播放",
                                        tint = HollerTheme.colors.AccentText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            if (cols == 2 && rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
