package com.vongzh.holler.ui

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.vongzh.holler.audio.AudioRouteResolver
import com.vongzh.holler.audio.FloatingTalkService
import com.vongzh.holler.audio.HollerEngine
import com.vongzh.holler.audio.HollerForegroundService
import com.vongzh.holler.audio.PhraseSpeaker
import com.vongzh.holler.audio.PhraseStore
import com.vongzh.holler.audio.dsp.SoundFxSynthesizer
import com.vongzh.holler.audio.media.HollerMediaEngine
import com.vongzh.holler.audio.media.LocalMediaScanner
import com.vongzh.holler.audio.media.MediaItem
import com.vongzh.holler.ui.theme.HollerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Holler 主界面入口。
 *
 * 顶栏、中央 PTT 主按钮、底部 DOCK 与设置齿轮拆分至 [MainConsoleSections.kt]，
 * 各浮层面板分别位于 [VoiceEffectSheet.kt]、[PhraseSheet.kt]、[SoundFxSheet.kt]、
 * [ExteriorMusicSheet.kt]、[DeviceSelectorSheet.kt]、[SettingsSheet.kt]。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = applicationContext.getSharedPreferences(PhraseStore.PREF, Context.MODE_PRIVATE)

        setContent {
            var themeMode by remember { mutableIntStateOf(prefs.getInt(PhraseStore.KEY_THEME_MODE, 0)) }
            DisposableEffect(prefs) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == PhraseStore.KEY_THEME_MODE) {
                        themeMode = prefs.getInt(PhraseStore.KEY_THEME_MODE, 0)
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            HollerTheme(themeMode = themeMode) {
                HollerApp()
            }
        }

        // 前台保活服务：保证喊话随时可用
        HollerForegroundService.start(this)

        // 自动拉起车机常驻悬浮控制
        runCatching {
            val store = PhraseStore(this)
            if (store.floatingEnabled && Settings.canDrawOverlays(this)) {
                FloatingTalkService.start(this)
            }
        }.onFailure { Log.w("Holler", "悬浮服务启动失败: ${it.message}") }
    }
}

@Composable
fun HollerApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val engine = remember { HollerEngine.get(context) }
    val store = remember { PhraseStore(context) }
    val speaker = remember { PhraseSpeaker.get(context) }
    val mediaEngine = remember { HollerMediaEngine.get(context) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val prefs = remember { context.applicationContext.getSharedPreferences(PhraseStore.PREF, Context.MODE_PRIVATE) }

    val stage by engine.stageFlow.collectAsState()
    val route by engine.routeFlow.collectAsState()
    var level by remember { mutableIntStateOf(0) }
    var elapsed by remember { mutableFloatStateOf(0f) }
    val defaultHint = "车载喊话系统已就绪"
    var hint by remember { mutableStateOf(defaultHint) }

    var showSettings by remember { mutableStateOf(false) }
    var showDeviceSelector by remember { mutableStateOf(false) }
    var showPhrase by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showSoundFxSheet by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var newPhraseInput by remember { mutableStateOf("") }
    var phraseList by remember { mutableStateOf(store.items()) }
    var voiceEffect by remember { mutableStateOf(store.voiceEffect) }
    var isCancelling by remember { mutableStateOf(false) }
    var cancelProgress by remember { mutableFloatStateOf(0f) }
    var volumeFraction by remember { mutableFloatStateOf(store.outputVolume) }

    LaunchedEffect(volumeFraction) {
        val maxVol = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(15).coerceAtLeast(1)
        val targetIndex = (volumeFraction * maxVol).roundToInt()
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0) }
        mediaEngine.musicVolume = volumeFraction
        engine.outputVolume = volumeFraction
    }

    var isMediaPlaying by remember { mutableStateOf(mediaEngine.isPlaying) }
    var currentTrack by remember { mutableStateOf(mediaEngine.currentTrack) }
    var mediaPos by remember { mutableStateOf(mediaEngine.currentPosition) }
    var mediaDur by remember { mutableStateOf(mediaEngine.duration) }
    var mediaTracks by remember { mutableStateOf(mediaEngine.tracks) }
    var mediaPlayMode by remember { mutableStateOf(mediaEngine.playMode) }

    DisposableEffect(mediaEngine) {
        val listener = object : HollerMediaEngine.Listener {
            override fun onPlaybackStateChanged(isPlaying: Boolean, track: MediaItem?) {
                isMediaPlaying = isPlaying
                currentTrack = track
            }
            override fun onProgressUpdate(positionMs: Long, durationMs: Long) {
                mediaPos = positionMs
                mediaDur = durationMs
            }
            override fun onPlaylistChanged(tracks: List<MediaItem>) {
                mediaTracks = tracks
            }
            override fun onPlayModeChanged(mode: HollerMediaEngine.PlayMode) {
                mediaPlayMode = mode
            }
        }
        mediaEngine.registerListener(listener)
        onDispose { mediaEngine.unregisterListener(listener) }
    }

    // 实时同步 SharedPreferences 变更（如前台时收到外部广播修改音色/快捷语/音量）
    DisposableEffect(prefs) {
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                PhraseStore.KEY_VOICE_EFFECT -> {
                    voiceEffect = store.voiceEffect
                    engine.syncConfig(store)
                }
                PhraseStore.KEY_ITEMS, PhraseStore.KEY_LAUNCH_INDEX -> {
                    phraseList = store.items()
                }
                PhraseStore.KEY_OUTPUT_VOLUME -> {
                    volumeFraction = store.outputVolume
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) }
    }

    val safAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val item = LocalMediaScanner.parseFromSafUri(context, uri)
                withContext(Dispatchers.Main) {
                    mediaEngine.addTrack(item, playImmediately = true)
                    hint = "已导入并播放：${item.title}"
                }
            }
        }
    }

    val active = stage == HollerEngine.Stage.RECORDING
    val playing = stage == HollerEngine.Stage.PLAYING
    val urgent = active && (HollerEngine.MAX_SECONDS - elapsed) <= 3f

    LaunchedEffect(active) {
        if (active) {
            showVoiceSheet = false
            showPhrase = false
            showSoundFxSheet = false
            showMusicSheet = false
            showDeviceSelector = false
        }
    }

    LaunchedEffect(hint, stage, isCancelling) {
        if (!active && !playing && !isCancelling && hint != defaultHint) {
            delay(3500)
            hint = defaultHint
        }
    }

    fun pushEngineConfig() {
        engine.syncConfig(store)
    }

    fun refreshRouting(): AudioRouteResolver.RouteInfo {
        val r = engine.refreshRouting(store)
        mediaEngine.refreshAudioRouting()
        return r
    }

    val playPhraseAudio: (PhraseStore.Item) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        hint = "正在播报：${item.text}"
        scope.launch {
            val spoken = engine.speakText(item.text, store, speaker)
            hint = if (spoken) "播报完毕：${item.text}" else "播报失败（TTS 未生成声音）"
        }
    }

    val micPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hint = if (granted) "麦克风已授权，按住开始喊话" else "需要麦克风权限才能喊话"
    }

    val notifPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                voiceEffect = store.voiceEffect
                phraseList = store.items()
                volumeFraction = store.outputVolume
                pushEngineConfig()
                scope.launch(Dispatchers.Default) { refreshRouting() }
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(Unit) { speaker.init() }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        pushEngineConfig()
        val r = withContext(Dispatchers.Default) { refreshRouting() }
        if (r.device == null && store.outputDeviceId >= 0) {
            hint = "指定的设备不存在"
        }

        if (store.launchAutoPlay) {
            delay(1200)
            val target = store.resolvePreferredPhrase()
            if (target != null) {
                hint = "启动自动播报：${target.text}"
                val spoken = engine.speakText(target.text, store, speaker)
                if (!spoken) {
                    hint = "启动自动播报失败（TTS 未就绪）"
                }
            }
        }
    }

    LaunchedEffect(stage) {
        when (stage) {
            HollerEngine.Stage.RECORDING -> {
                while (engine.isRecording) {
                    level = engine.peakLevel
                    elapsed = engine.elapsedSeconds
                    delay(60)
                }
                elapsed = 0f
            }
            HollerEngine.Stage.PLAYING -> {
                while (engine.isPlaying) {
                    level = engine.peakLevel
                    delay(35)
                }
            }
            else -> {
                level = 0
                elapsed = 0f
            }
        }
    }

    BackHandler(enabled = showPhrase || showSoundFxSheet || showMusicSheet || showVoiceSheet || showSettings || showDeviceSelector) {
        when {
            showDeviceSelector -> showDeviceSelector = false
            showSettings -> showSettings = false
            showVoiceSheet -> showVoiceSheet = false
            showPhrase -> showPhrase = false
            showSoundFxSheet -> showSoundFxSheet = false
            showMusicSheet -> showMusicSheet = false
        }
    }

    Surface(color = HollerTheme.colors.BgBase, modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(HollerTheme.colors.BgBaseTop, HollerTheme.colors.BgBase)
                    )
                ),
        ) {
            val isDefaultIdle = !active && !playing && !isCancelling && hint == defaultHint
            val showTopPill = !isDefaultIdle && !active && !isCancelling
            val greenFade = 1f - cancelProgress * cancelProgress

            val glassDark = HollerTheme.colors.BgBase.luminance() < 0.5f
            val dockGlass = GlassStyle(
                fillColors = listOf(HollerTheme.colors.GlassSurface, HollerTheme.colors.GlassSurfaceBottom),
                sheen = Color.White.copy(alpha = if (glassDark) 0f else 0.30f),
                specular = Color.White.copy(alpha = if (glassDark) 0f else 0.18f),
                underGlow = Color.White.copy(alpha = if (glassDark) 0f else 0.16f),
                edgeColors = listOf(HollerTheme.colors.GlassEdgeTop, HollerTheme.colors.GlassEdgeBottom),
                innerRim = Color.Transparent,
            )
            val bubbleGlass = GlassStyle(
                fillColors = if (glassDark)
                    listOf(HollerTheme.colors.GlassSurface, HollerTheme.colors.GlassSurfaceBottom)
                else
                    listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.10f)),
                sheen = Color.White.copy(alpha = if (glassDark) 0f else 0.46f),
                specular = Color.White.copy(alpha = if (glassDark) 0f else 0.34f),
                underGlow = Color.White.copy(alpha = if (glassDark) 0f else 0.30f),
                edgeColors = if (glassDark)
                    listOf(HollerTheme.colors.GlassEdgeTop, HollerTheme.colors.GlassEdgeBottom)
                else
                    listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.55f)),
                innerRim = if (glassDark) Color.Transparent else Color(0x1A404E63),
            )

            var voiceItemCenterPx by remember { mutableFloatStateOf(0f) }
            var bubbleLeftPx by remember { mutableFloatStateOf(0f) }
            var bubbleWidthPx by remember { mutableFloatStateOf(0f) }
            val bubbleAnchorX = voiceItemCenterPx - bubbleLeftPx
            val bubbleOriginX = if (bubbleWidthPx > 0f) {
                (bubbleAnchorX / bubbleWidthPx).coerceIn(0.12f, 0.88f)
            } else 0.5f

            if (showVoiceSheet) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { showVoiceSheet = false }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                TopConsoleBar(
                    showTopPill = showTopPill,
                    playing = playing,
                    hint = hint,
                    deviceName = route?.device?.productName?.toString(),
                    onToggleDeviceSelector = { showDeviceSelector = !showDeviceSelector },
                )

                VerticalVolumeBar(
                    volume = volumeFraction,
                    onVolumeChange = {
                        volumeFraction = it
                        store.outputVolume = it
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 26.dp),
                )

                PushToTalkCenter(
                    level = level,
                    elapsed = elapsed,
                    active = active,
                    playing = playing,
                    urgent = urgent,
                    isCancelling = isCancelling,
                    cancelProgress = cancelProgress,
                    greenFade = greenFade,
                    hasMicPermission = { hasMic(context) },
                    onRequestMicPermission = { micPerm.launch(Manifest.permission.RECORD_AUDIO) },
                    onStartTalk = {
                        val started = engine.startRecording()
                        if (started) hint = "正在喊话…松开发送"
                        started
                    },
                    onCancelProgress = { cancelProgress = it },
                    onCancellingChanged = { now ->
                        isCancelling = now
                        hint = if (now) "松开手指，取消喊话" else "正在喊话…松开发送"
                    },
                    onCancelRelease = {
                        engine.cancelRecording()
                        hint = "已取消喊话"
                    },
                    onCommitRelease = {
                        if (engine.isRecording) {
                            hint = "正在发送至车外喇叭…"
                            scope.launch {
                                val n = engine.stopAndPlay()
                                hint = if (n > 0) "已完成车外播报" else "录音太短"
                            }
                        }
                    },
                    onGestureReset = {
                        isCancelling = false
                        cancelProgress = 0f
                    },
                    onStartFailed = { hint = "录音启动失败" },
                )

                BottomActionDock(
                    active = active,
                    voiceEffect = voiceEffect,
                    showVoiceSheet = showVoiceSheet,
                    showPhrase = showPhrase,
                    showSoundFxSheet = showSoundFxSheet,
                    showMusicSheet = showMusicSheet,
                    isMediaPlaying = isMediaPlaying,
                    currentTrackTitle = currentTrack?.title,
                    dockGlass = dockGlass,
                    onVoiceItemCenterChanged = { voiceItemCenterPx = it },
                    onToggleVoice = {
                        showPhrase = false
                        showSoundFxSheet = false
                        showMusicSheet = false
                        showVoiceSheet = !showVoiceSheet
                    },
                    onTogglePhrase = {
                        showVoiceSheet = false
                        showSoundFxSheet = false
                        showMusicSheet = false
                        showPhrase = !showPhrase
                    },
                    onToggleSoundFx = {
                        showVoiceSheet = false
                        showPhrase = false
                        showMusicSheet = false
                        showSoundFxSheet = !showSoundFxSheet
                    },
                    onToggleMusic = {
                        showVoiceSheet = false
                        showPhrase = false
                        showSoundFxSheet = false
                        showMusicSheet = !showMusicSheet
                    },
                    onToggleMediaPlayPause = { mediaEngine.togglePlayPause() },
                )

                VoiceEffectSheet(
                    visible = showVoiceSheet,
                    voiceEffect = voiceEffect,
                    bubbleAnchorX = bubbleAnchorX,
                    bubbleOriginX = bubbleOriginX,
                    glassDark = glassDark,
                    bubbleGlass = bubbleGlass,
                    onBoundsChanged = { leftPx, widthPx ->
                        bubbleLeftPx = leftPx
                        bubbleWidthPx = widthPx
                    },
                    onSelectEffect = { effect ->
                        voiceEffect = effect
                        store.voiceEffect = effect
                        engine.setVoiceEffect(effect)
                        pushEngineConfig()
                        showVoiceSheet = false
                        hint = "已切换为：${effect.label}（${effect.desc}）"
                    },
                )

                SettingsGearButton(
                    active = active,
                    onClick = {
                        showVoiceSheet = false
                        showSettings = true
                    },
                )
            }

            PhraseSheet(
                visible = showPhrase,
                phraseList = phraseList,
                launchIndex = store.launchIndex,
                newPhraseInput = newPhraseInput,
                onNewPhraseInputChange = { newPhraseInput = it },
                onAddPhrase = { t ->
                    store.add(t)
                    phraseList = store.items()
                    newPhraseInput = ""
                    HollerForegroundService.update(context)
                    hint = "已新增快捷语：$t"
                },
                onPlayPhrase = { item ->
                    showPhrase = false
                    playPhraseAudio(item)
                },
                onDeletePhrase = { item ->
                    store.remove(item.id)
                    phraseList = store.items()
                    HollerForegroundService.update(context)
                    hint = "已删除快捷语"
                },
                onDismiss = { showPhrase = false },
            )

            SoundFxSheet(
                visible = showSoundFxSheet,
                onDismiss = { showSoundFxSheet = false },
                onPlayEffect = { fx ->
                    hint = "正在播放车外音效：${fx.title}"
                    scope.launch {
                        val pcm = when (fx) {
                            SoundFxKind.CHIME -> SoundFxSynthesizer.chimePcm()
                            SoundFxKind.DUCK -> SoundFxSynthesizer.duckPcm()
                            SoundFxKind.WHISTLE -> SoundFxSynthesizer.whistlePcm()
                            SoundFxKind.HORN -> SoundFxSynthesizer.hornPcm()
                            SoundFxKind.REVERSE -> SoundFxSynthesizer.reverseWarningPcm()
                            SoundFxKind.SIREN -> SoundFxSynthesizer.sirenPcm()
                            SoundFxKind.TONE -> SoundFxSynthesizer.tonePcm()
                        }
                        engine.playPcm(pcm)
                    }
                },
            )

            ExteriorMusicSheet(
                visible = showMusicSheet,
                onDismiss = { showMusicSheet = false },
                mediaEngine = mediaEngine,
                isPlaying = isMediaPlaying,
                currentTrack = currentTrack,
                positionMs = mediaPos,
                durationMs = mediaDur,
                tracks = mediaTracks,
                playMode = mediaPlayMode,
                duckingEnabled = store.duckingEnabled,
                onDuckingChange = {
                    store.duckingEnabled = it
                    mediaEngine.isDuckingEnabled = it
                    hint = if (it) "已开启车外音频闪避 (喊话时自动避让压低)" else "已关闭车外音频闪避"
                },
                onImportClick = { safAudioPicker.launch(arrayOf("audio/*")) },
                onScanClick = {
                    scope.launch(Dispatchers.IO) {
                        val scanned = LocalMediaScanner.scanAll(context)
                        withContext(Dispatchers.Main) {
                            mediaEngine.setPlaylist(scanned)
                            hint = "已重新扫描到 ${scanned.size} 首本地音乐"
                        }
                    }
                },
            )

            val availableDevices = remember(route) {
                (route?.outputDevices ?: AudioRouteResolver.listOutputDevices(context)).filter { dev ->
                    dev.type != AudioDeviceInfo.TYPE_TELEPHONY &&
                        dev.type != AudioDeviceInfo.TYPE_FM_TUNER &&
                        dev.type != AudioDeviceInfo.TYPE_TV_TUNER
                }
            }
            DeviceSelectorSheet(
                visible = showDeviceSelector,
                onDismiss = { showDeviceSelector = false },
                currentRoute = route,
                availableDevices = availableDevices,
                preferredDeviceId = store.outputDeviceId.takeIf { it >= 0 },
                onSelectDevice = { devId ->
                    store.outputDeviceId = devId ?: -1
                    refreshRouting()
                    hint = if (devId != null) "已切换车外广播输出设备" else "已恢复智能自动匹配通道"
                    showDeviceSelector = false
                },
                onOpenSettings = {
                    showDeviceSelector = false
                    showSettings = true
                },
            )

            SettingsDialog(
                visible = showSettings,
                context = context,
                store = store,
                engine = engine,
                route = route,
                onReresolve = { refreshRouting() },
                onPhrasesChanged = { phraseList = store.items() },
                onHint = { hint = it },
                onDismiss = { showSettings = false },
            )
        }
    }
}

private fun hasMic(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
