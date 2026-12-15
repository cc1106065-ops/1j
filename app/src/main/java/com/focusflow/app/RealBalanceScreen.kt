package com.focusflow.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RealBalanceRecord(
    val id: String,
    val deltaYuan: Int,
    val note: String,
    val timeMs: Long
)

object RealBalanceStore {
    private const val PREF_NAME = "focus_flow_real_balance"
    private const val KEY_RECORDS = "records_json"
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun loadRecords(context: Context): List<RealBalanceRecord> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<RealBalanceRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val delta = o.optInt("delta", 0)
                val note = o.optString("note")
                val timeMs = o.optLong("timeMs", 0L)
                if (id.isNotBlank() && delta != 0) {
                    list.add(RealBalanceRecord(id, delta, note, timeMs))
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecords(context: Context, records: List<RealBalanceRecord>) {
        val arr = JSONArray()
        records.take(500).forEach { r ->
            val o = JSONObject()
            o.put("id", r.id)
            o.put("delta", r.deltaYuan)
            o.put("note", r.note)
            o.put("timeMs", r.timeMs)
            arr.put(o)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }

    fun createRecord(deltaYuan: Int): RealBalanceRecord {
        val now = System.currentTimeMillis()
        val label = if (deltaYuan > 0) "克制攒下 +¥$deltaYuan" else "支出扣除 -¥${-deltaYuan}"
        return RealBalanceRecord(
            id = "rb_${now}_${(Math.random() * 10000).toInt()}",
            deltaYuan = deltaYuan,
            note = label,
            timeMs = now
        )
    }

    fun isToday(timeMs: Long): Boolean {
        return dayFmt.format(Date(timeMs)) == dayFmt.format(Date())
    }
}

@Composable
fun RealBalanceScreen(
    records: List<RealBalanceRecord>,
    themeIndex: Int,
    isLandscape: Boolean,
    bottomPad: Dp,
    onAdjustBalance: (Int) -> Unit,
    onUndoRecord: (String) -> Unit,
    onBackToRewards: () -> Unit
) {
    val t = RewardStoreThemes[themeIndex.coerceIn(0, RewardStoreThemes.lastIndex)]
    val balanceYuan = remember(records) { records.sumOf { it.deltaYuan } }
    val todaySaved = remember(records) {
        records.filter { RealBalanceStore.isToday(it.timeMs) && it.deltaYuan > 0 }.sumOf { it.deltaYuan }
    }
    val totalSaved = remember(records) {
        records.filter { it.deltaYuan > 0 }.sumOf { it.deltaYuan }
    }
    val totalSpent = remember(records) {
        records.filter { it.deltaYuan < 0 }.sumOf { -it.deltaYuan }
    }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    val saveSteps = listOf(1, 3, 5, 10, 15)
    val spendSteps = listOf(-1, -3, -5, -10, -15)

    val greenMain = Color(0xFF16A34A)
    val greenBg = if (!t.isLight) Color(0xFF0E2A1B) else Color(0xFFECFDF5)
    val greenBorder = if (!t.isLight) Color(0xFF1E5637) else Color(0xFFA7F3D0)

    val redMain = Color(0xFFDC2626)
    val redBg = if (!t.isLight) Color(0xFF2E1215) else Color(0xFFFEF2F2)
    val redBorder = if (!t.isLight) Color(0xFF6B2229) else Color(0xFFFECACA)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(t.bgColors))
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(
                start = if (isLandscape) 20.dp else 16.dp,
                end = if (isLandscape) 20.dp else 16.dp,
                top = if (isLandscape) 12.dp else 18.dp,
                bottom = bottomPad
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "实体余额",
                    color = t.titleColor,
                    fontSize = if (isLandscape) 20.sp else 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "克制不买 · 攒下来的真金白银",
                    color = t.subColor,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (records.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(t.pillBg)
                            .border(1.dp, t.cardBorder, RoundedCornerShape(50))
                            .clickable { onUndoRecord(records.first().id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("撤回上一笔", color = t.subColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(t.accentColor.copy(alpha = 0.14f))
                        .border(1.dp, t.accentColor.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .clickable(onClick = onBackToRewards)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("← 兑换台", color = t.accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 左侧：余额大卡 + 最近流水
                Column(
                    modifier = Modifier.weight(0.42f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RealBalanceHeroCard(
                        t = t,
                        balanceYuan = balanceYuan,
                        todaySaved = todaySaved,
                        totalSaved = totalSaved,
                        totalSpent = totalSpent
                    )
                    RealBalanceHistoryCard(
                        t = t,
                        records = records,
                        timeFmt = timeFmt,
                        greenMain = greenMain,
                        redMain = redMain,
                        onUndoRecord = onUndoRecord,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                // 右侧：存入 (+1/+3/+5/+10/+15) & 扣除 (-1/-3/-5/-10/-15)
                Column(
                    modifier = Modifier.weight(0.58f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RealBalanceStepPanel(
                        t = t,
                        title = "不买攒钱 · 存入余额（支持连续点击累加）",
                        steps = saveSteps,
                        accentColor = greenMain,
                        tileBg = greenBg,
                        tileBorder = greenBorder,
                        onTapStep = onAdjustBalance,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    RealBalanceStepPanel(
                        t = t,
                        title = "花费取出 · 扣除余额（支持连续点击扣除）",
                        steps = spendSteps,
                        accentColor = redMain,
                        tileBg = redBg,
                        tileBorder = redBorder,
                        onTapStep = onAdjustBalance,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    Text(
                        text = "提示：↑ 往上戳回兑换台 · ✋ 刘海虚晃直接回喝水/时间主界面",
                        color = t.subColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RealBalanceHeroCard(
                    t = t,
                    balanceYuan = balanceYuan,
                    todaySaved = todaySaved,
                    totalSaved = totalSaved,
                    totalSpent = totalSpent
                )
                RealBalanceStepPanel(
                    t = t,
                    title = "不买攒钱 · 存入余额（可连续点击累加）",
                    steps = saveSteps,
                    accentColor = greenMain,
                    tileBg = greenBg,
                    tileBorder = greenBorder,
                    onTapStep = onAdjustBalance,
                    modifier = Modifier.fillMaxWidth()
                )
                RealBalanceStepPanel(
                    t = t,
                    title = "花费取出 · 扣除余额（可连续点击扣除）",
                    steps = spendSteps,
                    accentColor = redMain,
                    tileBg = redBg,
                    tileBorder = redBorder,
                    onTapStep = onAdjustBalance,
                    modifier = Modifier.fillMaxWidth()
                )
                RealBalanceHistoryCard(
                    t = t,
                    records = records,
                    timeFmt = timeFmt,
                    greenMain = greenMain,
                    redMain = redMain,
                    onUndoRecord = onUndoRecord,
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                )
            }
        }
    }
}

@Composable
private fun RealBalanceHeroCard(
    t: RewardStoreTheme,
    balanceYuan: Int,
    todaySaved: Int,
    totalSaved: Int,
    totalSpent: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(t.heroBg))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "当前实体余额",
            color = t.heroSubText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "¥ $balanceYuan",
            color = t.heroText,
            fontSize = 38.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1).sp,
            maxLines = 1
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("今日攒 +¥$todaySaved", color = t.heroText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("累计攒 ¥$totalSaved", color = t.heroSubText, fontSize = 11.sp)
            Text("累计花 ¥$totalSpent", color = t.heroSubText, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RealBalanceStepPanel(
    t: RewardStoreTheme,
    title: String,
    steps: List<Int>,
    accentColor: Color,
    tileBg: Color,
    tileBorder: Color,
    onTapStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(t.cardBg)
            .border(1.dp, t.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = t.titleColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            steps.forEach { step ->
                val label = if (step > 0) "+$step" else "$step"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tileBg)
                        .border(1.5.dp, tileBorder, RoundedCornerShape(14.dp))
                        .clickable { onTapStep(step) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = label,
                            color = accentColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "元",
                            color = accentColor.copy(alpha = 0.78f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RealBalanceHistoryCard(
    t: RewardStoreTheme,
    records: List<RealBalanceRecord>,
    timeFmt: SimpleDateFormat,
    greenMain: Color,
    redMain: Color,
    onUndoRecord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(t.cardBg)
            .border(1.dp, t.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("最近记录（共 ${records.size} 笔）", color = t.subColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (records.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有记录，点右侧 +1/+3/+5/+10/+15 开始攒钱", color = t.subColor, fontSize = 12.sp)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                records.take(30).forEach { rec ->
                    val isPlus = rec.deltaYuan > 0
                    val amtText = if (isPlus) "+¥${rec.deltaYuan}" else "-¥${-rec.deltaYuan}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(t.pillBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = amtText,
                                color = if (isPlus) greenMain else redMain,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = timeFmt.format(Date(rec.timeMs)),
                                color = t.subColor,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = "撤销",
                            color = t.subColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onUndoRecord(rec.id) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
