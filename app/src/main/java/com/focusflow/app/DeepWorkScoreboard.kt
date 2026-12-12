package com.focusflow.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DeepWorkDayRecord(
    val dateKey: String, // yyyy-MM-dd
    val completedHours: Set<Int> = emptySet(), // 8..22 (representing 8-9 .. 22-23)
    val milestone: String = "",
    val completedEventIds: Set<String> = emptySet()
) {
    val score: Int get() = completedHours.count { it in 8..22 }
}

object DeepWorkStore {
    private const val PREF_NAME = "focus_flow_deep_work"
    private const val KEY_DAYS = "days_json"
    private const val KEY_WEEK_GOAL = "week_goal"

    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayKey(): String = keyFmt.format(Date())

    fun totalAllTimeHours(records: Map<String, DeepWorkDayRecord>): Int =
        records.values.sumOf { it.score }

    fun currentStreakDays(records: Map<String, DeepWorkDayRecord>): Int {
        val cal = Calendar.getInstance()
        var streak = 0
        val todayScore = records[dateKeyFor(cal)]?.score ?: 0
        if (todayScore <= 0) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (true) {
            val score = records[dateKeyFor(cal)]?.score ?: 0
            if (score > 0) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    fun dateKeyFor(cal: Calendar): String = keyFmt.format(cal.time)

    fun loadWeekGoal(context: Context): Int {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_WEEK_GOAL, 25)
            .coerceIn(1, 105)
    }

    fun saveWeekGoal(context: Context, goal: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_WEEK_GOAL, goal.coerceIn(1, 105))
            .apply()
    }

    fun loadAll(context: Context): Map<String, DeepWorkDayRecord> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DAYS, null) ?: return emptyMap()
        val result = mutableMapOf<String, DeepWorkDayRecord>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val dateKey = keys.next()
                val obj = root.optJSONObject(dateKey) ?: continue
                val hrs = mutableSetOf<Int>()
                val hArr = obj.optJSONArray("hours")
                if (hArr != null) {
                    for (i in 0 until hArr.length()) hrs.add(hArr.optInt(i))
                }
                val evIds = mutableSetOf<String>()
                val eArr = obj.optJSONArray("events")
                if (eArr != null) {
                    for (i in 0 until eArr.length()) evIds.add(eArr.optString(i))
                }
                result[dateKey] = DeepWorkDayRecord(
                    dateKey = dateKey,
                    completedHours = hrs,
                    milestone = obj.optString("milestone", ""),
                    completedEventIds = evIds
                )
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun saveAll(context: Context, records: Map<String, DeepWorkDayRecord>) {
        val root = JSONObject()
        records.forEach { (dateKey, rec) ->
            val obj = JSONObject()
            val hArr = JSONArray()
            rec.completedHours.sorted().forEach { hArr.put(it) }
            val eArr = JSONArray()
            rec.completedEventIds.forEach { eArr.put(it) }
            obj.put("hours", hArr)
            obj.put("events", eArr)
            obj.put("milestone", rec.milestone)
            root.put(dateKey, obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DAYS, root.toString())
            .apply()
    }

    /**
     * 计算某个日程覆盖的 8:00-23:00 整点小时格（例如 08:00-09:00 -> [8]，08:00-10:00 -> [8, 9]）
     */
    fun hoursForEvent(ev: CalendarTask): Set<Int> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ev.startMillis
        val startH = cal.get(Calendar.HOUR_OF_DAY)
        cal.timeInMillis = (ev.endMillis - 1000L).coerceAtLeast(ev.startMillis)
        val endH = cal.get(Calendar.HOUR_OF_DAY)
        val set = mutableSetOf<Int>()
        for (h in startH..endH) {
            if (h in 8..22) set.add(h)
        }
        if (set.isEmpty() && startH in 8..22) set.add(startH)
        return set
    }

    /**
     * 在今日日程里勾选/取消某个日程完成状态，自动涂黑/取消记分板对应小时方框并更新当日产出里程碑
     */
    fun toggleEventCompleted(
        records: Map<String, DeepWorkDayRecord>,
        ev: CalendarTask
    ): Pair<Map<String, DeepWorkDayRecord>, Boolean> {
        val dateKey = todayKey()
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val wasDone = ev.id in cur.completedEventIds
        val evHours = hoursForEvent(ev)

        val nextEvents = if (wasDone) cur.completedEventIds - ev.id else cur.completedEventIds + ev.id
        val nextHours = if (wasDone) cur.completedHours - evHours else cur.completedHours + evHours

        val nextMilestone = if (!wasDone) {
            val cleanTitle = ev.title.trim()
            if (cleanTitle.isEmpty()) {
                cur.milestone
            } else if (cur.milestone.isBlank()) {
                cleanTitle
            } else if (cur.milestone.contains(cleanTitle)) {
                cur.milestone
            } else {
                "${cur.milestone} / $cleanTitle"
            }
        } else {
            cur.milestone
        }

        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(
            completedHours = nextHours,
            completedEventIds = nextEvents,
            milestone = nextMilestone
        )
        return updated to !wasDone
    }

    fun toggleHourBox(
        records: Map<String, DeepWorkDayRecord>,
        dateKey: String,
        hour: Int
    ): Map<String, DeepWorkDayRecord> {
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val nextHours = if (hour in cur.completedHours) cur.completedHours - hour else cur.completedHours + hour
        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(completedHours = nextHours)
        return updated
    }

    fun updateMilestone(
        records: Map<String, DeepWorkDayRecord>,
        dateKey: String,
        milestone: String
    ): Map<String, DeepWorkDayRecord> {
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(milestone = milestone.trim())
        return updated
    }
}

private val BoardBg = Color(0xFFFDFBF7)
private val BoardInk = Color(0xFF141414)
private val BoardSub = Color(0xFF5A5A60)
private val BoardBorder = Color(0xFFD6D2C9)
private val MorningHeaderBg = Color(0xFFF9EEDB)
private val AfternoonHeaderBg = Color(0xFFE5F0EB)
private val EveningHeaderBg = Color(0xFFEAE8F6)

@Composable
fun DeepWorkScoreboardScreen(
    records: Map<String, DeepWorkDayRecord>,
    weekGoal: Int,
    bottomPad: Dp,
    onToggleHour: (String, Int) -> Unit,
    onUpdateMilestone: (String, String) -> Unit,
    onChangeWeekGoal: (Int) -> Unit
) {
    var weekOffset by remember { mutableIntStateOf(0) }
    var editingMilestoneDay by remember { mutableStateOf<Pair<String, String>?>(null) }

    val weekDays = remember(weekOffset) {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        cal.add(Calendar.WEEK_OF_YEAR, weekOffset)
        val displayFmt = SimpleDateFormat("M月d日", Locale.CHINA)
        List(7) { i ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, i)
            DeepWorkStore.dateKeyFor(c) to displayFmt.format(c.time)
        }
    }

    val todayKey = remember(records) { DeepWorkStore.todayKey() }
    val weekTotalScore = weekDays.sumOf { (key, _) -> records[key]?.score ?: 0 }
    val allTimeHours = remember(records) { DeepWorkStore.totalAllTimeHours(records) }
    val streakDays = remember(records) { DeepWorkStore.currentStreakDays(records) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BoardBg)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = bottomPad)
    ) {
        // 顶部标题栏 + 本周目标 + 周切换
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("深度工作周记分板", fontSize = 22.sp, fontWeight = FontWeight.Black, color = BoardInk)
                Text("累计专注 ${allTimeHours} 小时 · 连续打卡 ${streakDays} 天 · 勾选日程自动涂黑", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BoardSub)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 本周目标计数器
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFFF6E6))
                        .border(1.dp, Color(0xFFE4C592), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("本周进度 $weekTotalScore /", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BoardInk)
                    Text(
                        "-",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = BoardInk,
                        modifier = Modifier
                            .clickable { onChangeWeekGoal(weekGoal - 1) }
                            .padding(horizontal = 4.dp)
                    )
                    Text("$weekGoal", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color(0xFFC93B2B))
                    Text(
                        "+",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = BoardInk,
                        modifier = Modifier
                            .clickable { onChangeWeekGoal(weekGoal + 1) }
                            .padding(horizontal = 4.dp)
                    )
                }

                // 上一周 / 本周 / 下一周
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .border(1.dp, BoardBorder, RoundedCornerShape(50))
                        .clickable { weekOffset -= 1 }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("‹ 上周", fontSize = 11.sp, color = BoardInk)
                }
                if (weekOffset != 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(BoardInk)
                            .clickable { weekOffset = 0 }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("本周", fontSize = 11.sp, color = Color.White)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .border(1.dp, BoardBorder, RoundedCornerShape(50))
                        .clickable { weekOffset += 1 }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("下周 ›", fontSize = 11.sp, color = BoardInk)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 可横向 + 纵向滚动的记分板表格
        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()
        val dateW = 66.dp
        val cellW = 36.dp
        val milestoneW = 164.dp
        val scoreW = 48.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BoardBorder, RoundedCornerShape(14.dp))
                .background(Color.White)
                .horizontalScroll(hScroll)
                .verticalScroll(vScroll)
        ) {
            // 第一层分组表头：日期 | 上午(8-12) | 下午(12-18) | 晚上(18-23) | 当日关键产出 | 当日得分
            Row(modifier = Modifier.height(30.dp)) {
                HeaderCell("日期", dateW, Color(0xFFF2F0EA))
                HeaderCell("上午 (8:00-12:00)", cellW * 4, MorningHeaderBg)
                HeaderCell("下午 (12:00-18:00)", cellW * 6, AfternoonHeaderBg)
                HeaderCell("晚上 (18:00-23:00)", cellW * 5, EveningHeaderBg)
                HeaderCell("当日关键产出 / 里程碑", milestoneW, Color(0xFFF2F0EA))
                HeaderCell("得分", scoreW, Color(0xFFF2F0EA))
            }

            // 第二层小时表头：8-9 .. 22-23
            Row(modifier = Modifier.height(34.dp)) {
                HeaderCell("", dateW, Color(0xFFFAF8F3))
                for (h in 8..22) {
                    val bg = when {
                        h < 12 -> MorningHeaderBg.copy(alpha = 0.55f)
                        h < 18 -> AfternoonHeaderBg.copy(alpha = 0.55f)
                        else -> EveningHeaderBg.copy(alpha = 0.55f)
                    }
                    HeaderCell("$h\n${h + 1}", cellW, bg, fontSize = 9)
                }
                HeaderCell("点击可编辑", milestoneW, Color(0xFFFAF8F3), fontSize = 10)
                HeaderCell("总计", scoreW, Color(0xFFFAF8F3), fontSize = 10)
            }

            // 7 天数据行
            weekDays.forEach { (dateKey, dateLabel) ->
                val rec = records[dateKey] ?: DeepWorkDayRecord(dateKey)
                val isToday = dateKey == todayKey
                val rowBg = if (isToday) Color(0xFFFFFBF2) else Color.White

                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .background(rowBg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 日期列
                    Box(
                        modifier = Modifier
                            .width(dateW)
                            .fillMaxHeight()
                            .border(0.5.dp, BoardBorder),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isToday) "$dateLabel*" else dateLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isToday) FontWeight.Black else FontWeight.Medium,
                            color = if (isToday) Color(0xFFC93B2B) else BoardInk
                        )
                    }

                    // 15 个可涂黑方框（8:00-23:00）
                    for (h in 8..22) {
                        val filled = h in rec.completedHours
                        Box(
                            modifier = Modifier
                                .width(cellW)
                                .fillMaxHeight()
                                .border(0.5.dp, BoardBorder)
                                .clickable { onToggleHour(dateKey, h) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (filled) Color(0xFF141414) else Color.Transparent)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (filled) Color(0xFF141414) else Color(0xFF8C8C92),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                            )
                        }
                    }

                    // 当日关键产出 / 里程碑
                    Box(
                        modifier = Modifier
                            .width(milestoneW)
                            .fillMaxHeight()
                            .border(0.5.dp, BoardBorder)
                            .clickable { editingMilestoneDay = dateKey to rec.milestone }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = rec.milestone.ifBlank { "—" },
                            fontSize = 11.sp,
                            color = if (rec.milestone.isBlank()) Color(0xFFB8B8BE) else BoardInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 当日得分
                    Box(
                        modifier = Modifier
                            .width(scoreW)
                            .fillMaxHeight()
                            .border(0.5.dp, BoardBorder),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (rec.score > 0) "${rec.score}" else "0",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = if (rec.score > 0) Color(0xFF141414) else Color(0xFFB8B8BE)
                        )
                    }
                }
            }
        }
    }

    // 编辑当日关键产出弹窗
    editingMilestoneDay?.let { (dateKey, initialText) ->
        var text by remember(dateKey) { mutableStateOf(initialText) }
        AlertDialog(
            onDismissRequest = { editingMilestoneDay = null },
            containerColor = Color.White,
            title = { Text("当日关键产出 / 里程碑 ($dateKey)", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("例如：第15章《掌控习惯》") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateMilestone(dateKey, text)
                        editingMilestoneDay = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BoardInk)
                ) {
                    Text("保存", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMilestoneDay = null }) {
                    Text("取消", color = BoardSub)
                }
            }
        )
    }
}

@Composable
private fun HeaderCell(text: String, width: Dp, bg: Color, fontSize: Int = 11) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(bg)
            .border(0.5.dp, BoardBorder),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            color = BoardInk,
            textAlign = TextAlign.Center,
            lineHeight = (fontSize + 2).sp
        )
    }
}
