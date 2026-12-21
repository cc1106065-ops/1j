package com.focusflow.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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

fun isInLightMonitorWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
    if (startHour == endHour) return false
    return if (startHour < endHour) {
        hour in startHour until endHour
    } else {
        hour >= startHour || hour < endHour
    }
}

fun loadFocusSettings(context: Context): FocusSettings {
    val p = context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
    return FocusSettings(
        soundPresetIndex = p.getInt("set_sound_idx_v3", 0).coerceIn(0, FocusSoundPreset.entries.lastIndex),
        soundVolume = p.getFloat("set_sound_vol", 0.65f).coerceIn(0.05f, 1.0f),
        motionEnabled = p.getBoolean("set_motion_on", true),
        motionSensitivity = p.getInt("set_motion_sens", 1).coerceIn(0, 2),
        pokeUpActionIndex = p.getInt("set_poke_up_act", 10).coerceIn(0, TouchAction.entries.lastIndex),
        pokeDownActionIndex = p.getInt("set_poke_down_act", 11).coerceIn(0, TouchAction.entries.lastIndex),
        pokeCenterActionIndex = p.getInt("set_poke_center_act", 0).coerceIn(0, TouchAction.entries.lastIndex),
        rewardPokeUpActionIndex = p.getInt("set_reward_poke_up_act", TouchAction.SHOW_TASKS_PEEK.ordinal).coerceIn(0, TouchAction.entries.lastIndex),
        rewardPokeDownActionIndex = p.getInt("set_reward_poke_down_act", TouchAction.SHOW_SCHEDULE_20S.ordinal).coerceIn(0, TouchAction.entries.lastIndex),
        proximityWaveEnabled = p.getBoolean("set_prox_wave_on", true),
        proximityWaveActionIndex = p.getInt("set_prox_wave_act", TouchAction.SHOW_SCHEDULE_20S.ordinal).coerceIn(0, TouchAction.entries.lastIndex),
        deskDoubleTapEnabled = p.getBoolean("set_desk_dtap_on", true),
        deskDoubleTapSensitivity = p.getInt("set_desk_dtap_sens", 1).coerceIn(0, 3),
        deskDoubleTapActionIndex = p.getInt("set_desk_dtap_act", TouchAction.SHOW_SCHEDULE_20S.ordinal).coerceIn(0, TouchAction.entries.lastIndex),
        pokeDoubleUpEnabled = p.getBoolean("set_poke_dbl_up_on", true),
        pokeDoubleUpActionIndex = p.getInt("set_poke_dbl_up_act", TouchAction.SHOW_TASKS_PEEK.ordinal).coerceIn(0, TouchAction.entries.lastIndex),
        pokeFeedbackBeep = p.getBoolean("set_poke_fb_beep", true),
        pokeFeedbackVibrate = p.getBoolean("set_poke_fb_vib", true),
        autoBrightnessEnabled = p.getBoolean("set_auto_bright", true),
        brightHighHour = p.getInt("set_bright_high_h", 8).coerceIn(0, 23),
        brightLowHour = p.getInt("set_bright_low_h", 21).coerceIn(0, 23),
        lightSensorNightEnabled = p.getBoolean("set_light_sensor_night", true),
        lightSensorEndHour = p.getInt("set_light_sensor_end_h", 23).coerceIn(0, 23),
        darkAutoSleepWaveEnabled = p.getBoolean("set_dark_auto_sleep_wave", true),
        idleMicroStyleIndex = p.getInt("set_idle_micro_style", 0).coerceIn(0, IdleMicroThemes.lastIndex),
        idleMicroLayoutIndex = p.getInt("set_idle_micro_layout", 0).coerceIn(0, IdleMicroLayoutSpecs.lastIndex),
        idleFingerCameraEnabled = p.getBoolean("set_idle_finger_cam", false),
        clockEyeCareEnabled = p.getBoolean("set_clock_eye_care_on", true),
        idleCustomColorEnabled = p.getBoolean("set_idle_custom_color", false),
        idleCustomBgHue = p.getFloat("set_idle_bg_hue", 210f).coerceIn(0f, 360f),
        idleCustomBgLightness = p.getFloat("set_idle_bg_light", 0.96f).coerceIn(0.06f, 0.98f),
        idleCustomAccentHue = p.getFloat("set_idle_acc_hue", 215f).coerceIn(0f, 360f),
        rootChargeLimit90Enabled = p.getBoolean("set_root_charge_90", true),
        voiceEnabled = p.getBoolean("set_voice_on", false),
        useChinaMirror = p.getBoolean("set_china_mirror", true),
        autoCheckUpdateEnabled = p.getBoolean("set_auto_upd", true),
        schedulePeekDurationSec = p.getInt("set_sched_peek_sec", 20),
        showMotionStatusLight = p.getBoolean("set_show_light", true),
        vibrateOnFinish = p.getBoolean("set_vib_finish", true),
        vibrateOnStart = p.getBoolean("set_vib_start", true),
        vibrateDurationMs = p.getInt("set_vib_dur", 220).coerceIn(50, 1000),
        vibrateGapMs = p.getInt("set_vib_gap", 160).coerceIn(50, 1000),
        vibrateCount = p.getInt("set_vib_count", 2).coerceIn(1, 6),
        vibrateAmplitude = p.getInt("set_vib_amp", 85).coerceIn(20, 100),
        tickSoundEnabled = p.getBoolean("set_tick_on", false),
        tickSoundIndex = p.getInt("set_tick_idx", 0).coerceIn(0, ClockTickPreset.entries.lastIndex),
        tickSoundVolume = p.getFloat("set_tick_vol", 0.55f).coerceIn(0.05f, 1.0f),
        rootEnabled = p.getBoolean("set_root_on", true),
        rootSilentUpdateEnabled = p.getBoolean("set_root_silent_upd", true),
        rootCalendarSyncEveryMin = p.getBoolean("set_root_cal_1m", true),
        mixLayer1PresetIndex = p.getInt("set_mix1_idx", -1),
        mixLayer1Volume = p.getFloat("set_mix1_vol", 0.40f).coerceIn(0.05f, 1.0f),
        mixLayer2PresetIndex = p.getInt("set_mix2_idx", -1),
        mixLayer2Volume = p.getFloat("set_mix2_vol", 0.30f).coerceIn(0.05f, 1.0f),
        overtimeEnabled = p.getBoolean("set_overtime_on", true),
        otaIntervalSeconds = p.getInt("set_ota_interval", 60).coerceAtLeast(10),
        airWaveEnabled = p.getBoolean("set_airwave_on", false),
        airWaveSensitivity = p.getInt("set_airwave_sens", 1).coerceIn(0, 2),
        airWaveRightToLeftActionIndex = p.getInt("set_airwave_rtl_act", 11).coerceIn(0, TouchAction.entries.lastIndex),
        airWaveLeftToRightActionIndex = p.getInt("set_airwave_ltr_act", 5).coerceIn(0, TouchAction.entries.lastIndex),
        airWaveBottomToTopActionIndex = p.getInt("set_airwave_btt_act", 0).coerceIn(0, TouchAction.entries.lastIndex),
        airWaveFlipHorizontal = p.getBoolean("set_airwave_flip_h", false),
        airWaveProximityGuard = p.getBoolean("set_airwave_prox_guard_v2", false),
        finishExtendBannerSec = p.getInt("set_finish_banner_sec", 15).coerceIn(0, 60),
        pomodoroWorkMinutes = p.getInt("set_pomo_work_min", 45).coerceIn(5, 180),
        pomodoroBreakMinutes = p.getInt("set_pomo_break_min", 10).coerceIn(1, 60),
        pomodoroTotalRounds = p.getInt("set_pomo_rounds", 4).coerceIn(0, 20),
        syncMqttEnabled = p.getBoolean("set_sync_mqtt_on_v2", true),
        syncPassphrase = (p.getString("set_sync_pass", "") ?: "").ifBlank { CloudSyncManager.DEFAULT_SYNC_PASSPHRASE },
        syncMqttHost = (p.getString("set_sync_mqtt_host", "broker.emqx.io") ?: "broker.emqx.io").ifBlank { "broker.emqx.io" },
        syncMqttPort = p.getInt("set_sync_mqtt_port", 1883).coerceIn(1, 65535),
        syncSupabaseEnabled = p.getBoolean("set_sync_supa_on", false),
        syncSupabaseUrl = p.getString("set_sync_supa_url", "") ?: "",
        syncSupabaseKey = p.getString("set_sync_supa_key", "") ?: "",
        syncIncludeGestures = p.getBoolean("set_sync_gestures", true)
    )
}

fun saveFocusSettings(context: Context, s: FocusSettings) {
    context.getSharedPreferences("focus_flow_prefs", Context.MODE_PRIVATE)
        .edit()
        .putInt("set_sound_idx_v3", s.soundPresetIndex)
        .putFloat("set_sound_vol", s.soundVolume)
        .putBoolean("set_motion_on", s.motionEnabled)
        .putInt("set_motion_sens", s.motionSensitivity)
        .putInt("set_poke_up_act", s.pokeUpActionIndex)
        .putInt("set_poke_down_act", s.pokeDownActionIndex)
        .putInt("set_poke_center_act", s.pokeCenterActionIndex)
        .putInt("set_reward_poke_up_act", s.rewardPokeUpActionIndex)
        .putInt("set_reward_poke_down_act", s.rewardPokeDownActionIndex)
        .putBoolean("set_prox_wave_on", s.proximityWaveEnabled)
        .putInt("set_prox_wave_act", s.proximityWaveActionIndex)
        .putBoolean("set_desk_dtap_on", s.deskDoubleTapEnabled)
        .putInt("set_desk_dtap_sens", s.deskDoubleTapSensitivity)
        .putInt("set_desk_dtap_act", s.deskDoubleTapActionIndex)
        .putBoolean("set_poke_dbl_up_on", s.pokeDoubleUpEnabled)
        .putInt("set_poke_dbl_up_act", s.pokeDoubleUpActionIndex)
        .putBoolean("set_poke_fb_beep", s.pokeFeedbackBeep)
        .putBoolean("set_poke_fb_vib", s.pokeFeedbackVibrate)
        .putBoolean("set_auto_bright", s.autoBrightnessEnabled)
        .putInt("set_bright_high_h", s.brightHighHour)
        .putInt("set_bright_low_h", s.brightLowHour)
        .putBoolean("set_light_sensor_night", s.lightSensorNightEnabled)
        .putInt("set_light_sensor_end_h", s.lightSensorEndHour)
        .putBoolean("set_dark_auto_sleep_wave", s.darkAutoSleepWaveEnabled)
        .putInt("set_idle_micro_style", s.idleMicroStyleIndex)
        .putInt("set_idle_micro_layout", s.idleMicroLayoutIndex)
        .putBoolean("set_idle_finger_cam", s.idleFingerCameraEnabled)
        .putBoolean("set_clock_eye_care_on", s.clockEyeCareEnabled)
        .putBoolean("set_idle_custom_color", s.idleCustomColorEnabled)
        .putFloat("set_idle_bg_hue", s.idleCustomBgHue)
        .putFloat("set_idle_bg_light", s.idleCustomBgLightness)
        .putFloat("set_idle_acc_hue", s.idleCustomAccentHue)
        .putBoolean("set_root_charge_90", s.rootChargeLimit90Enabled)
        .putBoolean("set_voice_on", s.voiceEnabled)
        .putBoolean("set_china_mirror", s.useChinaMirror)
        .putBoolean("set_auto_upd", s.autoCheckUpdateEnabled)
        .putInt("set_sched_peek_sec", s.schedulePeekDurationSec)
        .putBoolean("set_show_light", s.showMotionStatusLight)
        .putBoolean("set_vib_finish", s.vibrateOnFinish)
        .putBoolean("set_vib_start", s.vibrateOnStart)
        .putInt("set_vib_dur", s.vibrateDurationMs)
        .putInt("set_vib_gap", s.vibrateGapMs)
        .putInt("set_vib_count", s.vibrateCount)
        .putInt("set_vib_amp", s.vibrateAmplitude)
        .putBoolean("set_tick_on", s.tickSoundEnabled)
        .putInt("set_tick_idx", s.tickSoundIndex)
        .putFloat("set_tick_vol", s.tickSoundVolume)
        .putBoolean("set_root_on", s.rootEnabled)
        .putBoolean("set_root_silent_upd", s.rootSilentUpdateEnabled)
        .putBoolean("set_root_cal_1m", s.rootCalendarSyncEveryMin)
        .putInt("set_mix1_idx", s.mixLayer1PresetIndex)
        .putFloat("set_mix1_vol", s.mixLayer1Volume)
        .putInt("set_mix2_idx", s.mixLayer2PresetIndex)
        .putFloat("set_mix2_vol", s.mixLayer2Volume)
        .putBoolean("set_overtime_on", s.overtimeEnabled)
        .putInt("set_ota_interval", s.otaIntervalSeconds)
        .putBoolean("set_airwave_on", s.airWaveEnabled)
        .putInt("set_airwave_sens", s.airWaveSensitivity)
        .putInt("set_airwave_rtl_act", s.airWaveRightToLeftActionIndex)
        .putInt("set_airwave_ltr_act", s.airWaveLeftToRightActionIndex)
        .putInt("set_airwave_btt_act", s.airWaveBottomToTopActionIndex)
        .putBoolean("set_airwave_flip_h", s.airWaveFlipHorizontal)
        .putBoolean("set_airwave_prox_guard_v2", s.airWaveProximityGuard)
        .putInt("set_finish_banner_sec", s.finishExtendBannerSec)
        .putInt("set_pomo_work_min", s.pomodoroWorkMinutes)
        .putInt("set_pomo_break_min", s.pomodoroBreakMinutes)
        .putInt("set_pomo_rounds", s.pomodoroTotalRounds)
        .putBoolean("set_sync_mqtt_on_v2", s.syncMqttEnabled)
        .putString("set_sync_pass", s.syncPassphrase)
        .putString("set_sync_mqtt_host", s.syncMqttHost)
        .putInt("set_sync_mqtt_port", s.syncMqttPort)
        .putBoolean("set_sync_supa_on", s.syncSupabaseEnabled)
        .putString("set_sync_supa_url", s.syncSupabaseUrl)
        .putString("set_sync_supa_key", s.syncSupabaseKey)
        .putBoolean("set_sync_gestures", s.syncIncludeGestures)
        .apply()
}

private enum class SettingsTab(val label: String) {
    SOUND("声景"),
    TICK_VIB("滴滴振动"),
    MOTION("手势语音"),
    SYNC("多机同步"),
    SYSTEM("亮度更新")
}

@Composable
fun FocusSettingsPanel(
    context: Context,
    settings: FocusSettings,
    isLandscape: Boolean,
    isSoundPlaying: Boolean,
    motionState: StandMotionState,
    voiceStatus: String,
    airWaveStatus: String,
    ambientLightState: AmbientLightState = AmbientLightState(),
    chargeLimitStatus: String = "",
    latestRelease: ReleaseInfo?,
    onReleaseFound: (ReleaseInfo?) -> Unit,
    onChange: (FocusSettings) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onToggleAirWave: (Boolean) -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                        fontSize = 11.sp,
                        maxLines = 1,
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
                SettingsTab.TICK_VIB -> TickAndVibrationSection(
                    context = context,
                    settings = settings,
                    onChange = onChange
                )
                SettingsTab.MOTION -> MotionAndVoiceSection(
                    settings = settings,
                    motionState = motionState,
                    voiceStatus = voiceStatus,
                    airWaveStatus = airWaveStatus,
                    onChange = onChange,
                    onToggleVoice = onToggleVoice,
                    onToggleAirWave = onToggleAirWave
                )
                SettingsTab.SYNC -> SyncSettingsSection(
                    context = context,
                    settings = settings,
                    onChange = onChange
                )
                SettingsTab.SYSTEM -> SystemUpdateSection(
                    context = context,
                    settings = settings,
                    ambientLightState = ambientLightState,
                    chargeLimitStatus = chargeLimitStatus,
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

    // 多轨白噪音混音（叠音 1 & 叠音 2，独立音量调节）
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PanelCard)
            .border(1.dp, Color(0xFFE8E8EE), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("多轨白噪音混音（可同时叠加 2 层声音）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
        val mixOptions = listOf(
            -1 to "关闭",
            FocusSoundPreset.RAIN_DARK.ordinal to "细雨",
            FocusSoundPreset.BROWN_NOISE.ordinal to "棕噪音",
            FocusSoundPreset.DEEP_OCEAN.ordinal to "深海",
            FocusSoundPreset.PINK_NOISE.ordinal to "粉噪音",
            FocusSoundPreset.ALPHA_10HZ.ordinal to "α波10Hz",
            FocusSoundPreset.GAMMA_40HZ.ordinal to "γ波40Hz"
        )
        Text("叠音层 1（音量 ${(settings.mixLayer1Volume * 100).roundToInt()}%）", fontSize = 11.sp, color = PanelSub)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            mixOptions.forEach { (idx, name) ->
                val sel = settings.mixLayer1PresetIndex == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                        .clickable { onChange(settings.copy(mixLayer1PresetIndex = idx)) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(name, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (sel) Color.White else PanelInk)
                }
            }
        }
        if (settings.mixLayer1PresetIndex >= 0) {
            Slider(
                value = settings.mixLayer1Volume,
                onValueChange = { onChange(settings.copy(mixLayer1Volume = it)) },
                valueRange = 0.05f..1.0f
            )
        }

        Text("叠音层 2（音量 ${(settings.mixLayer2Volume * 100).roundToInt()}%）", fontSize = 11.sp, color = PanelSub)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            mixOptions.forEach { (idx, name) ->
                val sel = settings.mixLayer2PresetIndex == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) PanelInk else Color(0xFFEAEAF2))
                        .clickable { onChange(settings.copy(mixLayer2PresetIndex = idx)) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(name, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (sel) Color.White else PanelInk)
                }
            }
        }
        if (settings.mixLayer2PresetIndex >= 0) {
            Slider(
                value = settings.mixLayer2Volume,
                onValueChange = { onChange(settings.copy(mixLayer2Volume = it)) },
                valueRange = 0.05f..1.0f
            )
        }
    }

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
    airWaveStatus: String,
    onChange: (FocusSettings) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onToggleAirWave: (Boolean) -> Unit
) {
    // 前置摄像头隔空挥手感应卡片（从右往左 / 从下往上 / 从左往右 3 方向独立定制）
    var editingAirDir by remember { mutableStateOf(AirWaveDirection.RIGHT_TO_LEFT) }
    var expandAirActions by remember { mutableStateOf(false) }
    val rtlTitle = TouchAction.entries[settings.airWaveRightToLeftActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val bttTitle = TouchAction.entries[settings.airWaveBottomToTopActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val ltrTitle = TouchAction.entries[settings.airWaveLeftToRightActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title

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
                Text("隔空挥手感应（前置摄像头）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("状态：$airWaveStatus（有 Root 自动授摄像头权限）", fontSize = 11.sp, color = PanelAccent, fontWeight = FontWeight.Medium)
            }
            Switch(
                checked = settings.airWaveEnabled,
                onCheckedChange = onToggleAirWave
            )
        }
        Text(
            text = "在摄像头前 10~35cm 处挥手即可免触控触发，内置 1.1 秒防回手冷却与强光过滤（退后台自动释放前摄）",
            fontSize = 11.sp,
            color = PanelSub
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("灵敏度", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
            listOf("低（防误触）", "中（推荐）", "高（轻挥）").forEachIndexed { idx, label ->
                val active = settings.airWaveSensitivity == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) PanelInk else Color.White)
                        .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(50))
                        .clickable { onChange(settings.copy(airWaveSensitivity = idx)) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(label, fontSize = 11.sp, color = if (active) Color.White else PanelInk)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("极严贴近模式（仅限 5cm 内）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("默认关闭以支持 30cm 隔空轻挥；若环境人多走动可开启此项", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.airWaveProximityGuard,
                onCheckedChange = { onChange(settings.copy(airWaveProximityGuard = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("左右挥手方向反转", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("若实测左挥与右挥正好相反，打开此项即可修正", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.airWaveFlipHorizontal,
                onCheckedChange = { onChange(settings.copy(airWaveFlipHorizontal = it)) }
            )
        }

        Text("点击下方方向可分别设置功能（15 种任选）：", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelInk)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                AirWaveDirection.RIGHT_TO_LEFT to "← 右往左挥\n$rtlTitle",
                AirWaveDirection.BOTTOM_TO_TOP to "↑ 下往上挥\n$bttTitle",
                AirWaveDirection.LEFT_TO_RIGHT to "→ 左往右挥\n$ltrTitle"
            ).forEach { (dir, label) ->
                val active = expandAirActions && editingAirDir == dir
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) PanelInk else Color.White)
                        .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(12.dp))
                        .clickable {
                            if (expandAirActions && editingAirDir == dir) {
                                expandAirActions = false
                            } else {
                                editingAirDir = dir
                                expandAirActions = true
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) Color.White else PanelInk,
                        maxLines = 2
                    )
                }
            }
        }

        if (expandAirActions) {
            val curAirIdx = when (editingAirDir) {
                AirWaveDirection.RIGHT_TO_LEFT -> settings.airWaveRightToLeftActionIndex
                AirWaveDirection.BOTTOM_TO_TOP -> settings.airWaveBottomToTopActionIndex
                AirWaveDirection.LEFT_TO_RIGHT -> settings.airWaveLeftToRightActionIndex
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                TouchAction.entries.forEachIndexed { idx, action ->
                    val selected = idx == curAirIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFFF1EEFF) else Color.White)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) PanelAccent else Color(0xFFE6E6EE),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                when (editingAirDir) {
                                    AirWaveDirection.RIGHT_TO_LEFT -> onChange(settings.copy(airWaveRightToLeftActionIndex = idx))
                                    AirWaveDirection.BOTTOM_TO_TOP -> onChange(settings.copy(airWaveBottomToTopActionIndex = idx))
                                    AirWaveDirection.LEFT_TO_RIGHT -> onChange(settings.copy(airWaveLeftToRightActionIndex = idx))
                                }
                                expandAirActions = false
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${idx + 1}. ${action.title}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                            Text(action.desc, fontSize = 10.sp, color = PanelSub)
                        }
                        if (selected) {
                            Text("已选", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelAccent)
                        }
                    }
                }
            }
        }
    }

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
            text = "精简高频口令（识别更准）：播放/继续/暂停/静音/下一个；今日日程/今日任务/日程和任务/记分板；下一页/换规格/换菜单；打开滴滴/关闭滴滴/换滴滴；纯黑/亮一点/同步日历/返回",
            fontSize = 11.sp,
            color = PanelSub
        )
    }

    val dotColor = when (motionState) {
        StandMotionState.ARMED -> Color(0xFF1B8A4B)
        StandMotionState.SETTLING -> Color(0xFFE68A00)
        StandMotionState.COOLDOWN -> PanelAccent
        StandMotionState.TOUCH_PAUSED -> Color(0xFFE53935)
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
                Text("放上软支架静止 2.5 秒后就绪，触摸屏幕时自动暂停防误触", fontSize = 11.sp, color = PanelSub)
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("右上角显示感应状态灯", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("绿=就绪 / 黄=回稳 / 紫=冷却 / 红=触屏暂停", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.showMotionStatusLight,
                onCheckedChange = { onChange(settings.copy(showMotionStatusLight = it)) }
            )
        }
    }

    // 今日日程预览停留时长设置
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("日程 / 任务浮层显示时长", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
        Text("触发「查看今日全部日程」后的自动关闭时间，选「不自动关闭」则常驻", fontSize = 11.sp, color = PanelSub)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val options = listOf(
                10 to "10秒",
                20 to "20秒",
                30 to "30秒",
                40 to "40秒",
                60 to "1分钟",
                300 to "5分钟",
                600 to "10分钟",
                0 to "不自动关闭"
            )
            options.forEach { (sec, label) ->
                val active = settings.schedulePeekDurationSec == sec
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) PanelInk else Color.White)
                        .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(50))
                        .clickable { onChange(settings.copy(schedulePeekDurationSec = sec)) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(label, fontSize = 11.sp, color = if (active) Color.White else PanelInk)
                }
            }
        }
    }

    // 轻碰触发反馈开关（滴滴声 / 震动可独立开启或同时开启）
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PanelCard)
            .border(1.dp, Color(0xFFE8E8EE), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("轻碰触发反馈（滴滴声 & 震动）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("轻碰「滴滴」声提示", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("触发上戳/下戳/戳正面边框时响一声清脆滴滴声", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.pokeFeedbackBeep,
                onCheckedChange = { onChange(settings.copy(pokeFeedbackBeep = it)) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("轻碰震动反馈", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("触发时短促震动一下（已防自身震动误触发）", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.pokeFeedbackVibrate,
                onCheckedChange = { onChange(settings.copy(pokeFeedbackVibrate = it)) }
            )
        }
    }

    // 新增三大盲操快捷手势独立开关 + 轻敲桌面两下 4 档灵敏度
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .border(1.dp, Color(0xFFE6E6EC), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("进阶盲操手势（均可在下方 15+ 项列表自由选功能）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelAccent)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("↑↑ 往上连戳两下（防支架回弹）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("往下和戳刘海保持单戳零延迟；默认打开任务表", fontSize = 10.sp, color = PanelSub)
            }
            Switch(checked = settings.pokeDoubleUpEnabled, onCheckedChange = { onChange(settings.copy(pokeDoubleUpEnabled = it)) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("✋ 刘海前手掌虚晃一下（红外零耗电）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("手掌在刘海前掠过遮挡约 0.1~1 秒触发；默认打开日程表", fontSize = 10.sp, color = PanelSub)
            }
            Switch(checked = settings.proximityWaveEnabled, onCheckedChange = { onChange(settings.copy(proximityWaveEnabled = it)) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("✊ 指节轻敲桌面两下（桌面共振双击）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("在桌边清脆“咚咚”连敲两下触发，支持 4 档灵敏度", fontSize = 10.sp, color = PanelSub)
            }
            Switch(checked = settings.deskDoubleTapEnabled, onCheckedChange = { onChange(settings.copy(deskDoubleTapEnabled = it)) })
        }
        if (settings.deskDoubleTapEnabled) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("低·防误触", "中·推荐", "高·轻敲", "极高·极轻").forEachIndexed { lvl, lbl ->
                    val sel = settings.deskDoubleTapSensitivity == lvl
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) PanelAccent else Color(0xFFF3F3F7))
                            .clickable { onChange(settings.copy(deskDoubleTapSensitivity = lvl)) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk, maxLines = 1)
                    }
                }
            }
        }
    }

    // 0=主界面往上戳, 1=主界面戳正面, 2=主界面往下戳, 3=奖励台往上戳, 4=奖励台往下戳, 5=往上连戳两下, 6=刘海虚晃一下, 7=轻敲桌面两下
    var editingSlot by remember { mutableIntStateOf(0) }
    val upTitle = TouchAction.entries[settings.pokeUpActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val centerTitle = TouchAction.entries[settings.pokeCenterActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val downTitle = TouchAction.entries[settings.pokeDownActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val rewardUpTitle = TouchAction.entries[settings.rewardPokeUpActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val rewardDownTitle = TouchAction.entries[settings.rewardPokeDownActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val dblUpTitle = TouchAction.entries[settings.pokeDoubleUpActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val proxTitle = TouchAction.entries[settings.proximityWaveActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title
    val deskTapTitle = TouchAction.entries[settings.deskDoubleTapActionIndex.coerceIn(0, TouchAction.entries.lastIndex)].title

    Text("选择轻碰位置并单独设置动作（${TouchAction.entries.size} 种任选）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            0 to "↑ 往上戳\n$upTitle",
            1 to "● 戳正面/边框\n$centerTitle",
            2 to "↓ 往下戳\n$downTitle"
        ).forEach { (slot, label) ->
            val active = editingSlot == slot
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) PanelInk else PanelCard)
                    .border(1.dp, if (active) PanelInk else Color(0xFFDDDDDF), RoundedCornerShape(14.dp))
                    .clickable { editingSlot = slot }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) Color.White else PanelInk,
                    maxLines = 2
                )
            }
        }
    }

    Text("专注奖励兑换台专属轻戳动作（同样支持全部 ${TouchAction.entries.size} 项任选）", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelAccent)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            3 to "奖励台 ↑ 往上戳\n$rewardUpTitle",
            4 to "奖励台 ↓ 往下戳\n$rewardDownTitle"
        ).forEach { (slot, label) ->
            val active = editingSlot == slot
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) PanelAccent else PanelCard)
                    .border(1.dp, if (active) PanelAccent else Color(0xFFDDDDDF), RoundedCornerShape(14.dp))
                    .clickable { editingSlot = slot }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) Color.White else PanelInk,
                    maxLines = 2
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            5 to "↑↑ 往上连戳两下\n$dblUpTitle",
            6 to "✋ 刘海虚晃一下\n$proxTitle",
            7 to "✊ 轻敲桌面两下\n$deskTapTitle"
        ).forEach { (slot, label) ->
            val active = editingSlot == slot
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) Color(0xFF0F766E) else PanelCard)
                    .border(1.dp, if (active) Color(0xFF0F766E) else Color(0xFFDDDDDF), RoundedCornerShape(14.dp))
                    .clickable { editingSlot = slot }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) Color.White else PanelInk,
                    maxLines = 2
                )
            }
        }
    }

    val currentIdx = when (editingSlot) {
        0 -> settings.pokeUpActionIndex
        1 -> settings.pokeCenterActionIndex
        2 -> settings.pokeDownActionIndex
        3 -> settings.rewardPokeUpActionIndex
        4 -> settings.rewardPokeDownActionIndex
        5 -> settings.pokeDoubleUpActionIndex
        6 -> settings.proximityWaveActionIndex
        else -> settings.deskDoubleTapActionIndex
    }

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
                    when (editingSlot) {
                        0 -> onChange(settings.copy(pokeUpActionIndex = idx))
                        1 -> onChange(settings.copy(pokeCenterActionIndex = idx))
                        2 -> onChange(settings.copy(pokeDownActionIndex = idx))
                        3 -> onChange(settings.copy(rewardPokeUpActionIndex = idx))
                        4 -> onChange(settings.copy(rewardPokeDownActionIndex = idx))
                        5 -> onChange(settings.copy(pokeDoubleUpActionIndex = idx))
                        6 -> onChange(settings.copy(proximityWaveActionIndex = idx))
                        else -> onChange(settings.copy(deskDoubleTapActionIndex = idx))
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
                    text = when (editingSlot) {
                        0 -> "↑ 已选"
                        1 -> "● 已选"
                        2 -> "↓ 已选"
                        3 -> "奖励台↑ 已选"
                        4 -> "奖励台↓ 已选"
                        5 -> "↑↑连戳 已选"
                        6 -> "✋虚晃 已选"
                        else -> "✊敲桌 已选"
                    },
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
    ambientLightState: AmbientLightState = AmbientLightState(),
    chargeLimitStatus: String = "",
    latestRelease: ReleaseInfo?,
    onReleaseFound: (ReleaseInfo?) -> Unit,
    onChange: (FocusSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("") }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val inHigh = isInHighBrightnessWindow(hour, settings.brightHighHour, settings.brightLowHour)
    val highStr = String.format("%02d:00", settings.brightHighHour)
    val lowStr = String.format("%02d:00", settings.brightLowHour)
    val brightDesc = when {
        !settings.autoBrightnessEnabled -> "当前：跟随系统亮度"
        settings.lightSensorNightEnabled -> if (ambientLightState.isRoomDark) {
            "当前：光线自动检测已关灯 → 最低护眼亮度（1%）"
        } else {
            "当前：光线自动检测开灯/明亮 → 保持正常高亮（100%）"
        }
        inHigh -> "当前：最高亮度（100%）· 手动时段 $highStr–$lowStr"
        else -> "当前：最低亮度（1%）· 手动时段 $lowStr–$highStr"
    }
    val sensorLiveText = if (!ambientLightState.hasSensor) {
        "光线传感器：未检测到硬件传感器（监测时段将保持高亮）"
    } else if (ambientLightState.currentLux < 0f) {
        "光线传感器：正在读取环境光..."
    } else {
        val stateWord = if (ambientLightState.isRoomDark) "判定：已关灯" else "判定：开灯中"
        val basePart = if (ambientLightState.litBaselineLux >= 22f) " · 开灯基线 ${ambientLightState.litBaselineLux.toInt()} lux" else ""
        "光线传感器：当前 ${ambientLightState.currentLux.toInt()} lux（$stateWord$basePart）"
    }

    // 空档喝水/微行动界面：专属摄像头手指识别 + 5 种布局规格 + 10 套预设/手调自定义配色
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text("喝水微行动界面 · 规格 / 配色 / 专属摄像头", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)

        // 专属摄像头手指识别开关（仅在喝水界面启用）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFEEEFF7))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("专属摄像头手指打卡（比 1–5 自动点）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("仅在喝水界面开启前置镜头：比 1=喝水、4=洗手，稳 1 秒自动打卡 +0.1 专注度，5 秒内可撤回", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.idleFingerCameraEnabled,
                onCheckedChange = { onChange(settings.copy(idleFingerCameraEnabled = it)) }
            )
        }

        // 时间界面专属：前置摄像头久坐 20 分钟护眼红屏提醒开关
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFEF2F2))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("时间界面 · 久坐 20 分钟红屏护眼提醒", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("仅在纯时间界面开启前置镜头：检测到在座满 20 分钟全屏变红提醒远眺；你在座位上时 3 分钟倒计时暂停，离开后才开始 3:00 倒计时", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.clockEyeCareEnabled,
                onCheckedChange = { onChange(settings.copy(clockEyeCareEnabled = it)) }
            )
        }

        // 5 种截然不同的布局规格
        Text("界面布局规格（5 种排布）", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelInk)
        IdleMicroLayoutSpecs.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEachIndexed { colIdx, specName ->
                    val idx = rowIdx * 2 + colIdx
                    val sel = settings.idleMicroLayoutIndex == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                            .clickable { onChange(settings.copy(idleMicroLayoutIndex = idx)) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(specName, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }

        // 手动画/自定义配色开关 + 调色滑条
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("自定义手调色（自己拖背景与强调色）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("开启后可自由调任何浅色/深色背景与高亮配色", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.idleCustomColorEnabled,
                onCheckedChange = { onChange(settings.copy(idleCustomColorEnabled = it)) }
            )
        }
        if (settings.idleCustomColorEnabled) {
            val previewBg = hslToComposeColor(settings.idleCustomBgHue, 0.30f, settings.idleCustomBgLightness)
            val previewAcc = hslToComposeColor(settings.idleCustomAccentHue, 0.78f, 0.48f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(previewBg)
                    .border(1.dp, previewAcc, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "实时配色预览",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (settings.idleCustomBgLightness >= 0.56f) Color(0xFF111827) else Color.White
                )
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(previewAcc))
            }
            Text("背景色相 (${settings.idleCustomBgHue.toInt()}°)", fontSize = 10.sp, color = PanelSub)
            Slider(
                value = settings.idleCustomBgHue,
                onValueChange = { onChange(settings.copy(idleCustomBgHue = it)) },
                valueRange = 0f..360f
            )
            Text("背景明暗 (${(settings.idleCustomBgLightness * 100).toInt()}% · 左深色 / 右浅白)", fontSize = 10.sp, color = PanelSub)
            Slider(
                value = settings.idleCustomBgLightness,
                onValueChange = { onChange(settings.copy(idleCustomBgLightness = it)) },
                valueRange = 0.06f..0.98f
            )
            Text("强调色相 (${settings.idleCustomAccentHue.toInt()}°)", fontSize = 10.sp, color = PanelSub)
            Slider(
                value = settings.idleCustomAccentHue,
                onValueChange = { onChange(settings.copy(idleCustomAccentHue = it)) },
                valueRange = 0f..360f
            )
        } else {
            Text("预设配色（前 6 款浅白 + 后 4 款深色）", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelInk)
            IdleMicroThemes.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEachIndexed { colIdx, theme ->
                        val idx = rowIdx * 2 + colIdx
                        val sel = settings.idleMicroStyleIndex == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                                .clickable { onChange(settings.copy(idleMicroStyleIndex = idx, idleCustomColorEnabled = false)) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(theme.bgBrushColors.first())
                                    .border(1.dp, if (theme.isLight) Color(0xFFCBD5E1) else Color(0xFF475569), CircleShape)
                            )
                            Text(
                                text = theme.name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else PanelInk,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    // 自定义时段定时自动亮度 + 夜间光线传感器监测卡片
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
                Text("光线自动感应调亮（以开关灯为准）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("已移除 23 点强制压暗，全天完全以检测开灯/关灯为准", fontSize = 11.sp, color = PanelSub)
            }
            Switch(
                checked = settings.autoBrightnessEnabled,
                onCheckedChange = { onChange(settings.copy(autoBrightnessEnabled = it)) }
            )
        }

        if (settings.autoBrightnessEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自动检测开灯/关灯调亮", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                    Text("开灯保持高亮；关灯骤暗 3.5 秒自动压到最低（抗微光/挥手误触）", fontSize = 10.sp, color = PanelSub)
                }
                Switch(
                    checked = settings.lightSensorNightEnabled,
                    onCheckedChange = { onChange(settings.copy(lightSensorNightEnabled = it)) }
                )
            }
            if (settings.lightSensorNightEnabled) {
                Text(sensorLiveText, fontSize = 10.sp, color = Color(0xFF2D6A4F), fontWeight = FontWeight.Medium)
            } else {
                HourAdjustRow("最高亮度开始时间", settings.brightHighHour) { h ->
                    onChange(settings.copy(brightHighHour = h))
                }
                HourAdjustRow("最低亮度开始时间", settings.brightLowHour) { h ->
                    onChange(settings.copy(brightLowHour = h))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("关灯自动助眠声（仅向上戳切 3 档）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                    Text("关灯自动开①深度睡眠波，向上戳依次切②屋顶雨声 ③自然雨声；开灯自动恢复", fontSize = 10.sp, color = PanelSub)
                }
                Switch(
                    checked = settings.darkAutoSleepWaveEnabled,
                    onCheckedChange = { onChange(settings.copy(darkAutoSleepWaveEnabled = it)) }
                )
            }
        }
        Text(brightDesc, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = PanelAccent)
    }

    // Root 90% 充电保护卡片（防 24 小时插电鼓包）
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
                Text("【Root】90% 充电上限保护", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("充到 90% 自动暂停充电防鼓包，掉到 82% 自动补电", fontSize = 11.sp, color = PanelSub)
            }
            Switch(
                checked = settings.rootChargeLimit90Enabled,
                onCheckedChange = { onChange(settings.copy(rootChargeLimit90Enabled = it)) }
            )
        }
        if (chargeLimitStatus.isNotBlank()) {
            Text(chargeLimitStatus, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF2D6A4F))
        }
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
            Column(modifier = Modifier.weight(1f)) {
                Text("每 10 秒实时检测新版本并自动下载安装", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("发现新版本自动后台下载，完成后自动弹出安装界面", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.autoCheckUpdateEnabled,
                onCheckedChange = { onChange(settings.copy(autoCheckUpdateEnabled = it)) }
            )
        }

        // OTA 检测频率选择（防限流）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(10 to "10秒", 60 to "1分钟(推荐)", 300 to "5分钟", 900 to "15分钟").forEach { (sec, lbl) ->
                val sel = settings.otaIntervalSeconds == sec
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                        .clickable { onChange(settings.copy(otaIntervalSeconds = sec)) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk)
                }
            }
        }

        // 倒计时结束自动转入超额正计时开关
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("倒计时结束自动转入「超额正计时」", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("到点仍处于心流状态时自动显示 +05:20 继续计时", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.overtimeEnabled,
                onCheckedChange = { onChange(settings.copy(overtimeEnabled = it)) }
            )
        }

        // 专注结束弹出「再续 10 分钟」小条时长选择
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("专注结束「+10 分钟续杯」小条时长", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
            Text("日历、手动、番茄每次到点都会弹出，超时自动收起不挡屏", fontSize = 10.sp, color = PanelSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "关闭", 10 to "10秒", 15 to "15秒(推荐)", 20 to "20秒", 30 to "30秒").forEach { (sec, lbl) ->
                    val sel = settings.finishExtendBannerSec == sec
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                            .clickable { onChange(settings.copy(finishExtendBannerSec = sec)) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk)
                    }
                }
            }
        }

        // 番茄自动循环默认参数（干活 + 休息）
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("番茄钟自动循环默认参数（待办页一键启动）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
            Text("独立运行不改谷歌日历，随时可点右上角「结束番茄」恢复日历", fontSize = 10.sp, color = PanelSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("专注", fontSize = 10.sp, color = PanelSub, modifier = Modifier.width(28.dp))
                listOf(25, 35, 45, 50, 60).forEach { m ->
                    val sel = settings.pomodoroWorkMinutes == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) PanelAccent else Color(0xFFEAEAF2))
                            .clickable { onChange(settings.copy(pomodoroWorkMinutes = m)) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${m}分", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("休息", fontSize = 10.sp, color = PanelSub, modifier = Modifier.width(28.dp))
                listOf(5, 10, 15).forEach { m ->
                    val sel = settings.pomodoroBreakMinutes == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) Color(0xFF2D6A4F) else Color(0xFFEAEAF2))
                            .clickable { onChange(settings.copy(pomodoroBreakMinutes = m)) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${m}分", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk)
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                listOf(2 to "2轮", 4 to "4轮", 0 to "无限").forEach { (r, lbl) ->
                    val sel = settings.pomodoroTotalRounds == r
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) PanelInk else Color(0xFFEAEAF2))
                            .clickable { onChange(settings.copy(pomodoroTotalRounds = r)) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PanelInk)
                    }
                }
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

    Spacer(Modifier.height(10.dp))

    var rootAuthorized by remember { mutableStateOf<Boolean?>(null) }
    var rootActionHint by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (settings.rootEnabled) {
            rootAuthorized = RootAutomationHelper.checkOrRequestRoot()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelCard)
            .border(1.dp, Color(0xFFE6E6EE), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Root 自动化（静默更新 & 1分钟日历刷新）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                val rootLabel = when (rootAuthorized) {
                    true -> "Root 状态：已授权 ✓（Magisk）"
                    false -> "Root 状态：未授权（普通手机不影响使用）"
                    null -> "Root 状态：检测中…"
                }
                Text(rootLabel, fontSize = 11.sp, color = if (rootAuthorized == true) Color(0xFF1B8A4B) else PanelSub)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PanelInk)
                    .clickable {
                        rootActionHint = "正在向 Magisk 申请 Root 权限…"
                        scope.launch {
                            val ok = RootAutomationHelper.checkOrRequestRoot(forceCheck = true)
                            rootAuthorized = ok
                            rootActionHint = if (ok) "Root 权限已获取成功！" else "未获取到 Root 权限，请在 Magisk 授权"
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("申请 Root", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Root 静默自动更新（免点安装）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("下载新版本后直接后台覆盖安装并自动重新打开专注", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.rootSilentUpdateEnabled,
                onCheckedChange = { onChange(settings.copy(rootSilentUpdateEnabled = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("每 1 分钟强制同步谷歌日历", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PanelInk)
                Text("打开专注期间每 60 秒主动拉取谷歌云端最新日程", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.rootCalendarSyncEveryMin,
                onCheckedChange = { onChange(settings.copy(rootCalendarSyncEveryMin = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PanelAccent)
                    .clickable {
                        rootActionHint = "正在强制同步谷歌日历…"
                        scope.launch {
                            RootAutomationHelper.forceRefreshGoogleCalendar(context, rootAuthorized == true)
                            rootActionHint = "已触发谷歌日历云端刷新！"
                        }
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("立即刷新日历", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1F2937))
                    .clickable {
                        rootActionHint = "正在执行 99 加速 + 刷新脚本…"
                        scope.launch {
                            val (_, msg) = RootAutomationHelper.runVpnFocusScript()
                            rootActionHint = msg
                        }
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("执行 99 加速刷新", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }

        if (rootActionHint.isNotEmpty()) {
            Text(rootActionHint, fontSize = 11.sp, color = PanelInk)
        }
    }
}


private data class VibPreset(val name: String, val dur: Int, val gap: Int, val cnt: Int, val amp: Int)

@Composable
private fun TickAndVibrationSection(
    context: Context,
    settings: FocusSettings,
    onChange: (FocusSettings) -> Unit
) {
    // 一、自定义振动提醒卡片
    val cycleMs = (settings.vibrateDurationMs + settings.vibrateGapMs).coerceAtLeast(100)
    val freqHz = 1000f / cycleMs.toFloat()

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
                Text("任务节点振动提醒（全参数自定义）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text(
                    text = "当前：${settings.vibrateDurationMs}ms × ${settings.vibrateCount}次 · 频率 ${String.format(java.util.Locale.US, "%.1f", freqHz)}次/秒 · 强度${settings.vibrateAmplitude}%",
                    fontSize = 11.sp,
                    color = PanelAccent,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PanelInk)
                    .clickable {
                        VibrationHelper.vibrateCustom(
                            context = context,
                            durationMs = settings.vibrateDurationMs,
                            gapMs = settings.vibrateGapMs,
                            count = settings.vibrateCount,
                            amplitudePercent = settings.vibrateAmplitude
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("试震一下", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("倒计时 / 任务结束时振动", fontSize = 12.sp, color = PanelInk, fontWeight = FontWeight.Medium)
            Switch(
                checked = settings.vibrateOnFinish,
                onCheckedChange = { onChange(settings.copy(vibrateOnFinish = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("下一个任务开始时振动", fontSize = 12.sp, color = PanelInk, fontWeight = FontWeight.Medium)
            Switch(
                checked = settings.vibrateOnStart,
                onCheckedChange = { onChange(settings.copy(vibrateOnStart = it)) }
            )
        }

        // 快捷手势预设
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val presets = listOf(
                VibPreset("轻柔单震", 120, 120, 1, 50),
                VibPreset("清晰双震", 220, 160, 2, 85),
                VibPreset("高频三连震", 110, 90, 3, 95),
                VibPreset("强力长震", 600, 250, 2, 100)
            )
            presets.forEach { p ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFDDDDDF), RoundedCornerShape(50))
                        .clickable {
                            onChange(
                                settings.copy(
                                    vibrateDurationMs = p.dur,
                                    vibrateGapMs = p.gap,
                                    vibrateCount = p.cnt,
                                    vibrateAmplitude = p.amp
                                )
                            )
                            VibrationHelper.vibrateCustom(context, p.dur, p.gap, p.cnt, p.amp)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(p.name, fontSize = 11.sp, color = PanelInk)
                }
            }
        }

        // 1. 单次振动时长
        VibSliderRow(
            label = "振动时长",
            valueText = "${settings.vibrateDurationMs}ms",
            value = settings.vibrateDurationMs.toFloat(),
            range = 50f..1000f
        ) { v ->
            onChange(settings.copy(vibrateDurationMs = (v / 10f).roundToInt() * 10))
        }

        // 2. 振动间隔（决定频率快慢）
        VibSliderRow(
            label = "振动间隔",
            valueText = "${settings.vibrateGapMs}ms",
            value = settings.vibrateGapMs.toFloat(),
            range = 50f..1000f
        ) { v ->
            onChange(settings.copy(vibrateGapMs = (v / 10f).roundToInt() * 10))
        }

        // 3. 振动次数
        VibSliderRow(
            label = "振动次数",
            valueText = "${settings.vibrateCount} 次",
            value = settings.vibrateCount.toFloat(),
            range = 1f..6f
        ) { v ->
            onChange(settings.copy(vibrateCount = v.roundToInt().coerceIn(1, 6)))
        }

        // 4. 振动强度（振幅）
        VibSliderRow(
            label = "振动强度",
            valueText = "${settings.vibrateAmplitude}%",
            value = settings.vibrateAmplitude.toFloat(),
            range = 20f..100f
        ) { v ->
            onChange(settings.copy(vibrateAmplitude = v.roundToInt().coerceIn(20, 100)))
        }
    }

    // 二、钟表“滴答”声卡片（8 种音色，可与白噪音同时叠加）
    val currentTick = ClockTickPreset.entries[settings.tickSoundIndex.coerceIn(0, ClockTickPreset.entries.lastIndex)]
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
                Text("钟表滴滴声（14 种单音音调）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("当前：${currentTick.displayName} · 可与学习声景同时叠加", fontSize = 11.sp, color = PanelSub)
            }
            Switch(
                checked = settings.tickSoundEnabled,
                onCheckedChange = { on ->
                    onChange(settings.copy(tickSoundEnabled = on))
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("滴滴音量 ${(settings.tickSoundVolume * 100).roundToInt()}%", fontSize = 11.sp, color = PanelSub, modifier = Modifier.width(74.dp))
            Slider(
                value = settings.tickSoundVolume,
                onValueChange = { v ->
                    val c = v.coerceIn(0.05f, 1.0f)
                    ClockTickEngine.setVolume(c)
                    onChange(settings.copy(tickSoundVolume = c))
                },
                valueRange = 0.05f..1.0f,
                modifier = Modifier.weight(1f)
            )
        }
    }

    ClockTickPreset.entries.forEachIndexed { idx, preset ->
        val selected = idx == settings.tickSoundIndex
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
                    onChange(settings.copy(tickSoundIndex = idx, tickSoundEnabled = true))
                    ClockTickEngine.selectPreset(preset)
                    ClockTickEngine.previewOnce(preset)
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${idx + 1}. ${preset.displayName}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text(preset.desc, fontSize = 11.sp, color = PanelSub)
            }
            if (selected) {
                Text(
                    text = if (settings.tickSoundEnabled) "滴滴中" else "已选",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PanelAccent
                )
            }
        }
    }
}

@Composable
private fun VibSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, fontSize = 11.sp, color = PanelInk, fontWeight = FontWeight.Medium, modifier = Modifier.width(54.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
        Text(valueText, fontSize = 11.sp, color = PanelAccent, fontWeight = FontWeight.Bold, modifier = Modifier.width(50.dp))
    }
}


@Composable
private fun SyncSettingsSection(
    context: Context,
    settings: FocusSettings,
    onChange: (FocusSettings) -> Unit
) {
    val syncUi by CloudSyncManager.uiState.collectAsState()
    var passInput by remember(settings.syncPassphrase) { mutableStateOf(settings.syncPassphrase) }
    var mqttHostInput by remember(settings.syncMqttHost) { mutableStateOf(settings.syncMqttHost) }
    var supaUrlInput by remember(settings.syncSupabaseUrl) { mutableStateOf(settings.syncSupabaseUrl) }
    var supaKeyInput by remember(settings.syncSupabaseKey) { mutableStateOf(settings.syncSupabaseKey) }
    var showSqlGuide by remember { mutableStateOf(false) }
    var showMqttAdvanced by remember { mutableStateOf(false) }
    var actionHint by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 顶部实时状态卡 + 一键安全上传/拉取
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF3F0FF))
                .border(1.dp, Color(0xFFD9D0FF), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("双引擎跨网实时同步（防覆盖保护已开启）", fontSize = 13.sp, fontWeight = FontWeight.Black, color = PanelInk)
            Text(
                text = "方案一 (MQTT秒推)：${syncUi.mqttStatus}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (syncUi.mqttStatus.startsWith("已连接")) Color(0xFF15803D) else PanelSub
            )
            Text(
                text = "方案二 (Supabase云库)：${syncUi.supabaseStatus}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (syncUi.supabaseStatus.startsWith("已连接")) Color(0xFF15803D) else PanelSub
            )
            Text(
                text = if (syncUi.lastSyncTime.isNotBlank()) "最近记录：${syncUi.lastSyncTime} · ${syncUi.lastSyncSummary}" else "状态：${syncUi.lastSyncSummary}",
                fontSize = 10.sp,
                color = PanelSub
            )
            if (actionHint.isNotBlank()) {
                Text(actionHint, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PanelAccent)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelAccent)
                        .clickable {
                            actionHint = "正在上传本机数据…"
                            CloudSyncManager.forcePushNow(context, settings) { msg ->
                                actionHint = msg
                            }
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("立即上传本机", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelInk)
                        .clickable {
                            actionHint = "正在拉取并智能合并…"
                            CloudSyncManager.forcePullNow(context, settings) { msg ->
                                actionHint = msg
                            }
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("拉取云端合并", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            Text(
                text = "安全提示：覆盖安装不会删老数据。先在已有余额的 OPPO A3 上填暗号并点「立即上传本机」，再去另一台手机填同一暗号即可无损同步。",
                fontSize = 10.sp,
                color = Color(0xFF5B4A8A)
            )
        }

        // 共享加密同步暗号
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelCard)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("第一步：设置两台手机共用的「同步暗号」", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
            Text("用于 AES-256 端到端加密与私密房间号，两台手机填完全一样的暗号即可（无需注册登录）", fontSize = 10.sp, color = PanelSub)
            OutlinedTextField(
                value = passInput,
                onValueChange = {
                    passInput = it
                    onChange(settings.copy(syncPassphrase = it.trim()))
                },
                placeholder = { Text("例如：myfocus2026（建议 6 位以上）", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 方案一：MQTT 0.5~2秒实时推送
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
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
                    Text("方案一：加密暗号 1 秒实时推送 (MQTT)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                    Text("不限 Wi-Fi，4G/5G 远程出差 0.5~2 秒到达，零配置直接用", fontSize = 10.sp, color = PanelSub)
                }
                Switch(
                    checked = settings.syncMqttEnabled,
                    onCheckedChange = { onChange(settings.copy(syncMqttEnabled = it)) }
                )
            }
            Text(
                text = if (showMqttAdvanced) "收起高级服务器地址 ▲" else "自定义 MQTT 服务器（默认 broker.emqx.io）▼",
                fontSize = 10.sp,
                color = PanelAccent,
                modifier = Modifier.clickable { showMqttAdvanced = !showMqttAdvanced }
            )
            if (showMqttAdvanced) {
                OutlinedTextField(
                    value = mqttHostInput,
                    onValueChange = {
                        mqttHostInput = it
                        onChange(settings.copy(syncMqttHost = it.trim().ifBlank { "broker.emqx.io" }))
                    },
                    label = { Text("MQTT 服务器域名", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 方案二：Supabase 免费云数据库永久备份
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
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
                    Text("方案二：Supabase 云数据库永久备份", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                    Text("每 6 秒同步 + 云端永久存档，换新手机/重装也能找回全部专注币", fontSize = 10.sp, color = PanelSub)
                }
                Switch(
                    checked = settings.syncSupabaseEnabled,
                    onCheckedChange = { onChange(settings.copy(syncSupabaseEnabled = it)) }
                )
            }
            OutlinedTextField(
                value = supaUrlInput,
                onValueChange = {
                    supaUrlInput = it
                    onChange(settings.copy(syncSupabaseUrl = it.trim()))
                },
                label = { Text("Supabase Project URL", fontSize = 11.sp) },
                placeholder = { Text("https://xxxx.supabase.co", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = supaKeyInput,
                onValueChange = {
                    supaKeyInput = it
                    onChange(settings.copy(syncSupabaseKey = it.trim()))
                },
                label = { Text("Supabase Anon / Publishable Key", fontSize = 11.sp) },
                placeholder = { Text("粘贴项目 API Key", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showSqlGuide) "收起建表 SQL ▲" else "查看 Supabase 4 行建表 SQL ▼",
                    fontSize = 10.sp,
                    color = PanelAccent,
                    modifier = Modifier.clickable { showSqlGuide = !showSqlGuide }
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFEAEAF2))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("supabase_sql", CloudSyncManager.SUPABASE_SETUP_SQL))
                            Toast.makeText(context, "已复制建表 SQL，去 Supabase SQL Editor 粘贴运行即可", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("一键复制 SQL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                }
            }
            if (showSqlGuide) {
                Text(
                    text = CloudSyncManager.SUPABASE_SETUP_SQL,
                    fontSize = 10.sp,
                    color = PanelInk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFE0E0E8), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
            }
        }

        // 手势设置同步开关
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelCard)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("同步手势设置（上戳 / 下戳 / 连戳 / 虚晃 / 敲桌）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                Text("开启后两台手机的手势动作保持一致；想分开设置可关闭", fontSize = 10.sp, color = PanelSub)
            }
            Switch(
                checked = settings.syncIncludeGestures,
                onCheckedChange = { onChange(settings.copy(syncIncludeGestures = it)) }
            )
        }
    }
}
