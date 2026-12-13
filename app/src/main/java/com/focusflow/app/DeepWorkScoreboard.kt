package com.focusflow.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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

data class DeepWorkLogEntry(
    val id: String,
    val title: String,
    val timeRange: String,
    val isFitness: Boolean = false,
    val isRest: Boolean = false
)

data class DeepWorkDayRecord(
    val dateKey: String, // yyyy-MM-dd
    val completedHours: Set<Int> = emptySet(), // 8..22 黑色专注格（计入专注得分）
    val fitnessHours: Set<Int> = emptySet(),   // 8..22 红色健身格（不计入专注度）
    val restHours: Set<Int> = emptySet(),      // 8..22 黄色兑换休息格（不计入专注度）
    val milestone: String = "",
    val completedEventIds: Set<String> = emptySet(),
    val completedLogs: List<DeepWorkLogEntry> = emptyList(),
    val hourLabels: Map<Int, String> = emptyMap()
) {
    // 严格只统计黑色专注格，红色健身格绝不计入专注度/得分
    val score: Int get() = completedHours.count { it in 8..22 }
    val fitnessCount: Int get() = completedLogs.count { it.isFitness }
}

object DeepWorkStore {
    private const val PREF_NAME = "focus_flow_deep_work"
    private const val KEY_DAYS = "days_json"
    private const val KEY_WEEK_GOAL = "week_goal"

    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val hmFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun isFitnessTitle(title: String): Boolean = title.contains("健身")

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
                val fitHrs = mutableSetOf<Int>()
                val fhArr = obj.optJSONArray("fitnessHours")
                if (fhArr != null) {
                    for (i in 0 until fhArr.length()) fitHrs.add(fhArr.optInt(i))
                }
                val restHrs = mutableSetOf<Int>()
                val rhArr = obj.optJSONArray("restHours")
                if (rhArr != null) {
                    for (i in 0 until rhArr.length()) restHrs.add(rhArr.optInt(i))
                }
                val evIds = mutableSetOf<String>()
                val eArr = obj.optJSONArray("events")
                if (eArr != null) {
                    for (i in 0 until eArr.length()) evIds.add(eArr.optString(i))
                }
                val logs = mutableListOf<DeepWorkLogEntry>()
                val lArr = obj.optJSONArray("logs")
                if (lArr != null) {
                    for (i in 0 until lArr.length()) {
                        val lo = lArr.optJSONObject(i) ?: continue
                        val id = lo.optString("id", "")
                        val title = lo.optString("title", "")
                        val range = lo.optString("range", "")
                        val isFit = lo.optBoolean("isFitness", isFitnessTitle(title))
                        val isRest = lo.optBoolean("isRest", false)
                        if (title.isNotBlank()) {
                            logs.add(DeepWorkLogEntry(id = id, title = title, timeRange = range, isFitness = isFit, isRest = isRest))
                        }
                    }
                }
                val labels = mutableMapOf<Int, String>()
                val lblObj = obj.optJSONObject("hourLabels")
                if (lblObj != null) {
                    val lk = lblObj.keys()
                    while (lk.hasNext()) {
                        val k = lk.next()
                        val hInt = k.toIntOrNull()
                        if (hInt != null) {
                            labels[hInt] = lblObj.optString(k, "")
                        }
                    }
                }
                result[dateKey] = DeepWorkDayRecord(
                    dateKey = dateKey,
                    completedHours = hrs - fitHrs - restHrs,
                    fitnessHours = fitHrs,
                    restHours = restHrs - fitHrs,
                    milestone = obj.optString("milestone", ""),
                    completedEventIds = evIds,
                    completedLogs = logs,
                    hourLabels = labels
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
            val fhArr = JSONArray()
            rec.fitnessHours.sorted().forEach { fhArr.put(it) }
            val rhArr = JSONArray()
            rec.restHours.sorted().forEach { rhArr.put(it) }
            val eArr = JSONArray()
            rec.completedEventIds.forEach { eArr.put(it) }
            val lArr = JSONArray()
            rec.completedLogs.forEach { entry ->
                val lo = JSONObject()
                lo.put("id", entry.id)
                lo.put("title", entry.title)
                lo.put("range", entry.timeRange)
                lo.put("isFitness", entry.isFitness)
                lo.put("isRest", entry.isRest)
                lArr.put(lo)
            }
            val lblObj = JSONObject()
            rec.hourLabels.forEach { (h, title) ->
                if (title.isNotBlank()) lblObj.put(h.toString(), title)
            }
            obj.put("hours", hArr)
            obj.put("fitnessHours", fhArr)
            obj.put("restHours", rhArr)
            obj.put("events", eArr)
            obj.put("logs", lArr)
            obj.put("hourLabels", lblObj)
            obj.put("milestone", rec.milestone)
            root.put(dateKey, obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DAYS, root.toString())
            .apply()
    }

    /**
     * 计算某个日程覆盖的 8:00-23:00 整点小时格（例如 20:00-21:00 -> [20]）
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

    private fun buildMilestoneFromLogs(logs: List<DeepWorkLogEntry>, fallbackMilestone: String): String {
        if (logs.isNotEmpty()) {
            return logs.map { it.title.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
        }
        return fallbackMilestone
    }

    /**
     * 在今日日程里勾选/取消某个日程完成状态：
     * - 自动把日程完整名字写入记分板今日记录与里程碑
     * - 若日程名称包含「健身」，对应方框涂成红色且绝不计入专注度/得分
     * - 普通日程对应方框涂成黑色并计入专注度/得分
     */
    fun toggleEventCompleted(
        records: Map<String, DeepWorkDayRecord>,
        ev: CalendarTask
    ): Pair<Map<String, DeepWorkDayRecord>, Boolean> {
        val dateKey = todayKey()
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val wasDone = ev.id in cur.completedEventIds
        val evHours = hoursForEvent(ev)
        val cleanTitle = ev.title.trim().ifBlank { "未命名日程" }
        val isFit = isFitnessTitle(cleanTitle)
        val timeRange = "${hmFmt.format(Date(ev.startMillis))}-${hmFmt.format(Date(ev.endMillis))}"

        val nextEvents = if (wasDone) cur.completedEventIds - ev.id else cur.completedEventIds + ev.id
        val nextFocusHours: Set<Int>
        val nextFitnessHours: Set<Int>
        val nextLogs: List<DeepWorkLogEntry>
        val nextLabels = cur.hourLabels.toMutableMap()

        if (wasDone) {
            nextFocusHours = if (isFit) cur.completedHours else cur.completedHours - evHours
            nextFitnessHours = if (isFit) cur.fitnessHours - evHours else cur.fitnessHours
            nextLogs = cur.completedLogs.filterNot { it.id == ev.id }
            evHours.forEach { h ->
                if (nextLabels[h] == cleanTitle) nextLabels.remove(h)
            }
        } else {
            if (isFit) {
                nextFitnessHours = cur.fitnessHours + evHours
                nextFocusHours = cur.completedHours - evHours // 健身格不计专注度
            } else {
                nextFocusHours = cur.completedHours + evHours
                nextFitnessHours = cur.fitnessHours - evHours
            }
            val newEntry = DeepWorkLogEntry(
                id = ev.id,
                title = cleanTitle,
                timeRange = timeRange,
                isFitness = isFit
            )
            nextLogs = cur.completedLogs.filterNot { it.id == ev.id } + newEntry
            evHours.forEach { h -> nextLabels[h] = cleanTitle }
        }

        val nextMilestone = if (nextLogs.isNotEmpty()) {
            buildMilestoneFromLogs(nextLogs, cur.milestone)
        } else if (wasDone) {
            // 取消勾选最后一条时，若旧里程碑仅包含该标题则清空
            val parts = cur.milestone.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != cleanTitle }
            parts.joinToString(" / ")
        } else {
            cur.milestone
        }

        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(
            completedHours = nextFocusHours,
            fitnessHours = nextFitnessHours,
            completedEventIds = nextEvents,
            completedLogs = nextLogs,
            hourLabels = nextLabels,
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
        val updated = records.toMutableMap()
        when {
            hour in cur.fitnessHours -> {
                // 点击已标红的健身格：取消标记
                updated[dateKey] = cur.copy(fitnessHours = cur.fitnessHours - hour)
            }
            hour in cur.restHours -> {
                // 点击已标黄的兑换休息格：取消标记
                updated[dateKey] = cur.copy(restHours = cur.restHours - hour)
            }
            hour in cur.completedHours -> {
                // 点击已涂黑的专注格：取消标记
                updated[dateKey] = cur.copy(completedHours = cur.completedHours - hour)
            }
            else -> {
                // 点击空白格：涂黑计入专注
                updated[dateKey] = cur.copy(completedHours = cur.completedHours + hour)
            }
        }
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

    /**
     * 倒计时结束弹窗点击「完成此任务」时调用：
     * 若匹配到今日日历日程则按该日程时间段写入；否则按当前小时写入，带「健身」自动标红不计专注度。
     */
    fun markTaskDoneFromBanner(
        records: Map<String, DeepWorkDayRecord>,
        taskId: String,
        taskTitle: String,
        matchedEvent: CalendarTask?
    ): Pair<Map<String, DeepWorkDayRecord>, Boolean> {
        if (matchedEvent != null) {
            val cur = records[todayKey()]
            if (cur != null && matchedEvent.id in cur.completedEventIds) {
                return records to true // 已经标记过，保持完成状态不撤销
            }
            return toggleEventCompleted(records, matchedEvent)
        }
        val dateKey = todayKey()
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val cleanTitle = taskTitle.trim().ifBlank { "专注任务" }
        val isFit = isFitnessTitle(cleanTitle)
        val cal = Calendar.getInstance()
        val curHour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(8, 22)
        val timeRange = hmFmt.format(cal.time)
        val entryId = taskId.ifBlank { "done_${System.currentTimeMillis()}" }

        val nextFocusHours = if (isFit) cur.completedHours - curHour else cur.completedHours + curHour
        val nextFitnessHours = if (isFit) cur.fitnessHours + curHour else cur.fitnessHours - curHour
        val nextEvents = cur.completedEventIds + entryId
        val nextLogs = cur.completedLogs.filterNot { it.id == entryId } + DeepWorkLogEntry(
            id = entryId,
            title = cleanTitle,
            timeRange = timeRange,
            isFitness = isFit
        )
        val nextLabels = cur.hourLabels.toMutableMap().apply { put(curHour, cleanTitle) }
        val nextMilestone = buildMilestoneFromLogs(nextLogs, cur.milestone)

        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(
            completedHours = nextFocusHours,
            fitnessHours = nextFitnessHours,
            completedEventIds = nextEvents,
            completedLogs = nextLogs,
            hourLabels = nextLabels,
            milestone = nextMilestone
        )
        return updated to true
    }

    /**
     * 兑换自由时长（10~60分钟）时，自动把对应时段涂成黄色写入记分板（不计入专注分/不加币）
     */
    fun recordRedeemedRest(
        records: Map<String, DeepWorkDayRecord>,
        recordId: String,
        title: String,
        durationMinutes: Int
    ): Map<String, DeepWorkDayRecord> {
        val dateKey = todayKey()
        val cur = records[dateKey] ?: DeepWorkDayRecord(dateKey)
        val nowMs = System.currentTimeMillis()
        val endMs = nowMs + durationMinutes.coerceAtLeast(1) * 60_000L
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        val startH = cal.get(Calendar.HOUR_OF_DAY)
        cal.timeInMillis = (endMs - 1000L).coerceAtLeast(nowMs)
        val endH = cal.get(Calendar.HOUR_OF_DAY)
        val spanHours = mutableSetOf<Int>()
        for (h in startH..endH) {
            if (h in 8..22) spanHours.add(h)
        }
        if (spanHours.isEmpty()) {
            spanHours.add(startH.coerceIn(8, 22))
        }
        // 不覆盖已获得的黑色专注格或红色健身格，只把空闲格标成黄色
        val newYellowHours = spanHours - cur.completedHours - cur.fitnessHours
        val cleanTitle = title.trim().ifBlank { "自由休息" }
        val timeRange = "${hmFmt.format(Date(nowMs))}-${hmFmt.format(Date(endMs))}"
        val entry = DeepWorkLogEntry(
            id = recordId,
            title = cleanTitle,
            timeRange = timeRange,
            isFitness = false,
            isRest = true
        )
        val nextLogs = cur.completedLogs.filterNot { it.id == recordId } + entry
        val nextLabels = cur.hourLabels.toMutableMap()
        newYellowHours.forEach { h -> nextLabels[h] = cleanTitle }
        val nextMilestone = buildMilestoneFromLogs(nextLogs, cur.milestone)

        val updated = records.toMutableMap()
        updated[dateKey] = cur.copy(
            restHours = cur.restHours + newYellowHours,
            completedLogs = nextLogs,
            hourLabels = nextLabels,
            milestone = nextMilestone
        )
        return updated
    }

    /**
     * 撤销自由时长兑换时，同步从记分板移除对应黄色休息记录
     */
    fun removeRedeemedRest(
        records: Map<String, DeepWorkDayRecord>,
        recordId: String
    ): Map<String, DeepWorkDayRecord> {
        val updated = records.toMutableMap()
        var changed = false
        records.forEach { (dateKey, cur) ->
            val target = cur.completedLogs.firstOrNull { it.id == recordId && it.isRest }
            if (target != null) {
                changed = true
                val nextLogs = cur.completedLogs.filterNot { it.id == recordId }
                val hoursToRemove = cur.hourLabels.filterValues { it == target.title }.keys
                val nextLabels = cur.hourLabels.toMutableMap()
                hoursToRemove.forEach { h -> nextLabels.remove(h) }
                val nextMilestone = if (nextLogs.isNotEmpty()) {
                    buildMilestoneFromLogs(nextLogs, cur.milestone)
                } else {
                    cur.milestone.split(" / ").map { it.trim() }
                        .filter { it.isNotEmpty() && it != target.title }
                        .joinToString(" / ")
                }
                updated[dateKey] = cur.copy(
                    restHours = cur.restHours - hoursToRemove,
                    completedLogs = nextLogs,
                    hourLabels = nextLabels,
                    milestone = nextMilestone
                )
            }
        }
        return if (changed) updated else records
    }
}

private val BoardBg = Color(0xFFFDFBF7)
private val BoardInk = Color(0xFF141414)
private val BoardSub = Color(0xFF5A5A60)
private val BoardBorder = Color(0xFFD6D2C9)
private val FitnessRed = Color(0xFFD93025)
private val FitnessRedSoft = Color(0xFFFDECEC)
private val RestYellow = Color(0xFFEAB308)
private val RestYellowSoft = Color(0xFFFEF9C3)
private val RestYellowText = Color(0xFFA16207)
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

    val todayKey = remember(records) { DeepWorkStore.todayKey() }
    var selectedDetailDateKey by remember(todayKey) { mutableStateOf(todayKey) }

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

    val weekTotalScore = weekDays.sumOf { (key, _) -> records[key]?.score ?: 0 }
    val allTimeHours = remember(records) { DeepWorkStore.totalAllTimeHours(records) }
    val streakDays = remember(records) { DeepWorkStore.currentStreakDays(records) }

    val detailRec = records[selectedDetailDateKey] ?: DeepWorkDayRecord(selectedDetailDateKey)
    val detailLabel = weekDays.firstOrNull { it.first == selectedDetailDateKey }?.second
        ?: if (selectedDetailDateKey == todayKey) "今日" else selectedDetailDateKey

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BoardBg)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .padding(bottom = bottomPad)
    ) {
        // 顶部标题栏 + 本周目标 + 周切换
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("深度工作周记分板", fontSize = 20.sp, fontWeight = FontWeight.Black, color = BoardInk)
                Text(
                    "累计专注 ${allTimeHours} 小时 · 连续 ${streakDays} 天 · 黑=专注 · 红=健身 · 黄=兑换休息",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BoardSub
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    Text("$weekGoal", fontSize = 14.sp, fontWeight = FontWeight.Black, color = FitnessRed)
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
                            .clickable {
                                weekOffset = 0
                                selectedDetailDateKey = todayKey
                            }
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

        Spacer(modifier = Modifier.height(8.dp))

        // 今日（或所选日期）干了什么一览条：一眼看到每次学的什么名字，健身标红、专注标黑
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .border(1.dp, BoardBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tagPrefix = if (selectedDetailDateKey == todayKey) "今日已完成" else "${detailLabel}已完成"
            Text(
                text = "$tagPrefix（专注${detailRec.score}h${if (detailRec.fitnessHours.isNotEmpty()) " · 健身${detailRec.fitnessHours.size}h" else ""}${if (detailRec.restHours.isNotEmpty()) " · 休息${detailRec.restHours.size}h" else ""}）：",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = BoardInk
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (detailRec.completedLogs.isNotEmpty()) {
                    detailRec.completedLogs.forEach { entry ->
                        val chipBg = when {
                            entry.isFitness -> FitnessRedSoft
                            entry.isRest -> RestYellowSoft
                            else -> Color(0xFFF1F1F5)
                        }
                        val chipBorder = when {
                            entry.isFitness -> FitnessRed
                            entry.isRest -> RestYellow
                            else -> Color(0xFFCCCCCC)
                        }
                        val dotColor = when {
                            entry.isFitness -> FitnessRed
                            entry.isRest -> RestYellow
                            else -> BoardInk
                        }
                        val textColor = when {
                            entry.isFitness -> FitnessRed
                            entry.isRest -> RestYellowText
                            else -> BoardInk
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = if (entry.timeRange.isNotBlank()) "${entry.timeRange} ${entry.title}" else entry.title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1
                            )
                        }
                    }
                } else if (detailRec.milestone.isNotBlank()) {
                    Text(
                        text = detailRec.milestone,
                        fontSize = 11.sp,
                        color = BoardInk,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = "勾选日程完成后，日程名字会自动出现在这里",
                        fontSize = 11.sp,
                        color = Color(0xFF9C9CA6)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 可横向 + 纵向滚动的记分板表格
        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()
        val dateW = 66.dp
        val cellW = 36.dp
        val milestoneW = 200.dp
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
            // 第一层分组表头
            Row(modifier = Modifier.height(30.dp)) {
                HeaderCell("日期", dateW, Color(0xFFF2F0EA))
                HeaderCell("上午 (8:00-12:00)", cellW * 4, MorningHeaderBg)
                HeaderCell("下午 (12:00-18:00)", cellW * 6, AfternoonHeaderBg)
                HeaderCell("晚上 (18:00-23:00)", cellW * 5, EveningHeaderBg)
                HeaderCell("今日完成了什么（自动记录）", milestoneW, Color(0xFFF2F0EA))
                HeaderCell("专注分", scoreW, Color(0xFFF2F0EA))
            }

            // 第二层小时表头：8-9 .. 22-23
            Row(modifier = Modifier.height(34.dp)) {
                HeaderCell("点日期看", dateW, Color(0xFFFAF8F3), fontSize = 9)
                for (h in 8..22) {
                    val bg = when {
                        h < 12 -> MorningHeaderBg.copy(alpha = 0.55f)
                        h < 18 -> AfternoonHeaderBg.copy(alpha = 0.55f)
                        else -> EveningHeaderBg.copy(alpha = 0.55f)
                    }
                    HeaderCell("$h\n${h + 1}", cellW, bg, fontSize = 9)
                }
                HeaderCell("点击可补充编辑", milestoneW, Color(0xFFFAF8F3), fontSize = 10)
                HeaderCell("黑格计", scoreW, Color(0xFFFAF8F3), fontSize = 9)
            }

            // 7 天数据行
            weekDays.forEach { (dateKey, dateLabel) ->
                val rec = records[dateKey] ?: DeepWorkDayRecord(dateKey)
                val isToday = dateKey == todayKey
                val isSelected = dateKey == selectedDetailDateKey
                val rowBg = when {
                    isSelected -> Color(0xFFFFF8E8)
                    isToday -> Color(0xFFFFFBF2)
                    else -> Color.White
                }

                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .background(rowBg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 日期列（点击切换上方「已完成明细条」查看当天干了什么）
                    Box(
                        modifier = Modifier
                            .width(dateW)
                            .fillMaxHeight()
                            .border(0.5.dp, BoardBorder)
                            .clickable { selectedDetailDateKey = dateKey },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isToday) "$dateLabel*" else dateLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isToday || isSelected) FontWeight.Black else FontWeight.Medium,
                            color = if (isToday) FitnessRed else BoardInk
                        )
                    }

                    // 15 个方框（8:00-23:00）：黑色=专注计分，红色=健身不计分，黄色=兑换休息不计分
                    for (h in 8..22) {
                        val isFocusFilled = h in rec.completedHours
                        val isFitnessFilled = h in rec.fitnessHours
                        val isRestFilled = h in rec.restHours
                        val fillColor = when {
                            isFitnessFilled -> FitnessRed
                            isFocusFilled -> Color(0xFF141414)
                            isRestFilled -> RestYellow
                            else -> Color.Transparent
                        }
                        val borderColor = when {
                            isFitnessFilled -> FitnessRed
                            isFocusFilled -> Color(0xFF141414)
                            isRestFilled -> RestYellow
                            else -> Color(0xFF8C8C92)
                        }
                        Box(
                            modifier = Modifier
                                .width(cellW)
                                .fillMaxHeight()
                                .border(0.5.dp, BoardBorder)
                                .clickable {
                                    selectedDetailDateKey = dateKey
                                    onToggleHour(dateKey, h)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(fillColor)
                                    .border(
                                        width = 1.5.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(4.dp)
                                    )
                            )
                        }
                    }

                    // 当日完成了什么 / 里程碑
                    val displaySummary = if (rec.milestone.isNotBlank()) {
                        rec.milestone
                    } else if (rec.completedLogs.isNotEmpty()) {
                        rec.completedLogs.joinToString(" / ") { it.title }
                    } else {
                        "—"
                    }
                    Box(
                        modifier = Modifier
                            .width(milestoneW)
                            .fillMaxHeight()
                            .border(0.5.dp, BoardBorder)
                            .clickable {
                                selectedDetailDateKey = dateKey
                                editingMilestoneDay = dateKey to rec.milestone
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = displaySummary,
                            fontSize = 11.sp,
                            color = if (displaySummary == "—") Color(0xFFB8B8BE) else BoardInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 当日专注得分（只算黑格，红格健身不算专注度）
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

    // 编辑当日完成内容 / 里程碑弹窗
    editingMilestoneDay?.let { (dateKey, initialText) ->
        var text by remember(dateKey) { mutableStateOf(initialText) }
        AlertDialog(
            onDismissRequest = { editingMilestoneDay = null },
            containerColor = Color.White,
            title = { Text("当日完成了什么 ($dateKey)", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("例如：学习第19章 / 健身房健身") },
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
