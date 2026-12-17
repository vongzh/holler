package com.vongzh.holler.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.audio.PhraseStore
import com.vongzh.holler.ui.theme.HollerTheme

/** 快捷语音悬浮面板：支持即点即播、删除以及底部直接新增短语。 */
@Composable
fun PhraseSheet(
    visible: Boolean,
    phraseList: List<PhraseStore.Item>,
    launchIndex: Long,
    newPhraseInput: String,
    onNewPhraseInputChange: (String) -> Unit,
    onAddPhrase: (String) -> Unit,
    onPlayPhrase: (PhraseStore.Item) -> Unit,
    onDeletePhrase: (PhraseStore.Item) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    HollerModalSheet(
        visible = visible,
        onDismiss = onDismiss,
        cardModifier = Modifier
            .widthIn(max = 620.dp)
            .fillMaxWidth(0.88f),
        shadowElevation = 24.dp,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
        useImePadding = true,
        enter = scaleIn(initialScale = 0.92f, animationSpec = tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
        exit = scaleOut(targetScale = 0.92f, animationSpec = tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(180)),
    ) {
        HollerSheetHeader(
            title = "快捷语音",
            subtitle = "点击条目即刻向车外扬声器播报",
            onDismiss = onDismiss,
            titleSize = 20.sp,
            closeButtonSize = 36.dp,
        )

        Spacer(Modifier.height(18.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(phraseList, key = { it.id }) { item ->
                val isLaunch = launchIndex == item.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HollerTheme.colors.Brand)
                        .border(
                            BorderStroke(1.dp, HollerTheme.colors.Stroke.copy(alpha = 0.6f)),
                            RoundedCornerShape(16.dp),
                        )
                        .clickable { onPlayPhrase(item) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    ) {
                        if (isLaunch) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "默认优先播报",
                                tint = Color(0xFFFFB300),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Text(
                            text = item.text,
                            color = HollerTheme.colors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (isLaunch) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(HollerTheme.colors.BrandElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "播报",
                                tint = HollerTheme.colors.Accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(HollerTheme.colors.BrandElevated)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeletePhrase(item)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "删除",
                                tint = HollerTheme.colors.TextSecondary.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val submitPhrase = {
            val t = newPhraseInput.trim()
            if (t.isNotEmpty()) {
                onAddPhrase(t)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(HollerTheme.colors.Brand)
                    .border(BorderStroke(1.dp, HollerTheme.colors.Stroke), RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (newPhraseInput.isEmpty()) {
                    Text(
                        text = "输入自定义播报文本…",
                        color = HollerTheme.colors.TextSecondary.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = newPhraseInput,
                    onValueChange = onNewPhraseInputChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = HollerTheme.colors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(HollerTheme.colors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitPhrase() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val canAdd = newPhraseInput.isNotBlank()
            val btnBgColor by animateColorAsState(
                targetValue = if (canAdd) HollerTheme.colors.Accent else HollerTheme.colors.Brand,
                animationSpec = tween(180),
                label = "addPhraseBtnBg",
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(btnBgColor)
                    .border(
                        BorderStroke(1.dp, if (canAdd) HollerTheme.colors.Accent else HollerTheme.colors.Stroke),
                        CircleShape,
                    )
                    .clickable(enabled = canAdd) { submitPhrase() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "添加",
                    tint = if (canAdd) HollerTheme.colors.OnAccent else HollerTheme.colors.TextSecondary.copy(alpha = 0.45f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
