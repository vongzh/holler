package com.vongzh.holler.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.audio.dsp.VoiceEffect
import com.vongzh.holler.ui.theme.HollerTheme

internal fun VoiceEffect.iconVector(): ImageVector = when (this) {
    VoiceEffect.NATIVE -> Icons.Rounded.Mic
    VoiceEffect.UNCLE -> Icons.Rounded.RecordVoiceOver
    VoiceEffect.LOLI -> Icons.Rounded.AutoAwesome
    VoiceEffect.ROBOT -> Icons.Rounded.SmartToy
    VoiceEffect.ELECTRO -> Icons.Rounded.GraphicEq
    VoiceEffect.MONSTER -> Icons.Rounded.Whatshot
}

/** 底部 DOCK 上方弹出的变声音色气泡选择器。 */
@Composable
internal fun BoxScope.VoiceEffectSheet(
    visible: Boolean,
    voiceEffect: VoiceEffect,
    bubbleAnchorX: Float,
    bubbleOriginX: Float,
    glassDark: Boolean,
    bubbleGlass: GlassStyle,
    onBoundsChanged: (leftPx: Float, widthPx: Float) -> Unit,
    onSelectEffect: (VoiceEffect) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 109.dp),
        enter = fadeIn(tween(140)) + scaleIn(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            initialScale = 0.90f,
            transformOrigin = TransformOrigin(bubbleOriginX, 1f),
        ),
        exit = fadeOut(tween(120)) + scaleOut(
            animationSpec = tween(160, easing = FastOutSlowInEasing),
            targetScale = 0.94f,
            transformOrigin = TransformOrigin(bubbleOriginX, 1f),
        ),
    ) {
        val bubbleShape = PopoverBubbleShape(
            anchorX = bubbleAnchorX,
            cornerDp = 22f,
            arrowHalfWidthDp = 9.5f,
            arrowHeightDp = 9f,
        )
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    onBoundsChanged(coords.boundsInWindow().left, coords.size.width.toFloat())
                }
                .shadow(
                    elevation = 20.dp,
                    shape = bubbleShape,
                    ambientColor = Color(0x261C2C40),
                    spotColor = Color(0x401C2C40),
                )
                .then(
                    if (glassDark) Modifier else Modifier.shadow(
                        elevation = 6.dp,
                        shape = bubbleShape,
                        ambientColor = Color(0x1A1C2C40),
                        spotColor = Color(0x241C2C40),
                    )
                )
                .glassFinish(bubbleShape, bubbleGlass)
                .padding(bottom = 9.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoiceEffect.entries.forEach { effect ->
                    val selected = effect == voiceEffect
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) HollerTheme.colors.AccentSoft else Color.Transparent)
                            .border(
                                BorderStroke(
                                    1.dp,
                                    if (selected) HollerTheme.colors.Accent else Color.Transparent,
                                ),
                                RoundedCornerShape(18.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelectEffect(effect)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = effect.iconVector(),
                            contentDescription = effect.label,
                            tint = if (selected) HollerTheme.colors.Accent else HollerTheme.colors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = effect.label,
                            color = if (selected) HollerTheme.colors.AccentText else HollerTheme.colors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
