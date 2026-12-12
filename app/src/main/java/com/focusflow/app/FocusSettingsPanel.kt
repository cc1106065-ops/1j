package com.focusflow.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

private val PanelInk = Color(0xFF141414)
private val PanelSub = Color(0xFF5A5A60)
private val PanelCard = Color(0xFFF6F6FA)
private val PanelAccent = Color(0xFF7B61FF)

fun isInHighBrightnessWindow(hour: Int, highStartHour: Int, lowStartHour: Int): Boolean {
    if (highStartHour == lowStartHour) return true
    return if (highStartHour < lowStartHour) {
        hour in highStartHour until lowStartHour
    } else {
        hour >= highStartHour || hour < lowStartHour
    }
}

fun loadFocusSettings(context: Context): FocusSettings {
    val p = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
    return FocusSettings(
        soundPresetIndex = p.getInt("set_sound_idx_v2", 9).coerceIn(0, FocusSoundPreset.entries.lastIndex),
        soundVolume = p.getFloat("set_sound_vol", 0.65f).coerceIn(0.05f, 1.0f),
        motionEnabled = p.getBoolean("set_motion_on", true),
        motionSensitivity = p.getInt("set_motion_sens", 1).coerceIn(0, 2),
        pokeUpActionIndex = p.getInt("set_poke_up_act", 10).coerceIn(0, TouchAction.entries.lastIndex),
        pokeDownActionIndex = p.getInt("set_poke_down_act", 11).coerceIn(0, TouchAction.entries.lastIndex),
        autoBrightnessEnabled = p.getBoolean("set_auto_bright", true),
        brightHighHour = p.getInt("set_bright_high_h", 8).coerceIn(0, 23),
        brightLowHour = p.getInt("set_bright_low_h", 21).coerceIn(0, 23),
        voiceEnabled = p.getBoolean("set_voice_on", false),
        useChinaMirror = p.getBoolean("set_china_mirror", true)
    )
}

fun saveFocusSettings(context: Context, s: FocusSettings) {
    context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
        .edit()
        .putInt("set_sound_idx_v2", s.soundPresetIndex)
        .putFloat("set_sound_vol", s.soundVolume)
        .putBoolean("set_motion_on", s.motionEnabled)
        .putInt("set_motion_sens", s.motionSensitivity)
        .putInt("set_poke_up_act", s.pokeUpActionIndex)
        .putInt("set_poke_down_act", s.pokeDownActionIndex)
        .putBoolean("set_auto_bright", s.autoBrightnessEnabled)
        .putInt("set_bright_high_h", s.brightHighHour)
        .putInt("set_bright_low_h", s.brightLowHour)
        .putBoolean("set_voice_on", s.voiceEnabled)
        .putBoolean("set_china_mirror", s.useChinaMirror)
        .apply()
}

private enum class SettingsTab(val label: String) {
    SOUND("20种声景"),
    MOTION("轻碰与语音"),
    SYSTEM("亮度与更新")
}

@Composable
fun FocusSettingsPanel(
    context: Context,
    settings: FocusSettings,
    isLandscape: Boolean,
    isSoundPlaying: Boolean,
    motionState: StandMotionState,
    voiceStatus: String,
    latestRelease: ReleaseInfo?,
    onReleaseFound: (ReleaseInfo?) -> Unit,
    onChange: (FocusSettings) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onToggleSound: () -> Unit,
    onSelectSoundAndPlay: (Int) -> Unit,
    onClose: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SettingsTab.SOUND) }
    val maxH = if (isLandscape) 260.dp else 480.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxH)
            .shadow(16.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF5FFFFFF))
            .border(1.dp, Color(0xFFE5E5EA), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("专注设置", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PanelInk)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PanelInk)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text("完成", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) PanelInk else PanelCard)
                        .clickable { activeTab = tab }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else PanelInk
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (activeTab) {
                SettingsTab.SOUND -> SoundSettingsSection(
                    settings = settings,
                    isSoundPlaying = isSoundPlaying,
                    onChange = onChange,
                    onToggleSound = onToggleSound,
                    onSelectSoundAndPlay = onSelectSoundAndPlay
                )
                SettingsTab.MOTION -> MotionAndVoiceSection(
                    settings = settings,
                    motionState = motionState,
                    voiceStatus = voiceStatus,
                    onChange = onChange,
                    onToggleVoice = onToggleVoice
                )
                SettingsTab.SYSTEM -> SystemUpdateSection(
                    context = context,
                    settings = settings,
                    latestRelease = latestRelease,
                    onReleaseFound = onReleaseFound,
                    onChange = onChange
                )
            }
        }
    }
}

@Composable
private fun SoundSettingsSection(
    settings: FocusSettings,
    isSoundPlaying: Boolean,
    onChange: (FocusSettings) -> Unit,
    onToggleSound: () -> Unit,
    onSelectSoundAndPlay: (Int) -> Unit
) {
    val currentPreset = FocusSoundPreset.entries[settings.soundPresetIndex.coerceIn(0, FocusSoundPreset.entries.lastIndex)]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSoundPlaying) "正在播放 · ${currentPreset.displayName}" else "已暂停 · ${currentPreset.displayName}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = PanelInk
                )
                Text(currentPreset.benefit, fontSize = 11.sp, color = PanelSub)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isSoundPlaying) Color(0xFFE53935) else PanelAccent)
                    .clickable(onClick = onToggleSound)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isSoundPlaying) "停止" else "播放",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("音量 ${(settings.soundVolume * 100).roundToInt()}%", fontSize = 11.sp, color = PanelSub, modifier = Modifier.width(64.dp))
            Slider(
                value = settings.soundVolume,
                onValueChange = { v ->
                    val clamped = v.coerceIn(0.05f, 1.0f)
                    FocusSoundEngine.setVolume(clamped)
                    onChange(settings.copy(soundVolume = clamped))
                },
                valueRange = 0.05f..1.0f,
                modifier = Modifier.weight(1f)
            )
        }
    }

    FocusSoundPreset.entries.forEachIndexed { idx, preset ->
        val selected = idx == settings.soundPresetIndex
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) Color(0xFFF1EEFF) else PanelCard)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) PanelAccent else Color(0xFFE8E8EE),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable { onSelectSoundAndPlay(idx) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${idx + 1}. ${preset.displayName}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = PanelInk
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (preset.category == "脑波系") Color(0xFFE7E2FF) else Color(0xFFE8EFEA))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = preset.category,
                            fontSize = 10.sp,
                            color = if (preset.category == "脑波系") PanelAccent else Color(0xFF1B5E3A)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(preset.benefit, fontSize = 11.sp, color = PanelSub)
            }
            if (selected) {
                Text(
                    text = if (isSoundPlaying) "播放中" else "已选",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PanelAccent
                )
            }
        }
    }
}

@Composable
private fun MotionAndVoiceSection(
    settings: FocusSettings,
    motionState: StandMotionState,
    voiceStatus: String,
    onChange: (FocusSettings) -> Unit,
    onToggleVoice: (Boolean) -> Unit
) {
    // 语音指令控制卡片
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("语音口令控制（需录音权限）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("状态：$voiceStatus", fontSize = 11.sp, color = PanelAccent, fontWeight = FontWeight.Medium)
            }
            Switch(
                checked = settings.voiceEnabled,
                onCheckedChange = onToggleVoice
            )
        }
        Text(
            text = "支持口令：「播放」「暂停」「下一个」「阿尔法波」「棕噪音」「白噪音」「伽马波」「切换背景」「下一套界面」「看日程」「提亮」「同步日历」",
            fontSize = 11.sp,
            color = PanelSub
        )
    }

    val dotColor = when (motionState) {
        StandMotionState.ARMED -> Color(0xFF1B8A4B)
        StandMotionState.SETTLING -> Color(0xFFE68A00)
        StandMotionState.COOLDOWN -> PanelAccent
        StandMotionState.DISABLED -> Color(0xFF9E9EA8)
    }

    // 陀螺仪防抖感应卡片
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("支架轻碰感应（陀螺仪防抖）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("放上软支架静止 2.5 秒后就绪，触发后自动回稳防连触", fontSize = 11.sp, color = PanelSub)
            }
            Switch(
                checked = settings.motionEnabled,
                onCheckedChange = { onChange(settings.copy(motionEnabled = it)) }
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
            Text("当前状态：${motionState.label}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = PanelInk)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("灵敏度", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
            listOf("低（防误触）", "中（推荐）", "高（轻点）").forEachIndexed { idx, label ->
                val active = settings.motionSensitivity == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) PanelInk else Color.White)
                        .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(50))
                        .clickable { onChange(settings.copy(motionSensitivity = idx)) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(label, fontSize = 11.sp, color = if (active) Color.White else PanelInk)
                }
            }
        }
    }

    var editingDir by remember { mutableStateOf(PokeDirection.UP) }
    val upTitle = TouchAction.entries[settings.pokeUpActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val downTitle = TouchAction.entries[settings.pokeDownActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title

    Text("选择方向并单独设置触发动作（12 种任选）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            PokeDirection.UP to "↑ 从下往上戳：$upTitle",
            PokeDirection.DOWN to "↓ 从上往下戳：$downTitle"
        ).forEach { (dir, label) ->
            val active = editingDir == dir
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) PanelInk else PanelCard)
                    .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(14.dp))
                    .clickable { editingDir = dir }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) Color.White else PanelInk,
                    maxLines = 2
                )
            }
        }
    }

    val currentIdx = if (editingDir == PokeDirection.UP) settings.pokeUpActionIndex else settings.pokeDownActionIndex

    TouchAction.entries.forEachIndexed { idx, action ->
        val selected = idx == currentIdx
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) Color(0xFFF1EEFF) else PanelCard)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) PanelAccent else Color(0xFFE8E8EE),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable {
                    if (editingDir == PokeDirection.UP) {
                        onChange(settings.copy(pokeUpActionIndex = idx))
                    } else {
                        onChange(settings.copy(pokeDownActionIndex = idx))
                    }
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${idx + 1}. ${action.title}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text(action.desc, fontSize = 11.sp, color = PanelSub)
            }
            if (selected) {
                Text(
                    text = if (editingDir == PokeDirection.UP) "↑ 已选" else "↓ 已选",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PanelAccent
                )
            }
        }
    }
}

@Composable
private fun HourAdjustRow(label: String, hour: Int, onChangeHour: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = PanelInk, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .border(1.dp, Color(0xFFDDDDDF), RoundedCornerShape(50))
                    .clickable { onChangeHour((hour + 23) % 24) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("-1时", fontSize = 11.sp, color = PanelInk)
            }
            Text(
                text = String.format("%02d:00", hour),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = PanelAccent
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .border(1.dp, Color(0xFFDDDDDF), RoundedCornerShape(50))
                    .clickable { onChangeHour((hour + 1) % 24) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("+1时", fontSize = 11.sp, color = PanelInk)
            }
        }
    }
}

@Composable
private fun SystemUpdateSection(
    context: Context,
    settings: FocusSettings,
    latestRelease: ReleaseInfo?,
    onReleaseFound: (ReleaseInfo?) -> Unit,
    onChange: (FocusSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("") }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val inHigh = isInHighBrightnessWindow(hour, settings.brightHighHour, settings.brightLowHour)
    val highStr = String.format("%02d:00", settings.brightHighHour)
    val lowStr = String.format("%02d:00", settings.brightLowHour)
    val brightDesc = when {
        !settings.autoBrightnessEnabled -> "当前：跟随系统亮度"
        inHigh -> "当前：最高亮度（100%）· 高亮时段 $highStr–$lowStr"
        else -> "当前：最低护眼亮度（1%）· 低亮时段 $lowStr–$highStr"
    }

    // 自定义时段定时自动亮度卡片
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("定时自动调节屏幕亮度", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("自由设定最高亮度与最低亮度的切换时间", fontSize = 11.sp, color = PanelSub)
            }
            Switch(
                checked = settings.autoBrightnessEnabled,
                onCheckedChange = { onChange(settings.copy(autoBrightnessEnabled = it)) }
            )
        }

        if (settings.autoBrightnessEnabled) {
            HourAdjustRow("最高亮度开始时间", settings.brightHighHour) { h ->
                onChange(settings.copy(brightHighHour = h))
            }
            HourAdjustRow("最低亮度开始时间", settings.brightLowHour) { h ->
                onChange(settings.copy(brightLowHour = h))
            }
        }
        Text(brightDesc, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = PanelAccent)
    }

    // 日历同步频率说明
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("谷歌日历高频自动同步", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
        Text("已开启极速模式：每 2 秒刷新本地日历库，每 10 秒主动触发一次谷歌云端同步", fontSize = 11.sp, color = PanelSub)
    }

    // APP 内在线自动更新卡片
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("应用内在线更新（OTA）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("当前版本：v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", fontSize = 11.sp, color = PanelSub)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (checking || downloading) Color(0xFFCCCCCC) else PanelInk)
                    .clickable(enabled = !checking && !downloading) {
                        checking = true
                        statusText = "正在检查最新版本…"
                        scope.launch {
                            val res = AppUpdater.checkLatest(settings.useChinaMirror)
                            checking = false
                            res.onSuccess { info ->
                                onReleaseFound(info)
                                statusText = if (info.versionCode > BuildConfig.VERSION_CODE) {
                                    "发现新版本 v${info.versionName} (Build ${info.versionCode})！"
                                } else {
                                    "当前已是最新版本 (v${BuildConfig.VERSION_NAME})"
                                }
                            }.onFailure { err ->
                                statusText = "检查失败：${err.message ?: "请检查网络"}"
                            }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(if (checking) "检查中…" else "检查更新", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("国内加速镜像（备用机免 VPN 推荐开启）", fontSize = 11.sp, color = PanelSub)
            Switch(
                checked = settings.useChinaMirror,
                onCheckedChange = { onChange(settings.copy(useChinaMirror = it)) }
            )
        }

        if (statusText.isNotEmpty()) {
            Text(statusText, fontSize = 12.sp, color = PanelInk, fontWeight = FontWeight.Medium)
        }

        val hasNew = latestRelease != null && latestRelease.versionCode > BuildConfig.VERSION_CODE
        if (hasNew && latestRelease != null) {
            if (downloading) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                    )
                    Text("正在下载安装包：$downloadProgress%", fontSize = 11.sp, color = PanelAccent)
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(PanelAccent)
                        .clickable {
                            downloading = true
                            downloadProgress = 0
                            statusText = "开始下载 v${latestRelease.versionName}…"
                            scope.launch {
                                val dl = AppUpdater.downloadApk(
                                    context = context,
                                    apkUrl = latestRelease.apkUrl,
                                    useChinaMirror = settings.useChinaMirror
                                ) { pct ->
                                    downloadProgress = pct
                                }
                                downloading = false
                                dl.onSuccess { file ->
                                    statusText = "下载完成，正在打开系统安装器…"
                                    AppUpdater.installApk(context, file)
                                }.onFailure { err ->
                                    statusText = "下载失败：${err.message ?: "请重试"}"
                                }
                            }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "立即下载并安装 v${latestRelease.versionName}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
