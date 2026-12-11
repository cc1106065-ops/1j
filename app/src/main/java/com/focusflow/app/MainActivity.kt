package com.focusflow.app

import android.Manifest
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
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

    private var calendarObserver: ContentObserver? = null
    private val calendarVersion = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        calendarObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                calendarVersion.intValue++
            }
        }
        try {
            contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                calendarObserver!!
            )
        } catch (_: Exception) {
        }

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
                FocusFlowApp(calendarRefreshTick = calendarVersion.intValue)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        calendarVersion.intValue++
    }

    override fun onDestroy() {
        calendarObserver?.let { contentResolver.unregisterContentObserver(it) }
        super.onDestroy()
    }
}

private fun CalendarTask.toQueuedTask(timeFmt: SimpleDateFormat): QueuedTask {
    val startStr = timeFmt.format(Date(startMillis))
    val endStr = timeFmt.format(Date(endMillis))
    val sec = ((endMillis - startMillis) / 1000L).toInt().coerceAtLeast(60)
    return QueuedTask(
        id = id,
        title = title,
        timeRange = "$startStr - $endStr",
        durationSeconds = sec,
        accentColor = color
    )
}

@Composable
fun FocusFlowApp(calendarRefreshTick: Int) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(2) }
    val timerState by TimerRepository.state.collectAsState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var hasCalendarPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var calendarEvents by remember { mutableStateOf<List<CalendarTask>>(emptyList()) }
    var todos by remember { mutableStateOf(TodoStore.load(context)) }
    var showNewTaskDialog by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCalendarPerm = grants[Manifest.permission.READ_CALENDAR] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        if (hasCalendarPerm) {
            calendarEvents = CalendarHelper.loadTodayEvents(context)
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
    }

    LaunchedEffect(hasCalendarPerm, calendarRefreshTick) {
        if (hasCalendarPerm) {
            calendarEvents = CalendarHelper.loadTodayEvents(context)
        }
    }

    val calendarQueue = remember(calendarEvents) {
        calendarEvents.map { it.toQueuedTask(timeFmt) }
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
                    FocusTimerService.startFocus(context, item.title, item.minutes * 60)
                    selectedTab = 2
                },
                onAddClick = { showNewTaskDialog = true }
            )
            1 -> CalendarScreen(
                hasPermission = hasCalendarPerm,
                events = calendarEvents,
                onRequestPermission = {
                    permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR))
                },
                onRefresh = {
                    if (hasCalendarPerm) calendarEvents = CalendarHelper.loadTodayEvents(context)
                },
                onStartEvent = { ev ->
                    val idx = calendarQueue.indexOfFirst { it.id == ev.id }.coerceAtLeast(0)
                    if (calendarQueue.isNotEmpty()) {
                        FocusTimerService.startQueue(context, calendarQueue, idx)
                    } else {
                        FocusTimerService.startFocus(
                            context,
                            ev.title,
                            ev.durationMinutes * 60,
                            "${timeFmt.format(Date(ev.startMillis))} - ${timeFmt.format(Date(ev.endMillis))}"
                        )
                    }
                    selectedTab = 2
                }
            )
            else -> FocusScreen(
                timerState = timerState,
                calendarQueue = calendarQueue,
                calendarEvents = calendarEvents,
                onNewTask = { showNewTaskDialog = true },
                onStartQueueAt = { queue, index ->
                    FocusTimerService.startQueue(context, queue, index)
                },
                onPauseResume = {
                    if (timerState.isRunning) {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_PAUSE)
                    } else {
                        FocusTimerService.sendAction(context, FocusTimerService.ACTION_RESUME)
                    }
                },
                onNextNow = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_NEXT)
                },
                onStop = {
                    FocusTimerService.sendAction(context, FocusTimerService.ACTION_STOP)
                },
                onToggleAutoAdvance = { enabled ->
                    TimerRepository.setAutoAdvance(enabled)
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
                    FocusTimerService.startFocus(context, title, minutes * 60)
                    selectedTab = 2
                }
            }
        )
    }
}

@Composable
fun FocusScreen(
    timerState: TimerState,
    calendarQueue: List<QueuedTask>,
    calendarEvents: List<CalendarTask>,
    onNewTask: () -> Unit,
    onStartQueueAt: (List<QueuedTask>, Int) -> Unit,
    onPauseResume: () -> Unit,
    onNextNow: () -> Unit,
    onStop: () -> Unit,
    onToggleAutoAdvance: (Boolean) -> Unit
) {
    val hasActive = timerState.totalSeconds > 0
    val displayQueue = remember(timerState.queue, calendarQueue, hasActive) {
        when {
            hasActive && timerState.queue.isNotEmpty() -> timerState.queue
            calendarQueue.isNotEmpty() -> calendarQueue
            else -> emptyList()
        }
    }

    if (displayQueue.isEmpty()) {
        EmptyFocusContent(onNewTask = onNewTask)
        return
    }

    val initialIdx = remember(displayQueue, calendarEvents, timerState.currentIndex, hasActive) {
        if (hasActive && timerState.currentIndex in displayQueue.indices) {
            timerState.currentIndex
        } else {
            val now = System.currentTimeMillis()
            val hit = calendarEvents.indexOfFirst { now in it.startMillis..it.endMillis }
            if (hit in displayQueue.indices) {
                hit
            } else {
                val upcoming = calendarEvents.indexOfFirst { it.startMillis > now }
                if (upcoming in displayQueue.indices) upcoming else 0
            }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = initialIdx.coerceIn(0, displayQueue.lastIndex),
        pageCount = { displayQueue.size }
    )
    val coroutineScope = rememberCoroutineScope()

    // 自动连播切到下一个任务时，页面自动滑到新任务
    LaunchedEffect(timerState.taskId, timerState.currentIndex, displayQueue.size) {
        if (hasActive && timerState.currentIndex in displayQueue.indices) {
            if (pagerState.currentPage != timerState.currentIndex) {
                pagerState.animateScrollToPage(timerState.currentIndex)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 94.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // 顶部状态条：如果正在后台跑别的任务而用户滑到了预览页，点此一键回去
        if (hasActive && pagerState.currentPage != timerState.currentIndex && timerState.currentIndex in displayQueue.indices) {
            val runSec = timerState.remainingSeconds
            val runStr = String.format(Locale.getDefault(), "%02d:%02d", runSec / 60, runSec % 60)
            Box(
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LavenderTrack)
                    .clickable {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(timerState.currentIndex)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "进行中：${timerState.taskTitle} ($runStr) · 点此返回",
                    fontSize = 13.sp,
                    color = LavenderProgress,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 左右滑动切换任务（支持提前滑到下一个任务做好准备）
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val task = displayQueue[page]
            val isThisActive = hasActive && timerState.taskId == task.id
            val animatedProgress by animateFloatAsState(
                targetValue = if (isThisActive) timerState.progress else 1f,
                label = "ringProgress_$page"
            )
            val displaySec = if (isThisActive) timerState.remainingSeconds else task.durationSeconds
            val timeString = String.format(Locale.getDefault(), "%02d:%02d", displaySec / 60, displaySec % 60)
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
                    text = if (isThisActive && timerState.isFinished) "${task.title} · 已完成" else task.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 明确显示几点到几点 + 时长 + 队列进度
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CardBg)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${task.timeRange} · ${mins}分钟 · ${page + 1}/${displayQueue.size}",
                        fontSize = 13.sp,
                        color = SubGray
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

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
                            text = if (page > timerState.currentIndex && hasActive) "已准备好" else "待开始",
                            fontSize = 14.sp,
                            color = SubGray,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                Text(
                    text = timeString,
                    fontSize = 62.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    color = InkBlack,
                    letterSpacing = 2.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                if (isThisActive) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!timerState.isFinished) {
                            Button(
                                onClick = onPauseResume,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 13.dp)
                            ) {
                                Text(if (timerState.isRunning) "暂停" else "继续", color = Color.White, fontSize = 15.sp)
                            }
                        }
                        if (page + 1 < displayQueue.size && !timerState.isFinished) {
                            OutlinedButton(
                                onClick = onNextNow,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp)
                            ) {
                                Text("下一个", color = InkBlack, fontSize = 15.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onStop,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp)
                        ) {
                            Text(if (timerState.isFinished) "完成" else "结束", color = InkBlack, fontSize = 15.sp)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onStartQueueAt(displayQueue, page) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = InkBlack),
                            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 13.dp)
                        ) {
                            Text(
                                if (hasActive) "提前开始此任务" else "开始专注",
                                color = Color.White,
                                fontSize = 15.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onNewTask,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp)
                        ) {
                            Text("新建任务", color = InkBlack, fontSize = 15.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 底部自动连播开关 + 下一个任务快速预览条
        val nextPreview = displayQueue.getOrNull(pagerState.currentPage + 1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (timerState.autoAdvance) LavenderTrack else CardBg)
                    .clickable { onToggleAutoAdvance(!timerState.autoAdvance) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (timerState.autoAdvance) "自动连播：开" else "自动连播：关",
                    fontSize = 12.sp,
                    color = if (timerState.autoAdvance) LavenderProgress else SubGray,
                    fontWeight = FontWeight.Medium
                )
            }

            if (nextPreview != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CardBg)
                        .clickable {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "下一个：${nextPreview.title} (${nextPreview.timeRange}) ›",
                        fontSize = 12.sp,
                        color = SubGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyFocusContent(onNewTask: () -> Unit) {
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
        Text("新建任务，开始专注", fontSize = 16.sp, color = SubGray)
        Spacer(modifier = Modifier.height(40.dp))
        Box(modifier = Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 36.dp.toPx()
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
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = "00:00",
            fontSize = 64.sp,
            fontFamily = FontFamily.Serif,
            color = InkBlack,
            letterSpacing = 2.sp
        )
        Spacer(modifier = Modifier.height(24.dp))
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
                Text(dateTitle, fontSize = 14.sp, color = SubGray)
            }
            if (hasPermission) {
                TextButton(onClick = onRefresh) {
                    Text("刷新同步", color = LavenderProgress, fontWeight = FontWeight.Medium)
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
                    Text("需要日历权限以自动读取谷歌/系统日程", color = InkBlack, fontSize = 15.sp)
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(CardBg)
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
                                .background(InkBlack)
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text("专注", color = Color.White, fontSize = 13.sp)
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
