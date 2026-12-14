package com.focusflow.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

data class FocusRewardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val cost: Int = 1,
    val costTenths: Int = cost * 10, // 10 = 1.0 专注币，1 = 0.1 专注币
    val countdownMinutes: Int = 0, // >0 表示兑换后直接自动启动对应分钟倒计时
    val priceTag: String = "",
    val badgeColor: Color,
    val isClothingTier: Boolean = false,
    val planTitle: String = ""
)

data class RewardRedemptionRecord(
    val id: String,
    val itemId: String,
    val title: String,
    val cost: Int = 1,
    val costTenths: Int = cost * 10,
    val dateKey: String,
    val timeStr: String,
    val timestampMs: Long
)

data class RewardStoreTheme(
    val name: String,
    val isLight: Boolean,
    val bgColors: List<Color>,
    val cardBg: Color,
    val cardBorder: Color,
    val heroBg: List<Color>,
    val heroText: Color,
    val heroSubText: Color,
    val titleColor: Color,
    val subColor: Color,
    val accentColor: Color,
    val accentOnColor: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val pillText: Color,
    val progressTrack: Color,
    val unlockedBg: Color,
    val lockedBg: Color,
    val lockedText: Color
)

val RewardStoreThemes: List<RewardStoreTheme> = listOf(
    // 1. 极简纯白金卡（默认）
    RewardStoreTheme(
        name = "1. 纯白金卡",
        isLight = true,
        bgColors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F7FB)),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE5E7EB),
        heroBg = listOf(Color(0xFF18181B), Color(0xFF27272A)),
        heroText = Color(0xFFFEF3C7),
        heroSubText = Color(0xFFD4D4D8),
        titleColor = Color(0xFF111827),
        subColor = Color(0xFF6B7280),
        accentColor = Color(0xFFD97706),
        accentOnColor = Color(0xFFFFFFFF),
        pillBg = Color(0xFFF3F4F6),
        pillBorder = Color(0xFFD1D5DB),
        pillText = Color(0xFF374151),
        progressTrack = Color(0xFFE5E7EB),
        unlockedBg = Color(0xFF10B981),
        lockedBg = Color(0xFFF3F4F6),
        lockedText = Color(0xFF9CA3AF)
    ),
    // 2. 奶油复古小铺
    RewardStoreTheme(
        name = "2. 奶油小铺",
        isLight = true,
        bgColors = listOf(Color(0xFFFDFBF7), Color(0xFFF5EFE2)),
        cardBg = Color(0xFFFFFEFA),
        cardBorder = Color(0xFFE8DFCE),
        heroBg = listOf(Color(0xFF5C3D2E), Color(0xFF7D533E)),
        heroText = Color(0xFFFFF8EB),
        heroSubText = Color(0xFFEBD9C5),
        titleColor = Color(0xFF2C241E),
        subColor = Color(0xFF786B5D),
        accentColor = Color(0xFFC2410C),
        accentOnColor = Color(0xFFFFFFFF),
        pillBg = Color(0xFFF4EDE0),
        pillBorder = Color(0xFFDFD2BB),
        pillText = Color(0xFF5C4B3B),
        progressTrack = Color(0xFFE8DFCE),
        unlockedBg = Color(0xFF15803D),
        lockedBg = Color(0xFFF4EDE0),
        lockedText = Color(0xFF9C8B7A)
    ),
    // 3. 薄荷清新账本
    RewardStoreTheme(
        name = "3. 薄荷清新",
        isLight = true,
        bgColors = listOf(Color(0xFFF2FAF5), Color(0xFFE5F4EB)),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFCBE6D6),
        heroBg = listOf(Color(0xFF065F46), Color(0xFF047857)),
        heroText = Color(0xFFECFDF5),
        heroSubText = Color(0xFFA7F3D0),
        titleColor = Color(0xFF0F2E22),
        subColor = Color(0xFF4B7562),
        accentColor = Color(0xFF059669),
        accentOnColor = Color(0xFFFFFFFF),
        pillBg = Color(0xFFE1F4E9),
        pillBorder = Color(0xFFB7DEC8),
        pillText = Color(0xFF1E563F),
        progressTrack = Color(0xFFD1EAD9),
        unlockedBg = Color(0xFF059669),
        lockedBg = Color(0xFFECF7F0),
        lockedText = Color(0xFF7DA390)
    ),
    // 4. 苹果冰霜白蓝
    RewardStoreTheme(
        name = "4. 苹果冰霜",
        isLight = true,
        bgColors = listOf(Color(0xFFF2F5FA), Color(0xFFE8EEF7)),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFD7E0EC),
        heroBg = listOf(Color(0xFF0F172A), Color(0xFF1E3A8A)),
        heroText = Color(0xFFFFFFFF),
        heroSubText = Color(0xFFBFDBFE),
        titleColor = Color(0xFF0F172A),
        subColor = Color(0xFF64748B),
        accentColor = Color(0xFF007AFF),
        accentOnColor = Color(0xFFFFFFFF),
        pillBg = Color(0xFFFFFFFF),
        pillBorder = Color(0xFFCBD5E1),
        pillText = Color(0xFF334155),
        progressTrack = Color(0xFFE2E8F0),
        unlockedBg = Color(0xFF007AFF),
        lockedBg = Color(0xFFF1F5F9),
        lockedText = Color(0xFF94A3B8)
    ),
    // 5. 暗夜黑金尊享
    RewardStoreTheme(
        name = "5. 暗夜黑金",
        isLight = false,
        bgColors = listOf(Color(0xFF0A0A0D), Color(0xFF141419)),
        cardBg = Color(0xFF17171D),
        cardBorder = Color(0xFF2B2822),
        heroBg = listOf(Color(0xFF292112), Color(0xFF1C170E)),
        heroText = Color(0xFFFDE68A),
        heroSubText = Color(0xFFD6C39A),
        titleColor = Color(0xFFF5F5F7),
        subColor = Color(0xFF9CA3AF),
        accentColor = Color(0xFFF59E0B),
        accentOnColor = Color(0xFF1A1404),
        pillBg = Color(0xFF22222A),
        pillBorder = Color(0xFF3A3528),
        pillText = Color(0xFFE5D4AE),
        progressTrack = Color(0xFF2A2A33),
        unlockedBg = Color(0xFFF59E0B),
        lockedBg = Color(0xFF23232B),
        lockedText = Color(0xFF6B7280)
    ),
    // 6. 深海霓虹蓝
    RewardStoreTheme(
        name = "6. 深海霓虹",
        isLight = false,
        bgColors = listOf(Color(0xFF07111F), Color(0xFF0D1D33)),
        cardBg = Color(0xFF10223A),
        cardBorder = Color(0xFF1F3B61),
        heroBg = listOf(Color(0xFF0C4A6E), Color(0xFF1E3A5F)),
        heroText = Color(0xFFE0F2FE),
        heroSubText = Color(0xFF7DD3FC),
        titleColor = Color(0xFFF0F9FF),
        subColor = Color(0xFF93C5FD),
        accentColor = Color(0xFF38BDF8),
        accentOnColor = Color(0xFF082F49),
        pillBg = Color(0xFF162D4C),
        pillBorder = Color(0xFF274973),
        pillText = Color(0xFFBAE6FD),
        progressTrack = Color(0xFF1B3354),
        unlockedBg = Color(0xFF22D3EE),
        lockedBg = Color(0xFF162B47),
        lockedText = Color(0xFF6488B2)
    ),
    // 7. 复古抹茶森林
    RewardStoreTheme(
        name = "7. 抹茶森林",
        isLight = false,
        bgColors = listOf(Color(0xFF0B1712), Color(0xFF13261E)),
        cardBg = Color(0xFF162C22),
        cardBorder = Color(0xFF254738),
        heroBg = listOf(Color(0xFF14532D), Color(0xFF1B3A2B)),
        heroText = Color(0xFFDCFCE7),
        heroSubText = Color(0xFF86EFAC),
        titleColor = Color(0xFFECFDF5),
        subColor = Color(0xFF9BC2AF),
        accentColor = Color(0xFF34D399),
        accentOnColor = Color(0xFF062C1E),
        pillBg = Color(0xFF1D392C),
        pillBorder = Color(0xFF2D5543),
        pillText = Color(0xFFA7F3D0),
        progressTrack = Color(0xFF224234),
        unlockedBg = Color(0xFF34D399),
        lockedBg = Color(0xFF1C352A),
        lockedText = Color(0xFF6E9985)
    ),
    // 8. 暖橘落日影院
    RewardStoreTheme(
        name = "8. 落日影院",
        isLight = false,
        bgColors = listOf(Color(0xFF191112), Color(0xFF261719)),
        cardBg = Color(0xFF2B1B1E),
        cardBorder = Color(0xFF472D32),
        heroBg = listOf(Color(0xFF7C2D12), Color(0xFF9A3412)),
        heroText = Color(0xFFFFEDD5),
        heroSubText = Color(0xFFFDBA74),
        titleColor = Color(0xFFFFF7ED),
        subColor = Color(0xFFD6B4AE),
        accentColor = Color(0xFFFB923C),
        accentOnColor = Color(0xFF2A1205),
        pillBg = Color(0xFF3A2327),
        pillBorder = Color(0xFF5A373D),
        pillText = Color(0xFFFED7AA),
        progressTrack = Color(0xFF41282D),
        unlockedBg = Color(0xFFFB923C),
        lockedBg = Color(0xFF352125),
        lockedText = Color(0xFF9E7B76)
    )
)

// 自由时长兑换可选用途标签（点选后再点下方时长，直接写入倒计时与日历）
val FreeTimePurposes: List<String> = listOf(
    "看闲书",
    "自由放松",
    "随便复习",
    "干点正事",
    "拿快递",
    "刷手机",
    "外出办事",
    "整理收拾"
)

// 自由时长兑换（10~60 分钟六档：每 10 分钟 = 0.1 专注币，兑换后直接开始倒计时）
val FocusTimeTiers: List<FocusRewardItem> = listOf(
    FocusRewardItem(
        id = "free_time_10m",
        title = "自由放松 / 看闲书 10 分钟",
        subtitle = "换完直接倒数 10 分钟",
        cost = 0,
        costTenths = 1,
        countdownMinutes = 10,
        priceTag = "10分钟",
        badgeColor = Color(0xFF0EA5E9)
    ),
    FocusRewardItem(
        id = "free_time_20m",
        title = "自由放松 / 看闲书 20 分钟",
        subtitle = "换完直接倒数 20 分钟",
        cost = 0,
        costTenths = 2,
        countdownMinutes = 20,
        priceTag = "20分钟",
        badgeColor = Color(0xFF06B6D4)
    ),
    FocusRewardItem(
        id = "free_time_30m",
        title = "自由放松 / 看闲书 30 分钟",
        subtitle = "换完直接倒数 30 分钟",
        cost = 0,
        costTenths = 3,
        countdownMinutes = 30,
        priceTag = "30分钟",
        badgeColor = Color(0xFF8B5CF6)
    ),
    FocusRewardItem(
        id = "free_time_40m",
        title = "自由放松 / 看闲书 40 分钟",
        subtitle = "换完直接倒数 40 分钟",
        cost = 0,
        costTenths = 4,
        countdownMinutes = 40,
        priceTag = "40分钟",
        badgeColor = Color(0xFF6366F1)
    ),
    FocusRewardItem(
        id = "free_time_50m",
        title = "自由放松 / 看闲书 50 分钟",
        subtitle = "换完直接倒数 50 分钟",
        cost = 0,
        costTenths = 5,
        countdownMinutes = 50,
        priceTag = "50分钟",
        badgeColor = Color(0xFFEC4899)
    ),
    FocusRewardItem(
        id = "free_time_60m",
        title = "自由放松 / 看闲书 60 分钟",
        subtitle = "换完直接倒数 60 分钟",
        cost = 0,
        costTenths = 6,
        countdownMinutes = 60,
        priceTag = "60分钟",
        badgeColor = Color(0xFFF59E0B)
    )
)

val FocusDailyRewards: List<FocusRewardItem> = listOf(
    FocusRewardItem(
        id = "tv_episode",
        title = "看一集电视剧",
        subtitle = "放松追剧 · 0.5 专注币解锁（不自动倒计时）",
        cost = 0,
        costTenths = 5,
        countdownMinutes = 0,
        badgeColor = Color(0xFF3B82F6)
    ),
    FocusRewardItem(
        id = "youtube_40m",
        title = "刷 40 分钟油管 (YouTube)",
        subtitle = "自由刷收藏视频 · 0.4 专注币，兑换后直接倒数 40 分钟",
        cost = 0,
        costTenths = 4,
        countdownMinutes = 40,
        badgeColor = Color(0xFFEF4444)
    ),
    FocusRewardItem(
        id = "drink_bottle",
        title = "喝一瓶喜欢的饮料",
        subtitle = "冰饮 / 奶茶 / 咖啡 · 0.5 专注币解锁",
        cost = 0,
        costTenths = 5,
        countdownMinutes = 0,
        badgeColor = Color(0xFF06B6D4)
    ),
    FocusRewardItem(
        id = "tastien_burger",
        title = "吃一个塔斯汀汉堡",
        subtitle = "香脆中国汉堡 · 3 专注币解锁",
        cost = 3,
        costTenths = 30,
        countdownMinutes = 0,
        badgeColor = Color(0xFFF59E0B)
    )
)

// 买一件衣服（平均 8 元 ≈ 1 个专注块，40~80 元五档清晰分档）
val FocusClothingTiers: List<FocusRewardItem> = listOf(
    FocusRewardItem(
        id = "cloth_40",
        title = "买一件衣服（40元档）",
        subtitle = "均价 8 元/块 · 5 × 8 = 40 元",
        cost = 5,
        priceTag = "¥40",
        badgeColor = Color(0xFF10B981),
        isClothingTier = true
    ),
    FocusRewardItem(
        id = "cloth_50",
        title = "买一件衣服（50元档）",
        subtitle = "约 8 元/块 · 6 块解锁 50 元档",
        cost = 6,
        priceTag = "¥50",
        badgeColor = Color(0xFF059669),
        isClothingTier = true
    ),
    FocusRewardItem(
        id = "cloth_60",
        title = "买一件衣服（60元档）",
        subtitle = "约 8 元/块 · 8 块解锁 60 元档",
        cost = 8,
        priceTag = "¥60",
        badgeColor = Color(0xFF0EA5E9),
        isClothingTier = true
    ),
    FocusRewardItem(
        id = "cloth_70",
        title = "买一件衣服（70元档）",
        subtitle = "约 8 元/块 · 9 块解锁 70 元档",
        cost = 9,
        priceTag = "¥70",
        badgeColor = Color(0xFF6366F1),
        isClothingTier = true
    ),
    FocusRewardItem(
        id = "cloth_80",
        title = "买一件衣服（80元档）",
        subtitle = "均价 8 元/块 · 10 × 8 = 80 元",
        cost = 10,
        priceTag = "¥80",
        badgeColor = Color(0xFFEC4899),
        isClothingTier = true
    )
)

val RewardLayoutSpecs: List<String> = listOf(
    "经典卡片流",
    "苹果磁贴矩阵",
    "极简清单速兑",
    "大字双栏控制台"
)

object FocusRewardStore {
    private const val PREF_NAME = "focus_reward_store_v1"
    private const val KEY_RECORDS = "redemption_records_json"
    private const val KEY_THEME = "reward_theme_idx"
    private const val KEY_LAYOUT = "reward_layout_idx"
    private const val KEY_FREE_TIME_PURPOSE = "free_time_purpose_idx"
    private const val KEY_COINS_PER_HOUR_TENTHS = "coins_per_hour_tenths"

    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val hmFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun todayKey(): String = dayFmt.format(Date())

    fun loadThemeIndex(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_THEME, 0).coerceIn(0, RewardStoreThemes.lastIndex)
    }

    fun saveThemeIndex(context: Context, index: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME, index.coerceIn(0, RewardStoreThemes.lastIndex))
            .apply()
    }

    fun loadLayoutIndex(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_LAYOUT, 0).coerceIn(0, RewardLayoutSpecs.lastIndex)
    }

    fun saveLayoutIndex(context: Context, index: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAYOUT, index.coerceIn(0, RewardLayoutSpecs.lastIndex))
            .apply()
    }

    fun loadFreeTimePurposeIndex(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_FREE_TIME_PURPOSE, 0).coerceIn(0, FreeTimePurposes.lastIndex)
    }

    fun saveFreeTimePurposeIndex(context: Context, index: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_FREE_TIME_PURPOSE, index.coerceIn(0, FreeTimePurposes.lastIndex))
            .apply()
    }

    /** 自定义 1 小时专注 = X 专注币（tenths：10=1.0, 15=1.5, 20=2.0, 30=3.0, 40=4.0, 50=5.0） */
    fun loadCoinsPerHourTenths(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_COINS_PER_HOUR_TENTHS, 10).coerceIn(5, 100)
    }

    fun saveCoinsPerHourTenths(context: Context, tenths: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_COINS_PER_HOUR_TENTHS, tenths.coerceIn(5, 100))
            .apply()
    }

    fun loadRecords(context: Context): List<RewardRedemptionRecord> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<RewardRedemptionRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val legacyCost = obj.optInt("cost", 1).coerceAtLeast(0)
                val ct = obj.optInt("costTenths", legacyCost * 10).coerceAtLeast(1)
                list.add(
                    RewardRedemptionRecord(
                        id = obj.optString("id"),
                        itemId = obj.optString("itemId"),
                        title = obj.optString("title"),
                        cost = legacyCost,
                        costTenths = ct,
                        dateKey = obj.optString("dateKey"),
                        timeStr = obj.optString("timeStr"),
                        timestampMs = obj.optLong("timestampMs", 0L)
                    )
                )
            }
            list.sortedByDescending { it.timestampMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecords(context: Context, records: List<RewardRedemptionRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            val obj = JSONObject()
            obj.put("id", r.id)
            obj.put("itemId", r.itemId)
            obj.put("title", r.title)
            obj.put("cost", r.cost)
            obj.put("costTenths", r.costTenths)
            obj.put("dateKey", r.dateKey)
            obj.put("timeStr", r.timeStr)
            obj.put("timestampMs", r.timestampMs)
            arr.put(obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }

    fun createRecord(item: FocusRewardItem): RewardRedemptionRecord {
        val now = System.currentTimeMillis()
        val d = Date(now)
        return RewardRedemptionRecord(
            id = "rw_${now}_${item.id}",
            itemId = item.id,
            title = item.title,
            cost = item.cost,
            costTenths = item.costTenths,
            dateKey = dayFmt.format(d),
            timeStr = hmFmt.format(d),
            timestampMs = now
        )
    }
}

fun formatTenths(tenths: Int): String {
    val safe = tenths.coerceAtLeast(0)
    return if (safe % 10 == 0) "${safe / 10}" else "${safe / 10}.${safe % 10}"
}

fun formatYuanFromTenths(tenths: Int): String {
    val centsTenths = tenths.coerceAtLeast(0) * 8 // 0.1 块 = 0.8 元 -> tenths * 8 角
    return if (centsTenths % 10 == 0) "${centsTenths / 10}" else "${centsTenths / 10}.${centsTenths % 10}"
}

val CoinRatePresetsTenths: List<Int> = listOf(10, 15, 20, 30, 40, 50)

@Composable
fun FocusRewardScreen(
    deepWorkRecords: Map<String, DeepWorkDayRecord>,
    redemptions: List<RewardRedemptionRecord>,
    totalMicroChecks: Int = 0,
    todayMicroChecks: Int = 0,
    coinsPerHourTenths: Int = 10,
    themeIndex: Int,
    bottomPad: Dp,
    onSelectTheme: (Int) -> Unit,
    onChangeCoinsPerHourTenths: (Int) -> Unit = {},
    onRedeem: (FocusRewardItem) -> Unit,
    onUndoRedemption: (RewardRedemptionRecord) -> Unit,
    onGoScoreboard: () -> Unit,
    onGoHabits: () -> Unit = {}
) {
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    val safeThemeIdx = themeIndex.coerceIn(0, RewardStoreThemes.lastIndex)
    val theme = RewardStoreThemes[safeThemeIdx]
    val context = LocalContext.current
    var showSkinPicker by remember { mutableStateOf(false) }
    var layoutIndex by remember { mutableIntStateOf(FocusRewardStore.loadLayoutIndex(context)) }
    var selectedPurposeIndex by remember { mutableIntStateOf(FocusRewardStore.loadFreeTimePurposeIndex(context)) }

    val todayKey = remember { FocusRewardStore.todayKey() }
    val safeRateTenths = coinsPerHourTenths.coerceIn(5, 100)
    val todayEarnedTenths = (deepWorkRecords[todayKey]?.completedHours?.size ?: 0) * safeRateTenths + todayMicroChecks
    val totalEarnedTenths = remember(deepWorkRecords, totalMicroChecks, safeRateTenths) {
        deepWorkRecords.values.sumOf { it.completedHours.size } * safeRateTenths + totalMicroChecks
    }
    val totalSpentTenths = remember(redemptions) {
        redemptions.sumOf { it.costTenths }
    }
    val availableTenths = (totalEarnedTenths - totalSpentTenths).coerceAtLeast(0)
    val todayRedemptions = remember(redemptions, todayKey) {
        redemptions.filter { it.dateKey == todayKey }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(theme.bgColors))
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (isLandscape) 22.dp else 16.dp,
                end = if (isLandscape) 22.dp else 16.dp,
                top = if (isLandscape) 12.dp else 18.dp,
                bottom = bottomPad + 18.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 顶部标题栏 + 换皮肤按钮
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "专注奖励兑换台",
                            fontSize = if (isLandscape) 20.sp else 22.sp,
                            fontWeight = FontWeight.Black,
                            color = theme.titleColor
                        )
                        Text(
                            text = "1 小时专注 = ${formatTenths(safeRateTenths)} 专注币 · 1 次微行动 = 0.1 币",
                            fontSize = 11.sp,
                            color = theme.subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.pillBg)
                                .border(1.dp, theme.pillBorder, RoundedCornerShape(50))
                                .clickable(onClick = onGoHabits)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("喝水台", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = theme.pillText)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.pillBg)
                                .border(1.dp, theme.pillBorder, RoundedCornerShape(50))
                                .clickable(onClick = onGoScoreboard)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("记分板", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = theme.pillText)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.pillBg)
                                .border(1.dp, theme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .clickable {
                                    val next = (layoutIndex + 1) % RewardLayoutSpecs.size
                                    layoutIndex = next
                                    FocusRewardStore.saveLayoutIndex(context, next)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "规格 ${layoutIndex + 1}/${RewardLayoutSpecs.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = theme.accentColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.accentColor)
                                .clickable { showSkinPicker = !showSkinPicker }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "换皮肤 ${safeThemeIdx + 1}/${RewardStoreThemes.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.accentOnColor
                            )
                        }
                    }
                }
            }

            // 2. 展开式 8 套精致皮肤快速选择器
            item {
                AnimatedVisibility(visible = showSkinPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(theme.cardBg)
                            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("选择奖励页皮肤（4 款浅色 + 4 款深色）", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.titleColor)
                            Text(
                                text = "收起",
                                fontSize = 11.sp,
                                color = theme.accentColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { showSkinPicker = false }
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RewardStoreThemes.forEachIndexed { idx, t ->
                                val selected = idx == safeThemeIdx
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) theme.accentColor else theme.pillBg)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) theme.accentColor else theme.pillBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectTheme(idx) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(t.bgColors.first())
                                            .border(1.dp, t.accentColor, CircleShape)
                                    )
                                    Text(
                                        text = t.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) theme.accentOnColor else theme.pillText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. 专注块余额资产大卡（今日获得 / 可用余额 / 累计获得 / 累计已换）
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (theme.isLight) 8.dp else 12.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(theme.heroBg))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "当前可用专注币",
                                fontSize = 11.sp,
                                color = theme.heroSubText,
                                fontWeight = FontWeight.Medium
                            )
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = formatTenths(availableTenths),
                                    fontSize = if (isLandscape) 38.sp else 42.sp,
                                    fontWeight = FontWeight.Black,
                                    color = theme.heroText
                                )
                                Text(
                                    text = "专注币（约折合 ¥${formatYuanFromTenths(availableTenths)}）",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.heroSubText,
                                    modifier = Modifier.padding(bottom = 7.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HeroStatCol("今日完成", "+${formatTenths(todayEarnedTenths)}", theme.heroText, theme.heroSubText)
                            HeroStatCol("累计赚到", formatTenths(totalEarnedTenths), theme.heroText, theme.heroSubText)
                            HeroStatCol("累计已换", formatTenths(totalSpentTenths), theme.heroText, theme.heroSubText)
                        }
                    }
                }
            }

            // 3.2 自定义 1 小时专注兑换汇率（1 / 1.5 / 2 / 3 / 4 / 5 专注币）
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.cardBg)
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "1小时专注 =",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.subColor
                    )
                    CoinRatePresetsTenths.forEach { preset ->
                        val active = safeRateTenths == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) theme.accentColor else theme.pillBg)
                                .border(
                                    1.dp,
                                    if (active) theme.accentColor else theme.pillBorder,
                                    RoundedCornerShape(50)
                                )
                                .clickable { onChangeCoinsPerHourTenths(preset) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${formatTenths(preset)} 币",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) theme.accentOnColor else theme.pillText
                            )
                        }
                    }
                }
            }

            // 3.5 自由时长兑换（10~60分钟 6档 · 换完直接启动倒计时）
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(theme.cardBg)
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val selectedPurpose = FreeTimePurposes[selectedPurposeIndex.coerceIn(0, FreeTimePurposes.lastIndex)]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "自由时长兑换",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = theme.titleColor
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.accentColor.copy(alpha = 0.15f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text("0.1币/10分", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.accentColor)
                        }
                    }

                    // 用途快捷切换栏（看闲书 / 自由放松 / 随便复习 / 干点正事 / 拿快递 等）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FreeTimePurposes.forEachIndexed { idx, purpose ->
                            val isSelected = idx == selectedPurposeIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isSelected) theme.accentColor else theme.pillBg)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) theme.accentColor else theme.pillBorder,
                                        shape = RoundedCornerShape(50)
                                    )
                                    .clickable {
                                        selectedPurposeIndex = idx
                                        FocusRewardStore.saveFreeTimePurposeIndex(context, idx)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = purpose,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) theme.accentOnColor else theme.pillText
                                )
                            }
                        }
                    }

                    // 6 档时长网格（2 行 × 3 列）
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusTimeTiers.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { tier ->
                                    val can = availableTenths >= tier.costTenths
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (can) tier.badgeColor.copy(alpha = if (theme.isLight) 0.10f else 0.22f) else theme.lockedBg)
                                            .border(
                                                1.dp,
                                                if (can) tier.badgeColor.copy(alpha = 0.55f) else theme.cardBorder,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable {
                                                onRedeem(
                                                    tier.copy(
                                                        title = "$selectedPurpose ${tier.countdownMinutes} 分钟",
                                                        planTitle = selectedPurpose
                                                    )
                                                )
                                            }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = tier.priceTag,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (can) tier.badgeColor else theme.lockedText
                                        )
                                        Text(
                                            text = "${formatTenths(tier.costTenths)} 专注币",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (can) theme.titleColor else theme.lockedText
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (can) tier.badgeColor else theme.cardBorder)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = if (can) "开倒数" else "差 ${formatTenths(tier.costTenths - availableTenths)}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (can) Color.White else theme.lockedText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. 日常奖励区标题（带当前规格名提示）
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("日常娱乐与吃喝奖励", fontSize = 15.sp, fontWeight = FontWeight.Black, color = theme.titleColor)
                    Text(
                        text = "${RewardLayoutSpecs[layoutIndex.coerceIn(0, RewardLayoutSpecs.lastIndex)]} · 点击兑换",
                        fontSize = 11.sp,
                        color = theme.subColor
                    )
                }
            }

            // 5. 根据所选规格（4 种）渲染日常奖励区
            when (layoutIndex.coerceIn(0, RewardLayoutSpecs.lastIndex)) {
                1 -> {
                    // 规格 2：苹果磁贴矩阵（2×2 大方格磁贴，大字清晰）
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FocusDailyRewards.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        RewardTileCard(
                                            item = item,
                                            balanceTenths = availableTenths,
                                            theme = theme,
                                            modifier = Modifier.weight(1f),
                                            onRedeem = { onRedeem(item) }
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // 规格 3：极简清单速兑（大字紧凑单行，价格和按钮一眼看清）
                    items(FocusDailyRewards, key = { "compact_${it.id}" }) { item ->
                        RewardCompactRow(
                            item = item,
                            balanceTenths = availableTenths,
                            theme = theme,
                            onRedeem = { onRedeem(item) }
                        )
                    }
                }
                3 -> {
                    // 规格 4：大字双栏控制台（高对比度彩色顶条大卡，横屏/竖屏都醒目）
                    item {
                        val cols = if (isLandscape) 4 else 2
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FocusDailyRewards.chunked(cols).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        RewardConsoleBigCard(
                                            item = item,
                                            balanceTenths = availableTenths,
                                            theme = theme,
                                            modifier = Modifier.weight(1f),
                                            onRedeem = { onRedeem(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    // 规格 1：经典卡片流
                    items(FocusDailyRewards, key = { it.id }) { item ->
                        RewardItemCard(
                            item = item,
                            balanceTenths = availableTenths,
                            theme = theme,
                            onRedeem = { onRedeem(item) }
                        )
                    }
                }
            }

            // 6. 买一件衣服 · 40~80 元五档专属区
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(theme.cardBg)
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "买一件衣服 · 价位分档兑换",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = theme.titleColor
                            )
                            Text(
                                text = "平均 8 元 ≈ 1 专注币，40–80 元五档自由挑",
                                fontSize = 11.sp,
                                color = theme.subColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.accentColor.copy(alpha = 0.15f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text("¥8 ≈ 1 币", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.accentColor)
                        }
                    }

                    // 5 档衣服价位网格（横屏 5 列一排，竖屏 2+3 紧凑排布）
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FocusClothingTiers.forEach { tier ->
                                ClothingTierCard(
                                    item = tier,
                                    balanceTenths = availableTenths,
                                    theme = theme,
                                    modifier = Modifier.weight(1f),
                                    onRedeem = { onRedeem(tier) }
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FocusClothingTiers.take(3).forEach { tier ->
                                    ClothingTierCard(
                                        item = tier,
                                        balanceTenths = availableTenths,
                                        theme = theme,
                                        modifier = Modifier.weight(1f),
                                        onRedeem = { onRedeem(tier) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FocusClothingTiers.drop(3).forEach { tier ->
                                    ClothingTierCard(
                                        item = tier,
                                        balanceTenths = availableTenths,
                                        theme = theme,
                                        modifier = Modifier.weight(1f),
                                        onRedeem = { onRedeem(tier) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. 今日已兑换 & 最近兑换记录（带一键撤销退回专注块）
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(theme.cardBg)
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已兑换记录（今日 ${todayRedemptions.size} 项 / 共 ${redemptions.size} 项）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = theme.titleColor
                        )
                        Text("点错了可点撤销退回", fontSize = 10.sp, color = theme.subColor)
                    }
                    if (redemptions.isEmpty()) {
                        Text(
                            text = "还没有兑换记录。完成专注块后，选一个喜欢的奖励犒劳自己吧！",
                            fontSize = 12.sp,
                            color = theme.subColor
                        )
                    } else {
                        redemptions.take(12).forEach { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.pillBg)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.titleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rec.dateKey} ${rec.timeStr} · 消耗 ${formatTenths(rec.costTenths)} 专注币",
                                        fontSize = 10.sp,
                                        color = theme.subColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0x1AEF4444))
                                        .clickable { onUndoRedemption(rec) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "撤销",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatCol(label: String, value: String, mainColor: Color, subColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Black, color = mainColor)
        Text(label, fontSize = 10.sp, color = subColor)
    }
}

@Composable
private fun RewardItemCard(
    item: FocusRewardItem,
    balanceTenths: Int,
    theme: RewardStoreTheme,
    onRedeem: () -> Unit
) {
    val costTenths = item.costTenths
    val canRedeem = balanceTenths >= costTenths
    val progress = (balanceTenths.toFloat() / costTenths.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val shortageTenths = (costTenths - balanceTenths).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(theme.cardBg)
            .border(
                width = if (canRedeem) 1.2.dp else 1.dp,
                color = if (canRedeem) item.badgeColor.copy(alpha = 0.55f) else theme.cardBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 左侧色条标识
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(item.badgeColor)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(item.badgeColor.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${formatTenths(item.costTenths)} 专注币",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = item.badgeColor
                        )
                    }
                }
                Text(
                    text = item.subtitle,
                    fontSize = 11.sp,
                    color = theme.subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (canRedeem) theme.unlockedBg else theme.lockedBg)
                    .clickable(onClick = onRedeem)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (canRedeem) (if (item.countdownMinutes > 0) "兑换并倒数" else "立即兑换") else "差 ${formatTenths(shortageTenths)} 币",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (canRedeem) Color.White else theme.lockedText
                )
            }
        }

        // 底部精致进度条（多块奖励一眼看出攒到哪了）
        if (item.costTenths > 10) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(theme.progressTrack)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(item.badgeColor)
                )
            }
        }
    }
}

@Composable
private fun ClothingTierCard(
    item: FocusRewardItem,
    balanceTenths: Int,
    theme: RewardStoreTheme,
    modifier: Modifier = Modifier,
    onRedeem: () -> Unit
) {
    val costTenths = item.costTenths
    val canRedeem = balanceTenths >= costTenths
    val progress = (balanceTenths.toFloat() / costTenths.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val shortageTenths = (costTenths - balanceTenths).coerceAtLeast(0)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(if (canRedeem) item.badgeColor.copy(alpha = if (theme.isLight) 0.10f else 0.18f) else theme.pillBg)
            .border(
                width = if (canRedeem) 1.5.dp else 1.dp,
                color = if (canRedeem) item.badgeColor else theme.pillBorder,
                shape = RoundedCornerShape(15.dp)
            )
            .clickable(onClick = onRedeem)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = item.priceTag,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            color = if (canRedeem) item.badgeColor else theme.titleColor
        )
        Text(
            text = "需 ${formatTenths(item.costTenths)} 专注币",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = theme.subColor
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(theme.progressTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(item.badgeColor)
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (canRedeem) theme.unlockedBg else theme.lockedBg)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (canRedeem) "可兑换" else "差 ${formatTenths(shortageTenths)} 币",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (canRedeem) Color.White else theme.lockedText
            )
        }
    }
}


@Composable
private fun RewardTileCard(
    item: FocusRewardItem,
    balanceTenths: Int,
    theme: RewardStoreTheme,
    modifier: Modifier = Modifier,
    onRedeem: () -> Unit
) {
    val can = balanceTenths >= item.costTenths
    Column(
        modifier = modifier
            .shadow(if (theme.isLight) 4.dp else 8.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(theme.cardBg)
            .border(1.2.dp, if (can) item.badgeColor.copy(alpha = 0.45f) else theme.cardBorder, RoundedCornerShape(20.dp))
            .clickable { onRedeem() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(item.badgeColor.copy(alpha = if (theme.isLight) 0.14f else 0.25f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${formatTenths(item.costTenths)} 专注币",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = item.badgeColor
                )
            }
            if (item.countdownMinutes > 0) {
                Text(
                    text = "倒数${item.countdownMinutes}分",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = theme.accentColor
                )
            }
        }
        Text(
            text = item.title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            color = theme.titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (can) item.badgeColor else theme.lockedBg)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (can) (if (item.countdownMinutes > 0) "兑换并开倒数" else "立即兑换") else "还差 ${formatTenths(item.costTenths - balanceTenths)} 币",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (can) Color.White else theme.lockedText
            )
        }
    }
}

@Composable
private fun RewardCompactRow(
    item: FocusRewardItem,
    balanceTenths: Int,
    theme: RewardStoreTheme,
    onRedeem: () -> Unit
) {
    val can = balanceTenths >= item.costTenths
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(theme.cardBg)
            .border(1.dp, if (can) item.badgeColor.copy(alpha = 0.35f) else theme.cardBorder, RoundedCornerShape(14.dp))
            .clickable { onRedeem() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(item.badgeColor)
            )
            Text(
                text = item.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = theme.titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${formatTenths(item.costTenths)} 币",
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = item.badgeColor
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (can) item.badgeColor else theme.lockedBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (can) (if (item.countdownMinutes > 0) "倒数" else "兑换") else "不足",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (can) Color.White else theme.lockedText
                )
            }
        }
    }
}

@Composable
private fun RewardConsoleBigCard(
    item: FocusRewardItem,
    balanceTenths: Int,
    theme: RewardStoreTheme,
    modifier: Modifier = Modifier,
    onRedeem: () -> Unit
) {
    val can = balanceTenths >= item.costTenths
    Column(
        modifier = modifier
            .shadow(if (theme.isLight) 4.dp else 10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (can) item.badgeColor.copy(alpha = if (theme.isLight) 0.12f else 0.24f)
                else theme.cardBg
            )
            .border(1.5.dp, if (can) item.badgeColor else theme.cardBorder, RoundedCornerShape(22.dp))
            .clickable { onRedeem() }
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "${formatTenths(item.costTenths)}",
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            color = if (can) item.badgeColor else theme.lockedText
        )
        Text(
            text = "专注币",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = theme.subColor
        )
        Text(
            text = item.title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            color = theme.titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (can) item.badgeColor else theme.lockedBg)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (can) (if (item.countdownMinutes > 0) "开倒数 ${item.countdownMinutes}m" else "立即兑换") else "差 ${formatTenths(item.costTenths - balanceTenths)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (can) Color.White else theme.lockedText
            )
        }
    }
}
