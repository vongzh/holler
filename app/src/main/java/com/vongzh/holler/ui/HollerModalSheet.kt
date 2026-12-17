package com.vongzh.holler.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.ui.theme.HollerTheme

/**
 * 统一的弹性浮层弹窗容器：收拢动画、空白处点击关闭、圆角描边阴影与内边距，
 * 供 SoundFxSheet / ExteriorMusicSheet / DeviceSelectorSheet / PhraseSheet 复用。
 */
@Composable
fun HollerModalSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    cornerRadius: Dp = 28.dp,
    shadowElevation: Dp = 24.dp,
    containerColor: Color = HollerTheme.colors.BrandElevated,
    borderColor: Color = HollerTheme.colors.Stroke,
    scrimColor: Color = Color.Transparent,
    contentPadding: PaddingValues = PaddingValues(horizontal = 26.dp, vertical = 22.dp),
    useImePadding: Boolean = false,
    enter: EnterTransition = scaleIn(
        initialScale = 0.90f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
    ) + fadeIn(tween(200)),
    exit: ExitTransition = scaleOut(
        targetScale = 0.92f,
        animationSpec = tween(160),
    ) + fadeOut(tween(160)),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (scrimColor.alpha > 0f) Modifier.background(scrimColor) else Modifier)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .then(if (useImePadding) Modifier.imePadding() else Modifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
            contentAlignment = alignment,
        ) {
            Box(
                modifier = cardModifier
                    .animateEnterExit(enter = enter, exit = exit)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .then(
                        if (shadowElevation > 0.dp) {
                            Modifier.shadow(
                                elevation = shadowElevation,
                                shape = shape,
                                ambientColor = Color(0x301C2C40),
                                spotColor = Color(0x451C2C40),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(shape)
                    .background(containerColor)
                    .border(BorderStroke(1.dp, borderColor), shape)
                    .padding(contentPadding),
            ) {
                Column(content = content)
            }
        }
    }
}

/** 弹窗统一顶栏：可选圆形徽标 + 主副标题 + 可选右侧扩展操作 + 关闭圆钮。 */
@Composable
fun HollerSheetHeader(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    titleSize: TextUnit = 19.sp,
    closeButtonSize: Dp = 34.dp,
    trailingActions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(HollerTheme.colors.Accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = HollerTheme.colors.AccentText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold,
                    color = HollerTheme.colors.TextPrimary,
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = HollerTheme.colors.TextSecondary,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            trailingActions()
            HollerSheetCloseButton(
                onClick = onDismiss,
                size = closeButtonSize,
            )
        }
    }
}

@Composable
fun HollerSheetCloseButton(
    onClick: () -> Unit,
    size: Dp = 34.dp,
    backgroundColor: Color = HollerTheme.colors.Brand,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭",
            tint = HollerTheme.colors.TextSecondary,
            modifier = Modifier.size(size * 0.53f),
        )
    }
}
