package com.focusflow.app

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class LossAversionConfig(
    val targets: Map<String, Int> = DefaultHabitTargets,
    val cooldownMinutes: Int = 10, // 防 23:55 狂点刷单冷却（分钟），0 = 关闭
    val dailyCapTenths: Int = 25,  // 单日微习惯最高扣币封顶（25 = 2.5 专注币），0 = 不封顶
    val focusBlockPenaltyEnabled: Boolean = true, // 今日日程专注块失约扣 1.0 币
    val exemptDates: Set<String> = emptySet(),    // 已使用请假免罚券的日期 yyyy-MM-dd
    val exemptEventIds: Set<String> = emptySet()  // 手动豁免/标记已完成的日程 ID
)

val DefaultHabitTargets: Map<String, Int> = mapOf(
    "drink_water" to 5,
    "wash_hands" to 10,
    "wash_face" to 3,
    "stretch_neck" to 3,
    "tidy_room" to 3
)

object LossAversionStore {
    private const val PREF_NAME = "focus_flow_loss_aversion_v1"
    private const val KEY_TARGETS = "habit_targets_json"
    private const val KEY_COOLDOWN_MIN = "cooldown_minutes"
    private const val KEY_DAILY_CAP_TENTHS = "daily_cap_tenths"
    private const val KEY_FOCUS_BLOCK_PENALTY = "focus_block_penalty_enabled"
    private const val KEY_EXEMPT_DATES = "exempt_dates_json"
    private const val KEY_EXEMPT_EVENT_IDS = "exempt_event_ids_json"
    private const val KEY_LAST_CHECK_MS = "last_check_ms_json"
    private const val KEY_INSTALLED_DATE = "installed_date_key"
    private const val KEY_INSTALLED_AT_MS = "installed_at_ms"
    private const val KEY_SETTLED_MICRO_DATES = "settled_micro_dates_json"
    private const val KEY_SETTLED_EVENT_KEYS = "settled_event_keys_json"
    private const val KEY_REFUND_45M_DONE = "refund_le_45m_penalties_v1_done"

    const val MICRO_PENALTY_TENTHS_PER_MISS = 5   // 每次未达标扣 0.5 专注币
    const val FOCUS_BLOCK_PENALTY_TENTHS = 5      // 专注块失约扣 0.5 专注币
    const val MIN_FOCUS_BLOCK_MINUTES = 45        // 仅严格超过 45 分钟（>45分钟）的任务才参与失约扣币，<=45分钟一律不扣

    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val hmFmt = SimpleDateFormat("HH:mm", Locale.US)

    private val nonFocusKeywords = listOf(
        "准备", "预备", "休息", "洗漱", "补剂", "吃药", "午休", "睡觉", "起床",
        "吃饭", "早餐", "午餐", "晚餐", "外卖", "摸鱼", "自由", "放松", "拿快递",
        "刷手机", "外出", "收拾", "买书", "看书架", "逛街", "聚餐", "通勤", "打车",
        "坐车", "洗澡", "闲鱼", "娱乐", "追剧", "游戏", "刷油管", "发呆", "喝水",
        "健身", "运动", "跑步", "拉伸", "散步", "买菜"
    )

    fun todayKey(nowMs: Long = System.currentTimeMillis()): String = dayFmt.format(Date(nowMs))

    fun weekKey(dateKey: String): String {
        return try {
            val d = dayFmt.parse(dateKey) ?: Date()
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                time = d
            }
            val yr = cal.get(Calendar.YEAR)
            val wk = cal.get(Calendar.WEEK_OF_YEAR)
            String.format(Locale.US, "%04d-W%02d", yr, wk)
        } catch (_: Exception) {
            dateKey.take(7)
        }
    }

    /** 首次初始化保护线：绝不追扣升级前的历史日程或历史未打卡日期 */
    fun ensureInitialized(context: Context): Pair<String, Long> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        var dKey = prefs.getString(KEY_INSTALLED_DATE, null)
        var atMs = prefs.getLong(KEY_INSTALLED_AT_MS, 0L)
        if (dKey.isNullOrBlank() || atMs <= 0L) {
            val now = System.currentTimeMillis()
            dKey = todayKey(now)
            atMs = now
            prefs.edit()
                .putString(KEY_INSTALLED_DATE, dKey)
                .putLong(KEY_INSTALLED_AT_MS, atMs)
                .apply()
        }
        return dKey to atMs
    }

    fun loadConfig(context: Context): LossAversionConfig {
        ensureInitialized(context)
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val targets = DefaultHabitTargets.toMutableMap()
        val rawTargets = prefs.getString(KEY_TARGETS, null)
        if (!rawTargets.isNullOrBlank()) {
            try {
                val obj = JSONObject(rawTargets)
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    targets[k] = obj.optInt(k, targets[k] ?: 0).coerceIn(0, 30)
                }
            } catch (_: Exception) {
            }
        }
        return LossAversionConfig(
            targets = targets,
            cooldownMinutes = prefs.getInt(KEY_COOLDOWN_MIN, 10).coerceIn(0, 60),
            dailyCapTenths = prefs.getInt(KEY_DAILY_CAP_TENTHS, 25).coerceIn(0, 100),
            focusBlockPenaltyEnabled = prefs.getBoolean(KEY_FOCUS_BLOCK_PENALTY, true),
            exemptDates = readStringSetJson(prefs.getString(KEY_EXEMPT_DATES, null)),
            exemptEventIds = readStringSetJson(prefs.getString(KEY_EXEMPT_EVENT_IDS, null))
        )
    }

    fun saveConfig(context: Context, cfg: LossAversionConfig) {
        val tObj = JSONObject()
        cfg.targets.forEach { (k, v) -> tObj.put(k, v.coerceIn(0, 30)) }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TARGETS, tObj.toString())
            .putInt(KEY_COOLDOWN_MIN, cfg.cooldownMinutes.coerceIn(0, 60))
            .putInt(KEY_DAILY_CAP_TENTHS, cfg.dailyCapTenths.coerceIn(0, 100))
            .putBoolean(KEY_FOCUS_BLOCK_PENALTY, cfg.focusBlockPenaltyEnabled)
            .putString(KEY_EXEMPT_DATES, writeStringSetJson(cfg.exemptDates))
            .putString(KEY_EXEMPT_EVENT_IDS, writeStringSetJson(cfg.exemptEventIds))
            .apply()
    }

    fun exportConfigJson(context: Context): JSONObject {
        val cfg = loadConfig(context)
        val root = JSONObject()
        val tObj = JSONObject()
        cfg.targets.forEach { (k, v) -> tObj.put(k, v) }
        root.put("targets", tObj)
        root.put("cooldownMinutes", cfg.cooldownMinutes)
        root.put("dailyCapTenths", cfg.dailyCapTenths)
        root.put("focusBlockPenaltyEnabled", cfg.focusBlockPenaltyEnabled)
        root.put("exemptDates", JSONArray(cfg.exemptDates.toList()))
        root.put("exemptEventIds", JSONArray(cfg.exemptEventIds.toList()))
        return root
    }

    fun importMergedConfigJson(context: Context, remote: JSONObject): Boolean {
        val local = loadConfig(context)
        val mergedTargets = local.targets.toMutableMap()
        remote.optJSONObject("targets")?.let { obj ->
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                mergedTargets[k] = obj.optInt(k, mergedTargets[k] ?: 0).coerceIn(0, 30)
            }
        }
        val mergedExemptDates = local.exemptDates.toMutableSet()
        remote.optJSONArray("exemptDates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) mergedExemptDates.add(s)
            }
        }
        val mergedExemptEvents = local.exemptEventIds.toMutableSet()
        remote.optJSONArray("exemptEventIds")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) mergedExemptEvents.add(s)
            }
        }
        val merged = LossAversionConfig(
            targets = mergedTargets,
            cooldownMinutes = remote.optInt("cooldownMinutes", local.cooldownMinutes).coerceIn(0, 60),
            dailyCapTenths = remote.optInt("dailyCapTenths", local.dailyCapTenths).coerceIn(0, 100),
            focusBlockPenaltyEnabled = remote.optBoolean("focusBlockPenaltyEnabled", local.focusBlockPenaltyEnabled),
            exemptDates = mergedExemptDates,
            exemptEventIds = mergedExemptEvents
        )
        if (merged != local) {
            saveConfig(context, merged)
            return true
        }
        return false
    }

    /** 本周剩余免罚券张数（每周 1 张） */
    fun remainingLeaveTicketsThisWeek(cfg: LossAversionConfig, today: String = todayKey()): Int {
        val curWk = weekKey(today)
        val usedThisWeek = cfg.exemptDates.count { weekKey(it) == curWk }
        return (1 - usedThisWeek).coerceAtLeast(0)
    }

    fun isTodayExempt(cfg: LossAversionConfig, today: String = todayKey()): Boolean {
        return cfg.exemptDates.contains(today)
    }

    fun loadLastCheckMs(context: Context): Map<String, Long> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CHECK_MS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                map[k] = obj.optLong(k, 0L)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun recordCheckTimestamp(context: Context, actionId: String, nowMs: Long = System.currentTimeMillis()) {
        val map = loadLastCheckMs(context).toMutableMap()
        map[actionId] = nowMs
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CHECK_MS, obj.toString())
            .apply()
    }

    /** 撤销打卡时同步清除该动作的防刷冷却时间戳，避免误点撤销后被锁 10 分钟 */
    fun clearCheckTimestamp(context: Context, actionId: String) {
        val map = loadLastCheckMs(context).toMutableMap()
        if (map.remove(actionId) != null) {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_CHECK_MS, obj.toString())
                .apply()
        }
    }

    /** 检查是否处于防狂点冷却中，返回剩余秒数（0 表示可正常打卡） */
    fun cooldownRemainingSec(
        context: Context,
        actionId: String,
        cooldownMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (cooldownMinutes <= 0) return 0
        val last = loadLastCheckMs(context)[actionId] ?: return 0
        val diffMs = nowMs - last
        val needMs = cooldownMinutes * 60_000L
        if (diffMs < 0L || diffMs >= needMs) return 0
        return ((needMs - diffMs + 999L) / 1000L).toInt()
    }

    /** 计算今日微习惯实时待扣总额（tenths，已应用封顶与免罚日） */
    fun calcPendingMicroPenaltyTenths(
        counts: Map<String, Int>,
        cfg: LossAversionConfig,
        today: String = todayKey()
    ): Pair<Int, Int> {
        // returns (rawMissCount, cappedPenaltyTenths)
        var missCount = 0
        DefaultIdleMicroActions.forEach { item ->
            val target = cfg.targets[item.id] ?: 0
            if (target > 0) {
                val done = counts[item.id] ?: 0
                if (done < target) missCount += (target - done)
            }
        }
        if (isTodayExempt(cfg, today)) return missCount to 0
        val rawTenths = missCount * MICRO_PENALTY_TENTHS_PER_MISS
        val capped = if (cfg.dailyCapTenths > 0) rawTenths.coerceAtMost(cfg.dailyCapTenths) else rawTenths
        return missCount to capped
    }

    /** 智能识别日程是否为「专注块」（过滤掉 10 分钟“准备”、休息、洗漱等非专注日程） */
    fun isFocusBlockEvent(ev: CalendarTask): Boolean {
        if (ev.durationMinutes <= MIN_FOCUS_BLOCK_MINUTES) return false
        val t = ev.title.trim()
        if (t.isBlank()) return false
        if (nonFocusKeywords.any { kw -> t.contains(kw, ignoreCase = true) }) return false
        return true
    }

    /** 判断某条今日专注块日程是否已完成（完成倒计时 OR 记分牌该时段已有黑色专注块 OR 已手动豁免） */
    fun isFocusBlockSatisfied(
        ev: CalendarTask,
        todayRecord: DeepWorkDayRecord?,
        cfg: LossAversionConfig
    ): Boolean {
        if (cfg.exemptEventIds.contains(ev.id)) return true
        if (todayRecord != null) {
            if (todayRecord.completedEventIds.contains(ev.id)) return true
            val calStart = Calendar.getInstance().apply { timeInMillis = ev.startMillis }
            val calEnd = Calendar.getInstance().apply { timeInMillis = (ev.endMillis - 1L).coerceAtLeast(ev.startMillis) }
            val hStart = calStart.get(Calendar.HOUR_OF_DAY)
            val hEnd = calEnd.get(Calendar.HOUR_OF_DAY)
            for (h in hStart..hEnd) {
                if (todayRecord.completedHours.contains(h)) return true
            }
        }
        return false
    }

    /** 跨天自动结算昨日及启用后的未达标微习惯扣币（幂等去重，绝不重复扣或追扣升级前老日子） */
    fun settlePastMicroHabitsIfNeeded(
        context: Context,
        currentRecords: List<RewardRedemptionRecord>,
        nowMs: Long = System.currentTimeMillis()
    ): List<RewardRedemptionRecord> {
        val (installedDate, _) = ensureInitialized(context)
        val today = todayKey(nowMs)
        if (today <= installedDate) return emptyList()

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val settled = readStringSetJson(prefs.getString(KEY_SETTLED_MICRO_DATES, null)).toMutableSet()
        val existingIds = currentRecords.map { it.id }.toSet()
        val cfg = loadConfig(context)
        val allMicroJson = IdleMicroActionStore.exportAllJson(context)

        val newPenalties = mutableListOf<RewardRedemptionRecord>()
        val cal = Calendar.getInstance().apply {
            time = dayFmt.parse(installedDate) ?: Date(nowMs)
        }
        var guard = 0
        while (guard < 31) {
            guard++
            val dk = dayFmt.format(cal.time)
            if (dk >= today) break
            if (!settled.contains(dk)) {
                val recId = "penalty_micro_$dk"
                if (!existingIds.contains(recId) && !cfg.exemptDates.contains(dk)) {
                    val dayObj = allMicroJson.optJSONObject(dk)
                    val dayCounts = mutableMapOf<String, Int>()
                    if (dayObj != null) {
                        val it = dayObj.keys()
                        while (it.hasNext()) {
                            val id = it.next()
                            dayCounts[id] = dayObj.optInt(id, 0)
                        }
                    }
                    val (missCount, penaltyTenths) = calcPendingMicroPenaltyTenths(dayCounts, cfg, dk)
                    if (penaltyTenths > 0) {
                        newPenalties.add(
                            RewardRedemptionRecord(
                                id = recId,
                                itemId = "penalty_micro",
                                title = "微习惯未达标扣币 ($dk · 差${missCount}次)",
                                cost = penaltyTenths / 10,
                                costTenths = penaltyTenths,
                                dateKey = dk,
                                timeStr = "23:59",
                                timestampMs = nowMs
                            )
                        )
                    }
                }
                settled.add(dk)
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (settled.isNotEmpty()) {
            prefs.edit().putString(KEY_SETTLED_MICRO_DATES, writeStringSetJson(settled)).apply()
        }
        return newPenalties
    }

    /** 实时检测今日已结束但未完成的「专注块」日程，失约自动扣 1.0 专注币（给 5 分钟缓冲，绝不误扣历史） */
    fun checkAndSettleMissedFocusBlocks(
        context: Context,
        todayEvents: List<CalendarTask>,
        todayRecord: DeepWorkDayRecord?,
        currentRecords: List<RewardRedemptionRecord>,
        nowMs: Long = System.currentTimeMillis()
    ): List<RewardRedemptionRecord> {
        val (_, installedAtMs) = ensureInitialized(context)
        val cfg = loadConfig(context)
        val today = todayKey(nowMs)
        if (!cfg.focusBlockPenaltyEnabled || isTodayExempt(cfg, today)) return emptyList()

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val settledKeys = readStringSetJson(prefs.getString(KEY_SETTLED_EVENT_KEYS, null)).toMutableSet()
        val existingIds = currentRecords.map { it.id }.toSet()
        val newPenalties = mutableListOf<RewardRedemptionRecord>()
        val graceMs = 5 * 60_000L

        todayEvents.forEach { ev ->
            if (!isFocusBlockEvent(ev)) return@forEach
            if (ev.endMillis < installedAtMs) return@forEach // 不追扣升级前已结束的旧日程
            if (nowMs < ev.endMillis + graceMs) return@forEach // 未结束或仍在 5 分钟缓冲内
            val evKey = "${today}_${ev.id}"
            val recId = "penalty_focus_$evKey"
            if (settledKeys.contains(evKey) || existingIds.contains(recId)) return@forEach
            if (isFocusBlockSatisfied(ev, todayRecord, cfg)) {
                settledKeys.add(evKey)
                return@forEach
            }
            newPenalties.add(
                RewardRedemptionRecord(
                    id = recId,
                    itemId = "penalty_focus_block",
                    title = "专注块失约扣币 · ${ev.title.take(14)}",
                    cost = 0,
                    costTenths = FOCUS_BLOCK_PENALTY_TENTHS,
                    dateKey = today,
                    timeStr = hmFmt.format(Date(ev.endMillis)),
                    timestampMs = nowMs
                )
            )
            settledKeys.add(evKey)
        }
        if (settledKeys.isNotEmpty()) {
            prefs.edit().putString(KEY_SETTLED_EVENT_KEYS, writeStringSetJson(settledKeys)).apply()
        }
        return newPenalties
    }

    /**
     * 一次性自动退回历史中「未超过 45 分钟（<=45分钟）」日程产生的专注块失约扣币，把之前扣的分全加回来。
     * 返回 Triple(更新后的记录列表, 退回笔数, 退回总 tenths)；若无需退回返回 null。
     */
    fun refundShortFocusBlockPenaltiesOnce(
        context: Context,
        todayEvents: List<CalendarTask>,
        currentRecords: List<RewardRedemptionRecord>
    ): Triple<List<RewardRedemptionRecord>, Int, Int>? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_REFUND_45M_DONE, false)) return null

        val focusPenalties = currentRecords.filter { it.itemId == "penalty_focus_block" }
        if (focusPenalties.isEmpty()) {
            prefs.edit().putBoolean(KEY_REFUND_45M_DONE, true).apply()
            return null
        }

        // 收集今日 + 近 30 天日历事件时长，精准核对每条历史扣分对应的任务时长
        val durationById = mutableMapOf<String, Int>()
        val durationByDateTitle = mutableMapOf<String, Int>()
        todayEvents.forEach { ev ->
            durationById[ev.id] = ev.durationMinutes
            val dk = dayFmt.format(Date(ev.startMillis))
            durationByDateTitle["${dk}_${ev.title.take(14)}"] = ev.durationMinutes
        }

        try {
            val nowMs = System.currentTimeMillis()
            val startMs = nowMs - 30L * 24L * 3600L * 1000L
            val endMs = nowMs + 24L * 3600L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, startMs)
            ContentUris.appendId(builder, endMs)
            val proj = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END
            )
            context.contentResolver.query(builder.build(), proj, null, null, null)?.use { c ->
                val iId = c.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val iTitle = c.getColumnIndex(CalendarContract.Instances.TITLE)
                val iBegin = c.getColumnIndex(CalendarContract.Instances.BEGIN)
                val iEnd = c.getColumnIndex(CalendarContract.Instances.END)
                while (c.moveToNext()) {
                    val b = if (iBegin >= 0) c.getLong(iBegin) else 0L
                    val e = if (iEnd >= 0) c.getLong(iEnd) else 0L
                    if (b <= 0L || e <= b) continue
                    val durMin = ((e - b) / 60_000L).toInt().coerceAtLeast(1)
                    val evId = if (iId >= 0) c.getLong(iId).toString() else ""
                    val title = if (iTitle >= 0) c.getString(iTitle)?.trim().orEmpty() else ""
                    if (evId.isNotBlank()) durationById[evId] = durMin
                    if (title.isNotBlank()) {
                        val dk = dayFmt.format(Date(b))
                        durationByDateTitle["${dk}_${title.take(14)}"] = durMin
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 若日历尚未加载完成（两条来源都为空），先不置完成标记，等下一次 tick 再核对
        if (durationById.isEmpty() && durationByDateTitle.isEmpty()) return null

        val refundedIds = mutableSetOf<String>()
        var refundedTenths = 0
        focusPenalties.forEach { rec ->
            val prefix = "penalty_focus_${rec.dateKey}_"
            val evId = if (rec.id.startsWith(prefix)) rec.id.removePrefix(prefix) else ""
            val titlePart = rec.title.substringAfter("· ", "").trim()
            val durMin = durationById[evId] ?: durationByDateTitle["${rec.dateKey}_$titlePart"]
            if (durMin != null && durMin <= MIN_FOCUS_BLOCK_MINUTES) {
                refundedIds.add(rec.id)
                refundedTenths += rec.costTenths
            }
        }

        prefs.edit().putBoolean(KEY_REFUND_45M_DONE, true).apply()
        if (refundedIds.isEmpty()) return null

        val updated = currentRecords.filterNot { it.id in refundedIds }
        return Triple(updated, refundedIds.size, refundedTenths)
    }

    private fun readStringSetJson(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) set.add(s)
            }
            set
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun writeStringSetJson(set: Set<String>): String {
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        return arr.toString()
    }
}

/**
 * 严格红 → 橙红 → 琥珀黄 → 黄绿 → 翠绿 连续渐变色阶（不插蓝色）
 * - target == 0：中性石板灰
 * - done >= target：达标翠绿
 * - done < target：按 done/target 线性插值，越接近达标越绿
 */
fun habitProgressColor(done: Int, target: Int): Color {
    if (target <= 0) return Color(0xFF475569)
    if (done >= target) return Color(0xFF16A34A)
    val p = (done.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val red = Color(0xFFDC2626)
    val orange = Color(0xFFEA580C)
    val amber = Color(0xFFD97706)
    val lime = Color(0xFF65A30D)
    return when {
        p < 0.35f -> lerp(red, orange, p / 0.35f)
        p < 0.70f -> lerp(orange, amber, (p - 0.35f) / 0.35f)
        else -> lerp(amber, lime, (p - 0.70f) / 0.30f)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HabitLossAversionScreen(
    counts: Map<String, Int>,
    config: LossAversionConfig,
    availableTenths: Int,
    todayEvents: List<CalendarTask>,
    todayRecord: DeepWorkDayRecord?,
    nowMs: Long,
    bottomPad: Dp,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onDecrement: (IdleMicroActionItem) -> Unit,
    onUpdateConfig: (LossAversionConfig) -> Unit,
    onGoRewards: () -> Unit
) {
    val context = LocalContext.current
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    val today = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(config, today)
    val remainLeaveTickets = LossAversionStore.remainingLeaveTicketsThisWeek(config, today)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, config, today)

    val totalTarget = DefaultIdleMicroActions.sumOf { config.targets[it.id] ?: 0 }
    val totalDoneCapped = DefaultIdleMicroActions.sumOf { item ->
        val t = config.targets[item.id] ?: 0
        if (t > 0) (counts[item.id] ?: 0).coerceAtMost(t) else 0
    }

    var editingTargetItem by remember { mutableStateOf<IdleMicroActionItem?>(null) }

    val focusBlocks = remember(todayEvents) { todayEvents.filter { LossAversionStore.isFocusBlockEvent(it) } }
    val nonFocusEvents = remember(todayEvents) { todayEvents.filterNot { LossAversionStore.isFocusBlockEvent(it) } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0F172A), Color(0xFF111827), Color(0xFF090D16))
                )
            )
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (isLandscape) 22.dp else 16.dp,
                end = if (isLandscape) 22.dp else 16.dp,
                top = if (isLandscape) 12.dp else 18.dp,
                bottom = bottomPad + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 顶部标题栏
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "喝水与微习惯 · 损失厌恶台",
                            fontSize = if (isLandscape) 20.sp else 21.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFF8FAFC)
                        )
                        Text(
                            text = "单击 +0.1 币并消减红字 · 长按卡片设每日保底次数",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF1E293B))
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(50))
                                .clickable(onClick = onGoRewards)
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "余额 ${formatTenths(availableTenths)} 币",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )
                        }
                    }
                }
            }

            // 2. 实时待扣红字总览卡 + 请假免罚券 + 冷却/封顶控制
            item {
                val allSafe = pendingPenaltyTenths == 0
                val heroColors = when {
                    isExemptToday -> listOf(Color(0xFF1E3A5F), Color(0xFF0F2942))
                    allSafe -> listOf(Color(0xFF14532D), Color(0xFF166534))
                    else -> listOf(Color(0xFF7F1D1D), Color(0xFF991B1B))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(10.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(heroColors))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = when {
                                    isExemptToday -> "今日请假免罚日保护中"
                                    allSafe -> "今日微习惯全部达标"
                                    else -> "今晚 0 点预计扣币（每差 1 次 -0.5 币）"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = when {
                                        isExemptToday -> "免罚 0 币"
                                        allSafe -> "安全 0 扣币"
                                        else -> "-${formatTenths(pendingPenaltyTenths)} 币"
                                    },
                                    fontSize = if (isLandscape) 30.sp else 34.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = "进度 $totalDoneCapped / $totalTarget 次" + if (missCount > 0 && !isExemptToday) "（还差 $missCount 次）" else "",
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                        }

                        // 请假免罚券按钮（每周 1 张）
                        val canUseLeave = isExemptToday || remainLeaveTickets > 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isExemptToday) Color(0xFF38BDF8)
                                    else if (canUseLeave) Color.White.copy(alpha = 0.18f)
                                    else Color.Black.copy(alpha = 0.25f)
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                .clickable(enabled = canUseLeave) {
                                    val nextDates = config.exemptDates.toMutableSet()
                                    if (isExemptToday) nextDates.remove(today) else nextDates.add(today)
                                    onUpdateConfig(config.copy(exemptDates = nextDates))
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (isExemptToday) "已开启免罚日" else "请假免罚券",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isExemptToday) Color(0xFF082F49) else Color.White
                                )
                                Text(
                                    text = if (isExemptToday) "点此撤销返还" else "本周剩 $remainLeaveTickets/1 张",
                                    fontSize = 10.sp,
                                    color = if (isExemptToday) Color(0xFF0C4A6E) else Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // 规则快捷条：防狂点冷却 / 单日扣款封顶 / 专注块失约开关
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val cooldownCycle = listOf(0, 5, 10, 15)
                        RuleChip(
                            text = if (config.cooldownMinutes == 0) "防刷冷却：关" else "防刷冷却：${config.cooldownMinutes}分钟",
                            onClick = {
                                val nextIdx = (cooldownCycle.indexOf(config.cooldownMinutes) + 1) % cooldownCycle.size
                                onUpdateConfig(config.copy(cooldownMinutes = cooldownCycle[nextIdx]))
                            }
                        )
                        val capCycle = listOf(15, 25, 40, 0)
                        RuleChip(
                            text = if (config.dailyCapTenths == 0) "单日封顶：不限" else "单日封顶：-${formatTenths(config.dailyCapTenths)}币",
                            onClick = {
                                val nextIdx = (capCycle.indexOf(config.dailyCapTenths) + 1) % capCycle.size
                                onUpdateConfig(config.copy(dailyCapTenths = capCycle[nextIdx]))
                            }
                        )
                        RuleChip(
                            text = if (config.focusBlockPenaltyEnabled) "专注块失约：扣0.5币" else "专注块失约：关",
                            onClick = {
                                onUpdateConfig(config.copy(focusBlockPenaltyEnabled = !config.focusBlockPenaltyEnabled))
                            }
                        )
                    }
                }
            }

            // 3. 五大微习惯 红→橙→黄→绿 渐变打卡卡片
            item {
                val rows = if (isLandscape) {
                    listOf(DefaultIdleMicroActions.take(3), DefaultIdleMicroActions.drop(3))
                } else {
                    DefaultIdleMicroActions.chunked(2)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { item ->
                                val done = counts[item.id] ?: 0
                                val target = config.targets[item.id] ?: 0
                                val remainSec = LossAversionStore.cooldownRemainingSec(
                                    context = context,
                                    actionId = item.id,
                                    cooldownMinutes = config.cooldownMinutes,
                                    nowMs = nowMs
                                )
                                HabitGradientCard(
                                    item = item,
                                    done = done,
                                    target = target,
                                    isExemptToday = isExemptToday,
                                    cooldownRemainSec = remainSec,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onCheckIn(item) },
                                    onLongClick = { editingTargetItem = item },
                                    onDecrement = { onDecrement(item) }
                                )
                            }
                            if (rowItems.size == 1 && !isLandscape) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 4. 今日日程「专注块」契约监测区（智能过滤准备/休息，只考核专注块）
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1E293B).copy(alpha = 0.72f))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日专注块失约监督（>45分钟 · 失约 -0.5 币）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFF1F5F9)
                        )
                        Text(
                            text = "${focusBlocks.size} 个专注块",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    if (focusBlocks.isEmpty()) {
                        Text(
                            text = "今天日历里暂未检测到 ≥超过 45 分钟的专注块日程。",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    } else {
                        val hm = remember { SimpleDateFormat("HH:mm", Locale.US) }
                        focusBlocks.forEach { ev ->
                            val satisfied = LossAversionStore.isFocusBlockSatisfied(ev, todayRecord, config)
                            val ended = nowMs > ev.endMillis + 5 * 60_000L
                            val ongoing = nowMs in ev.startMillis..ev.endMillis
                            val statusText = when {
                                satisfied -> "✓ 已完成"
                                isExemptToday -> "免罚日豁免"
                                ended -> "已失约 -1.0币"
                                ongoing -> "专注进行中"
                                else -> "待执行 · 失约-1币"
                            }
                            val statusColor = when {
                                satisfied -> Color(0xFF4ADE80)
                                isExemptToday -> Color(0xFF38BDF8)
                                ended -> Color(0xFFF87171)
                                ongoing -> Color(0xFFFBBF24)
                                else -> Color(0xFFFCA5A5)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0F172A).copy(alpha = 0.7f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF8FAFC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${hm.format(Date(ev.startMillis))}–${hm.format(Date(ev.endMillis))} · ${ev.durationMinutes}分钟",
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = statusText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                    if (!satisfied && !ended) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF334155))
                                                .clickable {
                                                    val next = config.exemptEventIds + ev.id
                                                    onUpdateConfig(config.copy(exemptEventIds = next))
                                                }
                                                .padding(horizontal = 7.dp, vertical = 4.dp)
                                        ) {
                                            Text("标记免扣", fontSize = 10.sp, color = Color(0xFFE2E8F0))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (nonFocusEvents.isNotEmpty()) {
                        val preview = nonFocusEvents.take(4).joinToString("、") { it.title }
                        Text(
                            text = "已自动排除非专注日程（不扣币）：$preview" + if (nonFocusEvents.size > 4) " 等${nonFocusEvents.size}项" else "",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        }
    }

    // 长按弹窗：设置每日保底次数
    editingTargetItem?.let { item ->
        val initTarget = config.targets[item.id] ?: 0
        var tempTarget by remember(item.id) { mutableIntStateOf(initTarget) }
        Dialog(onDismissRequest = { editingTargetItem = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF1E293B))
                    .border(1.dp, Color(0xFF475569), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "设置「${item.title}」每日保底次数",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                Text(
                    text = "每天至少完成该次数卡片才会变绿；每差 1 次扣 0.5 专注币（设 0 表示不考核）。",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF334155))
                            .clickable { if (tempTarget > 0) tempTarget-- },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                    Text(
                        text = if (tempTarget == 0) "不考核" else "$tempTarget 次/天",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF334155))
                            .clickable { if (tempTarget < 20) tempTarget++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0, 1, 3, 5, 8, 10).forEach { preset ->
                        val sel = tempTarget == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Color(0xFF0EA5E9) else Color(0xFF0F172A))
                                .clickable { tempTarget = preset }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (preset == 0) "关" else "${preset}次",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF334155))
                            .clickable { editingTargetItem = null }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("取消", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF16A34A))
                            .clickable {
                                val nextTargets = config.targets.toMutableMap()
                                nextTargets[item.id] = tempTarget
                                onUpdateConfig(config.copy(targets = nextTargets))
                                editingTargetItem = null
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("保存目标", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitGradientCard(
    item: IdleMicroActionItem,
    done: Int,
    target: Int,
    isExemptToday: Boolean,
    cooldownRemainSec: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDecrement: () -> Unit
) {
    val cardColor = habitProgressColor(done, target)
    val miss = if (target > 0) (target - done).coerceAtLeast(0) else 0
    val penaltyTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS
    val progress = if (target > 0) (done.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 1f

    Column(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(cardColor, cardColor.copy(alpha = 0.78f))
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (done > 0) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.24f))
                        .clickable(onClick = onDecrement),
                    contentAlignment = Alignment.Center
                ) {
                    Text("-", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = if (target > 0) "$done / $target 次" else "已做 $done 次",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.26f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = when {
                        target <= 0 -> "不考核"
                        miss == 0 -> "✓ 已安全"
                        isExemptToday -> "免罚日"
                        else -> "将扣 -${formatTenths(penaltyTenths)}"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // 进度条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.22f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.92f))
            )
        }

        Text(
            text = if (cooldownRemainSec > 0) {
                val m = cooldownRemainSec / 60
                val s = cooldownRemainSec % 60
                "防刷冷却中 ${m}分${s}秒"
            } else {
                "点一下 +0.1 币 · 长按改保底次数"
            },
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RuleChip(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.24f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}


@Composable
fun HabitTargetEditDialog(
    item: IdleMicroActionItem,
    currentTarget: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var tempTarget by remember(item.id, currentTarget) { mutableIntStateOf(currentTarget) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1E293B))
                .border(1.dp, Color(0xFF475569), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "设置「${item.title}」每日保底次数",
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(
                text = "每天至少完成该次数方块才会变绿；每差 1 次扣 0.5 专注币（设 0 表示不考核）。",
                fontSize = 12.sp,
                color = Color(0xFF94A3B8)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF334155))
                        .clickable { if (tempTarget > 0) tempTarget-- },
                    contentAlignment = Alignment.Center
                ) {
                    Text("-", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
                Text(
                    text = if (tempTarget == 0) "不考核" else "$tempTarget 次/天",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF38BDF8),
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF334155))
                        .clickable { if (tempTarget < 20) tempTarget++ },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0, 1, 3, 5, 8, 10).forEach { preset ->
                    val sel = tempTarget == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color(0xFF0EA5E9) else Color(0xFF0F172A))
                            .clickable { tempTarget = preset }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (preset == 0) "关" else "${preset}次",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF334155))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("取消", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF16A34A))
                        .clickable { onSave(tempTarget) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("保存目标", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun LossAversionControlDialog(
    counts: Map<String, Int>,
    config: LossAversionConfig,
    todayEvents: List<CalendarTask>,
    todayRecord: DeepWorkDayRecord?,
    nowMs: Long,
    onUpdateConfig: (LossAversionConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(config, today)
    val remainTickets = LossAversionStore.remainingLeaveTicketsThisWeek(config, today)
    val (missCount, pendingTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, config, today)
    val focusBlocks = remember(todayEvents) { todayEvents.filter { LossAversionStore.isFocusBlockEvent(it) } }
    val hm = remember { SimpleDateFormat("HH:mm", Locale.US) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("损失厌恶控制台", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Text(
                        text = if (isExemptToday) "今日已开启免罚保护" else if (pendingTenths == 0) "今日微习惯全部达标 · 0 扣币" else "今晚 0 点预计扣 -${formatTenths(pendingTenths)} 币（还差 $missCount 次）",
                        fontSize = 11.sp,
                        color = if (isExemptToday) Color(0xFF38BDF8) else if (pendingTenths == 0) Color(0xFF4ADE80) else Color(0xFFFCA5A5)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF334155))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("关闭", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            // 请假免罚券（每周 1 张）
            val canUseLeave = isExemptToday || remainTickets > 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isExemptToday) Color(0xFF0369A1) else Color(0xFF1E293B))
                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable(enabled = canUseLeave) {
                        val nextDates = config.exemptDates.toMutableSet()
                        if (isExemptToday) nextDates.remove(today) else nextDates.add(today)
                        onUpdateConfig(config.copy(exemptDates = nextDates))
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isExemptToday) "今日免罚日已开启（微习惯+专注块全免扣）" else "使用请假免罚券（今日免扣币）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (isExemptToday) "点击可撤销并返还本周免罚券" else "每周自动刷新 1 张 · 本周剩 $remainTickets/1 张",
                        fontSize = 11.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
                Text(
                    text = if (isExemptToday) "撤销" else if (canUseLeave) "开启" else "已用完",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF38BDF8)
                )
            }

            // 规则切换行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val cooldownCycle = listOf(0, 5, 10, 15)
                RuleChip(
                    text = if (config.cooldownMinutes == 0) "防刷冷却：关" else "防刷冷却：${config.cooldownMinutes}分钟",
                    onClick = {
                        val nextIdx = (cooldownCycle.indexOf(config.cooldownMinutes) + 1) % cooldownCycle.size
                        onUpdateConfig(config.copy(cooldownMinutes = cooldownCycle[nextIdx]))
                    }
                )
                val capCycle = listOf(15, 25, 40, 0)
                RuleChip(
                    text = if (config.dailyCapTenths == 0) "单日封顶：不限" else "单日封顶：-${formatTenths(config.dailyCapTenths)}币",
                    onClick = {
                        val nextIdx = (capCycle.indexOf(config.dailyCapTenths) + 1) % capCycle.size
                        onUpdateConfig(config.copy(dailyCapTenths = capCycle[nextIdx]))
                    }
                )
                RuleChip(
                    text = if (config.focusBlockPenaltyEnabled) "专注块失约：扣0.5币" else "专注块失约：关",
                    onClick = {
                        onUpdateConfig(config.copy(focusBlockPenaltyEnabled = !config.focusBlockPenaltyEnabled))
                    }
                )
            }

            // 今日专注块监督简表
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "今日专注块监督（≥25分 · 失约 -1 币，自动排除准备/休息）",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF94A3B8)
                )
                if (focusBlocks.isEmpty()) {
                    Text("今天暂无 ≥超过 45 分钟的专注块日程", fontSize = 11.sp, color = Color(0xFF64748B))
                } else {
                    focusBlocks.take(4).forEach { ev ->
                        val satisfied = LossAversionStore.isFocusBlockSatisfied(ev, todayRecord, config)
                        val ended = nowMs > ev.endMillis + 5 * 60_000L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${hm.format(Date(ev.startMillis))} ${ev.title}",
                                fontSize = 12.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (satisfied) {
                                Text("✓ 已完成", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80))
                            } else if (ended) {
                                Text("已失约 -1币", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
                            } else {
                                Text(
                                    text = "免扣",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier
                                        .clickable {
                                            onUpdateConfig(config.copy(exemptEventIds = config.exemptEventIds + ev.id))
                                        }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
