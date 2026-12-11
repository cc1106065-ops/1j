package com.focusflow.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgWhite = Color(0xFFFFFFFF)
private val LavenderTrack = Color(0xFFF1EFFD)
private val LavenderProgress = Color(0xFF9B8AFB)
private val PeachCenter = Color(0xFFFDF1E2)
private val InkBlack = Color(0xFF141414)
private val SubGray = Color(0xFF5A5A60)
private val PillSelected = Color(0xFFEAEAEA)
private val CardBg = Color(0xFFF7F7FA)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val timerState by TimerRepository.state.collectAsState()
            LaunchedEffect(timerState.isRunning) {
                if (timerState.isRunning) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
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
    }

    override fun onResume() {
        super.onResume()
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
fun FocusFlowApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(2) }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        when (selectedTab) {
            0 -> TodoScreen(
                todos = todos,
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
                onNewTask = { showNewTaskDialog = true },
                onStartTaskEarly = { task ->
                    FocusTimerService.startManualFocus(
                        context = context,
                        title = task.title,
                        seconds = task.durationSeconds,
                        timeRange = task.timeRange,
                        taskId = task.id
                    )
                },
                onPauseResumeManual = {
                    if (timerState.isRunning) {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_PAUSE_MANUAL)
                    } else {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_RESUME_MANUAL)
                    }
                },
                onReturnAuto = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_RETURN_AUTO)
                }
            )
        }

        BottomCapsuleBar(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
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
    onNewTask: () -> Unit,
    onStartTaskEarly: (QueuedTask) -> Unit,
    onPauseResumeManual: () -> Unit,
    onReturnAuto: () -> Unit
) {
    // 如果是手动新建的临时任务且不在日历队列里，直接显示临时专注页
    if (timerState.isManualMode && timerState.currentIndex !in timerState.queue.indices) {
        ManualFocusContent(
            timerState = timerState,
            onPauseResume = onPauseResumeManual,
            onReturnAuto = onReturnAuto
        )
        return
    }

    val queue = timerState.queue
    if (queue.isEmpty() || (!timerState.isRunning && !timerState.isWaitingUpcoming && !timerState.isManualMode)) {
        EmptyFocusContent(
            hasQueue = queue.isNotEmpty(),
            onNewTask = onNewTask
        )
        return
    }

    val targetIndex = timerState.currentIndex.coerceIn(0, queue.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = targetIndex,
        pageCount = { queue.size }
    )
    val coroutineScope = rememberCoroutineScope()

    // 实时时间切到下一个任务时，自动平滑滑到当前正在执行的日程
    LaunchedEffect(timerState.taskId, targetIndex, queue.size) {
        if (targetIndex in queue.indices && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 94.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // 如果用户往右滑预览了后续日程，顶部提示当前正在执行的日程，点一下立刻滑回
        if (pagerState.currentPage != targetIndex && targetIndex in queue.indices) {
            val badgeText = if (timerState.isRunning) {
                "正在执行：${timerState.taskTitle} (${formatDurationSec(timerState.remainingSeconds)}) · 点此返回"
            } else {
                "即将开始：${timerState.taskTitle} (${formatDurationSec(timerState.secondsUntilUpcoming)}) · 点此返回"
            }
            Box(
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LavenderTrack)
                    .clickable {
                        coroutineScope.launch { pagerState.animateScrollToPage(targetIndex) }
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = badgeText,
                    fontSize = 13.sp,
                    color = LavenderProgress,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val task = queue[page]
            val isThisActive = timerState.isRunning && timerState.taskId == task.id
            val isThisWaiting = !timerState.isRunning && timerState.isWaitingUpcoming && timerState.taskId == task.id
            val animatedProgress by animateFloatAsState(
                targetValue = if (isThisActive) timerState.progress else 0f,
                label = "ring_$page"
            )
            val displaySec = when {
                isThisActive -> timerState.remainingSeconds
                isThisWaiting -> timerState.secondsUntilUpcoming
                else -> task.durationSeconds
            }
            val mins = (task.durationSeconds / 60).coerceAtLeast(1)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "专注",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkBlack
                )
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = task.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isThisActive) LavenderTrack else CardBg)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    val statusTag = when {
                        isThisActive && timerState.isManualMode -> "手动进行中"
                        isThisActive -> "实时执行中"
                        isThisWaiting -> "距开始倒计时"
                        page > targetIndex -> "已提前准备好"
                        else -> "已过时间"
                    }
                    Text(
                        text = "${task.timeRange} · ${mins}分钟 · $statusTag",
                        fontSize = 13.sp,
                        color = if (isThisActive) LavenderProgress else SubGray,
                        fontWeight = if (isThisActive) FontWeight.Medium else FontWeight.Normal
                    )
                }

                Spacer(modifier = Modifier.height(26.dp))

                Box(
                    modifier = Modifier.size(252.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 34.dp.toPx()
                        val diameter = size.minDimension - strokePx
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

                        drawArc(
                            color = LavenderTrack,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokePx)
                        )
                        if (isThisActive && animatedProgress > 0f) {
                            drawArc(
                                color = LavenderProgress,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                        drawCircle(
                            color = PeachCenter,
                            radius = (diameter - strokePx) / 2f
                        )
                    }
                    if (!isThisActive) {
                        Text(
                            text = if (isThisWaiting) "即将自动开始" else if (page > targetIndex) "已准备好" else "已结束",
                            fontSize = 14.sp,
                            color = SubGray,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = formatDurationSec(displaySec),
                    fontSize = 62.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    color = InkBlack,
                    letterSpacing = 2.sp
                )

                Spacer(modifier = Modifier.height(18.dp))

                if (isThisActive && timerState.isManualMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onPauseResumeManual,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text(if (timerState.isRunning) "暂停" else "继续", color = Color.White, fontSize = 15.sp)
                        }
                        OutlinedButton(
                            onClick = onReturnAuto,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text("恢复实时日历", color = InkBlack, fontSize = 15.sp)
                        }
                    }
                } else if (isThisActive) {
                    OutlinedButton(
                        onClick = onNewTask,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Text("新建临时任务", color = InkBlack, fontSize = 14.sp)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onStartTaskEarly(task) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text("提前开始", color = Color.White, fontSize = 15.sp)
                        }
                        OutlinedButton(
                            onClick = onNewTask,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Text("新建任务", color = InkBlack, fontSize = 15.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 底部预览下一个日程（可点、可左右滑）
        val nextPreview = queue.getOrNull(pagerState.currentPage + 1)
        if (nextPreview != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(CardBg)
                    .clickable {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "下一个已备好：${nextPreview.title} (${nextPreview.timeRange}) ›",
                    fontSize = 12.sp,
                    color = SubGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = "今日共 ${queue.size} 个日程 · 实时同步谷歌日历",
                fontSize = 12.sp,
                color = SubGray
            )
        }
    }
}

@Composable
private fun ManualFocusContent(
    timerState: TimerState,
    onPauseResume: () -> Unit,
    onReturnAuto: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = timerState.progress,
        label = "manualRing"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("专注", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = InkBlack)
        Spacer(modifier = Modifier.height(8.dp))
        Text(timerState.taskTitle, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(LavenderTrack)
                .padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text("${timerState.timeRange} · 临时任务", fontSize = 13.sp, color = LavenderProgress)
        }
        Spacer(modifier = Modifier.height(28.dp))
        Box(modifier = Modifier.size(252.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 34.dp.toPx()
                val diameter = size.minDimension - strokePx
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                drawArc(LavenderTrack, -90f, 360f, false, topLeft, Size(diameter, diameter), style = Stroke(strokePx))
                if (animatedProgress > 0f) {
                    drawArc(
                        LavenderProgress, -90f, 360f * animatedProgress, false,
                        topLeft, Size(diameter, diameter), style = Stroke(strokePx, cap = StrokeCap.Round)
                    )
                }
                drawCircle(PeachCenter, radius = (diameter - strokePx) / 2f)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = formatDurationSec(timerState.remainingSeconds),
            fontSize = 62.sp,
            fontFamily = FontFamily.Serif,
            color = InkBlack,
            letterSpacing = 2.sp
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onPauseResume,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 13.dp)
            ) {
                Text(if (timerState.isRunning) "暂停" else "继续", color = Color.White, fontSize = 15.sp)
            }
            OutlinedButton(
                onClick = onReturnAuto,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp)
            ) {
                Text("结束并返回日历", color = InkBlack, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun EmptyFocusContent(hasQueue: Boolean, onNewTask: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("专注", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = InkBlack)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (hasQueue) "今日日程已全部完成 · 实时监听新日程中" else "当前无日程 · 实时监听谷歌日历中",
            fontSize = 15.sp,
            color = SubGray
        )
        Spacer(modifier = Modifier.height(36.dp))
        Box(modifier = Modifier.size(252.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 34.dp.toPx()
                val diameter = size.minDimension - strokePx
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                drawArc(
                    color = LavenderTrack,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(diameter, diameter),
                    style = Stroke(width = strokePx)
                )
                drawCircle(color = PeachCenter, radius = (diameter - strokePx) / 2f)
            }
        }
        Spacer(modifier = Modifier.height(30.dp))
        Text(
            text = "00:00",
            fontSize = 62.sp,
            fontFamily = FontFamily.Serif,
            color = InkBlack,
            letterSpacing = 2.sp
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onNewTask,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 14.dp)
        ) {
            Text("新建任务", color = Color.White, fontSize = 16.sp)
        }
    }
}

@Composable
fun CalendarScreen(
    hasPermission: Boolean,
    events: List<CalendarTask>,
    activeTaskId: String,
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
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 96.dp)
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
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit,
    onStartFocus: (TodoItem) -> Unit,
    onAddClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 96.dp)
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
