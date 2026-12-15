package com.focusflow.app

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val durationMinutes: Int = 2,
    val accentColor: Color,
    val softBgColor: Color
)

data class IdleMicroTheme(
    val name: String,
    val isLight: Boolean,
    val bgBrushColors: List<Color>,
    val clockMainColor: Color,
    val clockSecColor: Color,
    val metaTextColor: Color,
    val statCardBg: Color,
    val statCardBorder: Color,
    val statTitleColor: Color,
    val statSubColor: Color,
    val panelBg: Color,
    val panelBorder: Color,
    val panelHeaderColor: Color,
    val rowBg: Color,
    val rowDoneBg: Color,
    val rowBorder: Color,
    val rowDoneBorder: Color,
    val rowTitleColor: Color,
    val rowDurationColor: Color,
    val progressTrackColor: Color,
    val progressGradColors: List<Color>,
    val badgeBg: Color,
    val badgeText: Color,
    val doneAccent: Color,
    val doneCheckInk: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val pillText: Color
)

val IdleMicroThemes: List<IdleMicroTheme> = listOf(
    // 1. 极简纯白卡片风（默认）
    IdleMicroTheme(
        name = "1. 极简纯白",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC)),
        clockMainColor = Color(0xFF111827),
        clockSecColor = Color(0xFF2563EB),
        metaTextColor = Color(0xFF6B7280),
        statCardBg = Color(0xFFF8FAFC),
        statCardBorder = Color(0xFFE5E7EB),
        statTitleColor = Color(0xFF111827),
        statSubColor = Color(0xFF4B5563),
        panelBg = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFE5E7EB),
        panelHeaderColor = Color(0xFF111827),
        rowBg = Color(0xFFF9FAFB),
        rowDoneBg = Color(0xFFECFDF5),
        rowBorder = Color(0xFFE5E7EB),
        rowDoneBorder = Color(0xFF6EE7B7),
        rowTitleColor = Color(0xFF111827),
        rowDurationColor = Color(0xFF6B7280),
        progressTrackColor = Color(0xFFE5E7EB),
        progressGradColors = listOf(Color(0xFF2563EB), Color(0xFF10B981)),
        badgeBg = Color(0xFF10B981),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFF10B981),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFF3F4F6),
        pillBorder = Color(0xFFD1D5DB),
        pillText = Color(0xFF4B5563)
    ),
    // 2. 奶油纸张手账风
    IdleMicroTheme(
        name = "2. 奶油手账白",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFFDFBF7), Color(0xFFF7F2E7)),
        clockMainColor = Color(0xFF2C241E),
        clockSecColor = Color(0xFFD97706),
        metaTextColor = Color(0xFF786B5D),
        statCardBg = Color(0xFFFFFFFF),
        statCardBorder = Color(0xFFE8DFCE),
        statTitleColor = Color(0xFF2C241E),
        statSubColor = Color(0xFF6B5D4F),
        panelBg = Color(0xFFFFFEFA),
        panelBorder = Color(0xFFE6DCC8),
        panelHeaderColor = Color(0xFF2C241E),
        rowBg = Color(0xFFFBF7EE),
        rowDoneBg = Color(0xFFEEF7F0),
        rowBorder = Color(0xFFEADFC9),
        rowDoneBorder = Color(0xFF86EFAC),
        rowTitleColor = Color(0xFF2C241E),
        rowDurationColor = Color(0xFF8A7A68),
        progressTrackColor = Color(0xFFE8DFCE),
        progressGradColors = listOf(Color(0xFFF59E0B), Color(0xFF10B981)),
        badgeBg = Color(0xFFD97706),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFF16A34A),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFF4EDE0),
        pillBorder = Color(0xFFE0D4BE),
        pillText = Color(0xFF6B5D4F)
    ),
    // 3. 苹果极昼磨砂白
    IdleMicroTheme(
        name = "3. 苹果冰霜白",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFF2F5F9), Color(0xFFE9EFF6)),
        clockMainColor = Color(0xFF0F172A),
        clockSecColor = Color(0xFF007AFF),
        metaTextColor = Color(0xFF64748B),
        statCardBg = Color(0xFFFFFFFF),
        statCardBorder = Color(0xFFDDE5EE),
        statTitleColor = Color(0xFF0F172A),
        statSubColor = Color(0xFF475569),
        panelBg = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFD8E1EC),
        panelHeaderColor = Color(0xFF0F172A),
        rowBg = Color(0xFFF8FAFC),
        rowDoneBg = Color(0xFFEFF8FF),
        rowBorder = Color(0xFFE2E8F0),
        rowDoneBorder = Color(0xFF60A5FA),
        rowTitleColor = Color(0xFF0F172A),
        rowDurationColor = Color(0xFF64748B),
        progressTrackColor = Color(0xFFE2E8F0),
        progressGradColors = listOf(Color(0xFF007AFF), Color(0xFF34C759)),
        badgeBg = Color(0xFF007AFF),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFF34C759),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFFFFFFF),
        pillBorder = Color(0xFFCBD5E1),
        pillText = Color(0xFF475569)
    ),
    // 4. 森林薄荷白卡
    IdleMicroTheme(
        name = "4. 薄荷护眼白",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFF2FAF5), Color(0xFFE6F4EC)),
        clockMainColor = Color(0xFF133A29),
        clockSecColor = Color(0xFF059669),
        metaTextColor = Color(0xFF4B7562),
        statCardBg = Color(0xFFFFFFFF),
        statCardBorder = Color(0xFFCDE5D6),
        statTitleColor = Color(0xFF133A29),
        statSubColor = Color(0xFF3B6652),
        panelBg = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFC8E2D2),
        panelHeaderColor = Color(0xFF133A29),
        rowBg = Color(0xFFF6FBF8),
        rowDoneBg = Color(0xFFDCFCE7),
        rowBorder = Color(0xFFD7EDE0),
        rowDoneBorder = Color(0xFF34D399),
        rowTitleColor = Color(0xFF133A29),
        rowDurationColor = Color(0xFF56806D),
        progressTrackColor = Color(0xFFD1EAD9),
        progressGradColors = listOf(Color(0xFF10B981), Color(0xFF059669)),
        badgeBg = Color(0xFF059669),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFF059669),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFE2F3E9),
        pillBorder = Color(0xFFBEE0CC),
        pillText = Color(0xFF2D6A4F)
    ),
    // 5. 落日暖杏白
    IdleMicroTheme(
        name = "5. 暖杏珊瑚白",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFFFF8F4), Color(0xFFFEEDE4)),
        clockMainColor = Color(0xFF3B1E14),
        clockSecColor = Color(0xFFEA580C),
        metaTextColor = Color(0xFF8A5D4D),
        statCardBg = Color(0xFFFFFFFF),
        statCardBorder = Color(0xFFF7D9C9),
        statTitleColor = Color(0xFF3B1E14),
        statSubColor = Color(0xFF7C5142),
        panelBg = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFF5D5C4),
        panelHeaderColor = Color(0xFF3B1E14),
        rowBg = Color(0xFFFFFAF7),
        rowDoneBg = Color(0xFFFEF3C7),
        rowBorder = Color(0xFFF5DDD0),
        rowDoneBorder = Color(0xFFF59E0B),
        rowTitleColor = Color(0xFF3B1E14),
        rowDurationColor = Color(0xFF9A6D5C),
        progressTrackColor = Color(0xFFF5DDD0),
        progressGradColors = listOf(Color(0xFFF97316), Color(0xFFEAB308)),
        badgeBg = Color(0xFFEA580C),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFFEA580C),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFFEE8DC),
        pillBorder = Color(0xFFF3C8B2),
        pillText = Color(0xFF7C4430)
    ),
    // 6. 莫兰迪雾霾蓝白
    IdleMicroTheme(
        name = "6. 莫兰迪雾蓝",
        isLight = true,
        bgBrushColors = listOf(Color(0xFFEDF2F7), Color(0xFFE2E9F0)),
        clockMainColor = Color(0xFF1E3A5F),
        clockSecColor = Color(0xFF3B82F6),
        metaTextColor = Color(0xFF5D728C),
        statCardBg = Color(0xFFFFFFFF),
        statCardBorder = Color(0xFFCFD9E4),
        statTitleColor = Color(0xFF1E3A5F),
        statSubColor = Color(0xFF4B627D),
        panelBg = Color(0xFFFFFFFF),
        panelBorder = Color(0xFFCBD6E2),
        panelHeaderColor = Color(0xFF1E3A5F),
        rowBg = Color(0xFFF5F8FB),
        rowDoneBg = Color(0xFFE0F2FE),
        rowBorder = Color(0xFFD7E0EA),
        rowDoneBorder = Color(0xFF38BDF8),
        rowTitleColor = Color(0xFF1E3A5F),
        rowDurationColor = Color(0xFF677B94),
        progressTrackColor = Color(0xFFD5E0EB),
        progressGradColors = listOf(Color(0xFF3B82F6), Color(0xFF06B6D4)),
        badgeBg = Color(0xFF1E3A5F),
        badgeText = Color(0xFFFFFFFF),
        doneAccent = Color(0xFF0284C7),
        doneCheckInk = Color(0xFFFFFFFF),
        pillBg = Color(0xFFE1E8F0),
        pillBorder = Color(0xFFC2CEDC),
        pillText = Color(0xFF334E6F)
    ),
    // 7. 深邃极夜微光（经典深蓝黑）
    IdleMicroTheme(
        name = "7. 极夜微光",
        isLight = false,
        bgBrushColors = listOf(Color(0xFF0E1118), Color(0xFF141925), Color(0xFF0F141E)),
        clockMainColor = Color(0xFFF8FAFC),
        clockSecColor = Color(0xFF38BDF8),
        metaTextColor = Color(0xFF94A3B8),
        statCardBg = Color(0x1AFFFFFF),
        statCardBorder = Color(0x26FFFFFF),
        statTitleColor = Color(0xFFE2E8F0),
        statSubColor = Color(0xFFCBD5E1),
        panelBg = Color(0xFF1A2030),
        panelBorder = Color(0x2AFFFFFF),
        panelHeaderColor = Color(0xFFF1F5F9),
        rowBg = Color(0xFF232B3E),
        rowDoneBg = Color(0xFF1E2D2B),
        rowBorder = Color(0x1FFFFFFF),
        rowDoneBorder = Color(0x5510B981),
        rowTitleColor = Color(0xFFF8FAFC),
        rowDurationColor = Color(0xFF94A3B8),
        progressTrackColor = Color(0x26FFFFFF),
        progressGradColors = listOf(Color(0xFF38BDF8), Color(0xFF10B981)),
        badgeBg = Color(0xFF10B981),
        badgeText = Color(0xFF032318),
        doneAccent = Color(0xFF10B981),
        doneCheckInk = Color(0xFF032318),
        pillBg = Color(0x22FFFFFF),
        pillBorder = Color(0x33FFFFFF),
        pillText = Color(0xFF94A3B8)
    ),
    // 8. OLED 纯黑极简
    IdleMicroTheme(
        name = "8. 纯黑省电",
        isLight = false,
        bgBrushColors = listOf(Color(0xFF000000), Color(0xFF050505)),
        clockMainColor = Color(0xFFFFFFFF),
        clockSecColor = Color(0xFF34D399),
        metaTextColor = Color(0xFF71717A),
        statCardBg = Color(0xFF0D0D0F),
        statCardBorder = Color(0xFF27272A),
        statTitleColor = Color(0xFFF4F4F5),
        statSubColor = Color(0xFFA1A1AA),
        panelBg = Color(0xFF0A0A0C),
        panelBorder = Color(0xFF27272A),
        panelHeaderColor = Color(0xFFF4F4F5),
        rowBg = Color(0xFF141417),
        rowDoneBg = Color(0xFF0D231B),
        rowBorder = Color(0xFF27272A),
        rowDoneBorder = Color(0xFF10B981),
        rowTitleColor = Color(0xFFFFFFFF),
        rowDurationColor = Color(0xFF71717A),
        progressTrackColor = Color(0xFF27272A),
        progressGradColors = listOf(Color(0xFF10B981), Color(0xFF34D399)),
        badgeBg = Color(0xFF10B981),
        badgeText = Color(0xFF022C22),
        doneAccent = Color(0xFF10B981),
        doneCheckInk = Color(0xFF022C22),
        pillBg = Color(0xFF18181B),
        pillBorder = Color(0xFF27272A),
        pillText = Color(0xFFA1A1AA)
    ),
    // 9. 暗夜琥珀护眼
    IdleMicroTheme(
        name = "9. 暗夜琥珀",
        isLight = false,
        bgBrushColors = listOf(Color(0xFF16110D), Color(0xFF1F1711)),
        clockMainColor = Color(0xFFFDE68A),
        clockSecColor = Color(0xFFF59E0B),
        metaTextColor = Color(0xFFA89078),
        statCardBg = Color(0xFF231B14),
        statCardBorder = Color(0xFF3D2E22),
        statTitleColor = Color(0xFFFEF3C7),
        statSubColor = Color(0xFFD6BE9F),
        panelBg = Color(0xFF201812),
        panelBorder = Color(0xFF3D2E22),
        panelHeaderColor = Color(0xFFFEF3C7),
        rowBg = Color(0xFF2A2018),
        rowDoneBg = Color(0xFF362917),
        rowBorder = Color(0xFF423225),
        rowDoneBorder = Color(0xFFF59E0B),
        rowTitleColor = Color(0xFFFEF3C7),
        rowDurationColor = Color(0xFFA89078),
        progressTrackColor = Color(0xFF3D2E22),
        progressGradColors = listOf(Color(0xFFF59E0B), Color(0xFFFBBF24)),
        badgeBg = Color(0xFFF59E0B),
        badgeText = Color(0xFF1E1305),
        doneAccent = Color(0xFFF59E0B),
        doneCheckInk = Color(0xFF1E1305),
        pillBg = Color(0xFF2B2118),
        pillBorder = Color(0xFF473729),
        pillText = Color(0xFFD6BE9F)
    ),
    // 10. 赛博霓虹玻璃
    IdleMicroTheme(
        name = "10. 赛博霓虹",
        isLight = false,
        bgBrushColors = listOf(Color(0xFF100B20), Color(0xFF1A1132)),
        clockMainColor = Color(0xFFF5F3FF),
        clockSecColor = Color(0xFF22D3EE),
        metaTextColor = Color(0xFFA78BFA),
        statCardBg = Color(0x22A855F7),
        statCardBorder = Color(0x44C084FC),
        statTitleColor = Color(0xFFF5F3FF),
        statSubColor = Color(0xFFDDD6FE),
        panelBg = Color(0xFF1B1333),
        panelBorder = Color(0x44A855F7),
        panelHeaderColor = Color(0xFFF5F3FF),
        rowBg = Color(0xFF241B42),
        rowDoneBg = Color(0xFF163042),
        rowBorder = Color(0x33A855F7),
        rowDoneBorder = Color(0xFF22D3EE),
        rowTitleColor = Color(0xFFF5F3FF),
        rowDurationColor = Color(0xFFA78BFA),
        progressTrackColor = Color(0x33FFFFFF),
        progressGradColors = listOf(Color(0xFFA855F7), Color(0xFF22D3EE)),
        badgeBg = Color(0xFF22D3EE),
        badgeText = Color(0xFF082F49),
        doneAccent = Color(0xFF22D3EE),
        doneCheckInk = Color(0xFF082F49),
        pillBg = Color(0x28A855F7),
        pillBorder = Color(0x55C084FC),
        pillText = Color(0xFFDDD6FE)
    )
)

val DefaultIdleMicroActions: List<IdleMicroActionItem> = listOf(
    IdleMicroActionItem(
        id = "drink_water",
        title = "喝一杯温水",
        durationLabel = "（2分钟）",
        durationMinutes = 2,
        accentColor = Color(0xFF0EA5E9),
        softBgColor = Color(0x1F0EA5E9)
    ),
    IdleMicroActionItem(
        id = "tidy_room",
        title = "收拾屋子",
        durationLabel = "（2分钟）",
        durationMinutes = 2,
        accentColor = Color(0xFFF59E0B),
        softBgColor = Color(0x1FF59E0B)
    ),
    IdleMicroActionItem(
        id = "stretch_neck",
        title = "拉伸颈椎与肩膀",
        durationLabel = "（3分钟）",
        durationMinutes = 3,
        accentColor = Color(0xFF8B5CF6),
        softBgColor = Color(0x1F8B5CF6)
    ),
    IdleMicroActionItem(
        id = "wash_hands",
        title = "洗手",
        durationLabel = "（2分钟）",
        durationMinutes = 2,
        accentColor = Color(0xFF14B8A6),
        softBgColor = Color(0x1F14B8A6)
    ),
    IdleMicroActionItem(
        id = "wash_face",
        title = "去洗把脸提神",
        durationLabel = "（3分钟）",
        durationMinutes = 3,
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

    /** 统计历史所有日期累计打卡总次数（每次 = 0.1 专注度 ≈ ¥0.8） */
    fun loadAllTimeTotalChecks(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DATA, null) ?: return 0
        return try {
            val root = JSONObject(raw)
            var sum = 0
            val dayKeys = root.keys()
            while (dayKeys.hasNext()) {
                val dk = dayKeys.next()
                val dayObj = root.optJSONObject(dk) ?: continue
                val itemKeys = dayObj.keys()
                while (itemKeys.hasNext()) {
                    val ik = itemKeys.next()
                    val v = dayObj.optInt(ik, 0)
                    if (v > 0) sum += v
                }
            }
            sum
        } catch (_: Exception) {
            0
        }
    }

    /** 导出全部历史日期的喝水/微行动打卡记录用于多机云同步 */
    fun exportAllJson(context: Context): JSONObject {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DATA, null) ?: return JSONObject()
        return try {
            JSONObject(raw)
        } catch (_: Exception) {
            JSONObject()
        }
    }

    /** 写入已安全合并（取较大值）的全部历史喝水/微行动记录 */
    fun importMergedJson(context: Context, mergedRoot: JSONObject) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATA, mergedRoot.toString())
            .apply()
    }
}


val IdleMicroLayoutSpecs: List<String> = listOf(
    "1. 经典双栏悬浮卡",
    "2. 巨字居中五卡排",
    "3. 苹果桌面磁贴风",
    "4. 极简杂志竖排钟",
    "5. 手势交互大按钮"
)

data class IdleAutoCheckUndo(
    val fingerCount: Int,
    val item: IdleMicroActionItem,
    val createdAtMs: Long = System.currentTimeMillis()
)

fun hslToComposeColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        h < 60f -> { r1 = c; g1 = x; b1 = 0f }
        h < 120f -> { r1 = x; g1 = c; b1 = 0f }
        h < 180f -> { r1 = 0f; g1 = c; b1 = x }
        h < 240f -> { r1 = 0f; g1 = x; b1 = c }
        h < 300f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}

fun buildCustomIdleTheme(
    bgHue: Float,
    bgLightness: Float,
    accentHue: Float
): IdleMicroTheme {
    val hBg = bgHue.coerceIn(0f, 360f)
    val lBg = bgLightness.coerceIn(0.06f, 0.98f)
    val hAcc = accentHue.coerceIn(0f, 360f)
    val isLight = lBg >= 0.56f
    val satBg = if (lBg > 0.92f || lBg < 0.12f) 0.18f else 0.34f

    val bg1 = hslToComposeColor(hBg, satBg, lBg)
    val bg2 = hslToComposeColor((hBg + 14f) % 360f, (satBg + 0.06f).coerceAtMost(0.55f), (if (isLight) lBg - 0.045f else lBg + 0.055f).coerceIn(0.04f, 0.99f))
    val accent = hslToComposeColor(hAcc, if (isLight) 0.78f else 0.82f, if (isLight) 0.45f else 0.62f)
    val accent2 = hslToComposeColor((hAcc + 35f) % 360f, 0.72f, if (isLight) 0.44f else 0.58f)

    return if (isLight) {
        IdleMicroTheme(
            name = "自定义手调色",
            isLight = true,
            bgBrushColors = listOf(bg1, bg2),
            clockMainColor = Color(0xFF111827),
            clockSecColor = accent,
            metaTextColor = Color(0xFF4B5563),
            statCardBg = Color(0xEFFFFFFF),
            statCardBorder = accent.copy(alpha = 0.24f),
            statTitleColor = Color(0xFF111827),
            statSubColor = Color(0xFF4B5563),
            panelBg = Color(0xF5FFFFFF),
            panelBorder = accent.copy(alpha = 0.22f),
            panelHeaderColor = Color(0xFF111827),
            rowBg = hslToComposeColor(hBg, 0.22f, 0.96f),
            rowDoneBg = accent.copy(alpha = 0.12f),
            rowBorder = Color(0xFFE2E8F0),
            rowDoneBorder = accent.copy(alpha = 0.55f),
            rowTitleColor = Color(0xFF111827),
            rowDurationColor = Color(0xFF6B7280),
            progressTrackColor = Color(0xFFE5E7EB),
            progressGradColors = listOf(accent, accent2),
            badgeBg = accent,
            badgeText = Color.White,
            doneAccent = accent,
            doneCheckInk = Color.White,
            pillBg = Color(0xEAFFFFFF),
            pillBorder = accent.copy(alpha = 0.30f),
            pillText = Color(0xFF374151)
        )
    } else {
        IdleMicroTheme(
            name = "自定义手调色",
            isLight = false,
            bgBrushColors = listOf(bg1, bg2),
            clockMainColor = Color(0xFFF8FAFC),
            clockSecColor = accent,
            metaTextColor = Color(0xFFCBD5E1),
            statCardBg = Color(0x28FFFFFF),
            statCardBorder = accent.copy(alpha = 0.32f),
            statTitleColor = Color(0xFFF8FAFC),
            statSubColor = Color(0xFFCBD5E1),
            panelBg = Color(0x22FFFFFF),
            panelBorder = accent.copy(alpha = 0.30f),
            panelHeaderColor = Color(0xFFF8FAFC),
            rowBg = Color(0x18FFFFFF),
            rowDoneBg = accent.copy(alpha = 0.22f),
            rowBorder = Color(0x26FFFFFF),
            rowDoneBorder = accent.copy(alpha = 0.70f),
            rowTitleColor = Color(0xFFF8FAFC),
            rowDurationColor = Color(0xFFCBD5E1),
            progressTrackColor = Color(0x26FFFFFF),
            progressGradColors = listOf(accent, accent2),
            badgeBg = accent,
            badgeText = Color(0xFF0B1120),
            doneAccent = accent,
            doneCheckInk = Color(0xFF0B1120),
            pillBg = Color(0x26FFFFFF),
            pillBorder = accent.copy(alpha = 0.40f),
            pillText = Color(0xFFE2E8F0)
        )
    }
}

@Composable
fun IdleMicroActionScreen(
    styleIndex: Int = 0,
    layoutIndex: Int = 0,
    customColorEnabled: Boolean = false,
    customBgHue: Float = 210f,
    customBgLightness: Float = 0.96f,
    customAccentHue: Float = 215f,
    fingerState: IdleFingerDetectState = IdleFingerDetectState(),
    autoUndo: IdleAutoCheckUndo? = null,
    autoUndoRemainSec: Int = 0,
    clockH: String,
    clockM: String,
    clockS: String,
    ambientMeta: AmbientClockMeta,
    weatherText: String,
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    todayEvents: List<CalendarTask> = emptyList(),
    todayRecord: DeepWorkDayRecord? = null,
    nowMs: Long = System.currentTimeMillis(),
    isLandscape: Boolean,
    bottomPadding: Dp,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onDecrement: (IdleMicroActionItem) -> Unit,
    onUpdateLossAversionConfig: (LossAversionConfig) -> Unit = {},
    onUndoAutoCheck: () -> Unit = {},
    onDismissToClock: () -> Unit,
    onCycleStyle: () -> Unit = {},
    onCycleLayout: () -> Unit = {}
) {
    val theme = remember(styleIndex, customColorEnabled, customBgHue, customBgLightness, customAccentHue) {
        if (customColorEnabled) {
            buildCustomIdleTheme(customBgHue, customBgLightness, customAccentHue)
        } else {
            IdleMicroThemes[styleIndex.coerceIn(0, IdleMicroThemes.lastIndex)]
        }
    }
    val safeLayout = layoutIndex.coerceIn(0, IdleMicroLayoutSpecs.lastIndex)
    val totalChecks = counts.values.sum()
    val todayFocusBonusStr = String.format(Locale.US, "%.1f", totalChecks * 0.1f)
    val todayYuanStr = String.format(Locale.US, "%.1f", totalChecks * 0.8f)
    val doneCategories = DefaultIdleMicroActions.count { (counts[it.id] ?: 0) > 0 }
    val categoryProgress = (doneCategories.toFloat() / DefaultIdleMicroActions.size.toFloat()).coerceIn(0f, 1f)

    // 左下角“换规格 / 配色”按钮 10 秒自动隐藏，点击屏幕任意处立即重新显示
    var editingTargetItem by remember { mutableStateOf<IdleMicroActionItem?>(null) }
    var lastCheckedItemId by remember { mutableStateOf<String?>(null) }
    val trackedCheckIn: (IdleMicroActionItem) -> Unit = { item ->
        lastCheckedItemId = item.id
        onCheckIn(item)
    }
    val smartDecrement: (IdleMicroActionItem) -> Unit = { fallbackItem ->
        val preferred = lastCheckedItemId?.let { id ->
            DefaultIdleMicroActions.firstOrNull { it.id == id && (counts[it.id] ?: 0) > 0 }
        }
        onDecrement(preferred ?: fallbackItem)
    }
    var showLossControlDialog by remember { mutableStateOf(false) }
    var pillsVisible by remember { mutableStateOf(true) }
    var pillsTouchTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(pillsTouchTick, pillsVisible) {
        if (pillsVisible) {
            delay(10_000L)
            pillsVisible = false
        }
    }
    val wakePills: () -> Unit = {
        pillsVisible = true
        pillsTouchTick++
    }

    val summaryText = remember(counts) {
        val parts = DefaultIdleMicroActions.mapNotNull { item ->
            val c = counts[item.id] ?: 0
            if (c > 0) "${item.title}×$c" else null
        }
        if (parts.isEmpty()) "空档动起来，点卡片或比 1–5 手势打卡"
        else "今日：${parts.joinToString(" · ")}"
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

    val nextUpcomingTask = remember(todayEvents, nowMs / 1000L) {
        todayEvents
            .filter { it.startMillis > nowMs }
            .minByOrNull { it.startMillis }
    }
    val nextTaskLine = if (nextUpcomingTask != null) {
        val secLeft = ((nextUpcomingTask.startMillis - nowMs) / 1000L).coerceAtLeast(0L).toInt()
        val hh = secLeft / 3600
        val mm = (secLeft % 3600) / 60
        val ss = secLeft % 60
        val remainStr = if (hh > 0) String.format(Locale.US, "%d:%02d:%02d", hh, mm, ss)
        else String.format(Locale.US, "%02d:%02d", mm, ss)
        val hmFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val rangeStr = "${hmFmt.format(Date(nextUpcomingTask.startMillis))} - ${hmFmt.format(Date(nextUpcomingTask.endMillis))}"
        "下一个：${nextUpcomingTask.title} · $rangeStr · 还有 $remainStr"
    } else {
        ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors = theme.bgBrushColors))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            pillsVisible = true
                            pillsTouchTick++
                        }
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(
                start = if (isLandscape) 22.dp else 16.dp,
                end = if (isLandscape) 22.dp else 16.dp,
                top = if (isLandscape) 14.dp else 22.dp,
                bottom = bottomPadding + 12.dp
            )
    ) {
        // 5 种截然不同的精致布局规格
        when (safeLayout) {
            1 -> IdleLayoutCenteredFiveCards(
                theme = theme,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                metaLine = metaLine,
                nextTaskLine = nextTaskLine,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                nowMs = nowMs,
                totalChecks = totalChecks,
                todayFocusBonusStr = todayFocusBonusStr,
                todayYuanStr = todayYuanStr,
                fingerState = fingerState,
                pillsVisible = pillsVisible,
                isLandscape = isLandscape,
                layoutIndex = safeLayout,
                styleIndex = styleIndex,
                customColorEnabled = customColorEnabled,
                onCheckIn = trackedCheckIn,
                onLongPressItem = { editingTargetItem = it },
                onOpenLossControl = { showLossControlDialog = true },
                onDecrement = smartDecrement,
                onCycleLayout = { wakePills(); onCycleLayout() },
                onCycleStyle = { wakePills(); onCycleStyle() }
            )
            2 -> IdleLayoutAppleTiles(
                theme = theme,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                metaLine = metaLine,
                nextTaskLine = nextTaskLine,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                nowMs = nowMs,
                totalChecks = totalChecks,
                todayFocusBonusStr = todayFocusBonusStr,
                todayYuanStr = todayYuanStr,
                fingerState = fingerState,
                pillsVisible = pillsVisible,
                isLandscape = isLandscape,
                layoutIndex = safeLayout,
                styleIndex = styleIndex,
                customColorEnabled = customColorEnabled,
                onCheckIn = trackedCheckIn,
                onLongPressItem = { editingTargetItem = it },
                onOpenLossControl = { showLossControlDialog = true },
                onDecrement = smartDecrement,
                onCycleLayout = { wakePills(); onCycleLayout() },
                onCycleStyle = { wakePills(); onCycleStyle() }
            )
            3 -> IdleLayoutEditorialVerticalClock(
                theme = theme,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                metaLine = metaLine,
                nextTaskLine = nextTaskLine,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                nowMs = nowMs,
                totalChecks = totalChecks,
                todayFocusBonusStr = todayFocusBonusStr,
                todayYuanStr = todayYuanStr,
                fingerState = fingerState,
                pillsVisible = pillsVisible,
                isLandscape = isLandscape,
                layoutIndex = safeLayout,
                styleIndex = styleIndex,
                customColorEnabled = customColorEnabled,
                onCheckIn = trackedCheckIn,
                onLongPressItem = { editingTargetItem = it },
                onOpenLossControl = { showLossControlDialog = true },
                onDecrement = smartDecrement,
                onCycleLayout = { wakePills(); onCycleLayout() },
                onCycleStyle = { wakePills(); onCycleStyle() }
            )
            4 -> IdleLayoutGestureBigButtons(
                theme = theme,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                metaLine = metaLine,
                nextTaskLine = nextTaskLine,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                nowMs = nowMs,
                totalChecks = totalChecks,
                todayFocusBonusStr = todayFocusBonusStr,
                todayYuanStr = todayYuanStr,
                fingerState = fingerState,
                pillsVisible = pillsVisible,
                isLandscape = isLandscape,
                layoutIndex = safeLayout,
                styleIndex = styleIndex,
                customColorEnabled = customColorEnabled,
                onCheckIn = trackedCheckIn,
                onLongPressItem = { editingTargetItem = it },
                onOpenLossControl = { showLossControlDialog = true },
                onDecrement = smartDecrement,
                onCycleLayout = { wakePills(); onCycleLayout() },
                onCycleStyle = { wakePills(); onCycleStyle() }
            )
            else -> IdleLayoutClassicSplit(
                theme = theme,
                clockH = clockH,
                clockM = clockM,
                clockS = clockS,
                metaLine = metaLine,
                nextTaskLine = nextTaskLine,
                summaryText = summaryText,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                nowMs = nowMs,
                totalChecks = totalChecks,
                todayFocusBonusStr = todayFocusBonusStr,
                todayYuanStr = todayYuanStr,
                categoryProgress = categoryProgress,
                fingerState = fingerState,
                pillsVisible = pillsVisible,
                isLandscape = isLandscape,
                layoutIndex = safeLayout,
                styleIndex = styleIndex,
                customColorEnabled = customColorEnabled,
                onCheckIn = trackedCheckIn,
                onLongPressItem = { editingTargetItem = it },
                onOpenLossControl = { showLossControlDialog = true },
                onDecrement = smartDecrement,
                onCycleLayout = { wakePills(); onCycleLayout() },
                onCycleStyle = { wakePills(); onCycleStyle() }
            )
        }

        editingTargetItem?.let { item ->
            HabitTargetEditDialog(
                item = item,
                currentTarget = lossAversionConfig.targets[item.id] ?: 0,
                onDismiss = { editingTargetItem = null },
                onSave = { nextTarget ->
                    val nextMap = lossAversionConfig.targets.toMutableMap()
                    nextMap[item.id] = nextTarget
                    onUpdateLossAversionConfig(lossAversionConfig.copy(targets = nextMap))
                    editingTargetItem = null
                }
            )
        }
        if (showLossControlDialog) {
            LossAversionControlDialog(
                counts = counts,
                config = lossAversionConfig,
                todayEvents = todayEvents,
                todayRecord = todayRecord,
                nowMs = nowMs,
                onUpdateConfig = onUpdateLossAversionConfig,
                onDismiss = { showLossControlDialog = false }
            )
        }

        // 顶部居中：摄像头手势自动打卡后的「5 秒撤回防误触悬浮条」
        AnimatedVisibility(
            visible = autoUndo != null && autoUndoRemainSec > 0,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(50f)
                .padding(top = 2.dp)
        ) {
            if (autoUndo != null) {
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
                        text = if (autoUndo.fingerCount > 0) "手势[${autoUndo.fingerCount}]「${autoUndo.item.title}」余额 +0.1 币" else "「${autoUndo.item.title}」余额 +0.1 币",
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
                            .clickable(onClick = onUndoAutoCheck)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "撤回 (${autoUndoRemainSec}s)",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdleBottomSwitchPills(
    theme: IdleMicroTheme,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    canUndoLast: Boolean = false,
    onUndoLast: () -> Unit = {},
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = pillsVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(theme.pillBg)
                        .border(1.dp, theme.pillBorder, RoundedCornerShape(50))
                        .clickable(onClick = onCycleLayout)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "换规格 ${layoutIndex + 1}/${IdleMicroLayoutSpecs.size}",
                        color = theme.clockSecColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(theme.pillBg)
                        .border(1.dp, theme.pillBorder, RoundedCornerShape(50))
                        .clickable(onClick = onCycleStyle)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (customColorEnabled) "手调色" else "配色 ${styleIndex + 1}/${IdleMicroThemes.size}",
                        color = theme.pillText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (canUndoLast) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x26EF4444))
                            .border(1.dp, Color(0x88EF4444), RoundedCornerShape(50))
                            .clickable(onClick = onUndoLast)
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "撤回 -0.1",
                            color = Color(0xFFDC2626),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

    }
}

// ==========================================
// 规格 1：经典双栏悬浮卡（时间与秒数同大 + 左下角升级为规格3同款蓝底今日收益高亮框）
// ==========================================
@Composable
private fun IdleLayoutClassicSplit(
    theme: IdleMicroTheme,
    clockH: String,
    clockM: String,
    clockS: String,
    metaLine: String,
    nextTaskLine: String = "",
    summaryText: String,
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    nowMs: Long = System.currentTimeMillis(),
    totalChecks: Int,
    todayFocusBonusStr: String,
    todayYuanStr: String,
    categoryProgress: Float,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    isLandscape: Boolean,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onOpenLossControl: () -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit,
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    val todayKey = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(lossAversionConfig, todayKey)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, lossAversionConfig, todayKey)
    val totalTarget = DefaultIdleMicroActions.sumOf { lossAversionConfig.targets[it.id] ?: 0 }
    val totalDoneCapped = DefaultIdleMicroActions.sumOf { item ->
        val t = lossAversionConfig.targets[item.id] ?: 0
        if (t > 0) (counts[item.id] ?: 0).coerceAtMost(t) else 0
    }
    val goalProgress = if (totalTarget > 0) (totalDoneCapped.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f) else 1f
    val cardBrush = Brush.linearGradient(
        when {
            isExemptToday -> listOf(Color(0xFF0369A1), Color(0xFF0284C7))
            pendingPenaltyTenths == 0 -> listOf(Color(0xFF15803D), Color(0xFF16A34A))
            else -> listOf(Color(0xFF991B1B), Color(0xFFDC2626))
        }
    )

    if (isLandscape) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(0.47f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(metaLine, color = theme.metaTextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$clockH:$clockM", color = theme.clockMainColor, fontSize = 68.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp, maxLines = 1, softWrap = false)
                        Text(":$clockS", color = theme.clockSecColor, fontSize = 68.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp, maxLines = 1, softWrap = false)
                    }
                    if (nextTaskLine.isNotBlank()) {
                        Text(nextTaskLine, color = theme.metaTextColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // 左下角：红绿灯损失厌恶待扣总览卡（点此开免罚/规则控制台）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(8.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBrush)
                        .clickable(onClick = onOpenLossControl)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isExemptToday -> "今日请假免罚日保护中"
                                pendingPenaltyTenths == 0 -> "今日微习惯全部达标"
                                else -> "今晚 0 点预计扣币"
                            },
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "点此设免罚",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                isExemptToday -> "免罚 0 币"
                                pendingPenaltyTenths == 0 -> "安全 ✓"
                                else -> "-${formatTenths(pendingPenaltyTenths)} 币"
                            },
                            color = Color.White,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1).sp
                        )
                        Text(
                            text = "今日 +$todayFocusBonusStr 币 · 进度 $totalDoneCapped/$totalTarget",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 5.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.26f))) {
                        val animProg by animateFloatAsState(targetValue = goalProgress, label = "catProg")
                        Box(modifier = Modifier.fillMaxWidth(animProg).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
                    }
                    Text(
                        text = if (missCount > 0 && !isExemptToday) "还差 $missCount 次全部变绿 · 长按右侧条目改保底次数" else summaryText,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                    val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                    if (target != null) onDecrement(target)
                }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
            }
            IdleActionCardPanel(
                theme = theme,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                isExemptToday = isExemptToday,
                totalChecks = totalChecks,
                modifier = Modifier.weight(0.53f).fillMaxHeight(),
                onCheckIn = onCheckIn,
                onLongPressItem = onLongPressItem,
                onDecrement = onDecrement
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(metaLine, color = theme.metaTextColor, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$clockH:$clockM", color = theme.clockMainColor, fontSize = 56.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, maxLines = 1, softWrap = false)
                    Text(":$clockS", color = theme.clockSecColor, fontSize = 56.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, maxLines = 1, softWrap = false)
                }
                if (nextTaskLine.isNotBlank()) {
                    Text(nextTaskLine, color = theme.metaTextColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBrush)
                        .clickable(onClick = onOpenLossControl)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isExemptToday -> "今日免罚日保护中 · +$todayFocusBonusStr 币"
                            pendingPenaltyTenths == 0 -> "今日安全 0 扣 · +$todayFocusBonusStr 币"
                            else -> "今晚预计扣 -${formatTenths(pendingPenaltyTenths)} 币 (差${missCount}次)"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text("免罚/规则", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            IdleActionCardPanel(
                theme = theme,
                counts = counts,
                lossAversionConfig = lossAversionConfig,
                isExemptToday = isExemptToday,
                totalChecks = totalChecks,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onCheckIn = onCheckIn,
                onLongPressItem = onLongPressItem,
                onDecrement = onDecrement
            )
            Box(modifier = Modifier.align(Alignment.CenterHorizontally)) {
                IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                    val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                    if (target != null) onDecrement(target)
                }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
            }
        }
    }
}

// ==========================================
// 规格 2：巨字居中五卡排布（顶部巨型时钟 + 下方 5 张大字饱满竖卡一字排开）
// ==========================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IdleLayoutCenteredFiveCards(
    theme: IdleMicroTheme,
    clockH: String,
    clockM: String,
    clockS: String,
    metaLine: String,
    nextTaskLine: String = "",
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    nowMs: Long = System.currentTimeMillis(),
    totalChecks: Int,
    todayFocusBonusStr: String,
    todayYuanStr: String,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    isLandscape: Boolean,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onOpenLossControl: () -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit,
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    val todayKey = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(lossAversionConfig, todayKey)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, lossAversionConfig, todayKey)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(metaLine, color = theme.metaTextColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                val pillBg = when {
                    isExemptToday -> Color(0xFF0284C7)
                    pendingPenaltyTenths == 0 -> Color(0xFF16A34A)
                    else -> Color(0xFFDC2626)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .clickable(onClick = onOpenLossControl)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = when {
                            isExemptToday -> "今日免罚保护 · +$todayFocusBonusStr 币"
                            pendingPenaltyTenths == 0 -> "今日安全 0 扣 · +$todayFocusBonusStr 币"
                            else -> "今晚预计扣 -${formatTenths(pendingPenaltyTenths)} 币 (差${missCount}次) · 设免罚"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "$clockH:$clockM",
                    color = theme.clockMainColor,
                    fontSize = if (isLandscape) 66.sp else 58.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-2).sp
                )
                Text(
                    text = ":$clockS",
                    color = theme.clockSecColor,
                    fontSize = if (isLandscape) 30.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(bottom = 10.dp, start = 2.dp)
                )
            }
                if (nextTaskLine.isNotBlank()) {
                    Text(
                        text = nextTaskLine,
                        color = theme.metaTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 中部：5 张红→橙→黄→绿渐变竖卡一字排开
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DefaultIdleMicroActions.forEachIndexed { idx, item ->
                val cnt = counts[item.id] ?: 0
                val target = lossAversionConfig.targets[item.id] ?: 0
                val miss = if (target > 0) (target - cnt).coerceAtLeast(0) else 0
                val penTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS
                val bgColor = habitProgressColor(cnt, target)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .shadow(6.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(bgColor, bgColor.copy(alpha = 0.82f))))
                        .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                        .combinedClickable(
                            onClick = { onCheckIn(item) },
                            onLongClick = { onLongPressItem(item) }
                        )
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 34.dp else 28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${idx + 1}",
                            color = Color.White,
                            fontSize = if (isLandscape) 18.sp else 15.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = if (isLandscape) 19.sp else 14.sp,
                            lineHeight = if (isLandscape) 23.sp else 18.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (target > 0) "$cnt / $target 次" else "已做 $cnt 次",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = if (isLandscape) 14.sp else 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.26f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = when {
                                target <= 0 -> "不考核"
                                miss == 0 -> "✓ 安全"
                                isExemptToday -> "免罚日"
                                else -> "扣 -${formatTenths(penTenths)}"
                            },
                            color = Color.White,
                            fontSize = if (isLandscape) 13.sp else 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                if (target != null) onDecrement(target)
            }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
        }
    }
}

// ==========================================
// 规格 3：苹果桌面磁贴风（配色不变 · 左侧放大带秒时钟与日期 + 右侧大字精致磁贴 + 放大今日收益）
// ==========================================
@Composable
private fun IdleLayoutAppleTiles(
    theme: IdleMicroTheme,
    clockH: String,
    clockM: String,
    clockS: String,
    metaLine: String,
    nextTaskLine: String = "",
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    nowMs: Long = System.currentTimeMillis(),
    totalChecks: Int,
    todayFocusBonusStr: String,
    todayYuanStr: String,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    isLandscape: Boolean,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onOpenLossControl: () -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit,
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    val todayKey = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(lossAversionConfig, todayKey)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, lossAversionConfig, todayKey)
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧极简纯时钟区：顶部放大日期 + 居中单行大号 时:分:秒（右下角已有今日收益卡，左侧不再重复）
        Column(
            modifier = Modifier.weight(if (isLandscape) 0.39f else 0.42f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = metaLine,
                color = theme.metaTextColor,
                fontSize = if (isLandscape) 17.sp else 14.sp,
                lineHeight = if (isLandscape) 22.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "$clockH:$clockM",
                    color = theme.clockMainColor,
                    fontSize = if (isLandscape) 70.sp else 46.sp,
                    lineHeight = if (isLandscape) 72.sp else 48.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-2.5).sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = ":$clockS",
                    color = theme.clockSecColor,
                    fontSize = if (isLandscape) 48.sp else 32.sp,
                    lineHeight = if (isLandscape) 50.sp else 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.5).sp,
                    modifier = Modifier.padding(bottom = if (isLandscape) 6.dp else 3.dp, start = 2.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
                if (nextTaskLine.isNotBlank()) {
                    Text(
                        text = nextTaskLine,
                        color = theme.metaTextColor,
                        fontSize = if (isLandscape) 12.sp else 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                if (target != null) onDecrement(target)
            }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
        }

        // 右侧 2 行 × 3 列：5 个红→橙→黄→绿损失厌恶渐变方块 + 第 6 格待扣/免罚控制卡
        Column(
            modifier = Modifier.weight(if (isLandscape) 0.61f else 0.58f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DefaultIdleMicroActions.take(3).forEachIndexed { idx, item ->
                    AppleTileCell(
                        num = idx + 1,
                        item = item,
                        cnt = counts[item.id] ?: 0,
                        target = lossAversionConfig.targets[item.id] ?: 0,
                        isExemptToday = isExemptToday,
                        isLandscape = isLandscape,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onCheckIn = onCheckIn,
                        onLongPress = onLongPressItem
                    )
                }
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DefaultIdleMicroActions.drop(3).forEachIndexed { idx, item ->
                    AppleTileCell(
                        num = idx + 4,
                        item = item,
                        cnt = counts[item.id] ?: 0,
                        target = lossAversionConfig.targets[item.id] ?: 0,
                        isExemptToday = isExemptToday,
                        isLandscape = isLandscape,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onCheckIn = onCheckIn,
                        onLongPress = onLongPressItem
                    )
                }
                // 第 6 格：损失厌恶待扣总览 + 一键进入请假免罚日/规则设置
                val sixthGrad = when {
                    isExemptToday -> listOf(Color(0xFF0369A1), Color(0xFF0284C7))
                    pendingPenaltyTenths == 0 -> listOf(Color(0xFF15803D), Color(0xFF16A34A))
                    else -> listOf(Color(0xFF991B1B), Color(0xFFB91C1C))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .shadow(6.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(sixthGrad))
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenLossControl)
                        .padding(13.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            isExemptToday -> "今日免罚日"
                            pendingPenaltyTenths == 0 -> "今日全部达标"
                            else -> "今晚预计扣币"
                        },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = if (isLandscape) 13.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                isExemptToday -> "免罚 0 币"
                                pendingPenaltyTenths == 0 -> "安全 ✓"
                                else -> "-${formatTenths(pendingPenaltyTenths)}"
                            },
                            color = Color.White,
                            fontSize = if (isLandscape) 32.sp else 24.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "今日 +$todayFocusBonusStr 币" + if (missCount > 0 && !isExemptToday) " · 差${missCount}次" else "",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = if (isLandscape) 12.sp else 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "点此设免罚 / 规则",
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = if (isLandscape) 11.sp else 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppleTileCell(
    num: Int,
    item: IdleMicroActionItem,
    cnt: Int,
    target: Int,
    isExemptToday: Boolean,
    isLandscape: Boolean,
    modifier: Modifier,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPress: (IdleMicroActionItem) -> Unit
) {
    val bgColor = habitProgressColor(cnt, target)
    val miss = if (target > 0) (target - cnt).coerceAtLeast(0) else 0
    val penaltyTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS
    val progress = if (target > 0) (cnt.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 1f
    Column(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(bgColor, bgColor.copy(alpha = 0.82f))))
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = { onCheckIn(item) },
                onLongClick = { onLongPress(item) }
            )
            .padding(13.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (isLandscape) 26.dp else 22.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$num",
                    color = Color.White,
                    fontSize = if (isLandscape) 14.sp else 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.26f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = when {
                        target <= 0 -> "不考核"
                        miss == 0 -> "✓ 安全"
                        isExemptToday -> "免罚日"
                        else -> "-${formatTenths(penaltyTenths)}"
                    },
                    color = Color.White,
                    fontSize = if (isLandscape) 11.sp else 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
        Text(
            text = item.title,
            color = Color.White,
            fontSize = if (isLandscape) 18.sp else 14.sp,
            lineHeight = if (isLandscape) 21.sp else 18.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (target > 0) "$cnt / $target 次" else "已做 $cnt 次",
                    color = Color.White,
                    fontSize = if (isLandscape) 14.sp else 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "长按设次数",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 9.sp
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.24f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.92f))
                )
            }
        }
    }
}

// ==========================================
// 规格 4：极简杂志竖排大钟（超大艺术双行小时/分钟 + 右侧放大极简线条列表）
// ==========================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IdleLayoutEditorialVerticalClock(
    theme: IdleMicroTheme,
    clockH: String,
    clockM: String,
    clockS: String,
    metaLine: String,
    nextTaskLine: String = "",
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    nowMs: Long = System.currentTimeMillis(),
    totalChecks: Int,
    todayFocusBonusStr: String,
    todayYuanStr: String,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    isLandscape: Boolean,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onOpenLossControl: () -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit,
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    val todayKey = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(lossAversionConfig, todayKey)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, lossAversionConfig, todayKey)

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(0.40f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(metaLine, color = theme.metaTextColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy((-14).dp)) {
                Text(clockH, color = theme.clockMainColor, fontSize = if (isLandscape) 92.sp else 68.sp, fontWeight = FontWeight.Black, lineHeight = if (isLandscape) 90.sp else 66.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(clockM, color = theme.clockSecColor, fontSize = if (isLandscape) 92.sp else 68.sp, fontWeight = FontWeight.Black, lineHeight = if (isLandscape) 90.sp else 66.sp)
                    Text(":$clockS", color = theme.metaTextColor, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 14.dp, start = 4.dp))
                }
            }
                if (nextTaskLine.isNotBlank()) {
                    Text(
                        text = nextTaskLine,
                        color = theme.metaTextColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val pillBg = when {
                    isExemptToday -> Color(0xFF0284C7)
                    pendingPenaltyTenths == 0 -> Color(0xFF16A34A)
                    else -> Color(0xFFDC2626)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .clickable(onClick = onOpenLossControl)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = when {
                            isExemptToday -> "免罚日保护 · +$todayFocusBonusStr 币"
                            pendingPenaltyTenths == 0 -> "今日安全 ✓ · +$todayFocusBonusStr 币"
                            else -> "预计扣 -${formatTenths(pendingPenaltyTenths)} 币 (差${missCount}次) · 设免罚"
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                    val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                    if (target != null) onDecrement(target)
                }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
            }
        }

        Column(
            modifier = Modifier
                .weight(0.60f)
                .fillMaxHeight()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DefaultIdleMicroActions.forEachIndexed { idx, item ->
                val cnt = counts[item.id] ?: 0
                val target = lossAversionConfig.targets[item.id] ?: 0
                val miss = if (target > 0) (target - cnt).coerceAtLeast(0) else 0
                val penTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS
                val bgColor = habitProgressColor(cnt, target)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(bgColor, bgColor.copy(alpha = 0.82f))))
                        .border(1.2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = { onCheckIn(item) },
                            onLongClick = { onLongPressItem(item) }
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Text("0${idx + 1}", color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Column {
                            Text(item.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (target > 0) "$cnt / $target 次 · 长按设次数" else "已做 $cnt 次 · 长按设次数", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.26f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = when {
                                target <= 0 -> "不考核"
                                miss == 0 -> "✓ 安全"
                                isExemptToday -> "免罚日"
                                else -> "扣 -${formatTenths(penTenths)}"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 规格 5：手势交互大按钮版（红→橙→黄→绿损失厌恶渐变 + 摄像头比 1~5 手势）
// ==========================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IdleLayoutGestureBigButtons(
    theme: IdleMicroTheme,
    clockH: String,
    clockM: String,
    clockS: String,
    metaLine: String,
    nextTaskLine: String = "",
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    nowMs: Long = System.currentTimeMillis(),
    totalChecks: Int,
    todayFocusBonusStr: String,
    todayYuanStr: String,
    fingerState: IdleFingerDetectState,
    pillsVisible: Boolean,
    isLandscape: Boolean,
    layoutIndex: Int,
    styleIndex: Int,
    customColorEnabled: Boolean,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onOpenLossControl: () -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit,
    onCycleLayout: () -> Unit,
    onCycleStyle: () -> Unit
) {
    val todayKey = remember(nowMs / 60_000L) { LossAversionStore.todayKey(nowMs) }
    val isExemptToday = LossAversionStore.isTodayExempt(lossAversionConfig, todayKey)
    val (missCount, pendingPenaltyTenths) = LossAversionStore.calcPendingMicroPenaltyTenths(counts, lossAversionConfig, todayKey)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(theme.panelBg)
                .border(1.dp, theme.panelBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$clockH:$clockM:$clockS", color = theme.clockMainColor, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Text(metaLine, color = theme.metaTextColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
                if (nextTaskLine.isNotBlank()) {
                    Text(
                        text = nextTaskLine,
                        color = theme.metaTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val pillBg = when {
                isExemptToday -> Color(0xFF0284C7)
                pendingPenaltyTenths == 0 -> Color(0xFF16A34A)
                else -> Color(0xFFDC2626)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pillBg)
                    .clickable(onClick = onOpenLossControl)
                    .padding(horizontal = 13.dp, vertical = 6.dp)
            ) {
                Text(
                    text = when {
                        isExemptToday -> "今日免罚日 · +$todayFocusBonusStr 币"
                        pendingPenaltyTenths == 0 -> "今日安全 0 扣 · +$todayFocusBonusStr 币"
                        else -> "待扣 -${formatTenths(pendingPenaltyTenths)} 币 (差${missCount}次) · 设免罚"
                    },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DefaultIdleMicroActions.forEachIndexed { idx, item ->
                val num = idx + 1
                val cnt = counts[item.id] ?: 0
                val target = lossAversionConfig.targets[item.id] ?: 0
                val miss = if (target > 0) (target - cnt).coerceAtLeast(0) else 0
                val penTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS
                val bgColor = habitProgressColor(cnt, target)
                val isFingerTargeting = fingerState.active && fingerState.detectedFingers == num
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .shadow(if (isFingerTargeting) 12.dp else 6.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(listOf(bgColor, bgColor.copy(alpha = 0.82f))))
                        .border(
                            width = if (isFingerTargeting) 3.dp else 1.5.dp,
                            color = if (isFingerTargeting) Color.White else Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .combinedClickable(
                            onClick = { onCheckIn(item) },
                            onLongClick = { onLongPressItem(item) }
                        )
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.26f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("比 $num 指", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = if (isLandscape) 18.sp else 14.sp,
                        lineHeight = if (isLandscape) 22.sp else 18.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (target > 0) "$cnt / $target 次" else "已做 $cnt 次",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = when {
                                target <= 0 -> "不考核"
                                miss == 0 -> "✓ 安全"
                                isExemptToday -> "免罚日"
                                else -> "扣 -${formatTenths(penTenths)}"
                            },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IdleBottomSwitchPills(theme, layoutIndex, styleIndex, customColorEnabled, fingerState, pillsVisible, canUndoLast = totalChecks > 0, onUndoLast = {
                val target = DefaultIdleMicroActions.lastOrNull { (counts[it.id] ?: 0) > 0 }
                if (target != null) onDecrement(target)
            }, onCycleLayout = onCycleLayout, onCycleStyle = onCycleStyle)
            Text("总打卡 $totalChecks 次 · 长按卡片设保底", color = theme.metaTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun IdleActionCardPanel(
    theme: IdleMicroTheme,
    counts: Map<String, Int>,
    lossAversionConfig: LossAversionConfig = LossAversionConfig(),
    isExemptToday: Boolean = false,
    totalChecks: Int,
    modifier: Modifier = Modifier,
    onCheckIn: (IdleMicroActionItem) -> Unit,
    onLongPressItem: (IdleMicroActionItem) -> Unit = {},
    onDecrement: (IdleMicroActionItem) -> Unit
) {
    Column(
        modifier = modifier
            .shadow(if (theme.isLight) 10.dp else 16.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x33000000))
            .clip(RoundedCornerShape(24.dp))
            .background(theme.panelBg)
            .border(1.dp, theme.panelBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "微习惯 · 点打卡消红字 · 长按改保底",
                color = theme.panelHeaderColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            val safeCnt = DefaultIdleMicroActions.count {
                val t = lossAversionConfig.targets[it.id] ?: 0
                t <= 0 || (counts[it.id] ?: 0) >= t
            }
            Text(
                text = "达标 $safeCnt / ${DefaultIdleMicroActions.size}",
                color = theme.clockSecColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DefaultIdleMicroActions.forEachIndexed { idx, item ->
                IdleActionRow(
                    fingerNum = idx + 1,
                    item = item,
                    count = counts[item.id] ?: 0,
                    target = lossAversionConfig.targets[item.id] ?: 0,
                    isExemptToday = isExemptToday,
                    onCheckIn = { onCheckIn(item) },
                    onLongPress = { onLongPressItem(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IdleActionRow(
    fingerNum: Int,
    item: IdleMicroActionItem,
    count: Int,
    target: Int,
    isExemptToday: Boolean,
    onCheckIn: () -> Unit,
    onLongPress: () -> Unit
) {
    val bgColor = habitProgressColor(count, target)
    val miss = if (target > 0) (target - count).coerceAtLeast(0) else 0
    val penTenths = miss * LossAversionStore.MICRO_PENALTY_TENTHS_PER_MISS

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(bgColor, bgColor.copy(alpha = 0.82f))))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onCheckIn,
                onLongClick = onLongPress
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text("$fingerNum", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (target > 0) "$count / $target 次" else "已做 $count 次",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.26f))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = when {
                    target <= 0 -> "不考核"
                    miss == 0 -> "✓ 安全"
                    isExemptToday -> "免罚日"
                    else -> "扣 -${formatTenths(penTenths)}"
                },
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
