package com.focusflow.app

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class IdleMicroActionItem(
    val id: String,
    val title: String,
    val durationLabel: String,
    val accentColor: Color,
    val softBgColor: Color
)

val DefaultIdleMicroActions: List<IdleMicroActionItem> = listOf(
    IdleMicroActionItem(
        id = "drink_water",
        title = "喝一杯温水",
        durationLabel = "（2分钟）",
        accentColor = Color(0xFF0EA5E9),
        softBgColor = Color(0x1F0EA5E9)
    ),
    IdleMicroActionItem(
        id = "tidy_room",
        title = "收拾屋子",
        durationLabel = "（2分钟）",
        accentColor = Color(0xFFF59E0B),
        softBgColor = Color(0x1FF59E0B)
    ),
    IdleMicroActionItem(
        id = "stretch_neck",
        title = "拉伸颈椎与肩膀",
        durationLabel = "（3分钟）",
        accentColor = Color(0xFF8B5CF6),
        softBgColor = Color(0x1F8B5CF6)
    ),
    IdleMicroActionItem(
        id = "wash_hands",
        title = "洗手",
        durationLabel = "（2分钟）",
        accentColor = Color(0xFF14B8A6),
        softBgColor = Color(0x1F14B8A6)
    ),
    IdleMicroActionItem(
        id = "wash_face",
        title = "去洗把脸提神",
        durationLabel = "（3分钟）",
        accentColor = Color(0xFF10B981),
        softBgColor = Color(0x1F10B981)
    )
)

object IdleMicroActionStore {
    private const val PREF_NAME = "focus_flow_idle_actions"
    private const val KEY_DATA = "daily_counts_json"
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayKey(): String = dateFmt.format(Date())

    fun loadTodayCounts(context: Context): Map<String, Int> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DATA, null) ?: return emptyMap()
        val key = todayKey()
        return try {
            val root = JSONObject(raw)
            val dayObj = root.optJSONObject(key) ?: return emptyMap()
            val map = mutableMapOf<String, Int>()
            val it = dayObj.keys()
            while (it.hasNext()) {
                val id = it.next()
                val cnt = dayObj.optInt(id, 0)
                if (cnt > 0) map[id] = cnt
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveTodayCounts(context: Context, counts: Map<String, Int>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DATA, null)
        val root = try {
            if (raw != null) JSONObject(raw) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
        val dayObj = JSONObject()
        counts.forEach { (id, cnt) ->
            if (cnt > 0) dayObj.put(id, cnt)
        }
        root.put(todayKey(), dayObj)
        prefs.edit().putString(KEY_DATA, root.toString()).apply()
    }
}

@Composable
fun IdleMicroActionScreen(
    clockH: String,
    clockM: String,
    clockS: String,
    ambientMeta: AmbientClockMeta,
    weatherText: String,
    counts: Map<String, Int>,
    isLandscape: Boolean,
    bottomPadding: Dp,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onDecrement: (IdleMicroActionItem) -> Unit,
    onDismissToClock: () -> Unit
) {
    val totalChecks = counts.values.sum()
    val doneCategories = DefaultIdleMicroActions.count { (counts[it.id] ?: 0) > 0 }
    val categoryProgress = (doneCategories.toFloat() / DefaultIdleMicroActions.size.toFloat()).coerceIn(0f, 1f)

    val summaryText = remember(counts) {
        val parts = DefaultIdleMicroActions.mapNotNull { item ->
            val c = counts[item.id] ?: 0
            if (c > 0) "${item.title}×$c" else null
        }
        if (parts.isEmpty()) "空档时间动起来，点右侧圆点打卡记录" else "今日已打卡：${parts.joinToString(" · ")}"
    }

    val metaLine = buildString {
        append(ambientMeta.dateLine)
        append(" · ")
        append(ambientMeta.weekLunarLine)
        if (weatherText.isNotBlank()) {
            append(" · ")
            append(weatherText)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0E1118),
                        Color(0xFF141925),
                        Color(0xFF0F141E)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(
                start = if (isLandscape) 24.dp else 18.dp,
                end = if (isLandscape) 24.dp else 18.dp,
                top = if (isLandscape) 16.dp else 24.dp,
                bottom = bottomPadding + 14.dp
            )
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：大时间 + 今日成就能量卡 + 戳刘海切回提示
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = metaLine,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$clockH:$clockM",
                                color = Color(0xFFF8FAFC),
                                fontSize = 72.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-1).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = ":$clockS",
                                color = Color(0xFF38BDF8),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 12.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // 今日微行动能量统计卡片
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x1AFFFFFF))
                            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "今日微行动战绩",
                                color = Color(0xFFE2E8F0),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (totalChecks > 0) Color(0xFF10B981) else Color(0x33FFFFFF))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "已完成 $totalChecks 次",
                                    color = if (totalChecks > 0) Color(0xFF032318) else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        // 进度条
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x26FFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(categoryProgress)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF38BDF8), Color(0xFF10B981))
                                        )
                                    )
                            )
                        }

                        Text(
                            text = summaryText,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 15.sp
                        )
                    }

                    // 底部操作提示
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x22FFFFFF))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
                                .clickable(onClick = onDismissToClock)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "戳刘海/正面 · 切回纯时间页",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 右侧：悬浮精致 5 项微行动打卡卡片
                IdleActionCardPanel(
                    counts = counts,
                    totalChecks = totalChecks,
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight(),
                    onCheckIn = onCheckIn,
                    onDecrement = onDecrement
                )
            }
        } else {
            // 竖屏排布
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = metaLine,
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$clockH:$clockM",
                            color = Color(0xFFF8FAFC),
                            fontSize = 62.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = ":$clockS",
                            color = Color(0xFF38BDF8),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                    Text(
                        text = summaryText,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IdleActionCardPanel(
                    counts = counts,
                    totalChecks = totalChecks,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    onCheckIn = onCheckIn,
                    onDecrement = onDecrement
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x22FFFFFF))
                        .clickable(onClick = onDismissToClock)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text("戳刘海/正面 · 切回纯时间页", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun IdleActionCardPanel(
    counts: Map<String, Int>,
    totalChecks: Int,
    modifier: Modifier = Modifier,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onDecrement: (IdleMicroActionItem) -> Unit
) {
    Column(
        modifier = modifier
            .shadow(16.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x55000000))
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1A2030))
            .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "空档微行动 · 做完点右侧圆点",
                color = Color(0xFFF1F5F9),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (totalChecks > 0) "今日 +$totalChecks" else "0 / 5",
                color = if (totalChecks > 0) Color(0xFF34D399) else Color(0xFF64748B),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            DefaultIdleMicroActions.forEach { item ->
                val count = counts[item.id] ?: 0
                IdleActionRow(
                    item = item,
                    count = count,
                    onCheckIn = { onCheckIn(item) },
                    onDecrement = { onDecrement(item) }
                )
            }
        }
    }
}

@Composable
private fun IdleActionRow(
    item: IdleMicroActionItem,
    count: Int,
    onCheckIn: () -> Unit,
    onDecrement: () -> Unit
) {
    var justTapped by remember { mutableStateOf(false) }
    LaunchedEffect(justTapped) {
        if (justTapped) {
            delay(220L)
            justTapped = false
        }
    }
    val dotScale by animateFloatAsState(
        targetValue = if (justTapped) 1.22f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 450f),
        label = "dotScale"
    )
    val rowBg by animateColorAsState(
        targetValue = if (count > 0) Color(0xFF1E2D2B) else Color(0xFF232B3E),
        label = "rowBg"
    )
    val rowBorder by animateColorAsState(
        targetValue = if (count > 0) Color(0x5510B981) else Color(0x1FFFFFFF),
        label = "rowBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(15.dp))
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 左侧精致彩色能量竖条
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .background(if (count > 0) Color(0xFF10B981) else item.accentColor)
        )

        // 中间任务名 + 括号时长 + 今日完成次数徽章
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    color = Color(0xFFF8FAFC),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.durationLabel,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            if (count > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "今日已完成 $count 次",
                        color = Color(0xFF34D399),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "撤销",
                        color = Color(0xFF64748B),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onDecrement)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // 右侧大圆点打卡按钮（点一次 +1，高亮绿勾 + 弹性缩放反馈）
        Box(
            modifier = Modifier
                .size(32.dp)
                .scale(dotScale)
                .clip(CircleShape)
                .background(if (count > 0) Color(0xFF10B981) else item.softBgColor)
                .border(
                    width = 2.dp,
                    color = if (count > 0) Color(0xFF34D399) else item.accentColor,
                    shape = CircleShape
                )
                .clickable {
                    justTapped = true
                    onCheckIn()
                },
            contentAlignment = Alignment.Center
        ) {
            if (count > 0) {
                Text(
                    text = "✓",
                    color = Color(0xFF032318),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(item.accentColor)
                )
            }
        }
    }
}
