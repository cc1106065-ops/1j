package com.focusflow.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class AmbientClockMeta(
    val greeting: String,      // 例如：中午好!
    val dateLine: String,      // 例如：2026-12-12
    val weekLunarLine: String  // 例如：周六 十一月初四
)

object LunarCalendarHelper {
    // 2020–2035 标准农历压缩表（兼容 Android 5.0+ 全机型离线运行）
    private val LUNAR_INFO = mapOf(
        2020 to 0x07954,
        2021 to 0x06aa0,
        2022 to 0x0ad50,
        2023 to 0x05b52,
        2024 to 0x04b60,
        2025 to 0x0a6e6,
        2026 to 0x0a4e0,
        2027 to 0x0d260,
        2028 to 0x0ea65,
        2029 to 0x0d530,
        2030 to 0x05aa0,
        2031 to 0x076a3,
        2032 to 0x096d0,
        2033 to 0x04afb,
        2034 to 0x04ad0,
        2035 to 0x0a4d0
    )

    private val MONTH_NAMES = arrayOf(
        "", "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "十一月", "腊月"
    )
    private val DAY_NAMES = arrayOf(
        "", "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )
    private val WEEK_NAMES = arrayOf("", "周日", "周一", "周二", "周三", "周四", "周五", "周六")

    private fun leapMonth(y: Int): Int = (LUNAR_INFO[y] ?: 0) and 0xf
    private fun leapDays(y: Int): Int {
        val lm = leapMonth(y)
        return if (lm != 0) {
            if (((LUNAR_INFO[y] ?: 0) and 0x10000) != 0) 30 else 29
        } else 0
    }

    private fun monthDays(y: Int, m: Int): Int {
        val info = LUNAR_INFO[y] ?: return 29
        return if ((info and (0x10000 shr m)) != 0) 30 else 29
    }

    private fun yearDays(y: Int): Int {
        val info = LUNAR_INFO[y] ?: return 354
        var sum = 348
        var i = 0x8000
        while (i > 0x8) {
            if ((info and i) != 0) sum += 1
            i = i shr 1
        }
        return sum + leapDays(y)
    }

    fun toLunarText(cal: Calendar): String {
        val base = Calendar.getInstance().apply {
            set(2020, Calendar.JANUARY, 25, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = Calendar.getInstance().apply {
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var offset = ((target.timeInMillis - base.timeInMillis) / 86_400_000L).toInt()
        if (offset < 0) return ""

        var y = 2020
        while (y <= 2035) {
            val yd = yearDays(y)
            if (offset < yd) break
            offset -= yd
            y++
        }
        if (y > 2035) return ""

        val lm = leapMonth(y)
        var isLeap = false
        var m = 1
        while (m <= 12) {
            val md = if (lm > 0 && m == lm + 1 && !isLeap) {
                m -= 1
                isLeap = true
                leapDays(y)
            } else {
                monthDays(y, m)
            }
            if (offset < md) break
            offset -= md
            if (isLeap && m == lm) isLeap = false
            m++
        }
        val day = (offset + 1).coerceIn(1, 30)
        val prefix = if (isLeap) "闰" else ""
        return "$prefix${MONTH_NAMES[m.coerceIn(1, 12)]}${DAY_NAMES[day]}"
    }

    fun currentAmbientMeta(nowMs: Long = System.currentTimeMillis()): AmbientClockMeta {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 0..5 -> "夜深了!"
            in 6..8 -> "早上好!"
            in 9..11 -> "上午好!"
            in 12..13 -> "中午好!"
            in 14..17 -> "下午好!"
            in 18..22 -> "晚上好!"
            else -> "晚安!"
        }
        val dateLine = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        val week = WEEK_NAMES[cal.get(Calendar.DAY_OF_WEEK).coerceIn(1, 7)]
        val lunar = toLunarText(cal)
        val weekLunarLine = if (lunar.isNotEmpty()) "$week $lunar" else week
        return AmbientClockMeta(
            greeting = greeting,
            dateLine = dateLine,
            weekLunarLine = weekLunarLine
        )
    }
}

/**
 * 河北省保定市望都县实时天气获取（界面仅展示天气与温度，如「晴 3°C」「雾 -1°C」，不显示地名）
 */
object WangduWeatherHelper {
    private const val PREF_NAME = "focus_flow_weather"
    private const val KEY_WEATHER = "cached_weather_text"
    // 河北省保定市望都县经纬度
    private const val LAT = 38.7073
    private const val LON = 115.1544

    fun loadCached(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WEATHER, "") ?: ""
    }

    private fun saveCached(context: Context, text: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WEATHER, text)
            .apply()
    }

    private fun wmoCodeToChinese(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "大部晴"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55 -> "毛毛雨"
        56, 57 -> "冻雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "雪粒"
        80, 81, 82 -> "阵雨"
        85, 86 -> "阵雪"
        95, 96, 99 -> "雷阵雨"
        else -> "多云"
    }

    suspend fun fetchLatest(context: Context): String = withContext(Dispatchers.IO) {
        val openMeteo = tryFetchOpenMeteo()
        if (!openMeteo.isNullOrBlank()) {
            saveCached(context, openMeteo)
            return@withContext openMeteo
        }
        val wttr = tryFetchWttr()
        if (!wttr.isNullOrBlank()) {
            saveCached(context, wttr)
            return@withContext wttr
        }
        loadCached(context)
    }

    private fun tryFetchOpenMeteo(): String? {
        return try {
            val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$LAT&longitude=$LON&current=temperature_2m,weather_code&timezone=Asia%2FShanghai")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "FocusFlow-Android")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val current = JSONObject(body).optJSONObject("current") ?: return null
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val code = current.optInt("weather_code", -1)
            if (temp.isNaN() || code < 0) return null
            val desc = wmoCodeToChinese(code)
            "$desc ${temp.roundToInt()}°C"
        } catch (_: Exception) {
            null
        }
    }

    private fun tryFetchWttr(): String? {
        return try {
            val url = URL("https://wttr.in/$LAT,$LON?format=j1&lang=zh")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "FocusFlow-Android")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val curArr = JSONObject(body).optJSONArray("current_condition") ?: return null
            val cur = curArr.optJSONObject(0) ?: return null
            val temp = cur.optString("temp_C", "").trim()
            val zhArr = cur.optJSONArray("lang_zh")
            val desc = zhArr?.optJSONObject(0)?.optString("value", "")?.trim().orEmpty()
                .ifEmpty { "晴" }
            if (temp.isEmpty()) return null
            "$desc ${temp}°C"
        } catch (_: Exception) {
            null
        }
    }
}
