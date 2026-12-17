package com.vongzh.holler.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vongzh.holler.audio.HollerEngine
import com.vongzh.holler.audio.dsp.VoiceEffect
import com.vongzh.holler.ui.theme.HollerTheme

private const val CANCEL_DRAG_THRESHOLD_DP = 130f

private enum class CenterUiState { IDLE, RECORDING, CANCELLING, PLAYING }

/** 主控台顶栏：中央事件提示胶囊 + 右上角车外扬声器设备通道胶囊。 */
@Composable
internal fun BoxScope.TopConsoleBar(
    showTopPill: Boolean,
    playing: Boolean,
    hint: String,
    deviceName: String?,
    onToggleDeviceSelector: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    AnimatedVisibility(
        visible = showTopPill,
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { -it / 2 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (playing) HollerTheme.colors.AccentSoft else HollerTheme.colors.Brand)
                .border(
                    BorderStroke(
                        1.dp,
                        if (playing) HollerTheme.colors.Accent else HollerTheme.colors.Stroke,
                    ),
                    RoundedCornerShape(20.dp),
                )
                .padding(horizontal = 18.dp, vertical = 7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(HollerTheme.colors.Accent),
                )
                Text(
                    text = hint,
                    color = if (playing) HollerTheme.colors.AccentText else HollerTheme.colors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    val isDeviceConnected = deviceName != null
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 220.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(HollerTheme.colors.BrandElevated.copy(alpha = 0.85f))
                .border(BorderStroke(1.dp, HollerTheme.colors.Stroke), RoundedCornerShape(20.dp))
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleDeviceSelector()
                }
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "车外喇叭通道",
                    tint = if (isDeviceConnected) HollerTheme.colors.AccentText else HollerTheme.colors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = deviceName ?: "车载音频通路",
                    fontSize = 12.sp,
                    fontWeight = if (isDeviceConnected) FontWeight.Medium else FontWeight.Normal,
                    color = if (isDeviceConnected) HollerTheme.colors.TextPrimary else HollerTheme.colors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 中央喊话主圆钮（声波涟漪 + 倒计时环 + 物理质感球体 + 上滑取消手势层）。 */
@Composable
internal fun BoxScope.PushToTalkCenter(
    level: Int,
    elapsed: Float,
    active: Boolean,
    playing: Boolean,
    urgent: Boolean,
    isCancelling: Boolean,
    cancelProgress: Float,
    greenFade: Float,
    hasMicPermission: () -> Boolean,
    onRequestMicPermission: () -> Unit,
    onStartTalk: () -> Boolean,
    onCancelProgress: (Float) -> Unit,
    onCancellingChanged: (Boolean) -> Unit,
    onCancelRelease: () -> Unit,
    onCommitRelease: () -> Unit,
    onGestureReset: () -> Unit,
    onStartFailed: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentHasMicPermission by rememberUpdatedState(hasMicPermission)
    val currentOnRequestMicPermission by rememberUpdatedState(onRequestMicPermission)
    val currentOnStartTalk by rememberUpdatedState(onStartTalk)
    val currentOnCancelProgress by rememberUpdatedState(onCancelProgress)
    val currentOnCancellingChanged by rememberUpdatedState(onCancellingChanged)
    val currentOnCancelRelease by rememberUpdatedState(onCancelRelease)
    val currentOnCommitRelease by rememberUpdatedState(onCommitRelease)
    val currentOnGestureReset by rememberUpdatedState(onGestureReset)
    val currentOnStartFailed by rememberUpdatedState(onStartFailed)
    val scale by animateFloatAsState(
        targetValue = when {
            isCancelling -> 0.92f
            active -> 0.96f - 0.03f * cancelProgress.coerceIn(0f, 1f)
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 600f),
        label = "scale",
    )
    val dragOffsetY by animateFloatAsState(
        targetValue = if (active) -14f * cancelProgress.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 650f),
        label = "dragOffsetY",
    )
    val isDarkTheme = HollerTheme.colors.BgBase.luminance() < 0.5f

    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .offset(y = (-38).dp + dragOffsetY.dp)
            .size(320.dp),
        contentAlignment = Alignment.Center,
    ) {
        AudioGlowRippleView(
            level = level,
            active = active,
            playing = playing,
            isCancelling = isCancelling,
            urgent = urgent,
            fade = if (active) greenFade else 1f,
            baseRadiusDp = 134.dp,
            modifier = Modifier.size(880.dp),
        )

        val recordTone = if (urgent) HollerTheme.colors.Danger else HollerTheme.colors.Accent
        val recordToneText = if (urgent) HollerTheme.colors.DangerText else HollerTheme.colors.AccentText

        CountdownRing(
            elapsedSeconds = elapsed,
            maxSeconds = HollerEngine.MAX_SECONDS.toFloat(),
            active = active && !isCancelling,
            showText = false,
            fade = greenFade,
            customColor = recordTone,
            modifier = Modifier.size(284.dp),
        )

        val borderColor = when {
            isCancelling -> HollerTheme.colors.Danger.copy(alpha = 0.85f)
            active -> recordTone.copy(alpha = 0.55f)
            playing -> HollerTheme.colors.Accent.copy(alpha = 0.45f)
            else -> HollerTheme.colors.Stroke
        }

        val shadowAmbient = when {
            isCancelling -> Color(0x33FF3B30)
            active -> recordTone.copy(alpha = 0.20f)
            playing -> HollerTheme.colors.Accent.copy(alpha = 0.16f)
            else -> if (isDarkTheme) Color(0x33000000) else Color(0x1F1C2C40)
        }
        val shadowSpot = when {
            isCancelling -> Color(0x44FF453A)
            active -> recordTone.copy(alpha = 0.26f)
            playing -> HollerTheme.colors.Accent.copy(alpha = 0.20f)
            else -> if (isDarkTheme) Color(0x4D000000) else Color(0x2E1C2C40)
        }

        val baseCardGradient = Brush.verticalGradient(
            if (isDarkTheme) listOf(Color(0xFF1E2836), Color(0xFF121922))
            else listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FB))
        )

        Box(
            modifier = Modifier
                .size(268.dp)
                .scale(scale)
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = shadowAmbient,
                    spotColor = shadowSpot,
                )
                .clip(CircleShape)
                .background(baseCardGradient)
                .border(
                    BorderStroke(if (isCancelling) 2.dp else 1.2.dp, borderColor),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val haloSpec = when {
                isCancelling -> Triple(Color(0xFFFF3B30), 0.14f, 0.05f)
                active -> Triple(recordTone, 0.16f, 0.06f)
                playing -> Triple(HollerTheme.colors.Accent, 0.12f, 0.04f)
                else -> null
            }
            if (haloSpec != null) {
                val (haloColor, centerAlpha, midAlpha) = haloSpec
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    haloColor.copy(alpha = centerAlpha),
                                    haloColor.copy(alpha = midAlpha),
                                    Color.Transparent,
                                )
                            )
                        )
                )
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (active) 0.35f else if (isDarkTheme) 0.25f else 0.65f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.38f,
                    ),
                    startAngle = 210f,
                    sweepAngle = 120f,
                    useCenter = false,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            val centerState = when {
                isCancelling -> CenterUiState.CANCELLING
                active -> CenterUiState.RECORDING
                playing -> CenterUiState.PLAYING
                else -> CenterUiState.IDLE
            }
            AnimatedContent(
                targetState = centerState,
                transitionSpec = {
                    (fadeIn(tween(160)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180))) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.92f, animationSpec = tween(120)))
                },
                label = "pttCenterContent",
            ) { uiState ->
                when (uiState) {
                    CenterUiState.CANCELLING -> {
                        val dangerColor = HollerTheme.colors.Danger
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(72.dp),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                dangerColor.copy(alpha = 0.22f),
                                                dangerColor.copy(alpha = 0.06f),
                                                Color.Transparent,
                                            )
                                        )
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "取消喊话",
                                    tint = dangerColor,
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "松开 取消喊话",
                                color = HollerTheme.colors.DangerText,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "已放弃本次录音",
                                color = HollerTheme.colors.TextSecondary.copy(alpha = 0.8f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                            )
                        }
                    }
                    CenterUiState.RECORDING -> {
                        val isSlidingToCancel = cancelProgress > 0.15f
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AudioEqualizerBars(
                                color = recordTone,
                                level = level,
                                isRecording = true,
                                modifier = Modifier
                                    .size(width = 108.dp, height = 64.dp)
                                    .alpha(greenFade),
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (urgent) "松开  紧急广播" else "松开  发送广播",
                                color = recordToneText,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.alpha(greenFade),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (isSlidingToCancel) "↑ 继续上滑取消" else "↑ 上滑取消",
                                color = if (isSlidingToCancel) {
                                    HollerTheme.colors.DangerText.copy(alpha = (0.55f + 0.45f * cancelProgress).coerceIn(0f, 1f))
                                } else {
                                    HollerTheme.colors.TextSecondary.copy(alpha = 0.85f)
                                },
                                fontSize = 12.sp,
                                fontWeight = if (isSlidingToCancel) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                    CenterUiState.PLAYING -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AudioEqualizerBars(
                                color = HollerTheme.colors.Accent,
                                level = level,
                                isRecording = false,
                                modifier = Modifier.size(width = 118.dp, height = 66.dp),
                            )
                            Spacer(Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(HollerTheme.colors.Accent.copy(alpha = 0.12f))
                                    .border(
                                        BorderStroke(1.dp, HollerTheme.colors.Accent.copy(alpha = 0.35f)),
                                        RoundedCornerShape(16.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 5.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(HollerTheme.colors.Accent),
                                    )
                                    Text(
                                        "车外广播中...",
                                        color = HollerTheme.colors.AccentText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    )
                                }
                            }
                        }
                    }
                    CenterUiState.IDLE -> {
                        val accentCol = HollerTheme.colors.Accent
                        val iconPulseTransition = rememberInfiniteTransition(label = "iconPulse")
                        val idleGlowBreath by iconPulseTransition.animateFloat(
                            initialValue = 0.14f,
                            targetValue = 0.30f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(2200, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "idleGlowBreath",
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.size(140.dp)) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                accentCol.copy(alpha = idleGlowBreath * 0.6f),
                                                accentCol.copy(alpha = idleGlowBreath * 0.15f),
                                                Color.Transparent,
                                            )
                                        ),
                                        radius = size.minDimension / 2f,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "按住喊话",
                                    tint = accentCol,
                                    modifier = Modifier.size(84.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "按 住  喊 话",
                                color = HollerTheme.colors.TextPrimary,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "松开发送 · 上滑取消",
                                color = HollerTheme.colors.TextSecondary.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.4.sp,
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(268.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    val cancelThresholdPx = CANCEL_DRAG_THRESHOLD_DP.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()

                        if (!currentHasMicPermission()) {
                            currentOnRequestMicPermission()
                            return@awaitEachGesture
                        }

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnGestureReset()

                        if (!currentOnStartTalk()) {
                            currentOnStartFailed()
                            return@awaitEachGesture
                        }

                        val pointerId = down.id
                        val startY = down.position.y
                        var cancellingLocal = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                            if (change.pressed) {
                                val deltaY = startY - change.position.y
                                val cancellingNow = deltaY > cancelThresholdPx
                                currentOnCancelProgress((deltaY / cancelThresholdPx).coerceIn(0f, 1f))

                                if (cancellingNow != cancellingLocal) {
                                    cancellingLocal = cancellingNow
                                    currentOnCancellingChanged(cancellingNow)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            } else {
                                change.consume()
                                if (cancellingLocal) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnCancelRelease()
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnCommitRelease()
                                }
                                currentOnGestureReset()
                                break
                            }
                        }
                    }
                }
        )
    }
}

/** 底部玻璃功能栏 DOCK。 */
@Composable
internal fun BoxScope.BottomActionDock(
    active: Boolean,
    voiceEffect: VoiceEffect,
    showVoiceSheet: Boolean,
    showPhrase: Boolean,
    showSoundFxSheet: Boolean,
    showMusicSheet: Boolean,
    isMediaPlaying: Boolean,
    currentTrackTitle: String?,
    dockGlass: GlassStyle,
    onVoiceItemCenterChanged: (Float) -> Unit,
    onToggleVoice: () -> Unit,
    onTogglePhrase: () -> Unit,
    onToggleSoundFx: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleMediaPlayPause: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val dockGlassShape = RoundedCornerShape(32.dp)
    val dockAlpha by animateFloatAsState(
        targetValue = if (active) 0.32f else 1f,
        animationSpec = tween(180),
        label = "dockAlpha",
    )

    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 44.dp)
            .alpha(dockAlpha)
            .shadow(
                elevation = 12.dp,
                shape = dockGlassShape,
                ambientColor = Color(0x1F1C2C40),
                spotColor = Color(0x2E1C2C40),
            )
            .glassFinish(dockGlassShape, dockGlass)
            .clip(dockGlassShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DockTabItem(
                icon = voiceEffect.iconVector(),
                label = voiceEffect.label,
                selected = showVoiceSheet,
                enabled = !active,
                showBadgeDot = voiceEffect != VoiceEffect.NATIVE,
                modifier = Modifier.onGloballyPositioned { coords ->
                    onVoiceItemCenterChanged(coords.boundsInWindow().center.x)
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleVoice()
                },
            )

            DockTabItem(
                icon = Icons.Rounded.Bolt,
                label = "快捷短语",
                selected = showPhrase,
                enabled = !active,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePhrase()
                },
            )

            DockTabItem(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                label = "趣味音效",
                selected = showSoundFxSheet,
                enabled = !active,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleSoundFx()
                },
            )

            if (isMediaPlaying || currentTrackTitle != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(HollerTheme.colors.BrandElevated)
                        .border(
                            BorderStroke(1.dp, if (isMediaPlaying) HollerTheme.colors.Accent.copy(alpha = 0.6f) else HollerTheme.colors.Stroke),
                            RoundedCornerShape(24.dp),
                        )
                        .clickable(enabled = !active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMusic()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AudioEqualizerBars(
                            color = if (isMediaPlaying) HollerTheme.colors.Accent else HollerTheme.colors.TextSecondary,
                            level = if (isMediaPlaying) 65 else 0,
                            isRecording = false,
                            animate = isMediaPlaying,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = currentTrackTitle ?: "车外音乐",
                            color = HollerTheme.colors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp),
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(HollerTheme.colors.Brand)
                                .clickable(enabled = !active) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleMediaPlayPause()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isMediaPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "播放暂停",
                                tint = HollerTheme.colors.TextPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            } else {
                DockTabItem(
                    icon = Icons.Rounded.MusicNote,
                    label = "车外音乐",
                    selected = showMusicSheet,
                    enabled = !active,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleMusic()
                    },
                )
            }
        }
    }
}

/** 左下角设置齿轮按钮。 */
@Composable
internal fun BoxScope.SettingsGearButton(
    active: Boolean,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val gearAlpha by animateFloatAsState(
        targetValue = if (active) 0.32f else 1f,
        animationSpec = tween(180),
        label = "gearAlpha",
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 24.dp, bottom = 41.dp)
            .alpha(gearAlpha)
            .size(58.dp)
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Color(0x1F1C2C40),
                spotColor = Color(0x2E1C2C40),
            )
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(HollerTheme.colors.GlassSurface, HollerTheme.colors.GlassSurfaceBottom)
                )
            )
            .border(
                BorderStroke(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(HollerTheme.colors.GlassEdgeTop, HollerTheme.colors.GlassEdgeBottom)
                    ),
                ),
                CircleShape,
            )
            .clickable(enabled = !active) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "系统设置",
            tint = HollerTheme.colors.TextPrimary,
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun DockTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadgeDot: Boolean = false,
) {
    val tabBg by animateColorAsState(
        targetValue = if (selected) HollerTheme.colors.BrandElevated else Color.Transparent,
        animationSpec = tween(160),
        label = "dockTabBg",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(tabBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = HollerTheme.colors.TextPrimary,
                modifier = Modifier.size(17.dp),
            )
            Text(
                label,
                color = HollerTheme.colors.TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Top)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(HollerTheme.colors.Accent),
                )
            }
        }
    }
}
