package com.focusflow.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import java.util.Date
import java.util.Locale

private val BgWhite = Color(0xFFFFFFFF)
private val LavenderTrack = Color(0xFFF1EFFD)
private val LavenderProgress = Color(0xFF9B8AFB)
private val InkBlack = Color(0xFF141414)
private val SubGray = Color(0xFF5A5A60)
private val PillSelected = Color(0xFFEAEAEA)
private val CardBg = Color(0xFFF7F7FA)

class MainActivity : ComponentActivity() {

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
                FocusFlowApp()
            }
        }

        window.decorView.post { applyImmersiveFullscreen() }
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
        window.decorView.post { applyImmersiveFullscreen() }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            FocusTimerService.requestRefresh(this)
        }
    }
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
private fun rememberClockParts(): Triple<String, String, String> {
    val hFmt = remember { SimpleDateFormat("HH", Locale.getDefault()) }
    val mFmt = remember { SimpleDateFormat("mm", Locale.getDefault()) }
    val sFmt = remember { SimpleDateFormat("ss", Locale.getDefault()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }
    val d = Date(nowMs)
    return Triple(hFmt.format(d), mFmt.format(d), sFmt.format(d))
}

@Composable
fun FocusFlowApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(2) }
    var dockVisible by remember { mutableStateOf(true) }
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

    Box(modifier = Modifier.fillMaxSize()) {
        when (selectedTab) {
            0 -> TodoScreen(
                todos = todos,
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onToggle = { id ->
                    todos = todos.map { if (it.id == id) it.copy(done = !it.done) else it }
                    TodoStore.save(context, todos)
                },
                onDelete = { id ->
                    todos = todos.filterNot { it.id == id }
                    TodoStore.save(context, todos)
                },
                onStartFocus = { item ->
                    FocusTimerService.startManualFocus(context, item.title, item.minutes * 60)
                    selectedTab = 2
                },
                onAddClick = { showNewTaskDialog = true }
            )
            1 -> CalendarScreen(
                hasPermission = hasCalendarPerm,
                events = calendarEvents,
                activeTaskId = if (timerState.isRunning) timerState.taskId else "",
                bottomPad = if (dockVisible) 96.dp else 20.dp,
                onRequestPermission = {
                    permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR))
                },
                onRefresh = {
                    FocusTimerService.requestRefresh(context)
                },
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
            else -> FocusScreen(
                timerState = timerState,
                isLandscape = isLandscape,
                dockVisible = dockVisible,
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
                }
            )
        }

        // 底部 Dock 栏（支持一键隐藏）
        AnimatedVisibility(
            visible = dockVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isLandscape) 10.dp else 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BottomCapsuleBar(
                    selectedTab = selectedTab,
                    onSelect = { selectedTab = it }
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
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

        // Dock 栏隐藏后，右下角保留极简呼出按钮
        AnimatedVisibility(
            visible = !dockVisible,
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
}

@Composable
fun FocusScreen(
    timerState: TimerState,
    isLandscape: Boolean,
    dockVisible: Boolean,
    onStartTaskEarly: (QueuedTask) -> Unit,
    onReturnAuto: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE) }
    val savedStyle = remember { prefs.getInt("ui_style_index", 0).coerceIn(0, FocusStyleList.lastIndex) }

    val (clockH, clockM, clockS) = rememberClockParts()
    val bottomPadding = if (dockVisible) (if (isLandscape) 64.dp else 82.dp) else 0.dp
    val coroutineScope = rememberCoroutineScope()

    // 上下滑动：切换 6 套不同 UI 规格
    val stylePagerState = rememberPagerState(
        initialPage = savedStyle,
        pageCount = { FocusStyleList.size }
    )
    LaunchedEffect(stylePagerState.currentPage) {
        prefs.edit().putInt("ui_style_index", stylePagerState.currentPage).apply()
    }

    val queue = timerState.queue
    val hasQueue = queue.isNotEmpty()
    val targetIndex = if (hasQueue) {
        timerState.currentIndex.coerceIn(0, queue.lastIndex)
    } else {
        0
    }

    // 左右滑动：切换上一个 / 下一个日程
    val schedulePagerState = rememberPagerState(
        initialPage = targetIndex,
        pageCount = { if (hasQueue) queue.size else 1 }
    )

    LaunchedEffect(timerState.taskId, targetIndex, queue.size) {
        if (hasQueue && targetIndex in queue.indices && schedulePagerState.currentPage != targetIndex) {
            schedulePagerState.animateScrollToPage(targetIndex)
        }
    }

    val currentStyleMeta = FocusStyleList[stylePagerState.currentPage]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(currentStyleMeta.bgColor)
    ) {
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
                    clockH = clockH,
                    clockM = clockM,
                    clockS = clockS,
                    isLandscape = isLandscape,
                    dockVisible = dockVisible
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    FocusStyleContent(
                        styleIndex = styleIdx,
                        data = data,
                        bottomPadding = bottomPadding
                    )

                    // 如果用户左右滑到了非当前日程，底部留一个轻量按钮可提前开始
                    if (hasQueue && scheduleIdx in queue.indices) {
                        val task = queue[scheduleIdx]
                        val isThisActive = timerState.isRunning && timerState.taskId == task.id
                        val isThisWaiting = !timerState.isRunning && timerState.isWaitingUpcoming && timerState.taskId == task.id
                        if (!isThisActive && !isThisWaiting) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 18.dp, top = 14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (FocusStyleList[styleIdx].isDark) Color(0x33FFFFFF) else Color(0xFF141414))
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
                                    .background(if (FocusStyleList[styleIdx].isDark) Color(0x33FFFFFF) else Color(0xFFEAEAEA))
                                    .clickable { onReturnAuto() }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    "恢复日历",
                                    color = if (FocusStyleList[styleIdx].isDark) Color.White else InkBlack,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 左上角：规格标签（点一下也可直接循环切换下一个规格，上下滑动同样切换）
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 18.dp, top = 14.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (currentStyleMeta.isDark) Color(0x28FFFFFF) else Color(0x14141414)
                )
                .clickable {
                    coroutineScope.launch {
                        val next = (stylePagerState.currentPage + 1) % FocusStyleList.size
                        stylePagerState.animateScrollToPage(next)
                    }
                }
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = currentStyleMeta.shortLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (currentStyleMeta.isDark) Color(0xCCFFFFFF) else Color(0xAA141414)
            )
        }

        // 若左右滑到其他日程，顶部居中显示小胶囊一键回到当前执行日程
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
    }
}

private fun buildDisplayData(
    timerState: TimerState,
    queue: List<QueuedTask>,
    scheduleIdx: Int,
    clockH: String,
    clockM: String,
    clockS: String,
    isLandscape: Boolean,
    dockVisible: Boolean
): FocusDisplayData {
    // 手动临时任务且不在日历队列里
    if (timerState.isManualMode && timerState.currentIndex !in queue.indices) {
        val mins = (timerState.totalSeconds / 60).coerceAtLeast(1)
        return FocusDisplayData(
            title = timerState.taskTitle,
            timeRangeLine = "${timerState.timeRange} · ${mins}分钟",
            countdownText = formatDurationSec(timerState.remainingSeconds),
            progress = timerState.progress,
            showProgress = true,
            clockHour = clockH,
            clockMinute = clockM,
            clockSecond = clockS,
            isLandscape = isLandscape,
            dockVisible = dockVisible
        )
    }

    if (queue.isEmpty() || scheduleIdx !in queue.indices) {
        return FocusDisplayData(
            title = "暂无日程",
            timeRangeLine = "等待谷歌日历同步",
            countdownText = "00:00",
            progress = 0f,
            showProgress = false,
            clockHour = clockH,
            clockMinute = clockM,
            clockSecond = clockS,
            isLandscape = isLandscape,
            dockVisible = dockVisible
        )
    }

    val task = queue[scheduleIdx]
    val isThisActive = timerState.isRunning && timerState.taskId == task.id
    val isThisWaiting = !timerState.isRunning && timerState.isWaitingUpcoming && timerState.taskId == task.id
    val displaySec = when {
        isThisActive -> timerState.remainingSeconds
        isThisWaiting -> timerState.secondsUntilUpcoming
        else -> task.durationSeconds
    }
    val mins = (task.durationSeconds / 60).coerceAtLeast(1)

    return FocusDisplayData(
        title = task.title,
        timeRangeLine = "${task.timeRange} · ${mins}分钟",
        countdownText = formatDurationSec(displaySec),
        progress = if (isThisActive) timerState.progress else 0f,
        showProgress = isThisActive,
        clockHour = clockH,
        clockMinute = clockM,
        clockSecond = clockS,
        isLandscape = isLandscape,
        dockVisible = dockVisible
    )
}

@Composable
fun CalendarScreen(
    hasPermission: Boolean,
    events: List<CalendarTask>,
    activeTaskId: String,
    bottomPad: Dp,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("今日日历", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                Text("$dateTitle · 自动实时同步", fontSize = 13.sp, color = SubGray)
            }
            if (hasPermission) {
                TextButton(onClick = onRefresh) {
                    Text("立即同步", color = LavenderProgress, fontWeight = FontWeight.Medium)
                }
            }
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
                    Text("需要日历权限以实时同步谷歌/系统日程", color = InkBlack, fontSize = 15.sp)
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
                    "今天暂无谷歌/系统日历日程\n在日历 App 新建日程后会自动同步到这里",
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
                                color = InkBlack,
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
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(if (isNow) "进行中" else "专注", color = Color.White, fontSize = 13.sp)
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
    bottomPad: Dp,
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit,
    onStartFocus: (TodoItem) -> Unit,
    onAddClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = bottomPad)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("待办清单", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("+ 新建", color = Color.White, fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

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
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(50), ambientColor = Color(0x1A000000))
            .clip(RoundedCornerShape(50))
            .background(BgWhite)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TabPill(selected = selectedTab == 0, onClick = { onSelect(0) }) {
            TodoIcon(active = selectedTab == 0)
        }
        TabPill(selected = selectedTab == 1, onClick = { onSelect(1) }) {
            CalendarIcon(active = selectedTab == 1)
        }
        TabPill(selected = selectedTab == 2, onClick = { onSelect(2) }) {
            FocusRingIcon(active = selectedTab == 2)
        }
    }
}

@Composable
private fun TabPill(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(74.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) PillSelected else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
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
                    label = { Text("任务名称") },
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
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = SubGray)
            }
        }
    )
}
