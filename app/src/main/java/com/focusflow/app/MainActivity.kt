package com.focusflow.app

import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val BgWhite = Color(0xFFFFFFFF)
private val LavenderTrack = Color(0xFFF1EFFD)
private val LavenderProgress = Color(0xFF9B8AFB)
private val InkBlack = Color(0xFF141414)
private val SubGray = Color(0xFF5A5A60)
private val PillSelected = Color(0xFFEAEAEA)
private val CardBg = Color(0xFFF7F7FA)

class MainActivity : ComponentActivity() {

    var onTouchActivityState: ((Boolean) -> Unit)? = null
    var onTouchMoveHeartbeat: (() -> Unit)? = null
    var onActivityLifecycleActive: ((Boolean) -> Unit)? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> onTouchActivityState?.invoke(true)
            MotionEvent.ACTION_MOVE -> onTouchMoveHeartbeat?.invoke()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onTouchActivityState?.invoke(false)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = BgWhite,
                    surface = BgWhite,
                    primary = InkBlack
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = if (softUpsideDownState.value) 180f else 0f
                        }
                ) {
                    FocusFlowApp()
                }
            }
        }

        setupFourWayRotation()
        window.decorView.post { applyImmersiveFullscreen() }
    }

    private val softUpsideDownState = mutableStateOf(false)
    private var accelSensorManager: SensorManager? = null
    private var accelSensorListener: SensorEventListener? = null
    private var pendingOrientCode: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var pendingOrientSinceMs: Long = 0L

    @Suppress("DEPRECATION")
    private fun getCurrentDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.rotation ?: Surface.ROTATION_0
            } else {
                windowManager.defaultDisplay.rotation
            }
        } catch (_: Throwable) {
            Surface.ROTATION_0
        }
    }

    private fun setupFourWayRotation() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        accelSensorManager = sm
        accelSensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                val absX = kotlin.math.abs(ax)
                val absY = kotlin.math.abs(ay)

                // 即使手机平放在桌面上，只要稍微抬起任意一条边（含底部），重力分量 >= 2.5 m/s² 就能精准感应全部 4 个方向
                val target = when {
                    ay > 2.5f && absY > absX * 1.15f -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    ay < -2.5f && absY > absX * 1.15f -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                    ax > 3.0f && absX > absY * 1.15f -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    ax < -3.0f && absX > absY * 1.15f -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                    else -> return
                }

                val now = System.currentTimeMillis()
                if (target != pendingOrientCode) {
                    pendingOrientCode = target
                    pendingOrientSinceMs = now
                    return
                }
                if (now - pendingOrientSinceMs < 260L) return

                if (target == ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT) {
                    // 先请求系统倒立竖屏；若国产 ROM（澎湃 OS / ColorOS）底层屏蔽了 180° 窗口旋转，立即用 180° 软旋转无缝接管！
                    if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT &&
                        requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    ) {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                    val rot = getCurrentDisplayRotation()
                    if (rot == Surface.ROTATION_180) {
                        if (softUpsideDownState.value) softUpsideDownState.value = false
                    } else if (rot == Surface.ROTATION_0) {
                        if (!softUpsideDownState.value) softUpsideDownState.value = true
                    }
                } else {
                    if (softUpsideDownState.value) softUpsideDownState.value = false
                    if (requestedOrientation != target) {
                        requestedOrientation = target
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
    }



    private fun applyImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (getCurrentDisplayRotation() == Surface.ROTATION_180 && softUpsideDownState.value) {
            softUpsideDownState.value = false
        }
        window.decorView.post { applyImmersiveFullscreen() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.post { applyImmersiveFullscreen() }
        }
    }

    override fun onResume() {
        super.onResume()
        onActivityLifecycleActive?.invoke(true)
        accelSensorListener?.let { l -> accelSensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { s -> accelSensorManager?.registerListener(l, s, SensorManager.SENSOR_DELAY_UI) } }
        window.decorView.post { applyImmersiveFullscreen() }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            FocusTimerService.startAutoPilot(this)
        }
    }

    override fun onPause() {
        accelSensorListener?.let { accelSensorManager?.unregisterListener(it) }
        onActivityLifecycleActive?.invoke(false)
        super.onPause()
    }

    fun setWindowBrightness(brightness: Float) {
        val lp = window.attributes
        if (lp.screenBrightness != brightness) {
            lp.screenBrightness = brightness
            window.attributes = lp
        }
    }

    override fun onDestroy() {
        accelSensorListener?.let { accelSensorManager?.unregisterListener(it) }
        accelSensorListener = null
        FocusSoundEngine.stop()
        ClockTickEngine.stop()
        super.onDestroy()
    }
}

private fun loadElementCfg(p: android.content.SharedPreferences, prefix: String): ElementStyleConfig {
    return ElementStyleConfig(
        scalePercent = p.getInt("${prefix}_scale", 100).coerceIn(50, 200),
        offsetX = p.getInt("${prefix}_x", 0).coerceIn(-300, 300),
        offsetY = p.getInt("${prefix}_y", 0).coerceIn(-300, 300),
        colorIndex = p.getInt("${prefix}_c", 0).coerceIn(0, CustomFgPalette.size)
    )
}

private fun saveElementCfg(
    editor: android.content.SharedPreferences.Editor,
    prefix: String,
    el: ElementStyleConfig
) {
    editor.putInt("${prefix}_scale", el.scalePercent)
    editor.putInt("${prefix}_x", el.offsetX)
    editor.putInt("${prefix}_y", el.offsetY)
    editor.putInt("${prefix}_c", el.colorIndex)
}

private fun loadStyleConfig(context: Context, styleIdx: Int): FocusCustomConfig {
    val p = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
    val k = "st${styleIdx}"
    return FocusCustomConfig(
        bgColorIndex = p.getInt("${k}_bg", 0).coerceIn(0, CustomBgPalette.size),
        clock = loadElementCfg(p, "${k}_clock"),
        countdown = loadElementCfg(p, "${k}_cd"),
        progressBar = loadElementCfg(p, "${k}_bar"),
        timeRange = loadElementCfg(p, "${k}_range"),
        title = loadElementCfg(p, "${k}_title")
    )
}

private fun loadAllStyleConfigs(context: Context): List<FocusCustomConfig> {
    return List(FocusStyleList.size) { idx -> loadStyleConfig(context, idx) }
}

private fun saveStyleConfig(context: Context, styleIdx: Int, cfg: FocusCustomConfig) {
    val editor = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE).edit()
    val k = "st${styleIdx}"
    editor.putInt("${k}_bg", cfg.bgColorIndex)
    saveElementCfg(editor, "${k}_clock", cfg.clock)
    saveElementCfg(editor, "${k}_cd", cfg.countdown)
    saveElementCfg(editor, "${k}_bar", cfg.progressBar)
    saveElementCfg(editor, "${k}_range", cfg.timeRange)
    saveElementCfg(editor, "${k}_title", cfg.title)
    editor.apply()
}

private fun formatDurationSec(sec: Int): String {
    val safe = sec.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }
}

@Composable
private fun rememberSyncedClockNowMs(): Long {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        // 提前 35ms 向低延迟连续音频流注入“滴”声，精准抵消 Android 音频输出缓冲延迟，
        // 使声音到达耳朵的瞬间与屏幕时间秒数 + 倒计时秒数翻页完全合一
        val audioLeadMs = 35L
        while (true) {
            val cur = System.currentTimeMillis()
            val nextSecMs = ((cur / 1000L) + 1L) * 1000L
            val preTriggerWait = nextSecMs - audioLeadMs - cur
            if (preTriggerWait > 0L) {
                delay(preTriggerWait)
            }
            ClockTickEngine.triggerExactSecondTick()
            val visualWait = nextSecMs - System.currentTimeMillis()
            if (visualWait > 0L) {
                delay(visualWait)
            }
            nowMs = System.currentTimeMillis().coerceAtLeast(nextSecMs)
        }
    }
    return nowMs
}

@Composable
fun FocusFlowApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(2) }
    var dockVisible by remember { mutableStateOf(true) }
    var showEditPanel by remember { mutableStateOf(false) }
    var showSettingsPanel by remember { mutableStateOf(false) }
    val savedStyleInit = remember {
        context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
            .getInt("ui_style_index", 0)
            .coerceIn(0, FocusStyleList.lastIndex)
    }
    var currentStyleIndex by remember { mutableIntStateOf(savedStyleInit) }
    var styleConfigs by remember { mutableStateOf(loadAllStyleConfigs(context)) }
    val customConfig = styleConfigs.getOrElse(currentStyleIndex) { FocusCustomConfig() }
    var focusSettings by remember { mutableStateOf(loadFocusSettings(context)) }
    var latestRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var styleNextTrigger by remember { mutableIntStateOf(0) }
    var peekBrightUntilMs by remember { mutableLongStateOf(0L) }
    var schedulePeekOpen by remember { mutableStateOf(false) }
    var schedulePeekTab by remember { mutableIntStateOf(0) } // 0=今日日程, 1=今日任务, 2=日程+任务同屏
    var schedulePeekSec by remember { mutableIntStateOf(0) }

    // 系统返回键：先关闭设置/编辑/日程浮层并回到时间主界面；不在时间主界面时先回时间主界面；已在时间主界面再按才退出应用
    BackHandler(enabled = showSettingsPanel || showEditPanel || schedulePeekOpen || selectedTab != 2) {
        when {
            showSettingsPanel -> {
                showSettingsPanel = false
                selectedTab = 2
            }
            showEditPanel -> {
                showEditPanel = false
            }
            schedulePeekOpen -> {
                schedulePeekOpen = false
            }
            selectedTab != 2 -> {
                selectedTab = 2
            }
        }
    }
    var weatherText by remember { mutableStateOf(WangduWeatherHelper.loadCached(context)) }
    val syncedNowMs = rememberSyncedClockNowMs()
    var deepWorkRecords by remember { mutableStateOf(DeepWorkStore.loadAll(context)) }
    var rewardRedemptions by remember { mutableStateOf(FocusRewardStore.loadRecords(context)) }
    var realBalanceRecords by remember { mutableStateOf(RealBalanceStore.loadRecords(context)) }
    var rewardThemeIndex by remember { mutableIntStateOf(FocusRewardStore.loadThemeIndex(context)) }
    var coinsPerHourTenths by remember { mutableIntStateOf(FocusRewardStore.loadCoinsPerHourTenths(context)) }
    var lossAversionConfig by remember { mutableStateOf(LossAversionStore.loadConfig(context)) }
    var weekGoal by remember { mutableIntStateOf(DeepWorkStore.loadWeekGoal(context)) }
    val todayKey = DeepWorkStore.todayKey()
    val todayCompletedIds = deepWorkRecords[todayKey]?.completedEventIds ?: emptySet()

    val isSoundPlaying by FocusSoundEngine.isPlaying.collectAsState()

    val timerState by TimerRepository.state.collectAsState()
    val calendarEvents by TimerRepository.events.collectAsState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var hasCalendarPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var todos by remember { mutableStateOf(TodoStore.load(context)) }
    var googleTasksStatus by remember { mutableStateOf("Tasks 双向检测中") }
    var googleTasksSyncTrigger by remember { mutableIntStateOf(0) }
    val appScope = rememberCoroutineScope()
    var showNewTaskDialog by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCalendarPerm = grants[Manifest.permission.READ_CALENDAR] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        if (hasCalendarPerm) {
            FocusTimerService.startAutoPilot(context)
        }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasCalendarPerm) needed.add(Manifest.permission.READ_CALENDAR)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
        if (hasCalendarPerm) {
            FocusTimerService.startAutoPilot(context)
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val updateConfig: (FocusCustomConfig) -> Unit = { next ->
        val idx = currentStyleIndex.coerceIn(0, FocusStyleList.lastIndex)
        styleConfigs = styleConfigs.toMutableList().also { it[idx] = next }
        saveStyleConfig(context, idx, next)
    }

    var isApplyingRemoteSync by remember { mutableStateOf(false) }

    val updateSettings: (FocusSettings) -> Unit = { next ->
        val prev = focusSettings
        val gestureChanged = prev.motionSensitivity != next.motionSensitivity ||
            prev.pokeUpActionIndex != next.pokeUpActionIndex ||
            prev.pokeDownActionIndex != next.pokeDownActionIndex ||
            prev.pokeCenterActionIndex != next.pokeCenterActionIndex ||
            prev.rewardPokeUpActionIndex != next.rewardPokeUpActionIndex ||
            prev.rewardPokeDownActionIndex != next.rewardPokeDownActionIndex ||
            prev.proximityWaveEnabled != next.proximityWaveEnabled ||
            prev.proximityWaveActionIndex != next.proximityWaveActionIndex ||
            prev.deskDoubleTapEnabled != next.deskDoubleTapEnabled ||
            prev.deskDoubleTapSensitivity != next.deskDoubleTapSensitivity ||
            prev.deskDoubleTapActionIndex != next.deskDoubleTapActionIndex ||
            prev.pokeDoubleUpEnabled != next.pokeDoubleUpEnabled ||
            prev.pokeDoubleUpActionIndex != next.pokeDoubleUpActionIndex
        focusSettings = next
        saveFocusSettings(context, next)
        if (gestureChanged && !isApplyingRemoteSync) {
            CloudSyncManager.markGesturesLocallyModified(context)
            CloudSyncManager.notifyLocalChanged(context, next)
        }
    }

    // 同步音量与默认预设到声音引擎
    LaunchedEffect(Unit) {
        FocusSoundEngine.setVolume(focusSettings.soundVolume)
        val p = FocusSoundPreset.entries[focusSettings.soundPresetIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)]
        FocusSoundEngine.selectPreset(p, autoPlay = false)
    }

    // 同步钟表滴答声开关、音色与音量
    LaunchedEffect(
        focusSettings.tickSoundEnabled,
        focusSettings.tickSoundIndex,
        focusSettings.tickSoundVolume
    ) {
        ClockTickEngine.setVolume(focusSettings.tickSoundVolume)
        val tp = ClockTickPreset.entries[focusSettings.tickSoundIndex.coerceIn(0, ClockTickPreset.entries.lastIndex)]
        ClockTickEngine.setEnabled(focusSettings.tickSoundEnabled, tp)
    }

    // 每 15 分钟后台刷新一次河北省保定市望都县实时天气与温度
    LaunchedEffect(Unit) {
        while (true) {
            val fresh = WangduWeatherHelper.fetchLatest(context)
            if (fresh.isNotBlank()) {
                weatherText = fresh
            }
            delay(15 * 60 * 1000L)
        }
    }

    var rootGranted by remember { mutableStateOf(false) }

    // 启动时自动向 Magisk/su 申请或检测 Root 权限（无 Root 手机自动跳过，不影响正常使用）
    LaunchedEffect(focusSettings.rootEnabled) {
        rootGranted = if (focusSettings.rootEnabled) {
            RootAutomationHelper.checkOrRequestRoot()
        } else {
            false
        }
    }

    val appCoroutineScope = rememberCoroutineScope()
    var showVpnPromptDialog by remember { mutableStateOf(false) }
    var vpnCheckDoneThisLaunch by remember { mutableStateOf(false) }

    // 启动时若已获 Root，自动检测是否已连上 VPN；未连接且本机存在 99 加速脚本时自动弹窗询问
    LaunchedEffect(rootGranted) {
        if (rootGranted && !vpnCheckDoneThisLaunch) {
            vpnCheckDoneThisLaunch = true
            delay(800L)
            if (!RootAutomationHelper.isVpnActive() && RootAutomationHelper.hasVpnScript()) {
                showVpnPromptDialog = true
            }
        }
    }

    // 打开专注时钟期间，每 1 分钟强制刷新一次谷歌日历并拉取最新日程
    LaunchedEffect(focusSettings.rootCalendarSyncEveryMin, rootGranted) {
        if (!focusSettings.rootCalendarSyncEveryMin) return@LaunchedEffect
        delay(5_000L)
        while (true) {
            RootAutomationHelper.forceRefreshGoogleCalendar(context, rootGranted)
            delay(60_000L)
        }
    }

    // 同步多轨白噪音混音层到音频引擎
    LaunchedEffect(
        focusSettings.mixLayer1PresetIndex,
        focusSettings.mixLayer1Volume,
        focusSettings.mixLayer2PresetIndex,
        focusSettings.mixLayer2Volume
    ) {
        val p1 = FocusSoundPreset.entries.getOrNull(focusSettings.mixLayer1PresetIndex)
        val p2 = FocusSoundPreset.entries.getOrNull(focusSettings.mixLayer2PresetIndex)
        FocusSoundEngine.setMixLayers(p1, focusSettings.mixLayer1Volume, p2, focusSettings.mixLayer2Volume)
    }

    // 跨午夜 00:00 自动切日刷新日程队列与记分板
    var lastObservedDateKey by remember { mutableStateOf(DeepWorkStore.todayKey()) }
    LaunchedEffect(syncedNowMs / 60_000L) {
        val curKey = DeepWorkStore.todayKey()
        if (curKey != lastObservedDateKey) {
            lastObservedDateKey = curKey
            deepWorkRecords = DeepWorkStore.loadAll(context)
            RootAutomationHelper.forceRefreshGoogleCalendar(context, rootGranted)
        }
    }

    // 实时 OTA 更新循环（可调间隔防限流），有 Root 时自动静默安装并重启回到专注时钟
    LaunchedEffect(
        focusSettings.autoCheckUpdateEnabled,
        focusSettings.useChinaMirror,
        focusSettings.rootSilentUpdateEnabled,
        focusSettings.otaIntervalSeconds,
        rootGranted
    ) {
        if (!focusSettings.autoCheckUpdateEnabled) return@LaunchedEffect
        var lastTriggeredVersionCode = 0
        var autoDownloading = false
        delay(2000L)
        while (true) {
            if (!autoDownloading) {
                val res = AppUpdater.checkLatest(focusSettings.useChinaMirror)
                res.onSuccess { info ->
                    latestRelease = info
                    if (info.versionCode > BuildConfig.VERSION_CODE &&
                        info.versionCode > lastTriggeredVersionCode
                    ) {
                        lastTriggeredVersionCode = info.versionCode
                        autoDownloading = true
                        toastMessage = "发现新版本 v${info.versionName}，正在自动下载…"
                        var lastShownPct = -10
                        val dl = AppUpdater.downloadApk(
                            context = context,
                            apkUrl = info.apkUrl,
                            useChinaMirror = focusSettings.useChinaMirror
                        ) { pct ->
                            if (pct - lastShownPct >= 20 || pct == 100) {
                                lastShownPct = pct
                                toastMessage = "自动下载 v${info.versionName}：$pct%"
                            }
                        }
                        autoDownloading = false
                        dl.onSuccess { apkFile ->
                            if (rootGranted && focusSettings.rootSilentUpdateEnabled) {
                                toastMessage = "v${info.versionName} 下载完成，Root 静默更新并自动重启…"
                                val ok = RootAutomationHelper.silentInstallApkAndRelaunch(apkFile)
                                if (!ok) {
                                    AppUpdater.installApk(context, apkFile)
                                }
                            } else {
                                toastMessage = "v${info.versionName} 下载完成，正在打开安装界面…"
                                AppUpdater.installApk(context, apkFile)
                            }
                        }.onFailure {
                            // 下载失败允许下一轮 10 秒后自动重试
                            lastTriggeredVersionCode = 0
                            toastMessage = "自动下载失败，10秒后自动重试"
                        }
                    }
                }
            }
            delay(focusSettings.otaIntervalSeconds.coerceAtLeast(10) * 1000L)
        }
    }

    // 顶部提示气泡 2 秒后自动淡出
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2000L)
            toastMessage = null
        }
    }

    // 在专注时钟主界面，底部 Dock 栏 10 秒后自动隐藏（点右下角小箭头可随时再呼出）
    LaunchedEffect(
        selectedTab,
        dockVisible,
        showEditPanel,
        showSettingsPanel,
        schedulePeekOpen,
        showNewTaskDialog,
        showVpnPromptDialog
    ) {
        if (selectedTab == 2 && dockVisible && !showEditPanel && !showSettingsPanel &&
            !schedulePeekOpen && !showNewTaskDialog && !showVpnPromptDialog
        ) {
            delay(10_000L)
            dockVisible = false
        }
    }

    val openSchedulePeek: (Int) -> Unit = { tab ->
        val dur = focusSettings.schedulePeekDurationSec
        schedulePeekTab = tab.coerceIn(0, 2)
        schedulePeekOpen = true
        schedulePeekSec = dur
    }

    val toggleCalendarEventDone: (CalendarTask) -> Unit = { ev ->
        val (nextRecords, nowDone) = DeepWorkStore.toggleEventCompleted(deepWorkRecords, ev)
        deepWorkRecords = nextRecords
        DeepWorkStore.saveAll(context, nextRecords)
        val hrs = DeepWorkStore.hoursForEvent(ev)
        val hrLabel = if (hrs.isNotEmpty()) "${hrs.min()}:00-${hrs.max() + 1}:00" else "今日"
        val isFitness = DeepWorkStore.isFitnessTitle(ev.title)
        toastMessage = if (nowDone) {
            if (isFitness) {
                "已完成「${ev.title}」，记分板 $hrLabel 已标红（健身不计专注度）"
            } else {
                "已完成「${ev.title}」，记分板 $hrLabel 已涂黑并记入名称"
            }
        } else {
            "已取消「${ev.title}」完成标记"
        }
    }

    // 日程/任务预览浮层倒计时（0 表示常驻不自动关闭；弹窗输入新任务时暂停倒计时）
    LaunchedEffect(schedulePeekOpen, focusSettings.schedulePeekDurationSec) {
        if (schedulePeekOpen && schedulePeekSec > 0) {
            while (schedulePeekOpen && schedulePeekSec > 0) {
                delay(1000L)
                if (!showNewTaskDialog) {
                    schedulePeekSec = (schedulePeekSec - 1).coerceAtLeast(0)
                }
            }
            if (schedulePeekSec == 0 && !showNewTaskDialog) {
                schedulePeekOpen = false
            }
        }
    }

    // 光线传感器监测器（晚上 21:00–23:00 监测房间是否关灯，白天也持续学习开灯照度基线）
    val ambientLightMonitor = remember { AmbientLightMonitor(context) }
    val ambientLightState by ambientLightMonitor.state.collectAsState()
    DisposableEffect(
        focusSettings.autoBrightnessEnabled,
        focusSettings.lightSensorNightEnabled,
        focusSettings.darkAutoSleepWaveEnabled
    ) {
        val needLightSensor = (focusSettings.autoBrightnessEnabled && focusSettings.lightSensorNightEnabled) ||
            focusSettings.darkAutoSleepWaveEnabled
        if (needLightSensor) {
            ambientLightMonitor.start()
        } else {
            ambientLightMonitor.stop()
        }
        onDispose { ambientLightMonitor.stop() }
    }

    // Root 90% 充电保护：每 60 秒检查电量并自动控制硬件充电节点（充到 90% 暂停，低于 82% 恢复）
    var chargeLimitStatus by remember { mutableStateOf("") }
    LaunchedEffect(rootGranted, focusSettings.rootEnabled, focusSettings.rootChargeLimit90Enabled) {
        if (!rootGranted || !focusSettings.rootEnabled) {
            chargeLimitStatus = if (focusSettings.rootChargeLimit90Enabled) "等待 Root 授权后生效" else "充电保护已关闭"
            return@LaunchedEffect
        }
        while (true) {
            val (_, desc) = RootAutomationHelper.applyChargeLimitPolicy(
                enableLimit = focusSettings.rootChargeLimit90Enabled,
                maxPercent = 90,
                resumePercent = 82
            )
            chargeLimitStatus = desc
            delay(60_000L)
        }
    }

    // 关灯助眠三档声景（① 深度睡眠波默认自动开 → ② 屋顶雨声 → ③ 自然雨声；关灯时仅向上戳循环切换）
    val darkSleepPresets = remember {
        listOf(
            FocusSoundPreset.DELTA_2_5HZ,
            FocusSoundPreset.ROOF_RAIN,
            FocusSoundPreset.RAIN_DARK
        )
    }
    var sleepWaveAutoActive by remember { mutableStateOf(false) }
    var darkSleepSlot by remember { mutableIntStateOf(0) }
    var preDarkSoundIndex by remember { mutableIntStateOf(focusSettings.soundPresetIndex) }
    var preDarkWasPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(
        ambientLightState.isRoomDark,
        focusSettings.darkAutoSleepWaveEnabled
    ) {
        if (!focusSettings.darkAutoSleepWaveEnabled) {
            sleepWaveAutoActive = false
            return@LaunchedEffect
        }
        if (ambientLightState.isRoomDark && !sleepWaveAutoActive) {
            preDarkSoundIndex = focusSettings.soundPresetIndex
            preDarkWasPlaying = FocusSoundEngine.isPlaying.value
            sleepWaveAutoActive = true
            darkSleepSlot = 0
            val firstPreset = darkSleepPresets[0]
            updateSettings(focusSettings.copy(soundPresetIndex = firstPreset.ordinal))
            FocusSoundEngine.start(firstPreset)
            toastMessage = "检测到关灯 · 自动开启深度睡眠波（向上戳切换雨声）"
        } else if (!ambientLightState.isRoomDark && sleepWaveAutoActive) {
            sleepWaveAutoActive = false
            darkSleepSlot = 0
            val restoreIdx = preDarkSoundIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)
            val prevPreset = FocusSoundPreset.entries[restoreIdx]
            updateSettings(focusSettings.copy(soundPresetIndex = restoreIdx))
            if (FocusSoundEngine.isPlaying.value || preDarkWasPlaying) {
                FocusSoundEngine.start(prevPreset)
            } else {
                FocusSoundEngine.selectPreset(prevPreset, autoPlay = false)
            }
            toastMessage = "检测到开灯 · 已切回「${prevPreset.displayName}」"
        }
    }

    // 纯光线传感器自动亮度控制（已移除 23 点强制压暗，完全以检测开灯/关灯为准）
    LaunchedEffect(
        focusSettings.autoBrightnessEnabled,
        focusSettings.brightHighHour,
        focusSettings.brightLowHour,
        focusSettings.lightSensorNightEnabled,
        ambientLightState.isRoomDark,
        peekBrightUntilMs
    ) {
        val act = context as? MainActivity ?: return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            if (now < peekBrightUntilMs) {
                act.setWindowBrightness(0.80f)
                delay((peekBrightUntilMs - now).coerceAtLeast(200L))
                continue
            }
            if (!focusSettings.autoBrightnessEnabled) {
                act.setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            } else if (focusSettings.lightSensorNightEnabled) {
                // 全天候完全以光线传感器判定开灯/关灯为准（无 23 点强制最低）
                val targetBrightness = if (ambientLightState.isRoomDark) 0.01f else 1.0f
                act.setWindowBrightness(targetBrightness)
            } else {
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val inDayHigh = isInHighBrightnessWindow(h, focusSettings.brightHighHour, focusSettings.brightLowHour)
                act.setWindowBrightness(if (inDayHigh) 1.0f else 0.01f)
            }
            delay(15_000L)
        }
    }

    // 统一手势动作执行器（支架轻碰 + 前置摄像头隔空挥手共用）
    val executeTouchAction: (TouchAction, String) -> Unit = { action, prefix ->
        if (focusSettings.pokeFeedbackBeep) {
            val tickPreset = ClockTickPreset.entries[focusSettings.tickSoundIndex.coerceIn(0, ClockTickPreset.entries.lastIndex)]
            ClockTickEngine.previewOnce(tickPreset)
        }
        if (focusSettings.pokeFeedbackVibrate) {
            VibrationHelper.vibrateCustom(
                context = context,
                durationMs = 55,
                gapMs = 40,
                count = 1,
                amplitudePercent = focusSettings.vibrateAmplitude
            )
        }
        when (action) {
            TouchAction.TOGGLE_SOUND -> {
                val p = FocusSoundPreset.entries[focusSettings.soundPresetIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)]
                val playing = FocusSoundEngine.toggle(p)
                toastMessage = "$prefix：${if (playing) "已开启" else "已停止"} ${p.displayName}"
            }
            TouchAction.NEXT_SOUND -> {
                val nextIdx = (focusSettings.soundPresetIndex + 1) % FocusSoundPreset.entries.size
                val p = FocusSoundPreset.entries[nextIdx]
                updateSettings(focusSettings.copy(soundPresetIndex = nextIdx))
                FocusSoundEngine.start(p)
                toastMessage = "$prefix：切换 ${p.displayName}"
            }
            TouchAction.TOGGLE_ALPHA -> {
                val alphaIdx = FocusSoundPreset.ALPHA_10HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = alphaIdx))
                val playing = FocusSoundEngine.toggle(FocusSoundPreset.ALPHA_10HZ)
                toastMessage = "$prefix：${if (playing) "开启" else "停止"} 阿尔法波 (10Hz)"
            }
            TouchAction.TOGGLE_BROWN -> {
                val brownIdx = FocusSoundPreset.BROWN_NOISE.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = brownIdx))
                val playing = FocusSoundEngine.toggle(FocusSoundPreset.BROWN_NOISE)
                toastMessage = "$prefix：${if (playing) "开启" else "停止"} 棕噪音"
            }
            TouchAction.TOGGLE_NIGHT_BG -> {
                val nextBg = if (customConfig.bgColorIndex == 1) 0 else 1
                updateConfig(customConfig.copy(bgColorIndex = nextBg))
                toastMessage = "$prefix：${if (nextBg == 1) "纯黑夜间背景" else "默认浅色背景"}"
            }
            TouchAction.NEXT_STYLE -> {
                selectedTab = 2
                styleNextTrigger += 1
                toastMessage = "$prefix：切换下一套界面规格"
            }
            TouchAction.PEEK_BRIGHTNESS -> {
                peekBrightUntilMs = System.currentTimeMillis() + 8000L
                toastMessage = "$prefix：临时提亮 8 秒"
            }
            TouchAction.SYNC_CALENDAR -> {
                FocusTimerService.requestRefresh(context)
                toastMessage = "$prefix：正在同步谷歌日历…"
            }
            TouchAction.TOGGLE_DOCK -> {
                dockVisible = !dockVisible
                toastMessage = "$prefix：${if (dockVisible) "显示底栏" else "隐藏底栏"}"
            }
            TouchAction.PLAY_CHIME -> {
                FocusSoundEngine.playSoftChime()
                toastMessage = "$prefix：专注提示音"
            }
            TouchAction.TOGGLE_VOICE -> {
                val nextOn = !focusSettings.voiceEnabled
                updateSettings(focusSettings.copy(voiceEnabled = nextOn))
                toastMessage = "$prefix：${if (nextOn) "正在开启离线语音" else "已关闭离线语音"}"
            }
            TouchAction.SHOW_SCHEDULE_20S -> {
                if (schedulePeekOpen && schedulePeekTab == 0) {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                } else {
                    openSchedulePeek(0)
                    val dur = focusSettings.schedulePeekDurationSec
                    val hint = when {
                        dur == 0 -> "常驻显示"
                        dur >= 60 -> "${dur / 60}分钟后恢复"
                        else -> "${dur}秒后恢复"
                    }
                    toastMessage = "$prefix：今日全部日程（$hint）"
                }
            }
            TouchAction.SHOW_TASKS_PEEK -> {
                if (schedulePeekOpen && schedulePeekTab == 1) {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                } else {
                    openSchedulePeek(1)
                    toastMessage = "$prefix：近15天任务（${GoogleTasksSyncHelper.rolling15DayLabel()}）"
                }
            }
            TouchAction.SHOW_SCHEDULE_AND_TASKS -> {
                if (schedulePeekOpen && schedulePeekTab == 2) {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                } else {
                    openSchedulePeek(2)
                    toastMessage = "$prefix：今日日程 + 今日任务"
                }
            }
            TouchAction.TOGGLE_TICK -> {
                val nextTick = !focusSettings.tickSoundEnabled
                updateSettings(focusSettings.copy(tickSoundEnabled = nextTick))
                val tp = ClockTickPreset.entries[focusSettings.tickSoundIndex.coerceIn(0, ClockTickPreset.entries.lastIndex)]
                toastMessage = "$prefix：${if (nextTick) "开启" else "关闭"} ${tp.displayName}"
            }
            TouchAction.OPEN_REWARD_STORE -> {
                if (selectedTab == 4) {
                    selectedTab = 2
                    toastMessage = "$prefix：返回专注时钟"
                } else {
                    selectedTab = 4
                    toastMessage = "$prefix：打开专注奖励兑换表"
                }
            }
        }
    }

    // 空档微行动界面状态：无任务进入纯时间空档时自动显示；戳刘海/正面先切回普通时间界面（不执行代码），回到普通时间界面后再戳才执行代码
    val isIdleClockMode = !timerState.isRunning && !timerState.isManualMode
    var idleMicroDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(isIdleClockMode) {
        if (isIdleClockMode) {
            idleMicroDismissed = false
        }
    }
    val showIdleMicroScreen = isIdleClockMode && !idleMicroDismissed
    var idleMicroDateKey by remember { mutableStateOf(IdleMicroActionStore.todayKey()) }
    var idleMicroCounts by remember { mutableStateOf(IdleMicroActionStore.loadTodayCounts(context)) }
    var totalMicroChecks by remember { mutableIntStateOf(IdleMicroActionStore.loadAllTimeTotalChecks(context)) }

    // 双引擎多机同步（方案一 MQTT 实时秒推 + 方案二 Supabase 云端持久备份）
    LaunchedEffect(
        focusSettings.syncMqttEnabled,
        focusSettings.syncPassphrase,
        focusSettings.syncMqttHost,
        focusSettings.syncMqttPort,
        focusSettings.syncSupabaseEnabled,
        focusSettings.syncSupabaseUrl,
        focusSettings.syncSupabaseKey,
        focusSettings.syncIncludeGestures
    ) {
        CloudSyncManager.startOrUpdate(context, focusSettings) { mergedSettings ->
            isApplyingRemoteSync = true
            deepWorkRecords = DeepWorkStore.loadAll(context)
            idleMicroCounts = IdleMicroActionStore.loadTodayCounts(context)
            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
            rewardRedemptions = FocusRewardStore.loadRecords(context)
            coinsPerHourTenths = FocusRewardStore.loadCoinsPerHourTenths(context)
            lossAversionConfig = LossAversionStore.loadConfig(context)
            weekGoal = DeepWorkStore.loadWeekGoal(context)
            val prevTodosMap = todos.associateBy { it.id }
            val loadedTodos = TodoStore.load(context)
            todos = loadedTodos
            if (rootGranted && focusSettings.rootEnabled) {
                loadedTodos.forEach { t ->
                    val oldT = prevTodosMap[t.id]
                    if (t.id.startsWith("gtask_") && oldT != null && oldT.done != t.done) {
                        appScope.launch {
                            GoogleTasksSyncHelper.pushToggleToGoogleTasks(
                                context = context,
                                todoId = t.id,
                                newDone = t.done,
                                allowRoot = true
                            )
                        }
                    }
                }
            }
            if (mergedSettings != null) {
                focusSettings = mergedSettings
            }
            toastMessage = "已同步另一台手机的最新专注数据"
            isApplyingRemoteSync = false
        }
    }

    // Google Tasks 实时监测（每 5 秒检测谷歌 Tasks 任务软件数据库 & 日历 Tasks，检测到新任务自动写入任务栏）
    val currentTodosState = rememberUpdatedState(todos)
    LaunchedEffect(rootGranted, hasCalendarPerm, focusSettings.rootEnabled, googleTasksSyncTrigger) {
        val isManual = googleTasksSyncTrigger > 0
        while (true) {
            val res = GoogleTasksSyncHelper.pollAndMerge(
                context = context,
                currentTodos = currentTodosState.value,
                allowRoot = rootGranted && focusSettings.rootEnabled,
                hasCalendarPerm = hasCalendarPerm,
                forceReload = isManual
            )
            googleTasksStatus = res.statusText
            if (res.changed) {
                todos = res.mergedTodos
                TodoStore.save(context, res.mergedTodos)
                if (res.addedCount > 0) {
                    toastMessage = "已从 Google Tasks 自动同步 ${res.addedCount} 条新任务"
                }
            }
            delay(5000L)
        }
    }

    var localSyncBootstrapped by remember { mutableStateOf(false) }
    // 损失厌恶自动结算：跨天微习惯未达标扣币（每差1次-0.5币，带封顶与免罚日）+ 今日专注块失约扣1币
    LaunchedEffect(syncedNowMs / 30_000L, calendarEvents, deepWorkRecords, lossAversionConfig) {
        val nowMs = System.currentTimeMillis()
        val todayKey = LossAversionStore.todayKey(nowMs)
        val refundRes = LossAversionStore.refundShortFocusBlockPenaltiesOnce(
            context = context,
            todayEvents = calendarEvents,
            currentRecords = rewardRedemptions
        )
        val baseRecords = if (refundRes != null) {
            val (afterRefund, cnt, tenths) = refundRes
            rewardRedemptions = afterRefund
            FocusRewardStore.saveRecords(context, afterRefund)
            toastMessage = "已退回 $cnt 笔 ≤45 分钟任务扣币 (+${formatTenths(tenths)} 专注币)"
            afterRefund
        } else {
            rewardRedemptions
        }
        val pastMicro = LossAversionStore.settlePastMicroHabitsIfNeeded(
            context = context,
            currentRecords = baseRecords,
            nowMs = nowMs
        )
        val missedBlocks = LossAversionStore.checkAndSettleMissedFocusBlocks(
            context = context,
            todayEvents = calendarEvents,
            todayRecord = deepWorkRecords[todayKey],
            currentRecords = baseRecords + pastMicro,
            nowMs = nowMs
        )
        val added = pastMicro + missedBlocks
        if (added.isNotEmpty()) {
            val updated = (added + baseRecords).sortedByDescending { it.timestampMs }
            rewardRedemptions = updated
            FocusRewardStore.saveRecords(context, updated)
            val totalDeduct = added.sumOf { it.costTenths }
            toastMessage = "损失厌恶结算：已扣 -${formatTenths(totalDeduct)} 专注币（${added.first().title}）"
        }
    }

    LaunchedEffect(deepWorkRecords, idleMicroCounts, totalMicroChecks, rewardRedemptions, weekGoal, todos, coinsPerHourTenths, lossAversionConfig) {
        if (!localSyncBootstrapped) {
            localSyncBootstrapped = true
            return@LaunchedEffect
        }
        if (!isApplyingRemoteSync) {
            CloudSyncManager.notifyLocalChanged(context, focusSettings)
        }
    }
    var idleAutoUndo by remember { mutableStateOf<IdleAutoCheckUndo?>(null) }
    var idleAutoUndoRemainSec by remember { mutableIntStateOf(0) }
    var activityLifecycleActive by remember { mutableStateOf(true) }

    LaunchedEffect(syncedNowMs / 60_000L) {
        val curKey = IdleMicroActionStore.todayKey()
        if (curKey != idleMicroDateKey) {
            idleMicroDateKey = curKey
            idleMicroCounts = IdleMicroActionStore.loadTodayCounts(context)
            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
        }
    }

    // 手势自动打卡后的 15 秒撤回倒计时
    LaunchedEffect(idleAutoUndo?.createdAtMs) {
        val pending = idleAutoUndo
        if (pending == null) {
            idleAutoUndoRemainSec = 0
        } else {
            for (sec in 15 downTo 1) {
                idleAutoUndoRemainSec = sec
                delay(1000L)
                if (idleAutoUndo?.createdAtMs != pending.createdAtMs) break
            }
            if (idleAutoUndo?.createdAtMs == pending.createdAtMs) {
                idleAutoUndo = null
                idleAutoUndoRemainSec = 0
            }
        }
    }

    // 支架三向轻碰动作回调（往上戳 / 往下戳 / 戳正面边框）
    val onStandTriggeredState = rememberUpdatedState<(PokeDirection) -> Unit> { dir ->
        // 检测到关灯时：仅允许「向上戳」在 3 个助眠声音之间循环切换（深度睡眠波 → 屋顶雨声 → 自然雨声），禁用其他方向误触
        if (ambientLightState.isRoomDark) {
            if (dir == PokeDirection.UP) {
                val nextSlot = (darkSleepSlot + 1) % darkSleepPresets.size
                darkSleepSlot = nextSlot
                val nextPreset = darkSleepPresets[nextSlot]
                updateSettings(focusSettings.copy(soundPresetIndex = nextPreset.ordinal))
                FocusSoundEngine.start(nextPreset)
                if (focusSettings.pokeFeedbackVibrate) {
                    VibrationHelper.vibrateCustom(
                        context = context,
                        durationMs = 45,
                        gapMs = 30,
                        count = 1,
                        amplitudePercent = focusSettings.vibrateAmplitude
                    )
                }
                val label = when (nextSlot) {
                    0 -> "深度睡眠波"
                    1 -> "屋顶雨声"
                    else -> "自然雨声"
                }
                toastMessage = "关灯助眠 (${nextSlot + 1}/3)：$label"
            }
            return@rememberUpdatedState
        }
        // 若当前在专注币/奖励台、记分板、日历、待办或设置/浮层页，轻戳一下刘海/正面边框直接返回离开前的主界面（喝水主界面 或 时间主界面）
        if (dir == PokeDirection.CENTER && (showSettingsPanel || showEditPanel || schedulePeekOpen || selectedTab != 2)) {
            showSettingsPanel = false
            showEditPanel = false
            schedulePeekOpen = false
            selectedTab = 2
            if (focusSettings.pokeFeedbackVibrate) {
                VibrationHelper.vibrateCustom(
                    context = context,
                    durationMs = 45,
                    gapMs = 30,
                    count = 1,
                    amplitudePercent = focusSettings.vibrateAmplitude
                )
            }
            toastMessage = if (isIdleClockMode && !idleMicroDismissed) "已返回喝水主界面" else "已返回时间主界面"
            return@rememberUpdatedState
        }
        // 在专注奖励兑换台（selectedTab == 4）：往下戳一次直接进入「实体余额」界面；往上戳保持奖励台专属动作
        if (selectedTab == 4 && !showSettingsPanel && !showEditPanel && dir == PokeDirection.DOWN) {
            selectedTab = 6
            if (focusSettings.pokeFeedbackVibrate) {
                VibrationHelper.vibrateCustom(context, 40, 25, 1, focusSettings.vibrateAmplitude)
            }
            toastMessage = "↓ 往下戳：打开实体余额"
            return@rememberUpdatedState
        }
        if (selectedTab == 4 && !showSettingsPanel && !showEditPanel && dir == PokeDirection.UP) {
            val action = TouchAction.entries[focusSettings.rewardPokeUpActionIndex.coerceIn(0, TouchAction.entries.lastIndex)]
            executeTouchAction(action, "奖励台 ↑ 往上戳")
            return@rememberUpdatedState
        }
        // 在实体余额界面（selectedTab == 6）：往上戳返回专注奖励兑换台
        if (selectedTab == 6 && !showSettingsPanel && !showEditPanel && dir == PokeDirection.UP) {
            selectedTab = 4
            if (focusSettings.pokeFeedbackVibrate) {
                VibrationHelper.vibrateCustom(context, 40, 25, 1, focusSettings.vibrateAmplitude)
            }
            toastMessage = "↑ 往上戳：返回专注奖励兑换台"
            return@rememberUpdatedState
        }
        if (dir == PokeDirection.CENTER && selectedTab == 2 && isIdleClockMode) {
            idleMicroDismissed = !idleMicroDismissed
            if (focusSettings.pokeFeedbackVibrate) {
                VibrationHelper.vibrateCustom(
                    context = context,
                    durationMs = 45,
                    gapMs = 30,
                    count = 1,
                    amplitudePercent = focusSettings.vibrateAmplitude
                )
            }
            toastMessage = if (idleMicroDismissed) "已切回普通时间界面" else "已进入喝水微行动界面"
            return@rememberUpdatedState
        }
        val actionIdx = when (dir) {
            PokeDirection.UP -> focusSettings.pokeUpActionIndex
            PokeDirection.DOWN -> focusSettings.pokeDownActionIndex
            PokeDirection.CENTER -> focusSettings.pokeCenterActionIndex
            PokeDirection.DOUBLE_UP -> focusSettings.pokeDoubleUpActionIndex
        }
        val action = TouchAction.entries[actionIdx.coerceIn(0, TouchAction.entries.lastIndex)]
        val prefix = when (dir) {
            PokeDirection.UP -> "↑ 往上戳"
            PokeDirection.DOWN -> "↓ 往下戳"
            PokeDirection.CENTER -> "● 戳正面/边框"
            PokeDirection.DOUBLE_UP -> "↑↑ 往上连戳两下"
        }
        executeTouchAction(action, prefix)
    }

    // 前置摄像头隔空挥手动作回调（从右往左 / 从下往上 / 从左往右）
    val onAirWaveTriggeredState = rememberUpdatedState<(AirWaveDirection) -> Unit> { dir ->
        val actionIdx = when (dir) {
            AirWaveDirection.RIGHT_TO_LEFT -> focusSettings.airWaveRightToLeftActionIndex
            AirWaveDirection.BOTTOM_TO_TOP -> focusSettings.airWaveBottomToTopActionIndex
            AirWaveDirection.LEFT_TO_RIGHT -> focusSettings.airWaveLeftToRightActionIndex
        }
        val action = TouchAction.entries[actionIdx.coerceIn(0, TouchAction.entries.lastIndex)]
        val prefix = when (dir) {
            AirWaveDirection.RIGHT_TO_LEFT -> "← 右往左挥"
            AirWaveDirection.BOTTOM_TO_TOP -> "↑ 下往上挥"
            AirWaveDirection.LEFT_TO_RIGHT -> "→ 左往右挥"
        }
        executeTouchAction(action, prefix)
    }

    val airWaveDetector = remember {
        AirWaveGestureDetector(context) { dir ->
            onAirWaveTriggeredState.value.invoke(dir)
        }
    }
    val airWaveStatus by airWaveDetector.status.collectAsState()

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            updateSettings(focusSettings.copy(airWaveEnabled = true))
            airWaveDetector.updateConfig(true, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
            toastMessage = "前置摄像头隔空挥手感应已开启"
        } else {
            updateSettings(focusSettings.copy(airWaveEnabled = false))
            airWaveDetector.updateConfig(false, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
            toastMessage = "未获得摄像头权限，无法开启隔空挥手"
        }
    }

    // 喝水微行动界面专属：1~5 指摄像头手势识别（识别到后直接启动对应 2/3 分钟倒计时 + 打卡 0.1 专注币 + 5 秒可撤回）
    val onIdleFingerConfirmedState = rememberUpdatedState<(Int) -> Unit> { fingerCount ->
        val item = DefaultIdleMicroActions.getOrNull(fingerCount - 1)
        if (item != null) {
            val nextCount = (idleMicroCounts[item.id] ?: 0) + 1
            val nextMap = idleMicroCounts.toMutableMap().apply { put(item.id, nextCount) }
            idleMicroCounts = nextMap
            IdleMicroActionStore.saveTodayCounts(context, nextMap)
            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
            idleAutoUndo = IdleAutoCheckUndo(fingerCount = fingerCount, item = item)
            FocusTimerService.startManualFocus(
                context = context,
                title = item.title,
                seconds = item.durationMinutes * 60,
                autoFinishNoOvertime = true
            )
            if (focusSettings.pokeFeedbackVibrate) {
                VibrationHelper.vibrateCustom(
                    context = context,
                    durationMs = 55,
                    gapMs = 30,
                    count = 1,
                    amplitudePercent = focusSettings.vibrateAmplitude
                )
            }
            // 不弹顶部 Toast，避免遮挡最顶层的 15 秒红色一键撤回条
        }
    }

    val idleFingerDetector = remember {
        IdleFingerCameraDetector(context) { fingerCount ->
            onIdleFingerConfirmedState.value.invoke(fingerCount)
        }
    }
    val idleFingerState by idleFingerDetector.state.collectAsState()

    val clockEyeCareDetector = remember { ClockEyeCareCameraDetector(context) }
    val clockEyeCareCamState by clockEyeCareDetector.state.collectAsState()

    var eyeCareWorkRemainSec by remember { mutableIntStateOf(EYE_CARE_WORK_SECONDS) }
    var eyeCareIsRedBreak by remember { mutableStateOf(false) }
    var eyeCareBreakRemainSec by remember { mutableIntStateOf(EYE_CARE_BREAK_SECONDS) }
    var eyeCareAwayBeforeBreakSec by remember { mutableIntStateOf(0) }

    val writeCalendarPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val idleFingerCamPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            updateSettings(focusSettings.copy(idleFingerCameraEnabled = true))
            toastMessage = "喝水页手指识别摄像头已开启"
        } else {
            updateSettings(focusSettings.copy(idleFingerCameraEnabled = false))
            idleFingerDetector.setActive(false)
            toastMessage = "未获得摄像头权限，无法开启喝水页手指识别"
        }
    }

    val clockEyeCareCamPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            updateSettings(focusSettings.copy(clockEyeCareEnabled = true))
            toastMessage = "时间界面久坐护眼检测已开启"
        } else {
            updateSettings(focusSettings.copy(clockEyeCareEnabled = false))
            clockEyeCareDetector.setActive(false)
            toastMessage = "未获得摄像头权限，无法开启时间界面护眼检测"
        }
    }

    val idleFingerCamShouldRun = activityLifecycleActive &&
        selectedTab == 2 &&
        showIdleMicroScreen &&
        focusSettings.idleFingerCameraEnabled

    // 仅在「纯时间界面」（无任务执行且不在喝水界面）且开关打开时启用护眼摄像头
    val clockEyeCareShouldRun = activityLifecycleActive &&
        selectedTab == 2 &&
        isIdleClockMode &&
        !showIdleMicroScreen &&
        focusSettings.clockEyeCareEnabled

    // 时间界面 20 分钟久坐倒计时 + 3 分钟离座红屏护眼状态机
    LaunchedEffect(clockEyeCareShouldRun, focusSettings.clockEyeCareEnabled, isIdleClockMode) {
        if (!clockEyeCareShouldRun) {
            if (!focusSettings.clockEyeCareEnabled || !isIdleClockMode) {
                eyeCareIsRedBreak = false
                eyeCareWorkRemainSec = EYE_CARE_WORK_SECONDS
                eyeCareBreakRemainSec = EYE_CARE_BREAK_SECONDS
                eyeCareAwayBeforeBreakSec = 0
            } else {
                eyeCareIsRedBreak = false
                eyeCareBreakRemainSec = EYE_CARE_BREAK_SECONDS
            }
            return@LaunchedEffect
        }
        while (true) {
            delay(1000L)
            val camNow = clockEyeCareDetector.state.value
            if (!camNow.isRunning) continue
            val present = camNow.isPresent
            if (!eyeCareIsRedBreak) {
                if (present) {
                    eyeCareAwayBeforeBreakSec = 0
                    if (eyeCareWorkRemainSec > 1) {
                        eyeCareWorkRemainSec -= 1
                    } else {
                        eyeCareWorkRemainSec = 0
                        eyeCareIsRedBreak = true
                        eyeCareBreakRemainSec = EYE_CARE_BREAK_SECONDS
                        VibrationHelper.vibrateCustom(
                            context = context,
                            durationMs = 180,
                            gapMs = 120,
                            count = 2,
                            amplitudePercent = focusSettings.vibrateAmplitude
                        )
                    }
                } else {
                    if (eyeCareWorkRemainSec < EYE_CARE_WORK_SECONDS) {
                        eyeCareAwayBeforeBreakSec += 1
                        if (eyeCareAwayBeforeBreakSec >= EYE_CARE_AWAY_RESET_SECONDS) {
                            eyeCareWorkRemainSec = EYE_CARE_WORK_SECONDS
                            eyeCareAwayBeforeBreakSec = 0
                        }
                    }
                }
            } else {
                // 红屏期间：人在屏幕前时 3:00 倒计时死锁暂停；离开后才开始倒计时
                if (!present) {
                    if (eyeCareBreakRemainSec > 1) {
                        eyeCareBreakRemainSec -= 1
                    } else {
                        eyeCareIsRedBreak = false
                        eyeCareWorkRemainSec = EYE_CARE_WORK_SECONDS
                        eyeCareBreakRemainSec = EYE_CARE_BREAK_SECONDS
                        eyeCareAwayBeforeBreakSec = 0
                        VibrationHelper.vibrateCustom(
                            context = context,
                            durationMs = 120,
                            gapMs = 80,
                            count = 1,
                            amplitudePercent = focusSettings.vibrateAmplitude
                        )
                    }
                }
            }
        }
    }

    val clockEyeCareUiState = ClockEyeCareUiState(
        enabled = focusSettings.clockEyeCareEnabled && isIdleClockMode && !showIdleMicroScreen,
        isCameraRunning = clockEyeCareCamState.isRunning,
        isPresent = clockEyeCareCamState.isPresent,
        workRemainSec = eyeCareWorkRemainSec,
        isRedBreakActive = eyeCareIsRedBreak,
        breakRemainSec = eyeCareBreakRemainSec
    )

    // 统一协调前置摄像头占用：喝水页手指识别 > 时间界面护眼检测 > 隔空挥手，彻底避免 Camera2 冲突
    LaunchedEffect(
        idleFingerCamShouldRun,
        clockEyeCareShouldRun,
        focusSettings.idleFingerCameraEnabled,
        focusSettings.clockEyeCareEnabled,
        focusSettings.airWaveEnabled,
        focusSettings.airWaveSensitivity,
        focusSettings.airWaveFlipHorizontal,
        focusSettings.airWaveProximityGuard,
        rootGranted
    ) {
        if (idleFingerCamShouldRun) {
            clockEyeCareDetector.setActive(false)
            airWaveDetector.updateConfig(false, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
            var hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasCam && rootGranted) {
                RootAutomationHelper.grantCameraPermissionWithRoot(context.packageName)
                hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
            }
            if (hasCam) {
                idleFingerDetector.setActive(true)
            } else {
                idleFingerDetector.setActive(false)
                idleFingerCamPermLauncher.launch(Manifest.permission.CAMERA)
            }
        } else if (clockEyeCareShouldRun) {
            idleFingerDetector.setActive(false)
            airWaveDetector.updateConfig(false, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
            var hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasCam && rootGranted) {
                RootAutomationHelper.grantCameraPermissionWithRoot(context.packageName)
                hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
            }
            if (hasCam) {
                clockEyeCareDetector.setActive(true)
            } else {
                clockEyeCareDetector.setActive(false)
                clockEyeCareCamPermLauncher.launch(Manifest.permission.CAMERA)
            }
        } else {
            idleFingerDetector.setActive(false)
            clockEyeCareDetector.setActive(false)
            if (focusSettings.airWaveEnabled) {
                var hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (!hasCam && rootGranted) {
                    RootAutomationHelper.grantCameraPermissionWithRoot(context.packageName)
                    hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                }
                if (hasCam) {
                    airWaveDetector.updateConfig(true, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
                } else {
                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                }
            } else {
                airWaveDetector.updateConfig(false, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
            }
        }
    }

    val motionDetector = remember {
        StandMotionDetector(context) { dir ->
            onStandTriggeredState.value.invoke(dir)
        }
    }
    val motionState by motionDetector.state.collectAsState()

    var lastProxWaveScheduleMs by remember { mutableLongStateOf(0L) }
    val onProxWaveTriggeredState = rememberUpdatedState<() -> Unit> {
        val action = TouchAction.entries[focusSettings.proximityWaveActionIndex.coerceIn(0, TouchAction.entries.lastIndex)]
        if (focusSettings.pokeFeedbackVibrate) {
            VibrationHelper.vibrateCustom(context, 40, 25, 1, focusSettings.vibrateAmplitude)
        }
        val isPeekAction = action == TouchAction.SHOW_SCHEDULE_20S ||
            action == TouchAction.SHOW_TASKS_PEEK ||
            action == TouchAction.SHOW_SCHEDULE_AND_TASKS
        // 只要当前不在喝水/时间主界面（例如在专注奖励兑换台、日历、记分、外观、设置等任意页面），虚晃刘海一下一律直接返回主界面
        val isOnOtherPage = showSettingsPanel || showEditPanel || selectedTab != 2
        if (isOnOtherPage) {
            showSettingsPanel = false
            showEditPanel = false
            schedulePeekOpen = false
            schedulePeekSec = 0
            lastProxWaveScheduleMs = 0L
            selectedTab = 2
            toastMessage = if (isIdleClockMode && !idleMicroDismissed) "✋ 刘海虚晃：已返回喝水主界面" else "✋ 刘海虚晃：已返回时间主界面"
        } else if (isPeekAction) {
            val nowMs = System.currentTimeMillis()
            when {
                !schedulePeekOpen -> {
                    openSchedulePeek(0)
                    lastProxWaveScheduleMs = nowMs
                }
                schedulePeekTab == 0 -> {
                    openSchedulePeek(1)
                    lastProxWaveScheduleMs = 0L
                }
                else -> {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                    lastProxWaveScheduleMs = 0L
                    toastMessage = if (isIdleClockMode && !idleMicroDismissed) "✋ 刘海虚晃：已返回喝水主界面" else "✋ 刘海虚晃：已返回时间主界面"
                }
            }
        } else {
            executeTouchAction(action, "✋ 刘海虚晃")
        }
    }
    val proximityWaveDetector = remember {
        ProximityWaveDetector(context) {
            onProxWaveTriggeredState.value.invoke()
        }
    }

    val onDeskDoubleTapTriggeredState = rememberUpdatedState<() -> Unit> {
        val action = TouchAction.entries[focusSettings.deskDoubleTapActionIndex.coerceIn(0, TouchAction.entries.lastIndex)]
        if (focusSettings.pokeFeedbackVibrate) {
            VibrationHelper.vibrateCustom(context, 45, 30, 1, focusSettings.vibrateAmplitude)
        }
        executeTouchAction(action, "✊ 轻敲桌面两下")
    }
    val deskDoubleTapDetector = remember {
        DeskDoubleTapDetector(context) {
            onDeskDoubleTapTriggeredState.value.invoke()
        }
    }

    LaunchedEffect(focusSettings.motionEnabled, focusSettings.motionSensitivity, focusSettings.pokeDoubleUpEnabled) {
        motionDetector.updateConfig(focusSettings.motionEnabled, focusSettings.motionSensitivity, focusSettings.pokeDoubleUpEnabled)
    }
    LaunchedEffect(focusSettings.proximityWaveEnabled) {
        proximityWaveDetector.setEnabled(focusSettings.proximityWaveEnabled)
    }
    LaunchedEffect(focusSettings.deskDoubleTapEnabled, focusSettings.deskDoubleTapSensitivity) {
        deskDoubleTapDetector.updateConfig(focusSettings.deskDoubleTapEnabled, focusSettings.deskDoubleTapSensitivity)
    }
    DisposableEffect(context, motionDetector, Triple(airWaveDetector, idleFingerDetector, Pair(proximityWaveDetector, deskDoubleTapDetector))) {
        val act = context as? MainActivity
        act?.onTouchActivityState = { touching ->
            motionDetector.onScreenTouchActive(touching)
            airWaveDetector.setTouchPaused(touching)
            deskDoubleTapDetector.setScreenTouching(touching)
        }
        act?.onTouchMoveHeartbeat = {
            motionDetector.onScreenTouchMove()
        }
        act?.onActivityLifecycleActive = { active ->
            activityLifecycleActive = active
            airWaveDetector.setLifecycleActive(active)
            if (!active) {
                idleFingerDetector.setActive(false)
                clockEyeCareDetector.setActive(false)
            }
        }
        onDispose {
            act?.onTouchActivityState = null
            act?.onTouchMoveHeartbeat = null
            act?.onActivityLifecycleActive = null
            motionDetector.stopListening()
            airWaveDetector.release()
            idleFingerDetector.release()
            clockEyeCareDetector.release()
            proximityWaveDetector.release()
            deskDoubleTapDetector.release()
        }
    }

    // 语音指令解析与执行（精简高频常用口令，抗误触、识别更准）
    val onVoiceCommandState = rememberUpdatedState<(String) -> Boolean> { raw ->
        val t = raw.lowercase(Locale.ROOT).replace(" ", "")
        fun hasAny(vararg keys: String): Boolean = keys.any { t.contains(it) }
        when {
            hasAny("关闭日程", "关日程") -> {
                schedulePeekOpen = false
                schedulePeekSec = 0
                toastMessage = "语音指令：已关闭日程"
                true
            }
            hasAny("关闭滴滴", "关滴滴", "关闭滴答", "关滴答") -> {
                updateSettings(focusSettings.copy(tickSoundEnabled = false))
                toastMessage = "语音指令：已关闭钟表滴滴声"
                true
            }
            hasAny("换滴滴", "下一个滴滴", "换滴答", "下一个滴答") -> {
                val nextIdx = (focusSettings.tickSoundIndex + 1) % ClockTickPreset.entries.size
                val tp = ClockTickPreset.entries[nextIdx]
                updateSettings(focusSettings.copy(tickSoundIndex = nextIdx, tickSoundEnabled = true))
                toastMessage = "语音切换滴滴：${tp.displayName}"
                true
            }
            hasAny("打开滴滴", "开启滴滴", "滴滴", "打开滴答", "开启滴答", "滴答") -> {
                updateSettings(focusSettings.copy(tickSoundEnabled = true))
                val tp = ClockTickPreset.entries[focusSettings.tickSoundIndex.coerceIn(0, ClockTickPreset.entries.lastIndex)]
                toastMessage = "语音开启：${tp.displayName}"
                true
            }
            hasAny("暂停", "暂听", "站停", "停止", "停", "关闭声音", "关声音", "关掉", "静音", "闭嘴") -> {
                FocusSoundEngine.stop()
                toastMessage = "语音指令：已暂停专注声音"
                true
            }
            hasAny("下一页", "下一套", "换规格", "下一个规格", "换界面", "换菜单") -> {
                schedulePeekOpen = false
                selectedTab = 2
                styleNextTrigger += 1
                toastMessage = "语音切换：下一套界面规格"
                true
            }
            hasAny("下一个", "下一首", "换声音") -> {
                val nextIdx = (focusSettings.soundPresetIndex + 1) % FocusSoundPreset.entries.size
                val p = FocusSoundPreset.entries[nextIdx]
                updateSettings(focusSettings.copy(soundPresetIndex = nextIdx))
                FocusSoundEngine.start(p)
                toastMessage = "语音切换：${p.displayName}"
                true
            }
            hasAny("阿尔法", "阿法") -> {
                val idx = FocusSoundPreset.ALPHA_10HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.ALPHA_10HZ)
                toastMessage = "语音开启：标准阿尔法波 (10Hz)"
                true
            }
            hasAny("棕噪", "暗噪", "中噪") -> {
                val idx = FocusSoundPreset.BROWN_NOISE.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.BROWN_NOISE)
                toastMessage = "语音开启：棕噪音（暗噪音）"
                true
            }
            hasAny("白噪") -> {
                val idx = FocusSoundPreset.WHITE_NOISE.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.WHITE_NOISE)
                toastMessage = "语音开启：白噪音"
                true
            }
            hasAny("雨声") -> {
                val idx = FocusSoundPreset.RAIN_DARK.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.RAIN_DARK)
                toastMessage = "语音开启：深雨暗噪"
                true
            }
            hasAny("伽马", "嘎玛") -> {
                val idx = FocusSoundPreset.GAMMA_40HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.GAMMA_40HZ)
                toastMessage = "语音开启：标准伽马波 (40Hz)"
                true
            }
            hasAny("贝塔") -> {
                val idx = FocusSoundPreset.LOW_BETA_16HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.LOW_BETA_16HZ)
                toastMessage = "语音开启：低贝塔波 (16Hz)"
                true
            }
            hasAny("西塔") -> {
                val idx = FocusSoundPreset.THETA_5HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.THETA_5HZ)
                toastMessage = "语音开启：深西塔波 (5Hz)"
                true
            }
            hasAny("助眠", "德尔塔") -> {
                val idx = FocusSoundPreset.DELTA_2_5HZ.ordinal
                updateSettings(focusSettings.copy(soundPresetIndex = idx))
                FocusSoundEngine.start(FocusSoundPreset.DELTA_2_5HZ)
                toastMessage = "语音开启：德尔塔助眠波 (2.5Hz)"
                true
            }
            hasAny("播放", "播方", "继续", "继续播放", "打开声音") -> {
                val p = FocusSoundPreset.entries[focusSettings.soundPresetIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)]
                FocusSoundEngine.start(p)
                toastMessage = "语音播放：${p.displayName}"
                true
            }
            hasAny("切换背景", "换背景", "纯黑", "黑背景", "白背景") -> {
                val nextBg = if (customConfig.bgColorIndex == 1) 0 else 1
                updateConfig(customConfig.copy(bgColorIndex = nextBg))
                toastMessage = if (nextBg == 1) "语音切换：纯黑夜间背景" else "语音切换：默认浅色背景"
                true
            }
            hasAny("提亮", "亮一点") -> {
                peekBrightUntilMs = System.currentTimeMillis() + 8000L
                toastMessage = "语音指令：临时提亮 8 秒"
                true
            }
            hasAny("日程和任务", "任务和日程") -> {
                openSchedulePeek(2)
                toastMessage = "语音指令：今日日程 + 今日任务"
                true
            }
            hasAny("任务", "待办") -> {
                openSchedulePeek(1)
                val dur = focusSettings.schedulePeekDurationSec
                val hint = if (dur == 0) "常驻" else if (dur >= 60) "${dur / 60}分钟" else "${dur}秒"
                toastMessage = "语音指令：今日任务清单（$hint）"
                true
            }
            hasAny("日程", "日城", "安排") -> {
                openSchedulePeek(0)
                val dur = focusSettings.schedulePeekDurationSec
                val hint = if (dur == 0) "常驻" else if (dur >= 60) "${dur / 60}分钟" else "${dur}秒"
                toastMessage = "语音指令：今日全部日程（$hint）"
                true
            }
            hasAny("记分板", "积分板", "深度工作") -> {
                schedulePeekOpen = false
                selectedTab = 3
                toastMessage = "语音指令：打开深度工作周记分板"
                true
            }
            hasAny("奖励", "兑换", "奖品") -> {
                schedulePeekOpen = false
                selectedTab = 4
                toastMessage = "语音指令：打开专注奖励兑换表"
                true
            }
            hasAny("返回", "回主页") -> {
                schedulePeekOpen = false
                schedulePeekSec = 0
                showEditPanel = false
                showSettingsPanel = false
                selectedTab = 2
                toastMessage = "语音指令：返回专注时钟"
                true
            }
            hasAny("同步", "刷新日历") -> {
                FocusTimerService.requestRefresh(context)
                toastMessage = "语音指令：正在同步谷歌日历…"
                true
            }
            hasAny("隐藏底栏") -> {
                dockVisible = false
                toastMessage = "语音指令：已隐藏底栏"
                true
            }
            hasAny("显示底栏") -> {
                dockVisible = true
                toastMessage = "语音指令：已显示底栏"
                true
            }
            else -> false
        }
    }

    val voiceManager = remember {
        VoiceCommandManager(context) { text ->
            onVoiceCommandState.value.invoke(text)
        }
    }
    val voiceStatus by voiceManager.status.collectAsState()

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            updateSettings(focusSettings.copy(voiceEnabled = true))
            voiceManager.setEnabled(true)
            toastMessage = "语音控制已开启"
        } else {
            updateSettings(focusSettings.copy(voiceEnabled = false))
            toastMessage = "未获得录音权限，无法开启语音控制"
        }
    }

    LaunchedEffect(focusSettings.voiceEnabled) {
        if (focusSettings.voiceEnabled) {
            val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (hasAudio) {
                voiceManager.setEnabled(true)
            } else {
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            voiceManager.setEnabled(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceManager.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (selectedTab) {
            0 -> TodoScreen(
                todos = todos,
                googleTasksStatus = googleTasksStatus,
                pomodoroWorkMinutes = focusSettings.pomodoroWorkMinutes,
                pomodoroBreakMinutes = focusSettings.pomodoroBreakMinutes,
                pomodoroTotalRounds = focusSettings.pomodoroTotalRounds,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onSyncGoogleTasks = {
                    googleTasksSyncTrigger += 1
                    toastMessage = "正在立即读取 Google Tasks…"
                },
                onToggle = { id ->
                    val target = todos.firstOrNull { it.id == id }
                    val nextDone = !(target?.done ?: false)
                    val updated = todos.map { if (it.id == id) it.copy(done = nextDone) else it }
                    todos = updated
                    TodoStore.save(context, updated)
                    if (id.startsWith("gtask_")) {
                        appScope.launch {
                            val msg = GoogleTasksSyncHelper.pushToggleToGoogleTasks(
                                context = context,
                                todoId = id,
                                newDone = nextDone,
                                allowRoot = rootGranted && focusSettings.rootEnabled
                            )
                            if (!msg.isNullOrBlank()) toastMessage = msg
                        }
                    }
                },
                onDelete = { id ->
                    GoogleTasksSyncHelper.markDismissed(context, id)
                    todos = todos.filterNot { it.id == id }
                    TodoStore.save(context, todos)
                },
                onStartFocus = { item ->
                    FocusTimerService.startManualFocus(context, item.title, item.minutes * 60)
                    selectedTab = 2
                },
                onStartPomodoro = { title, workMin, breakMin, rounds ->
                    val updated = focusSettings.copy(
                        pomodoroWorkMinutes = workMin,
                        pomodoroBreakMinutes = breakMin,
                        pomodoroTotalRounds = rounds
                    )
                    focusSettings = updated
                    saveFocusSettings(context, updated)
                    FocusTimerService.startPomodoro(context, title, workMin, breakMin, rounds)
                    selectedTab = 2
                },
                onSelectPomodoroPreset = { workMin, breakMin ->
                    val updated = focusSettings.copy(
                        pomodoroWorkMinutes = workMin,
                        pomodoroBreakMinutes = breakMin
                    )
                    focusSettings = updated
                    saveFocusSettings(context, updated)
                },
                onAddClick = { showNewTaskDialog = true }
            )
            1 -> CalendarScreen(
                hasPermission = hasCalendarPerm,
                events = calendarEvents,
                activeTaskId = if (timerState.isRunning) timerState.taskId else "",
                completedEventIds = todayCompletedIds,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onRequestPermission = {
                    permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR))
                },
                onRefresh = {
                    FocusTimerService.requestRefresh(context)
                },
                onToggleEventDone = toggleCalendarEventDone,
                onStartEvent = { ev ->
                    val now = System.currentTimeMillis()
                    if (now >= ev.startMillis && now < ev.endMillis) {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                    } else {
                        val range = "${timeFmt.format(Date(ev.startMillis))} - ${timeFmt.format(Date(ev.endMillis))}"
                        FocusTimerService.startManualFocus(
                            context = context,
                            title = ev.title,
                            seconds = ev.durationMinutes * 60,
                            timeRange = range,
                            taskId = ev.id
                        )
                    }
                    selectedTab = 2
                }
            )
            3 -> DeepWorkScoreboardScreen(
                records = deepWorkRecords,
                weekGoal = weekGoal,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onToggleHour = { dateKey, hour ->
                    deepWorkRecords = DeepWorkStore.toggleHourBox(deepWorkRecords, dateKey, hour)
                    DeepWorkStore.saveAll(context, deepWorkRecords)
                },
                onUpdateMilestone = { dateKey, text ->
                    deepWorkRecords = DeepWorkStore.updateMilestone(deepWorkRecords, dateKey, text)
                    DeepWorkStore.saveAll(context, deepWorkRecords)
                },
                onChangeWeekGoal = { nextGoal ->
                    weekGoal = nextGoal
                    DeepWorkStore.saveWeekGoal(context, nextGoal)
                }
            )
            4 -> FocusRewardScreen(
                deepWorkRecords = deepWorkRecords,
                redemptions = rewardRedemptions,
                totalMicroChecks = totalMicroChecks,
                todayMicroChecks = idleMicroCounts.values.sum(),
                coinsPerHourTenths = coinsPerHourTenths,
                themeIndex = rewardThemeIndex,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onSelectTheme = { idx ->
                    rewardThemeIndex = idx
                    FocusRewardStore.saveThemeIndex(context, idx)
                    toastMessage = "奖励页已切换皮肤：${RewardStoreThemes[idx.coerceIn(0, RewardStoreThemes.lastIndex)].name}"
                },
                onChangeCoinsPerHourTenths = { nextRate ->
                    coinsPerHourTenths = nextRate
                    FocusRewardStore.saveCoinsPerHourTenths(context, nextRate)
                    toastMessage = "已设置：1 小时专注 = ${formatTenths(nextRate)} 专注币"
                },
                onRedeem = { item ->
                    val totalEarnedTenths = deepWorkRecords.values.sumOf { it.completedHours.size } * coinsPerHourTenths + totalMicroChecks
                    val totalSpentTenths = rewardRedemptions.sumOf { it.costTenths }
                    val balanceTenths = (totalEarnedTenths - totalSpentTenths).coerceAtLeast(0)
                    val needTenths = item.costTenths
                    if (balanceTenths < needTenths) {
                        val gapTenths = needTenths - balanceTenths
                        toastMessage = "还差 ${formatTenths(gapTenths)} 专注币就能兑换「${item.title}」"
                    } else {
                        val rec = FocusRewardStore.createRecord(item)
                        val updated = listOf(rec) + rewardRedemptions
                        rewardRedemptions = updated
                        FocusRewardStore.saveRecords(context, updated)
                        if (focusSettings.pokeFeedbackVibrate) {
                            VibrationHelper.vibrateCustom(
                                context = context,
                                durationMs = 65,
                                gapMs = 45,
                                count = 2,
                                amplitudePercent = focusSettings.vibrateAmplitude
                            )
                        }
                        val remainTenths = (balanceTenths - needTenths).coerceAtLeast(0)
                        if (item.countdownMinutes > 0) {
                            val planTitle = when {
                                item.planTitle.isNotBlank() -> item.planTitle
                                item.id.startsWith("free_") -> "自由看书"
                                item.id == "youtube_40m" -> "刷油管"
                                else -> item.title
                            }
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                                writeCalendarPermLauncher.launch(Manifest.permission.WRITE_CALENDAR)
                            }
                            if (item.id.startsWith("free_")) {
                                val updatedBoard = DeepWorkStore.recordRedeemedRest(
                                    records = deepWorkRecords,
                                    recordId = rec.id,
                                    title = item.title,
                                    durationMinutes = item.countdownMinutes
                                )
                                deepWorkRecords = updatedBoard
                                DeepWorkStore.saveAll(context, updatedBoard)
                            }
                            FocusTimerService.startManualFocus(
                                context = context,
                                title = planTitle,
                                seconds = item.countdownMinutes * 60,
                                autoFinishNoOvertime = true,
                                rewardRecordId = rec.id
                            )
                            selectedTab = 2
                            toastMessage = "已兑换「${item.title}」(-${formatTenths(needTenths)}币)，开始倒数 ${item.countdownMinutes} 分钟 · 剩 ${formatTenths(remainTenths)} 币"
                        } else {
                            toastMessage = "已兑换「${item.title}」(-${formatTenths(needTenths)}币) · 剩余 ${formatTenths(remainTenths)} 专注币"
                        }
                    }
                },
                onUndoRedemption = { rec ->
                    CloudSyncManager.recordDeletedRewardId(context, rec.id)
                    val updated = rewardRedemptions.filterNot { it.id == rec.id }
                    rewardRedemptions = updated
                    FocusRewardStore.saveRecords(context, updated)
                    val updatedBoard = DeepWorkStore.removeRedeemedRest(deepWorkRecords, rec.id)
                    if (updatedBoard !== deepWorkRecords) {
                        deepWorkRecords = updatedBoard
                        DeepWorkStore.saveAll(context, updatedBoard)
                    }
                    toastMessage = "已撤销「${rec.title}」，退回 +${formatTenths(rec.costTenths)} 专注币"
                },
                onGoScoreboard = { selectedTab = 3 },
                onGoHabits = { selectedTab = 5 }
            )
            5 -> {
                val totalEarnedTenths = deepWorkRecords.values.sumOf { it.completedHours.size } * coinsPerHourTenths + totalMicroChecks
                val totalSpentTenths = rewardRedemptions.sumOf { it.costTenths }
                val availableTenths = (totalEarnedTenths - totalSpentTenths).coerceAtLeast(0)
                val todayKey = LossAversionStore.todayKey(syncedNowMs)
                HabitLossAversionScreen(
                    counts = idleMicroCounts,
                    config = lossAversionConfig,
                    availableTenths = availableTenths,
                    todayEvents = calendarEvents,
                    todayRecord = deepWorkRecords[todayKey],
                    nowMs = syncedNowMs,
                    bottomPad = if (dockVisible) 96.dp else 20.dp,
                    onCheckIn = { item ->
                        val remSec = LossAversionStore.cooldownRemainingSec(
                            context = context,
                            actionId = item.id,
                            cooldownMinutes = lossAversionConfig.cooldownMinutes
                        )
                        if (remSec > 0) {
                            val m = remSec / 60
                            val sec = remSec % 60
                            toastMessage = "「${item.title}」防刷冷却中，还剩 ${m}分${sec}秒"
                        } else {
                            val curCount = (idleMicroCounts[item.id] ?: 0) + 1
                            val nextMap = idleMicroCounts.toMutableMap().apply { put(item.id, curCount) }
                            idleMicroCounts = nextMap
                            IdleMicroActionStore.saveTodayCounts(context, nextMap)
                            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                            LossAversionStore.recordCheckTimestamp(context, item.id)
                            if (focusSettings.pokeFeedbackVibrate) {
                                VibrationHelper.vibrateCustom(
                                    context = context,
                                    durationMs = 45,
                                    gapMs = 30,
                                    count = 1,
                                    amplitudePercent = focusSettings.vibrateAmplitude
                                )
                            }
                            val target = lossAversionConfig.targets[item.id] ?: 0
                            toastMessage = if (target > 0 && curCount >= target) {
                                "「${item.title}」已达标 ($curCount/$target) · 今日安全 ✓"
                            } else {
                                "「${item.title}」+1 (+0.1币，今日 $curCount" + (if (target > 0) "/$target" else "") + "次)"
                            }
                        }
                    },
                    onDecrement = { item ->
                        val curCount = idleMicroCounts[item.id] ?: 0
                        if (curCount > 0) {
                            val nextMap = idleMicroCounts.toMutableMap()
                            if (curCount <= 1) nextMap.remove(item.id) else nextMap[item.id] = curCount - 1
                            idleMicroCounts = nextMap
                            IdleMicroActionStore.saveTodayCounts(context, nextMap)
                            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                            LossAversionStore.clearCheckTimestamp(context, item.id)
                            toastMessage = "已撤回 1 次「${item.title}」"
                        }
                    },
                    onUpdateConfig = { nextCfg ->
                        lossAversionConfig = nextCfg
                        LossAversionStore.saveConfig(context, nextCfg)
                    },
                    onGoRewards = { selectedTab = 4 }
                )
            }
            6 -> RealBalanceScreen(
                records = realBalanceRecords,
                themeIndex = rewardThemeIndex,
                isLandscape = isLandscape,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onAdjustBalance = { deltaYuan ->
                    val rec = RealBalanceStore.createRecord(deltaYuan)
                    val updated = listOf(rec) + realBalanceRecords
                    realBalanceRecords = updated
                    RealBalanceStore.saveRecords(context, updated)
                    if (focusSettings.pokeFeedbackVibrate) {
                        VibrationHelper.vibrateCustom(context, 30, 20, 1, focusSettings.vibrateAmplitude)
                    }
                    val total = updated.sumOf { it.deltaYuan }
                    val signStr = if (deltaYuan > 0) "+¥$deltaYuan" else "-¥${-deltaYuan}"
                    toastMessage = "实体余额 $signStr · 当前 ¥$total"
                },
                onUndoRecord = { recId ->
                    val target = realBalanceRecords.firstOrNull { it.id == recId }
                    if (target != null) {
                        val updated = realBalanceRecords.filterNot { it.id == recId }
                        realBalanceRecords = updated
                        RealBalanceStore.saveRecords(context, updated)
                        val total = updated.sumOf { it.deltaYuan }
                        val signStr = if (target.deltaYuan > 0) "+¥${target.deltaYuan}" else "-¥${-target.deltaYuan}"
                        toastMessage = "已撤销 $signStr · 当前实体余额 ¥$total"
                    }
                },
                onBackToRewards = { selectedTab = 4 }
            )
            else -> FocusScreen(
                timerState = timerState,
                styleConfigs = styleConfigs,
                initialStyleIndex = currentStyleIndex,
                onStyleChanged = { currentStyleIndex = it },
                isLandscape = isLandscape,
                dockVisible = dockVisible && !showEditPanel && !showSettingsPanel,
                styleNextTrigger = styleNextTrigger,
                motionState = motionState,
                showMotionStatusLight = focusSettings.showMotionStatusLight,
                finishExtendBannerSec = focusSettings.finishExtendBannerSec,
                syncedNowMs = syncedNowMs,
                weatherText = weatherText,
                onStartTaskEarly = { task ->
                    FocusTimerService.startManualFocus(
                        context = context,
                        title = task.title,
                        seconds = task.durationSeconds,
                        timeRange = task.timeRange,
                        taskId = task.id
                    )
                },
                onReturnAuto = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                },
                onDelayCurrentTask = { taskId, title, minutes ->
                    FocusTimerService.delayTask(context, taskId, minutes)
                    if (focusSettings.pokeFeedbackVibrate) {
                        VibrationHelper.vibrateCustom(
                            context = context,
                            durationMs = 35,
                            gapMs = 20,
                            count = 1,
                            amplitudePercent = focusSettings.vibrateAmplitude
                        )
                    }
                    toastMessage = "已延迟「$title」$minutes 分钟，到点自动开始"
                },
                onExtendMinutes = { title, taskId, minutes ->
                    FocusTimerService.extendMinutes(context, title, taskId, minutes)
                    toastMessage = "已延迟 +${minutes} 分钟（连续后续任务自动顺延，不影响下午日程）"
                },
                onCompleteTaskFromBanner = { prompt ->
                    val matchedEv = calendarEvents.firstOrNull { it.id == prompt.taskId }
                    val (nextRecords, _) = DeepWorkStore.markTaskDoneFromBanner(
                        records = deepWorkRecords,
                        taskId = prompt.taskId,
                        taskTitle = prompt.taskTitle,
                        matchedEvent = matchedEv
                    )
                    deepWorkRecords = nextRecords
                    DeepWorkStore.saveAll(context, nextRecords)
                    TimerRepository.dismissFinishPrompt()
                    if (timerState.isManualMode && (timerState.isOvertime || timerState.remainingSeconds <= 0)) {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                    }
                    val isFit = DeepWorkStore.isFitnessTitle(prompt.taskTitle)
                    toastMessage = if (isFit) {
                        "已完成「${prompt.taskTitle}」，已标红计入健身记录"
                    } else {
                        "已完成「${prompt.taskTitle}」，已计入今日记分板"
                    }
                },
                onPauseManual = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_PAUSE_MANUAL)
                },
                onResumeManual = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_RESUME_MANUAL)
                },
                onSkipPomodoroBreak = {
                    FocusTimerService.skipPomodoroBreak(context)
                },
                showIdleMicroScreen = showIdleMicroScreen,
                idleMicroStyleIndex = focusSettings.idleMicroStyleIndex,
                idleMicroLayoutIndex = focusSettings.idleMicroLayoutIndex,
                idleCustomColorEnabled = focusSettings.idleCustomColorEnabled,
                idleCustomBgHue = focusSettings.idleCustomBgHue,
                idleCustomBgLightness = focusSettings.idleCustomBgLightness,
                idleCustomAccentHue = focusSettings.idleCustomAccentHue,
                idleFingerState = idleFingerState,
                clockEyeCareUiState = clockEyeCareUiState,
                onDismissClockEyeCareBreak = {
                    eyeCareIsRedBreak = false
                    eyeCareWorkRemainSec = EYE_CARE_WORK_SECONDS
                    eyeCareBreakRemainSec = EYE_CARE_BREAK_SECONDS
                    eyeCareAwayBeforeBreakSec = 0
                },
                idleAutoUndo = idleAutoUndo,
                idleAutoUndoRemainSec = idleAutoUndoRemainSec,
                isIdleClockMode = isIdleClockMode,
                idleMicroCounts = idleMicroCounts,
                lossAversionConfig = lossAversionConfig,
                todayCalendarEvents = calendarEvents,
                todayDeepWorkRecord = deepWorkRecords[LossAversionStore.todayKey(syncedNowMs)],
                onUpdateLossAversionConfig = { nextCfg ->
                    lossAversionConfig = nextCfg
                    LossAversionStore.saveConfig(context, nextCfg)
                },
                onIdleMicroCheckIn = { item ->
                    val remSec = LossAversionStore.cooldownRemainingSec(
                        context = context,
                        actionId = item.id,
                        cooldownMinutes = lossAversionConfig.cooldownMinutes
                    )
                    if (remSec > 0) {
                        val m = remSec / 60
                        val sec = remSec % 60
                        toastMessage = "「${item.title}」防刷冷却中，还剩 ${m}分${sec}秒"
                    } else {
                        val nextCount = (idleMicroCounts[item.id] ?: 0) + 1
                        val nextMap = idleMicroCounts.toMutableMap().apply { put(item.id, nextCount) }
                        idleMicroCounts = nextMap
                        IdleMicroActionStore.saveTodayCounts(context, nextMap)
                        totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                        LossAversionStore.recordCheckTimestamp(context, item.id)
                        val totalEarnedTenths = deepWorkRecords.values.sumOf { it.completedHours.size } * coinsPerHourTenths + totalMicroChecks
                        val totalSpentTenths = rewardRedemptions.sumOf { it.costTenths }
                        val balanceTenths = (totalEarnedTenths - totalSpentTenths).coerceAtLeast(0)
                        val target = lossAversionConfig.targets[item.id] ?: 0
                        val savedHint = if (target > 0 && nextCount <= target) " · 少扣0.5币" else ""
                        toastMessage = "「${item.title}」余额 +0.1 币 (+0.8元)$savedHint · 当前余额 ${formatTenths(balanceTenths)} 币"
                        if (focusSettings.pokeFeedbackVibrate) {
                            VibrationHelper.vibrateCustom(
                                context = context,
                                durationMs = 40,
                                gapMs = 25,
                                count = 1,
                                amplitudePercent = focusSettings.vibrateAmplitude
                            )
                        }
                    }
                },
                onIdleMicroDecrement = { item ->
                    val cur = idleMicroCounts[item.id] ?: 0
                    if (cur > 0) {
                        val nextMap = idleMicroCounts.toMutableMap()
                        if (cur <= 1) nextMap.remove(item.id) else nextMap[item.id] = cur - 1
                        idleMicroCounts = nextMap
                        IdleMicroActionStore.saveTodayCounts(context, nextMap)
                        totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                        LossAversionStore.clearCheckTimestamp(context, item.id)
                        idleAutoUndo = null
                        idleAutoUndoRemainSec = 0
                        toastMessage = "已撤回「${item.title}」(-0.1币，冷却已解除)"
                    }
                },
                onUndoIdleAutoCheck = {
                    val pending = idleAutoUndo
                    if (pending != null) {
                        val cur = idleMicroCounts[pending.item.id] ?: 0
                        if (cur > 0) {
                            val nextMap = idleMicroCounts.toMutableMap()
                            if (cur <= 1) nextMap.remove(pending.item.id) else nextMap[pending.item.id] = cur - 1
                            idleMicroCounts = nextMap
                            IdleMicroActionStore.saveTodayCounts(context, nextMap)
                            totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                            LossAversionStore.clearCheckTimestamp(context, pending.item.id)
                        }
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                        idleAutoUndo = null
                        idleAutoUndoRemainSec = 0
                        toastMessage = "已撤回「${pending.item.title}」打卡并取消倒计时"
                    }
                },
                onDismissIdleMicro = {
                    idleMicroDismissed = true
                },
                onReopenIdleMicro = {
                    idleMicroDismissed = false
                },
                onCycleIdleMicroStyle = {
                    val nextStyle = (focusSettings.idleMicroStyleIndex + 1) % IdleMicroThemes.size
                    updateSettings(focusSettings.copy(idleMicroStyleIndex = nextStyle, idleCustomColorEnabled = false))
                    toastMessage = "已切换喝水页配色：${IdleMicroThemes[nextStyle].name}"
                },
                onCycleIdleMicroLayout = {
                    val nextLayout = (focusSettings.idleMicroLayoutIndex + 1) % IdleMicroLayoutSpecs.size
                    updateSettings(focusSettings.copy(idleMicroLayoutIndex = nextLayout))
                    toastMessage = "已切换喝水页规格：${IdleMicroLayoutSpecs[nextLayout]}"
                }
            )
        }

        // 兑换自由时长/娱乐计划执行中：左上角常驻极简小按钮「撤销」（点一下立刻撤销计划+退还专注币+删日历+回喝水界面）
        AnimatedVisibility(
            visible = selectedTab == 2 && !showIdleMicroScreen && timerState.activeRewardRecordId != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(45f)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(start = 16.dp, top = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC181A20))
                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(50))
                    .clickable {
                        val recId = timerState.activeRewardRecordId
                        if (!recId.isNullOrBlank()) {
                            val targetRec = rewardRedemptions.firstOrNull { it.id == recId }
                            if (targetRec != null) {
                                CloudSyncManager.recordDeletedRewardId(context, recId)
                                val updated = rewardRedemptions.filterNot { it.id == recId }
                                rewardRedemptions = updated
                                FocusRewardStore.saveRecords(context, updated)
                            }
                            val updatedBoard = DeepWorkStore.removeRedeemedRest(deepWorkRecords, recId)
                            if (updatedBoard !== deepWorkRecords) {
                                deepWorkRecords = updatedBoard
                                DeepWorkStore.saveAll(context, updatedBoard)
                            }
                        }
                        FocusTimerService.cancelRewardPlan(context)
                        idleMicroDismissed = false
                        toastMessage = "已撤销兑换计划并退还专注币"
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "撤销",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 手势自动触发倒计时后的 15 秒防误触撤回悬浮条（切到倒计时页后仍可一键撤回）
        AnimatedVisibility(
            visible = !showIdleMicroScreen && idleAutoUndo != null && idleAutoUndoRemainSec > 0,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(50f)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
        ) {
            val pending = idleAutoUndo
            if (pending != null) {
                Row(
                    modifier = Modifier
                        .shadow(12.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xF018181B))
                        .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(50))
                        .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (pending.fingerCount > 0) "手势[${pending.fingerCount}] 开始「${pending.item.title}」${pending.item.durationMinutes}分钟倒计时" else "已打卡「${pending.item.title}」",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFEF4444))
                            .clickable {
                                val cur = idleMicroCounts[pending.item.id] ?: 0
                                if (cur > 0) {
                                    val nextMap = idleMicroCounts.toMutableMap()
                                    if (cur <= 1) nextMap.remove(pending.item.id) else nextMap[pending.item.id] = cur - 1
                                    idleMicroCounts = nextMap
                                    IdleMicroActionStore.saveTodayCounts(context, nextMap)
                                    totalMicroChecks = IdleMicroActionStore.loadAllTimeTotalChecks(context)
                                    LossAversionStore.clearCheckTimestamp(context, pending.item.id)
                                }
                                FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                                idleAutoUndo = null
                                idleAutoUndoRemainSec = 0
                                toastMessage = "已撤回「${pending.item.title}」打卡并取消倒计时"
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "撤回 -0.1币 (${idleAutoUndoRemainSec}s)",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // 实时编辑浮层面板（透明紧凑，边调边看实时效果）
        AnimatedVisibility(
            visible = showEditPanel,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            FocusEditPanel(
                styleIndex = currentStyleIndex,
                config = customConfig,
                isLandscape = isLandscape,
                onChange = updateConfig,
                onReset = { updateConfig(FocusCustomConfig()) },
                onClose = { showEditPanel = false }
            )
        }

        // 今日全部日程预览浮层（自动滚动到当前日程为第一条，可勾选完成自动涂黑记分板）
        AnimatedVisibility(
            visible = schedulePeekOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            SchedulePeekOverlay(
                events = calendarEvents,
                todos = todos,
                activeTaskId = if (timerState.isRunning) timerState.taskId else "",
                completedEventIds = todayCompletedIds,
                activeTab = schedulePeekTab,
                onSelectTab = { schedulePeekTab = it },
                isLandscape = isLandscape,
                remainSec = schedulePeekSec,
                isPersistent = focusSettings.schedulePeekDurationSec == 0,
                onToggleEventDone = toggleCalendarEventDone,
                onToggleTodo = { id ->
                    val target = todos.firstOrNull { it.id == id }
                    val nextDone = !(target?.done ?: false)
                    val updated = todos.map { if (it.id == id) it.copy(done = nextDone) else it }
                    todos = updated
                    TodoStore.save(context, updated)
                    if (id.startsWith("gtask_")) {
                        appScope.launch {
                            val msg = GoogleTasksSyncHelper.pushToggleToGoogleTasks(
                                context = context,
                                todoId = id,
                                newDone = nextDone,
                                allowRoot = rootGranted && focusSettings.rootEnabled
                            )
                            if (!msg.isNullOrBlank()) toastMessage = msg
                        }
                    }
                },
                onAddTodoClick = { showNewTaskDialog = true },
                onOpenScoreboard = {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                    selectedTab = 3
                },
                onDismiss = {
                    schedulePeekOpen = false
                    schedulePeekSec = 0
                }
            )
        }

        // 顶部居中触发反馈气泡
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .shadow(8.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xDE141414))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = toastMessage ?: "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }

        // 设置面板（专注声音 / 轻碰感应 / 亮度与更新）
        AnimatedVisibility(
            visible = showSettingsPanel,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            FocusSettingsPanel(
                context = context,
                settings = focusSettings,
                isLandscape = isLandscape,
                isSoundPlaying = isSoundPlaying,
                motionState = motionState,
                voiceStatus = voiceStatus,
                airWaveStatus = airWaveStatus,
                ambientLightState = ambientLightState,
                chargeLimitStatus = chargeLimitStatus,
                latestRelease = latestRelease,
                onReleaseFound = { latestRelease = it },
                onChange = updateSettings,
                onToggleAirWave = { wantOn ->
                    if (!wantOn) {
                        updateSettings(focusSettings.copy(airWaveEnabled = false))
                        airWaveDetector.updateConfig(false, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
                    } else {
                        appCoroutineScope.launch {
                            var hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (!hasCam && rootGranted) {
                                RootAutomationHelper.grantCameraPermissionWithRoot(context.packageName)
                                hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                            }
                            if (hasCam) {
                                updateSettings(focusSettings.copy(airWaveEnabled = true))
                                airWaveDetector.updateConfig(true, focusSettings.airWaveSensitivity, focusSettings.airWaveFlipHorizontal, focusSettings.airWaveProximityGuard)
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    }
                },
                onToggleVoice = { wantOn ->
                    if (!wantOn) {
                        updateSettings(focusSettings.copy(voiceEnabled = false))
                        voiceManager.setEnabled(false)
                    } else {
                        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (hasAudio) {
                            updateSettings(focusSettings.copy(voiceEnabled = true))
                            voiceManager.setEnabled(true)
                        } else {
                            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                onToggleSound = {
                    val p = FocusSoundPreset.entries[focusSettings.soundPresetIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)]
                    FocusSoundEngine.toggle(p)
                },
                onSelectSoundAndPlay = { idx ->
                    updateSettings(focusSettings.copy(soundPresetIndex = idx))
                    FocusSoundEngine.start(FocusSoundPreset.entries[idx])
                },
                onClose = { showSettingsPanel = false }
            )
        }

        // 底部 Dock 栏（左下角独立红色「喝水」胶囊 + 主胶囊「日历/专注/记分/兑换/外观/设置」+ 收起圆圈，同上同下）
        val hasNewUpdate = latestRelease != null && (latestRelease?.versionCode ?: 0) > BuildConfig.VERSION_CODE
        AnimatedVisibility(
            visible = dockVisible && !showEditPanel && !showSettingsPanel,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = if (isLandscape) 16.dp else 10.dp,
                    end = if (isLandscape) 16.dp else 10.dp,
                    bottom = if (isLandscape) 10.dp else 18.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 左下角独立红色「喝水」胶囊
                val isWaterActive = selectedTab == 2 && showIdleMicroScreen
                Box(
                    modifier = Modifier
                        .height(50.dp)
                        .shadow(10.dp, RoundedCornerShape(50), ambientColor = Color(0x26E53935))
                        .clip(RoundedCornerShape(50))
                        .background(if (isWaterActive) Color(0xFFC62828) else Color(0xFFE53935))
                        .clickable {
                            selectedTab = 2
                            idleMicroDismissed = false
                            if (!isIdleClockMode) {
                                toastMessage = "当前专注中，结束后自动进入喝水界面"
                            }
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "喝水",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 右侧：主胶囊 + 收起小圆圈
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BottomCapsuleBar(
                        selectedTab = selectedTab,
                        hasUpdateBadge = hasNewUpdate,
                        onSelect = { selectedTab = it },
                        onEditClick = {
                            selectedTab = 2
                            showSettingsPanel = false
                            showEditPanel = true
                        },
                        onSettingsClick = {
                            showEditPanel = false
                            showSettingsPanel = true
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(8.dp, CircleShape, ambientColor = Color(0x1A000000))
                            .clip(CircleShape)
                            .background(BgWhite)
                            .clickable { dockVisible = false },
                        contentAlignment = Alignment.Center
                    ) {
                        ChevronIcon(pointUp = false)
                    }
                }
            }
        }

        // Dock 栏隐藏后，右下角保留极简呼出按钮
        AnimatedVisibility(
            visible = !dockVisible && !showEditPanel && !showSettingsPanel,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0x99F1EFFD))
                    .clickable { dockVisible = true },
                contentAlignment = Alignment.Center
            ) {
                ChevronIcon(pointUp = true)
            }
        }

        // 全局右上角：支架轻碰红绿灯状态指示灯（所有界面常驻：时间/喝水/奖励台/记分板/日历/待办/设置均有）
        if (focusSettings.showMotionStatusLight && motionState != StandMotionState.DISABLED) {
            val lightColor = when (motionState) {
                StandMotionState.ARMED -> Color(0xFF22C55E)
                StandMotionState.SETTLING -> Color(0xFFF59E0B)
                StandMotionState.COOLDOWN -> Color(0xFF8B5CF6)
                StandMotionState.TOUCH_PAUSED -> Color(0xFFEF4444)
                StandMotionState.DISABLED -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(90f)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(end = 14.dp, top = 12.dp)
                    .size(11.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(lightColor)
                    .border(1.5.dp, Color(0x88FFFFFF), CircleShape)
            )
        }
    }

    if (showNewTaskDialog) {
        NewTaskDialog(
            onDismiss = { showNewTaskDialog = false },
            onConfirm = { title, minutes, startNow ->
                val item = TodoItem(
                    id = System.currentTimeMillis().toString(),
                    title = title,
                    minutes = minutes
                )
                todos = listOf(item) + todos
                TodoStore.save(context, todos)
                showNewTaskDialog = false
                if (startNow) {
                    FocusTimerService.startManualFocus(context, title, minutes * 60)
                    selectedTab = 2
                }
            }
        )
    }

    if (showVpnPromptDialog) {
        AlertDialog(
            onDismissRequest = { showVpnPromptDialog = false },
            title = {
                Text(
                    text = "未检测到 VPN 连接",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkBlack
                )
            },
            text = {
                Text(
                    text = "当前尚未开启 VPN（如刚重启手机），谷歌日历将无法实时同步。\n\n是否立即执行 99 手游加速脚本并自动回到专注？",
                    fontSize = 14.sp,
                    color = SubGray,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showVpnPromptDialog = false
                        toastMessage = "正在启动 99 手游加速脚本…"
                        appCoroutineScope.launch {
                            val (_, msg) = RootAutomationHelper.runVpnFocusScript()
                            toastMessage = msg
                        }
                    }
                ) {
                    Text("立即执行 99 加速", fontWeight = FontWeight.Bold, color = InkBlack)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVpnPromptDialog = false }) {
                    Text("暂不执行", color = SubGray)
                }
            },
            containerColor = BgWhite,
            shape = RoundedCornerShape(22.dp)
        )
    }
}

private enum class EditTarget(val label: String) {
    CLOCK("当前时间"),
    COUNTDOWN("倒计时"),
    PROGRESS("进度条"),
    RANGE("时间段"),
    TITLE("任务名"),
    BACKGROUND("背景")
}

@Composable
private fun FocusEditPanel(
    styleIndex: Int,
    config: FocusCustomConfig,
    isLandscape: Boolean,
    onChange: (FocusCustomConfig) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    var target by remember { mutableStateOf(EditTarget.CLOCK) }
    val maxH = if (isLandscape) 232.dp else 380.dp

    fun currentElement(): ElementStyleConfig = when (target) {
        EditTarget.CLOCK -> config.clock
        EditTarget.COUNTDOWN -> config.countdown
        EditTarget.PROGRESS -> config.progressBar
        EditTarget.RANGE -> config.timeRange
        EditTarget.TITLE -> config.title
        EditTarget.BACKGROUND -> ElementStyleConfig()
    }

    fun updateElement(transform: (ElementStyleConfig) -> ElementStyleConfig) {
        val updated = when (target) {
            EditTarget.CLOCK -> config.copy(clock = transform(config.clock))
            EditTarget.COUNTDOWN -> config.copy(countdown = transform(config.countdown))
            EditTarget.PROGRESS -> config.copy(progressBar = transform(config.progressBar))
            EditTarget.RANGE -> config.copy(timeRange = transform(config.timeRange))
            EditTarget.TITLE -> config.copy(title = transform(config.title))
            EditTarget.BACKGROUND -> config
        }
        onChange(updated)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxH)
            .shadow(14.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xEEFFFFFF))
            .border(1.dp, Color(0xFFE5E5EA), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // 顶部栏：标题 + 重置当前 + 全部重置 + 完成
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("编辑 · 规格 ${styleIndex + 1}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CardBg)
                        .clickable {
                            if (target == EditTarget.BACKGROUND) {
                                onChange(config.copy(bgColorIndex = 0))
                            } else {
                                updateElement { ElementStyleConfig() }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("重置此项", fontSize = 11.sp, color = SubGray, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CardBg)
                        .clickable(onClick = onReset)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("全部重置", fontSize = 11.sp, color = SubGray, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(InkBlack)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 13.dp, vertical = 5.dp)
                ) {
                    Text("完成", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 选择要调整的对象：当前时间 / 倒计时 / 进度条 / 时间段 / 任务名 / 背景
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditTarget.entries.forEach { item ->
                val selected = target == item
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) InkBlack else CardBg)
                        .border(
                            1.dp,
                            if (selected) InkBlack else Color(0xFFE0E0E6),
                            RoundedCornerShape(50)
                        )
                        .clickable { target = item }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else InkBlack
                    )
                }
            }
        }

        if (target == EditTarget.BACKGROUND) {
            val bgName = if (config.bgColorIndex == 0) "跟随规格" else CustomBgPalette.getOrNull(config.bgColorIndex - 1)?.name ?: ""
            ColorSwatchRow(
                label = "背景($bgName)",
                selectedIndex = config.bgColorIndex,
                palette = CustomBgPalette,
                onSelect = { idx -> onChange(config.copy(bgColorIndex = idx)) }
            )
            Text(
                text = "夜间睡觉常亮推荐选「纯黑」或「炭黑」，文字会自动适配浅色显示",
                fontSize = 11.sp,
                color = SubGray
            )
        } else {
            val el = currentElement()

            // 1. 大小（50% ~ 200%，精确到 1%）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "大小 ${el.scalePercent}%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkBlack,
                    modifier = Modifier.width(68.dp)
                )
                SmallPillBtn("-1%") {
                    updateElement { it.copy(scalePercent = (it.scalePercent - 1).coerceIn(50, 200)) }
                }
                Slider(
                    value = el.scalePercent.toFloat(),
                    onValueChange = { v ->
                        updateElement { it.copy(scalePercent = v.roundToInt().coerceIn(50, 200)) }
                    },
                    valueRange = 50f..200f,
                    modifier = Modifier.weight(1f)
                )
                SmallPillBtn("+1%") {
                    updateElement { it.copy(scalePercent = (it.scalePercent + 1).coerceIn(50, 200)) }
                }
            }

            // 2. 位置上下左右微调
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("位置", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkBlack, modifier = Modifier.width(34.dp))
                SmallPillBtn("← 左") { updateElement { it.copy(offsetX = (it.offsetX - 6).coerceIn(-300, 300)) } }
                SmallPillBtn("→ 右") { updateElement { it.copy(offsetX = (it.offsetX + 6).coerceIn(-300, 300)) } }
                SmallPillBtn("↑ 上") { updateElement { it.copy(offsetY = (it.offsetY - 6).coerceIn(-300, 300)) } }
                SmallPillBtn("↓ 下") { updateElement { it.copy(offsetY = (it.offsetY + 6).coerceIn(-300, 300)) } }
                SmallPillBtn("归中") { updateElement { it.copy(offsetX = 0, offsetY = 0) } }
                Text("(${el.offsetX},${el.offsetY})", fontSize = 11.sp, color = SubGray)
            }

            // 3. 颜色（全色系 18 色 + 默认）
            val fgName = if (el.colorIndex == 0) "默认" else CustomFgPalette.getOrNull(el.colorIndex - 1)?.name ?: ""
            ColorSwatchRow(
                label = "颜色($fgName)",
                selectedIndex = el.colorIndex,
                palette = CustomFgPalette,
                onSelect = { idx -> updateElement { it.copy(colorIndex = idx) } }
            )
        }
    }
}

@Composable
private fun SmallPillBtn(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(CardBg)
            .border(1.dp, Color(0xFFE0E0E6), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = InkBlack)
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedIndex: Int,
    palette: List<SwatchColor>,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkBlack
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selectedIndex == 0) InkBlack else CardBg)
                    .clickable { onSelect(0) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    "默认",
                    fontSize = 11.sp,
                    color = if (selectedIndex == 0) Color.White else SubGray,
                    fontWeight = FontWeight.Medium
                )
            }
            palette.forEachIndexed { idx, sw ->
                val active = selectedIndex == idx + 1
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(sw.color)
                        .border(
                            width = if (active) 2.5.dp else 1.dp,
                            color = if (active) Color(0xFF7B61FF) else Color(0xFFCCCCCC),
                            shape = CircleShape
                        )
                        .clickable { onSelect(idx + 1) }
                )
            }
        }
    }
}

@Composable
fun FocusScreen(
    timerState: TimerState,
    styleConfigs: List<FocusCustomConfig>,
    initialStyleIndex: Int,
    onStyleChanged: (Int) -> Unit,
    isLandscape: Boolean,
    dockVisible: Boolean,
    styleNextTrigger: Int = 0,
    motionState: StandMotionState = StandMotionState.DISABLED,
    showMotionStatusLight: Boolean = true,
    finishExtendBannerSec: Int = 15,
    syncedNowMs: Long = System.currentTimeMillis(),
    weatherText: String = "",
    onStartTaskEarly: (QueuedTask) -> Unit,
    onDelayCurrentTask: (String, String, Int) -> Unit = { _, _, _ -> },
    onReturnAuto: () -> Unit,
    onExtendMinutes: (String, String, Int) -> Unit = { _, _, _ -> },
    onCompleteTaskFromBanner: (FinishExtendPrompt) -> Unit = {},
    onPauseManual: () -> Unit = {},
    onResumeManual: () -> Unit = {},
    onSkipPomodoroBreak: () -> Unit = {},
    showIdleMicroScreen: Boolean = false,
    idleMicroStyleIndex: Int = 0,
    idleMicroLayoutIndex: Int = 0,
    idleCustomColorEnabled: Boolean = false,
    idleCustomBgHue: Float = 210f,
    idleCustomBgLightness: Float = 0.96f,
    idleCustomAccentHue: Float = 215f,
    idleFingerState: IdleFingerDetectState = IdleFingerDetectState(),
    clockEyeCareUiState: ClockEyeCareUiState = ClockEyeCareUiState(),
    onDismissClockEyeCareBreak: () -> Unit = {},
    idleAutoUndo: IdleAutoCheckUndo? = null,
    idleAutoUndoRemainSec: Int = 0,
    isIdleClockMode: Boolean = false,
    idleMicroCounts: Map<String, Int> = emptyMap(),
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    todayCalendarEvents: List<CalendarTask> = emptyList(),
    todayDeepWorkRecord: DeepWorkDayRecord? = null,
    onUpdateLossAversionConfig: (LossAversionConfig) -> Unit = {},
    onIdleMicroCheckIn: (IdleMicroActionItem) -> Unit = {},
    onIdleMicroDecrement: (IdleMicroActionItem) -> Unit = {},
    onUndoIdleAutoCheck: () -> Unit = {},
    onDismissIdleMicro: () -> Unit = {},
    onReopenIdleMicro: () -> Unit = {},
    onCycleIdleMicroStyle: () -> Unit = {},
    onCycleIdleMicroLayout: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE) }
    val fallbackStyle = initialStyleIndex.coerceIn(0, FocusStyleList.lastIndex)
    val isTaskMode = timerState.isRunning || timerState.isManualMode

    // 分别持久记忆「纯时间空闲页」与「任务执行倒计时页」上次选择的规格几，切换状态自动回位不互相覆盖
    var savedTaskStyle by remember {
        mutableIntStateOf(
            prefs.getInt("ui_style_index_task", fallbackStyle).coerceIn(0, FocusStyleList.lastIndex)
        )
    }
    var savedClockStyle by remember {
        mutableIntStateOf(
            prefs.getInt("ui_style_index_clock", fallbackStyle).coerceIn(0, FocusStyleList.lastIndex)
        )
    }
    var isAutoSwitchingStyle by remember { mutableStateOf(false) }
    var lastObservedTaskMode by remember { mutableStateOf<Boolean?>(null) }

    val hFmt = remember { SimpleDateFormat("HH", Locale.getDefault()) }
    val mFmt = remember { SimpleDateFormat("mm", Locale.getDefault()) }
    val sFmt = remember { SimpleDateFormat("ss", Locale.getDefault()) }
    val nowDate = Date(syncedNowMs)
    val clockH = hFmt.format(nowDate)
    val clockM = mFmt.format(nowDate)
    val clockS = sFmt.format(nowDate)
    val minuteBucket = syncedNowMs / 60_000L
    val ambientMeta = remember(minuteBucket) { LunarCalendarHelper.currentAmbientMeta(syncedNowMs) }
    val bottomPadding = if (dockVisible) (if (isLandscape) 64.dp else 82.dp) else 0.dp
    val coroutineScope = rememberCoroutineScope()

    val stylePagerState = rememberPagerState(
        initialPage = if (isTaskMode) savedTaskStyle else savedClockStyle,
        pageCount = { FocusStyleList.size }
    )
    var showStyleBadge by remember { mutableStateOf(true) }

    // 当「无任务纯时间」与「有任务执行」状态切换时，自动切回各自上次记忆的规格几
    LaunchedEffect(isTaskMode) {
        val prev = lastObservedTaskMode
        lastObservedTaskMode = isTaskMode
        if (prev != null && prev != isTaskMode) {
            val targetStyle = if (isTaskMode) savedTaskStyle else savedClockStyle
            if (stylePagerState.currentPage != targetStyle) {
                isAutoSwitchingStyle = true
                try {
                    stylePagerState.scrollToPage(targetStyle)
                    onStyleChanged(targetStyle)
                } finally {
                    isAutoSwitchingStyle = false
                }
            }
        }
    }

    LaunchedEffect(stylePagerState.currentPage) {
        val page = stylePagerState.currentPage
        onStyleChanged(page)
        if (!isAutoSwitchingStyle) {
            val editor = prefs.edit().putInt("ui_style_index", page)
            if (isTaskMode) {
                savedTaskStyle = page
                editor.putInt("ui_style_index_task", page)
            } else {
                savedClockStyle = page
                editor.putInt("ui_style_index_clock", page)
            }
            editor.apply()
        }
        showStyleBadge = true
        delay(2000L)
        showStyleBadge = false
    }

    LaunchedEffect(styleNextTrigger) {
        if (styleNextTrigger > 0) {
            val nextPage = (stylePagerState.currentPage + 1) % FocusStyleList.size
            stylePagerState.animateScrollToPage(nextPage)
        }
    }

    val queue = timerState.queue
    val hasQueue = queue.isNotEmpty()
    val targetIndex = if (hasQueue) {
        timerState.currentIndex.coerceIn(0, queue.lastIndex)
    } else {
        0
    }

    val schedulePagerState = rememberPagerState(
        initialPage = targetIndex,
        pageCount = { if (hasQueue) queue.size else 1 }
    )

    // 任务开始或结束（包括无下一个计划转纯时间）时，立即无动画精准跳转，杜绝卡在已结束的旧日程页
    LaunchedEffect(timerState.isRunning, timerState.taskId, targetIndex, queue.size) {
        if (hasQueue && targetIndex in queue.indices && schedulePagerState.currentPage != targetIndex) {
            schedulePagerState.scrollToPage(targetIndex)
        }
    }

    val currentStyleMeta = FocusStyleList[stylePagerState.currentPage]
    val activeCfg = styleConfigs.getOrElse(stylePagerState.currentPage) { FocusCustomConfig() }
    val containerBg = resolveCustomBg(activeCfg) ?: currentStyleMeta.bgColor

    val finishPrompt by TimerRepository.finishPrompt.collectAsState()
    var bannerRemainSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(finishPrompt?.eventId, finishExtendBannerSec) {
        val activePrompt = finishPrompt
        if (activePrompt == null || finishExtendBannerSec <= 0) {
            bannerRemainSec = 0
            if (activePrompt != null && finishExtendBannerSec <= 0) {
                TimerRepository.dismissFinishPrompt()
            }
            return@LaunchedEffect
        }
        var sec = finishExtendBannerSec
        bannerRemainSec = sec
        while (sec > 0) {
            delay(1000L)
            sec -= 1
            bannerRemainSec = sec
        }
        TimerRepository.dismissFinishPrompt()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (timerState.isPomodoro && timerState.isPomodoroBreak) Color(0xFFEAF6EE) else containerBg)
    ) {
        if (timerState.isPomodoro && timerState.isPomodoroBreak) {
            PomodoroBreakOverlay(
                timerState = timerState,
                syncedNowMs = syncedNowMs,
                clockText = "$clockH:$clockM:$clockS",
                isLandscape = isLandscape,
                bottomPadding = bottomPadding,
                onSkipBreak = onSkipPomodoroBreak,
                onStopPomodoro = onReturnAuto
            )
        } else if (showIdleMicroScreen) {
            IdleMicroActionScreen(
                styleIndex = idleMicroStyleIndex,
                layoutIndex = idleMicroLayoutIndex,
                customColorEnabled = idleCustomColorEnabled,
                customBgHue = idleCustomBgHue,
                customBgLightness = idleCustomBgLightness,
                customAccentHue = idleCustomAccentHue,
                fingerState = idleFingerState,
                autoUndo = idleAutoUndo,
                autoUndoRemainSec = idleAutoUndoRemainSec,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                ambientMeta = ambientMeta,
                weatherText = weatherText,
                counts = idleMicroCounts,
                lossAversionConfig = lossAversionConfig,
                todayEvents = todayCalendarEvents,
                todayRecord = todayDeepWorkRecord,
                nowMs = syncedNowMs,
                isLandscape = isLandscape,
                bottomPadding = bottomPadding,
                onCheckIn = onIdleMicroCheckIn,
                onDecrement = onIdleMicroDecrement,
                onUpdateLossAversionConfig = onUpdateLossAversionConfig,
                onUndoAutoCheck = onUndoIdleAutoCheck,
                onDismissToClock = onDismissIdleMicro,
                onCycleStyle = onCycleIdleMicroStyle,
                onCycleLayout = onCycleIdleMicroLayout
            )
        } else {
        VerticalPager(
            state = stylePagerState,
            modifier = Modifier.fillMaxSize()
        ) { styleIdx ->
            HorizontalPager(
                state = schedulePagerState,
                modifier = Modifier.fillMaxSize()
            ) { scheduleIdx ->
                val data = buildDisplayData(
                    timerState = timerState,
                    queue = queue,
                    scheduleIdx = scheduleIdx,
                    targetIndex = targetIndex,
                    syncedNowMs = syncedNowMs,
                    clockH = clockH,
                    clockM = clockM,
                    clockS = clockS,
                    isLandscape = isLandscape,
                    dockVisible = dockVisible,
                    ambientMeta = ambientMeta,
                    weatherText = weatherText
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    val pageCfg = styleConfigs.getOrElse(styleIdx) { FocusCustomConfig() }
                    FocusStyleContent(
                        styleIndex = styleIdx,
                        data = data,
                        config = pageCfg,
                        bottomPadding = bottomPadding
                    )

                    if (hasQueue && scheduleIdx in queue.indices) {
                        val task = queue[scheduleIdx]
                        val isThisActive = timerState.isRunning && timerState.taskId == task.id
                        val isThisWaiting = !timerState.isRunning && timerState.isWaitingUpcoming && timerState.taskId == task.id
                        if (!data.clockOnlyMode && !isThisActive && !isThisWaiting && task.endMillis > syncedNowMs) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 18.dp, top = 14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF141414))
                                    .clickable { onStartTaskEarly(task) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("提前开始", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        } else if (isThisActive && timerState.isManualMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 18.dp, top = 14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFFEAEAEA))
                                    .clickable { onReturnAuto() }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("恢复日历", color = InkBlack, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // 左上角：规格标签，显示 2 秒自动淡出
        AnimatedVisibility(
            visible = showStyleBadge,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 18.dp, top = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(currentStyleMeta.badgeBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = currentStyleMeta.shortLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = currentStyleMeta.badgeFg
                )
            }
        }

        if (hasQueue && schedulePagerState.currentPage != targetIndex && targetIndex in queue.indices) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LavenderTrack)
                    .clickable {
                        coroutineScope.launch { schedulePagerState.animateScrollToPage(targetIndex) }
                    }
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "返回当前：${timerState.taskTitle.ifBlank { queue[targetIndex].title }}",
                    fontSize = 12.sp,
                    color = LavenderProgress,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 手动专注 / 番茄干活状态：右上角提供清晰可控的「暂停/继续」与「结束番茄/恢复日历」按钮
        if (dockVisible && timerState.isManualMode && !timerState.isPomodoroBreak && timerState.currentIndex !in queue.indices) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(end = 34.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xDD181A20))
                        .clickable {
                            if (timerState.isRunning) onPauseManual() else onResumeManual()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (timerState.isRunning) "暂停" else "继续",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xE6EAEAEA))
                        .clickable { onReturnAuto() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (timerState.isPomodoro) "结束番茄" else "恢复日历",
                        color = InkBlack,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 日历日程自动执行中：点屏幕唤出底栏时，右上角显示「延迟 5分 | 10分 | 15分」一键推迟开始
        if (dockVisible && !timerState.isManualMode && timerState.isRunning && timerState.taskId.isNotBlank()) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(end = 34.dp, top = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xDD181A20))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "延迟",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                listOf(5, 10, 15).forEach { min ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable {
                                onDelayCurrentTask(timerState.taskId, timerState.taskTitle, min)
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${min}分",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 纯时间界面右上角：护眼 20 分钟久坐倒计时小胶囊（仅在时间界面且未进入红屏时显示）
        if (isIdleClockMode && !showIdleMicroScreen && clockEyeCareUiState.enabled && !clockEyeCareUiState.isRedBreakActive) {
            val isClockDarkBg = (containerBg.red * 0.299f + containerBg.green * 0.587f + containerBg.blue * 0.114f) < 0.45f
            ClockEyeCareTopRightPill(
                uiState = clockEyeCareUiState,
                isDarkBg = isClockDarkBg,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = if (showMotionStatusLight) 34.dp else 14.dp, top = 12.dp)
            )
        }

        } // end else (not pomodoro break / idle micro)

        // 纯时间界面满 20 分钟全屏红屏护眼覆盖层（离开 3 分钟后自动恢复，人在屏幕前倒计时不走）
        if (isIdleClockMode && !showIdleMicroScreen && clockEyeCareUiState.enabled && clockEyeCareUiState.isRedBreakActive) {
            ClockEyeCareRedBreakOverlay(
                uiState = clockEyeCareUiState,
                isLandscape = isLandscape,
                onManualDismiss = onDismissClockEyeCareBreak
            )
        }

        // 顶部居中：专注结束悬浮操作卡（多档延迟 +5/+10/+15 分钟 + 下方「完成此任务」计入记分板，同时间自动收起）
        AnimatedVisibility(
            visible = finishPrompt != null && finishExtendBannerSec > 0 && bannerRemainSec > 0,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 10.dp, start = 14.dp, end = 14.dp)
        ) {
            val prompt = finishPrompt
            if (prompt != null) {
                val isFit = DeepWorkStore.isFitnessTitle(prompt.taskTitle)
                Column(
                    modifier = Modifier
                        .widthIn(min = 280.dp, max = if (isLandscape) 430.dp else 340.dp)
                        .shadow(14.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xF2181A20))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (prompt.isFromPomodoroWork) "本轮完成 · ${prompt.taskTitle}" else "专注到点 · ${prompt.taskTitle}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${bannerRemainSec}秒后自动收起",
                                color = Color(0xFFB0B6C6),
                                fontSize = 10.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0x26FFFFFF))
                                .clickable { TimerRepository.dismissFinishPrompt() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("×", color = Color(0xFFD0D5E2), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 第一排：需要延迟？多档可选（5分钟 / 10分钟 / 15分钟），延迟完到点会再次弹出
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("延迟：", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        listOf(5, 10, 15).forEach { mins ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFFF59E0B))
                                    .clickable {
                                        onExtendMinutes(prompt.taskTitle, prompt.taskId, mins)
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+${mins}分钟",
                                    color = Color(0xFF1A1404),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // 第二排：算不算记分板 —— 「完成此任务」（带健身字样自动标红不计专注度）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(if (isFit) Color(0xFFD93025) else Color(0xFF10B981))
                            .clickable { onCompleteTaskFromBanner(prompt) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFit) "完成此任务（健身标红记录）" else "完成此任务（计入记分板）",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }


    }
}

@Composable
private fun PomodoroBreakOverlay(
    timerState: TimerState,
    syncedNowMs: Long,
    clockText: String,
    isLandscape: Boolean,
    bottomPadding: Dp,
    onSkipBreak: () -> Unit,
    onStopPomodoro: () -> Unit
) {
    val syncedSec = syncedNowMs / 1000L
    val remainSec = if (timerState.isRunning && timerState.targetEndEpochMs > 0L) {
        ((timerState.targetEndEpochMs / 1000L) - syncedSec).coerceAtLeast(0L).toInt()
    } else {
        timerState.remainingSeconds.coerceAtLeast(0)
    }
    val progress = if (timerState.totalSeconds > 0) {
        (remainSec.toFloat() / timerState.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val roundBadge = if (timerState.pomodoroTotalRounds > 0) {
        "番茄休息中 · 第 ${timerState.pomodoroRound}/${timerState.pomodoroTotalRounds} 轮已完成"
    } else {
        "番茄休息中 · 第 ${timerState.pomodoroRound} 轮已完成"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF6EE))
            .padding(horizontal = 28.dp)
            .padding(top = if (isLandscape) 24.dp else 64.dp, bottom = bottomPadding + 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFFD5EEDD))
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = roundBadge,
                color = Color(0xFF1B4332),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatDurationSec(remainSec),
                color = Color(0xFF1B4332),
                fontSize = if (isLandscape) 96.sp else 76.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "起身喝口水 · 远眺放松眼睛 · 当前 $clockText",
                color = Color(0xFF3E6B56),
                fontSize = if (isLandscape) 16.sp else 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (isLandscape) 0.56f else 0.78f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFCDE7D6))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF2D6A4F))
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2D6A4F))
                    .clickable(onClick = onSkipBreak)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("跳过休息，直接下一轮", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFD5EEDD))
                    .clickable(onClick = onStopPomodoro)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text("结束番茄循环", color = Color(0xFF1B4332), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun buildDisplayData(
    timerState: TimerState,
    queue: List<QueuedTask>,
    scheduleIdx: Int,
    targetIndex: Int,
    syncedNowMs: Long,
    clockH: String,
    clockM: String,
    clockS: String,
    isLandscape: Boolean,
    dockVisible: Boolean,
    ambientMeta: AmbientClockMeta,
    weatherText: String
): FocusDisplayData {
    // 统一以同一整秒 syncedSec 同时驱动「当前时间秒数」与「倒计时秒数」，确保同帧 0ms 零漂移跳变
    val syncedSec = syncedNowMs / 1000L

    if (timerState.isManualMode && timerState.currentIndex !in queue.indices) {
        val mins = (timerState.totalSeconds / 60).coerceAtLeast(1)
        val (cdText, liveProg, showOvertime) = if (timerState.isRunning && timerState.targetEndEpochMs > 0L) {
            val diff = (timerState.targetEndEpochMs / 1000L) - syncedSec
            if (diff > 0L) {
                Triple(
                    formatDurationSec(diff.toInt()),
                    (diff.toFloat() / timerState.totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
                    false
                )
            } else if (timerState.isOvertime) {
                Triple("+${formatDurationSec((-diff).coerceAtLeast(1L).toInt())}", 0f, true)
            } else {
                Triple("00:00", 0f, false)
            }
        } else {
            Triple(
                if (timerState.isOvertime) "+${formatDurationSec(timerState.overtimeSeconds)}" else formatDurationSec(timerState.remainingSeconds),
                timerState.progress,
                timerState.isOvertime
            )
        }
        return FocusDisplayData(
            title = timerState.taskTitle,
            timeRangeLine = if (showOvertime) "已超额专注 · 随时可结束" else "${timerState.timeRange} · ${mins}分钟",
            countdownText = cdText,
            progress = liveProg,
            showProgress = true,
            clockHour = clockH,
            clockMinute = clockM,
            clockSecond = clockS,
            isLandscape = isLandscape,
            dockVisible = dockVisible,
            clockOnlyMode = false,
            greeting = ambientMeta.greeting,
            dateLine = ambientMeta.dateLine,
            weekLunarLine = ambientMeta.weekLunarLine,
            weatherText = weatherText
        )
    }

    // 今天没有任何日程，或当前时刻没有正在进行的日程（且未左右滑动预览其他日程）时：纯显示当前时间
    if (queue.isEmpty() || scheduleIdx !in queue.indices || (!timerState.isRunning && scheduleIdx == targetIndex)) {
        val nextUpcoming = queue.firstOrNull { it.startMillis > syncedNowMs }
        val nextTaskLine = if (nextUpcoming != null) {
            "下一个：${nextUpcoming.title} · ${nextUpcoming.timeRange}"
        } else {
            ""
        }
        val nextTaskCountdown = if (nextUpcoming != null) {
            val secLeft = ((nextUpcoming.startMillis / 1000L) - syncedSec).coerceAtLeast(0L).toInt()
            "还有 ${formatDurationSec(secLeft)}"
        } else {
            ""
        }
        return FocusDisplayData(
            title = "",
            timeRangeLine = "",
            countdownText = "",
            progress = 0f,
            showProgress = false,
            clockHour = clockH,
            clockMinute = clockM,
            clockSecond = clockS,
            isLandscape = isLandscape,
            dockVisible = dockVisible,
            clockOnlyMode = true,
            greeting = ambientMeta.greeting,
            dateLine = ambientMeta.dateLine,
            weekLunarLine = ambientMeta.weekLunarLine,
            weatherText = weatherText,
            nextTaskLine = nextTaskLine,
            nextTaskCountdown = nextTaskCountdown
        )
    }

    val task = queue[scheduleIdx]
    val isThisActive = timerState.isRunning && timerState.taskId == task.id
    val isThisWaiting = !timerState.isRunning && timerState.isWaitingUpcoming && timerState.taskId == task.id
    val mins = (task.durationSeconds / 60).coerceAtLeast(1)

    val (cdText, liveProg, rangeLine) = when {
        isThisActive -> {
            val endMs = if (timerState.targetEndEpochMs > 0L) timerState.targetEndEpochMs else task.endMillis
            val diff = (endMs / 1000L) - syncedSec
            if (diff > 0L) {
                Triple(
                    formatDurationSec(diff.toInt()),
                    (diff.toFloat() / timerState.totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
                    "${task.timeRange} · ${mins}分钟"
                )
            } else if (timerState.isManualMode && timerState.isOvertime) {
                Triple(
                    "+${formatDurationSec((-diff).coerceAtLeast(1L).toInt())}",
                    0f,
                    "已超额专注 · 随时可结束"
                )
            } else {
                Triple("00:00", 0f, "${task.timeRange} · ${mins}分钟")
            }
        }
        isThisWaiting -> {
            val startMs = if (timerState.upcomingStartEpochMs > 0L) timerState.upcomingStartEpochMs else task.startMillis
            val waitSec = ((startMs / 1000L) - syncedSec).coerceAtLeast(0L).toInt()
            Triple(formatDurationSec(waitSec), 0f, "${task.timeRange} · ${mins}分钟")
        }
        else -> Triple(formatDurationSec(task.durationSeconds), 0f, "${task.timeRange} · ${mins}分钟")
    }

    return FocusDisplayData(
        title = task.title,
        timeRangeLine = rangeLine,
        countdownText = cdText,
        progress = liveProg,
        showProgress = isThisActive,
        clockHour = clockH,
        clockMinute = clockM,
        clockSecond = clockS,
        isLandscape = isLandscape,
        dockVisible = dockVisible,
        clockOnlyMode = false,
        greeting = ambientMeta.greeting,
        dateLine = ambientMeta.dateLine,
        weekLunarLine = ambientMeta.weekLunarLine,
        weatherText = weatherText
    )
}

@Composable
fun CalendarScreen(
    hasPermission: Boolean,
    events: List<CalendarTask>,
    activeTaskId: String,
    completedEventIds: Set<String>,
    bottomPad: Dp,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onToggleEventDone: (CalendarTask) -> Unit,
    onStartEvent: (CalendarTask) -> Unit
) {
    val dateTitle = remember {
        SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(Date())
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = bottomPad)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("今日日历", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Text(dateTitle, fontSize = 13.sp, color = SubGray)
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("需要日历权限以实时同步系统/谷歌日程", color = InkBlack, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = InkBlack)
                    ) {
                        Text("授权读取日历", color = Color.White)
                    }
                }
            }
        } else if (events.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBg)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "今天暂无日历日程\n在日历 App 新建日程后会自动同步到这里",
                    color = SubGray,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(events, key = { it.id }) { ev ->
                    val startStr = timeFmt.format(Date(ev.startMillis))
                    val endStr = timeFmt.format(Date(ev.endMillis))
                    val isNow = ev.id == activeTaskId
                    val isDone = ev.id in completedEventIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isNow) LavenderTrack else CardBg)
                            .clickable { onStartEvent(ev) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(ev.color))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isDone) SubGray else InkBlack,
                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$startStr - $endStr · ${ev.durationMinutes}分钟 · ${ev.calendarName}",
                                fontSize = 13.sp,
                                color = SubGray
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isNow) LavenderProgress else InkBlack)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(if (isNow) "进行中" else "专注", color = Color.White, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        // 右侧打卡圆圈：点击勾选完成并自动涂黑深度工作记分板对应时段
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isDone) InkBlack else Color.White)
                                .border(2.dp, if (isDone) InkBlack else Color(0xFFB5B5BE), CircleShape)
                                .clickable { onToggleEventDone(ev) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDone) {
                                Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TodoScreen(
    todos: List<TodoItem>,
    googleTasksStatus: String = "Tasks 实时检测中",
    pomodoroWorkMinutes: Int = 45,
    pomodoroBreakMinutes: Int = 10,
    pomodoroTotalRounds: Int = 4,
    bottomPad: Dp,
    onSyncGoogleTasks: () -> Unit = {},
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit,
    onStartFocus: (TodoItem) -> Unit,
    onStartPomodoro: (title: String, workMin: Int, breakMin: Int, rounds: Int) -> Unit = { _, _, _, _ -> },
    onSelectPomodoroPreset: (workMin: Int, breakMin: Int) -> Unit = { _, _ -> },
    onAddClick: () -> Unit
) {
    val roundsLabel = if (pomodoroTotalRounds == 0) "无限循环" else "共 ${pomodoroTotalRounds} 轮"
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .padding(horizontal = 24.dp)
            .padding(top = 20.dp, bottom = bottomPad)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("待办清单", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                Row(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFEFF6FF))
                        .border(1.dp, Color(0xFFBFDBFE), RoundedCornerShape(50))
                        .clickable(onClick = onSyncGoogleTasks)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2563EB))
                    )
                    Text(
                        text = "Google Tasks · $googleTasksStatus（点此刷新）",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1D4ED8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("+ 新建", color = Color.White, fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (todos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBg)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无待办任务，点右上角新建一个吧", color = SubGray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(todos, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardBg)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.done,
                            onCheckedChange = { onToggle(item.id) }
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onStartFocus(item) }
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 16.sp,
                                color = if (item.done) SubGray else InkBlack,
                                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None
                            )
                            Text("${item.minutes} 分钟", fontSize = 12.sp, color = SubGray)
                        }
                        TextButton(onClick = { onStartFocus(item) }) {
                            Text("专注", color = LavenderProgress, fontSize = 13.sp)
                        }
                        TextButton(onClick = { onDelete(item.id) }) {
                            Text("删", color = SubGray, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BottomCapsuleBar(
    selectedTab: Int,
    hasUpdateBadge: Boolean = false,
    onSelect: (Int) -> Unit,
    onEditClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(50), ambientColor = Color(0x1A000000))
            .clip(RoundedCornerShape(50))
            .background(BgWhite)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextTabPill(label = "日历", selected = selectedTab == 1, onClick = { onSelect(1) })
        TextTabPill(label = "专注", selected = selectedTab == 2, onClick = { onSelect(2) })
        TextTabPill(label = "记分", selected = selectedTab == 3, onClick = { onSelect(3) })
        TextTabPill(label = "兑换", selected = selectedTab == 4, onClick = { onSelect(4) })
        TextTabPill(label = "外观", selected = false, onClick = onEditClick)
        TextTabPill(label = "设置", selected = false, showBadge = hasUpdateBadge, onClick = onSettingsClick)
    }
}

@Composable
private fun TextTabPill(
    label: String,
    selected: Boolean,
    showBadge: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) InkBlack else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else SubGray,
                maxLines = 1
            )
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .offset(x = 5.dp, y = (-2).dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                )
            }
        }
    }
}

@Composable
private fun SettingsGearIcon() {
    val c = Color(0xFF5A5A60)
    Canvas(modifier = Modifier.size(21.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.44f
        val innerR = size.minDimension * 0.30f
        val stroke = 2.dp.toPx()
        drawCircle(c, radius = innerR, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawCircle(c, radius = 2.2.dp.toPx(), center = Offset(cx, cy))
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val x1 = cx + (innerR * 0.95f * cos(angle)).toFloat()
            val y1 = cy + (innerR * 0.95f * sin(angle)).toFloat()
            val x2 = cx + (outerR * cos(angle)).toFloat()
            val y2 = cy + (outerR * sin(angle)).toFloat()
            drawLine(c, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun EditSlidersIcon() {
    val c = Color(0xFF5A5A60)
    Canvas(modifier = Modifier.size(21.dp)) {
        val stroke = 2.dp.toPx()
        val y1 = size.height * 0.25f
        val y2 = size.height * 0.50f
        val y3 = size.height * 0.75f
        drawLine(c, Offset(2.dp.toPx(), y1), Offset(size.width - 2.dp.toPx(), y1), stroke, StrokeCap.Round)
        drawLine(c, Offset(2.dp.toPx(), y2), Offset(size.width - 2.dp.toPx(), y2), stroke, StrokeCap.Round)
        drawLine(c, Offset(2.dp.toPx(), y3), Offset(size.width - 2.dp.toPx(), y3), stroke, StrokeCap.Round)
        drawCircle(c, radius = 2.8.dp.toPx(), center = Offset(size.width * 0.35f, y1))
        drawCircle(c, radius = 2.8.dp.toPx(), center = Offset(size.width * 0.68f, y2))
        drawCircle(c, radius = 2.8.dp.toPx(), center = Offset(size.width * 0.42f, y3))
    }
}

@Composable
private fun ChevronIcon(pointUp: Boolean) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val c = SubGray
        val stroke = 2.2.dp.toPx()
        if (pointUp) {
            drawLine(c, Offset(size.width * 0.2f, size.height * 0.65f), Offset(size.width * 0.5f, size.height * 0.35f), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width * 0.5f, size.height * 0.35f), Offset(size.width * 0.8f, size.height * 0.65f), stroke, StrokeCap.Round)
        } else {
            drawLine(c, Offset(size.width * 0.2f, size.height * 0.35f), Offset(size.width * 0.5f, size.height * 0.65f), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width * 0.5f, size.height * 0.65f), Offset(size.width * 0.8f, size.height * 0.35f), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun TodoIcon(active: Boolean) {
    val c = if (active) InkBlack else Color(0xFF8E8E93)
    Canvas(modifier = Modifier.size(22.dp)) {
        drawRoundRect(
            color = c,
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
        drawLine(c, Offset(size.width * 0.28f, size.height * 0.52f), Offset(size.width * 0.45f, size.height * 0.68f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(c, Offset(size.width * 0.45f, size.height * 0.68f), Offset(size.width * 0.74f, size.height * 0.34f), 2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun CalendarIcon(active: Boolean) {
    val c = if (active) InkBlack else Color(0xFF8E8E93)
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(22.dp)) {
            drawRoundRect(
                color = c,
                cornerRadius = CornerRadius(5.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            drawLine(c, Offset(2.dp.toPx(), 7.dp.toPx()), Offset(size.width - 2.dp.toPx(), 7.dp.toPx()), 1.5.dp.toPx())
        }
        Text("31", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun FocusRingIcon(active: Boolean) {
    val activeColor = if (active) InkBlack else Color(0xFF8E8E93)
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 2.6.dp.toPx()
        drawArc(Color(0xFFD5D5DA), -90f, 360f, false, style = Stroke(stroke))
        drawArc(activeColor, -90f, 150f, false, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun HabitDropIcon(active: Boolean) {
    val strokeColor = if (active) Color(0xFF0EA5E9) else SubGray
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            cubicTo(w * 0.20f, h * 0.48f, w * 0.18f, h * 0.86f, w * 0.50f, h * 0.88f)
            cubicTo(w * 0.82f, h * 0.86f, w * 0.80f, h * 0.48f, w * 0.50f, h * 0.12f)
            close()
        }
        if (active) {
            drawPath(path = path, color = strokeColor.copy(alpha = 0.22f))
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun RewardGiftIcon(active: Boolean) {
    val c = if (active) Color(0xFFD97706) else Color(0xFF8E8E93)
    Canvas(modifier = Modifier.size(18.dp)) {
        val sw = 1.6.dp.toPx()
        // 礼盒下半部
        drawRoundRect(
            color = c,
            topLeft = Offset(size.width * 0.16f, size.height * 0.44f),
            size = Size(size.width * 0.68f, size.height * 0.44f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = sw)
        )
        // 礼盒盖子
        drawRoundRect(
            color = c,
            topLeft = Offset(size.width * 0.10f, size.height * 0.26f),
            size = Size(size.width * 0.80f, size.height * 0.18f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = sw)
        )
        // 中间丝带竖线
        drawLine(
            color = c,
            start = Offset(size.width * 0.50f, size.height * 0.26f),
            end = Offset(size.width * 0.50f, size.height * 0.88f),
            strokeWidth = sw
        )
        // 顶部蝴蝶结左/右小圆环
        drawCircle(
            color = c,
            radius = size.width * 0.11f,
            center = Offset(size.width * 0.37f, size.height * 0.17f),
            style = Stroke(width = sw * 0.9f)
        )
        drawCircle(
            color = c,
            radius = size.width * 0.11f,
            center = Offset(size.width * 0.63f, size.height * 0.17f),
            style = Stroke(width = sw * 0.9f)
        )
    }
}

@Composable
private fun ScoreboardIcon(active: Boolean) {
    val c = if (active) InkBlack else Color(0xFF8E8E93)
    Canvas(modifier = Modifier.size(21.dp)) {
        val s = 2.dp.toPx()
        drawRoundRect(
            color = c,
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = s)
        )
        val gap = size.width / 3f
        val hGap = size.height / 3f
        drawLine(c, Offset(gap, 2.dp.toPx()), Offset(gap, size.height - 2.dp.toPx()), 1.5.dp.toPx())
        drawLine(c, Offset(gap * 2f, 2.dp.toPx()), Offset(gap * 2f, size.height - 2.dp.toPx()), 1.5.dp.toPx())
        drawLine(c, Offset(2.dp.toPx(), hGap), Offset(size.width - 2.dp.toPx(), hGap), 1.5.dp.toPx())
        drawLine(c, Offset(2.dp.toPx(), hGap * 2f), Offset(size.width - 2.dp.toPx(), hGap * 2f), 1.5.dp.toPx())
        // 涂黑左上角一个格子，象征深度工作打格记分板
        drawRect(
            color = c,
            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(gap - 3.dp.toPx(), hGap - 3.dp.toPx())
        )
    }
}

@Composable
fun NewTaskDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("25") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgWhite,
        title = { Text("新建专注任务", fontWeight = FontWeight.SemiBold, color = InkBlack) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("任务名称（如：拿快递 / 退货）") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("专注时长（分钟）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        val t = title.trim().ifEmpty { "今日任务" }
                        val m = (minutesText.toIntOrNull() ?: 25).coerceIn(1, 360)
                        onConfirm(t, m, false)
                    }
                ) {
                    Text("仅存任务", color = LavenderProgress, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val t = title.trim().ifEmpty { "自由专注" }
                        val m = (minutesText.toIntOrNull() ?: 25).coerceIn(1, 360)
                        onConfirm(t, m, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InkBlack)
                ) {
                    Text("开始专注", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = SubGray)
            }
        }
    )
}

@Composable
private fun SchedulePeekOverlay(
    events: List<CalendarTask>,
    todos: List<TodoItem>,
    activeTaskId: String,
    completedEventIds: Set<String>,
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    isLandscape: Boolean,
    remainSec: Int,
    isPersistent: Boolean,
    onToggleEventDone: (CalendarTask) -> Unit,
    onToggleTodo: (String) -> Unit,
    onAddTodoClick: () -> Unit,
    onOpenScoreboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateTitle = remember { SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(Date()) }
    val scheduleListState = rememberLazyListState()

    // 打开时自动滚动到当前正在进行的日程（或下一个即将开始的日程）作为顶部第一条
    LaunchedEffect(events, activeTaskId, activeTab) {
        if (events.isNotEmpty() && (activeTab == 0 || activeTab == 2)) {
            val now = System.currentTimeMillis()
            val idx = events.indexOfFirst { it.id == activeTaskId && activeTaskId.isNotEmpty() }
                .takeIf { it >= 0 }
                ?: events.indexOfFirst { now in it.startMillis until it.endMillis }.takeIf { it >= 0 }
                ?: events.indexOfFirst { it.startMillis >= now }.takeIf { it >= 0 }
                ?: events.lastIndex
            scheduleListState.scrollToItem(idx.coerceIn(0, events.lastIndex))
        }
    }

    val closeBadgeText = if (isPersistent) {
        "常驻 · 关闭"
    } else {
        "${remainSec}秒 · 关闭"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF7F7F5F0))
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部切换栏：今日日程 | 今日任务 | 同屏 + 新增任务 + 记分板 + 关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        0 to "今日日程 (${events.size})",
                        1 to "近15天任务 (${todos.count { !it.done }})",
                        2 to "日程+任务"
                    ).forEach { (idx, label) ->
                        val selected = activeTab == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) InkBlack else Color.White)
                                .border(1.dp, if (selected) InkBlack else Color(0xFFDCDAD3), RoundedCornerShape(50))
                                .clickable { onSelectTab(idx) }
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else InkBlack
                            )
                        }
                    }
                    Text(
                        text = dateTitle,
                        fontSize = 12.sp,
                        color = SubGray,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeTab == 1 || activeTab == 2) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF1B8A4B))
                                .clickable(onClick = onAddTodoClick)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("+ 加任务", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFEBE8FF))
                            .clickable(onClick = onOpenScoreboard)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("记分板", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5B3EE8))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(InkBlack)
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(closeBadgeText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (activeTab) {
                0 -> SchedulePeekList(
                    events = events,
                    activeTaskId = activeTaskId,
                    completedEventIds = completedEventIds,
                    timeFmt = timeFmt,
                    listState = scheduleListState,
                    compact = false,
                    onToggleEventDone = onToggleEventDone,
                    modifier = Modifier.fillMaxSize()
                )
                1 -> TodoPeekList(
                    todos = todos,
                    compact = false,
                    onToggleTodo = onToggleTodo,
                    onAddTodoClick = onAddTodoClick,
                    modifier = Modifier.fillMaxSize()
                )
                else -> {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1.15f).fillMaxHeight()) {
                                Text("今日日程（排程）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SubGray)
                                Spacer(modifier = Modifier.height(6.dp))
                                SchedulePeekList(
                                    events = events,
                                    activeTaskId = activeTaskId,
                                    completedEventIds = completedEventIds,
                                    timeFmt = timeFmt,
                                    listState = scheduleListState,
                                    compact = true,
                                    onToggleEventDone = onToggleEventDone,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(0.85f).fillMaxHeight()) {
                                Text("近15天任务（${GoogleTasksSyncHelper.rolling15DayLabel()}）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SubGray)
                                Spacer(modifier = Modifier.height(6.dp))
                                TodoPeekList(
                                    todos = todos,
                                    compact = true,
                                    onToggleTodo = onToggleTodo,
                                    onAddTodoClick = onAddTodoClick,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("今日日程（排程）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SubGray)
                            SchedulePeekList(
                                events = events,
                                activeTaskId = activeTaskId,
                                completedEventIds = completedEventIds,
                                timeFmt = timeFmt,
                                listState = scheduleListState,
                                compact = true,
                                onToggleEventDone = onToggleEventDone,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                            Text("近15天任务（${GoogleTasksSyncHelper.rolling15DayLabel()}）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SubGray)
                            TodoPeekList(
                                todos = todos,
                                compact = true,
                                onToggleTodo = onToggleTodo,
                                onAddTodoClick = onAddTodoClick,
                                modifier = Modifier.weight(0.9f).fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedulePeekList(
    events: List<CalendarTask>,
    activeTaskId: String,
    completedEventIds: Set<String>,
    timeFmt: SimpleDateFormat,
    listState: androidx.compose.foundation.lazy.LazyListState,
    compact: Boolean,
    onToggleEventDone: (CalendarTask) -> Unit,
    modifier: Modifier = Modifier
) {
    if (events.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("今天暂无日历日程", fontSize = 16.sp, color = SubGray, fontWeight = FontWeight.Medium)
        }
    } else {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
        ) {
            items(events, key = { it.id }) { ev ->
                val s = timeFmt.format(Date(ev.startMillis))
                val e = timeFmt.format(Date(ev.endMillis))
                val now = System.currentTimeMillis()
                val isNow = ev.id == activeTaskId || (now in ev.startMillis until ev.endMillis)
                val isDone = ev.id in completedEventIds
                val isPast = ev.endMillis <= now && !isNow

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            when {
                                isNow -> Color(0xFFECE7FF)
                                isDone -> Color(0xFFF3F3F5)
                                else -> Color.White
                            }
                        )
                        .border(
                            width = if (isNow) 2.dp else 1.dp,
                            color = if (isNow) Color(0xFF7B61FF) else Color(0xFFE4E2DC),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 10.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "$s-$e",
                            fontSize = if (compact) 15.sp else 20.sp,
                            fontWeight = FontWeight.Black,
                            color = when {
                                isNow -> Color(0xFF6D52E8)
                                isDone || isPast -> SubGray
                                else -> InkBlack
                            }
                        )
                        Text(
                            text = ev.title,
                            fontSize = if (compact) 15.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDone || isPast) SubGray else InkBlack,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!compact) {
                            Text(
                                text = when {
                                    isNow -> "进行中 · ${ev.durationMinutes}分"
                                    isDone -> "已完成"
                                    isPast -> "已过"
                                    else -> "${ev.durationMinutes}分"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isNow) Color(0xFF6D52E8) else SubGray
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(if (compact) 28.dp else 32.dp)
                                .clip(CircleShape)
                                .background(if (isDone) InkBlack else Color.White)
                                .border(2.dp, if (isDone) InkBlack else Color(0xFF9E9EA8), CircleShape)
                                .clickable { onToggleEventDone(ev) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDone) {
                                Text("✓", color = Color.White, fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoPeekList(
    todos: List<TodoItem>,
    compact: Boolean,
    onToggleTodo: (String) -> Unit,
    onAddTodoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (todos.isEmpty()) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFE4E2DC), RoundedCornerShape(16.dp))
                .clickable(onClick = onAddTodoClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "近 15 天暂无待办任务\n点「+ 加任务」或等待 Google Tasks 自动同步",
                fontSize = 14.sp,
                color = SubGray,
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
        ) {
            items(todos, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (item.done) Color(0xFFF3F3F5) else Color.White)
                        .border(1.dp, Color(0xFFE4E2DC), RoundedCornerShape(16.dp))
                        .clickable { onToggleTodo(item.id) }
                        .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 10.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            fontSize = if (compact) 15.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.done) SubGray else InkBlack,
                            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(if (compact) 28.dp else 32.dp)
                            .clip(CircleShape)
                            .background(if (item.done) Color(0xFF1B8A4B) else Color.White)
                            .border(2.dp, if (item.done) Color(0xFF1B8A4B) else Color(0xFF9E9EA8), CircleShape)
                            .clickable { onToggleTodo(item.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.done) {
                            Text("✓", color = Color.White, fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}
