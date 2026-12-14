package com.focusflow.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class CloudSyncUiState(
    val mqttStatus: String = "未开启",
    val supabaseStatus: String = "未开启",
    val lastSyncTime: String = "",
    val lastSyncSummary: String = "尚未同步"
)

/**
 * 双引擎多机实时同步管理器（方案一：AES-256 加密 MQTT 0.5~2 秒实时推送 + 方案二：Supabase 免费云数据库永久备份）
 * 核心安全原则：
 * 1. 零第三方依赖，纯 Kotlin Socket + HttpURLConnection + AES-256-GCM。
 * 2. 永不以空数据覆盖老数据（OPPO A3 已有专注块/微行动/余额绝对安全）：
 *    - 记分板按日期并集合并
 *    - 喝水/微行动每日每项取较大值
 *    - 兑换记录按 ID 去重并集，仅对显式撤销的 ID（墓碑）同步移除
 *    - 手势设置仅当远端修改时间更新且开关打开时才覆盖
 */
object CloudSyncManager {
    const val DEFAULT_SYNC_PASSPHRASE = "ff_cc1106065_private_sync_2026"
    private const val PREF_SYNC_META = "focus_flow_sync_meta"
    private const val KEY_DEVICE_ID = "sync_device_id"
    private const val KEY_DELETED_REWARDS = "sync_deleted_reward_ids"
    private const val KEY_GESTURES_UPDATED_MS = "sync_gestures_updated_ms"
    private const val KEY_LAST_REMOTE_SUPA_TS = "sync_last_remote_supa_ts"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(CloudSyncUiState())
    val uiState: StateFlow<CloudSyncUiState> = _uiState.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentSettings: FocusSettings = FocusSettings()

    @Volatile
    private var onRemoteMergedCallback: ((FocusSettings?) -> Unit)? = null

    private var mqttJob: Job? = null
    private var supabasePollJob: Job? = null
    private var debouncePushJob: Job? = null

    @Volatile
    private var activeMqttSocket: Socket? = null

    @Volatile
    private var activeMqttOut: OutputStream? = null

    private val mqttWriteLock = Any()

    fun getDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun recordDeletedRewardId(context: Context, rewardId: String) {
        if (rewardId.isBlank()) return
        val prefs = context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
        val cur = loadDeletedRewardIds(context).toMutableList()
        if (rewardId !in cur) {
            cur.add(0, rewardId)
            val trimmed = cur.take(200)
            val arr = JSONArray()
            trimmed.forEach { arr.put(it) }
            prefs.edit().putString(KEY_DELETED_REWARDS, arr.toString()).apply()
        }
    }

    fun markGesturesLocallyModified(context: Context) {
        context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_GESTURES_UPDATED_MS, System.currentTimeMillis())
            .apply()
    }

    private fun loadDeletedRewardIds(context: Context): Set<String> {
        val raw = context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            .getString(KEY_DELETED_REWARDS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) out.add(s)
            }
            out
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun saveDeletedRewardIds(context: Context, ids: Set<String>) {
        val arr = JSONArray()
        ids.take(200).forEach { arr.put(it) }
        context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DELETED_REWARDS, arr.toString())
            .apply()
    }

    private fun loadGesturesUpdatedMs(context: Context): Long {
        return context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            .getLong(KEY_GESTURES_UPDATED_MS, 0L)
    }

    private fun saveGesturesUpdatedMs(context: Context, ts: Long) {
        context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_GESTURES_UPDATED_MS, ts)
            .apply()
    }

    fun startOrUpdate(
        context: Context,
        settings: FocusSettings,
        onRemoteMerged: (FocusSettings?) -> Unit
    ) {
        val appCtx = context.applicationContext
        appContext = appCtx
        onRemoteMergedCallback = onRemoteMerged

        val prev = currentSettings
        currentSettings = settings

        val mqttConfigChanged = prev.syncMqttEnabled != settings.syncMqttEnabled ||
            prev.syncPassphrase != settings.syncPassphrase ||
            prev.syncMqttHost != settings.syncMqttHost ||
            prev.syncMqttPort != settings.syncMqttPort

        if (mqttConfigChanged || (settings.syncMqttEnabled && mqttJob?.isActive != true)) {
            restartMqttEngine(appCtx, settings)
        }
        if (!settings.syncMqttEnabled) {
            stopMqttEngine()
            updateUi { it.copy(mqttStatus = "未开启") }
        }

        val supaConfigChanged = prev.syncSupabaseEnabled != settings.syncSupabaseEnabled ||
            prev.syncSupabaseUrl != settings.syncSupabaseUrl ||
            prev.syncSupabaseKey != settings.syncSupabaseKey ||
            prev.syncPassphrase != settings.syncPassphrase

        if (supaConfigChanged || (settings.syncSupabaseEnabled && supabasePollJob?.isActive != true)) {
            restartSupabaseEngine(appCtx, settings)
        }
        if (!settings.syncSupabaseEnabled) {
            supabasePollJob?.cancel()
            supabasePollJob = null
            updateUi { it.copy(supabaseStatus = "未开启") }
        }
    }

    fun stopAll() {
        stopMqttEngine()
        supabasePollJob?.cancel()
        supabasePollJob = null
        debouncePushJob?.cancel()
        debouncePushJob = null
    }

    /** 本地发生任何喝水/记分板/兑换/手势变化后调用：防抖 250ms 后立刻双通道推送 */
    fun notifyLocalChanged(context: Context, settings: FocusSettings) {
        appContext = context.applicationContext
        currentSettings = settings
        if (!settings.syncMqttEnabled && !settings.syncSupabaseEnabled) return

        debouncePushJob?.cancel()
        debouncePushJob = scope.launch {
            delay(250L)
            pushNowInternal(context.applicationContext, settings, reason = "自动同步")
        }
    }

    /** 手动按钮：立即将本机数据作为最新快照推送到已开启的通道（OPPO A3 升级后首选） */
    fun forcePushNow(context: Context, settings: FocusSettings, onResult: (String) -> Unit) {
        appContext = context.applicationContext
        currentSettings = settings
        scope.launch {
            val msg = pushNowInternal(context.applicationContext, settings, reason = "手动上传本机")
            mainHandler.post { onResult(msg) }
        }
    }

    /** 手动按钮：立即从 Supabase 拉取并合并（同时若 MQTT 在线也会补发最新状态） */
    fun forcePullNow(context: Context, settings: FocusSettings, onResult: (String) -> Unit) {
        appContext = context.applicationContext
        currentSettings = settings
        scope.launch {
            var summary = ""
            if (settings.syncSupabaseEnabled && isSupabaseConfigured(settings)) {
                val ok = pullFromSupabaseOnce(context.applicationContext, settings, forceApply = true)
                summary = if (ok) "已从 Supabase 拉取并智能合并" else "Supabase 暂无云端记录或连接失败"
            } else if (settings.syncMqttEnabled && settings.syncPassphrase.isNotBlank()) {
                restartMqttEngine(context.applicationContext, settings)
                summary = "已重连 MQTT 通道拉取最新保留快照"
            } else {
                summary = "请先开启方案一或方案二并填写配置"
            }
            mainHandler.post { onResult(summary) }
        }
    }

    private fun updateUi(transform: (CloudSyncUiState) -> CloudSyncUiState) {
        _uiState.value = transform(_uiState.value)
    }

    private fun nowTimeStr(): String = timeFmt.format(Date())

    private fun isSupabaseConfigured(s: FocusSettings): Boolean {
        return s.syncSupabaseUrl.trim().startsWith("http") && s.syncSupabaseKey.trim().length >= 16
    }

    // ==================== 快照打包与安全防覆盖合并 ====================

    private fun buildLocalSnapshotJson(context: Context, settings: FocusSettings): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("deviceId", getDeviceId(context))
        root.put("updatedAtMs", System.currentTimeMillis())

        // 1. 记分板全部天数
        val dwRaw = context.getSharedPreferences("focus_flow_deep_work", Context.MODE_PRIVATE)
            .getString("days_json", null)
        val dwObj = try {
            if (!dwRaw.isNullOrBlank()) JSONObject(dwRaw) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
        root.put("deepWorkDays", dwObj)
        root.put("weekGoal", DeepWorkStore.loadWeekGoal(context))

        // 2. 喝水/微行动全部历史日期次数
        root.put("idleMicroDaily", IdleMicroActionStore.exportAllJson(context))

        // 3. 奖励兑换记录 + 撤销墓碑
        val rewardRaw = context.getSharedPreferences("focus_reward_store_v1", Context.MODE_PRIVATE)
            .getString("redemption_records_json", null)
        val rewardArr = try {
            if (!rewardRaw.isNullOrBlank()) JSONArray(rewardRaw) else JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
        root.put("redemptions", rewardArr)

        val delArr = JSONArray()
        loadDeletedRewardIds(context).forEach { delArr.put(it) }
        root.put("deletedRewardIds", delArr)

        // 4. 手势与核心交互设置
        root.put("gesturesUpdatedAtMs", loadGesturesUpdatedMs(context))
        val gObj = JSONObject().apply {
            put("motionSensitivity", settings.motionSensitivity)
            put("pokeUpActionIndex", settings.pokeUpActionIndex)
            put("pokeDownActionIndex", settings.pokeDownActionIndex)
            put("pokeCenterActionIndex", settings.pokeCenterActionIndex)
            put("rewardPokeUpActionIndex", settings.rewardPokeUpActionIndex)
            put("rewardPokeDownActionIndex", settings.rewardPokeDownActionIndex)
            put("proximityWaveEnabled", settings.proximityWaveEnabled)
            put("proximityWaveActionIndex", settings.proximityWaveActionIndex)
            put("deskDoubleTapEnabled", settings.deskDoubleTapEnabled)
            put("deskDoubleTapSensitivity", settings.deskDoubleTapSensitivity)
            put("deskDoubleTapActionIndex", settings.deskDoubleTapActionIndex)
            put("pokeDoubleUpEnabled", settings.pokeDoubleUpEnabled)
            put("pokeDoubleUpActionIndex", settings.pokeDoubleUpActionIndex)
        }
        root.put("gestures", gObj)

        // 5. 任务栏（含 Google Tasks 自动导入的任务）
        val todosArr = JSONArray()
        TodoStore.load(context).forEach { t ->
            todosArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("minutes", t.minutes)
                    put("done", t.done)
                }
            )
        }
        root.put("todos", todosArr)
        root.put("coinsPerHourTenths", FocusRewardStore.loadCoinsPerHourTenths(context))
        root.put("lossAversion", LossAversionStore.exportConfigJson(context))
        return root
    }

    private fun computeDataWeight(
        records: Map<String, DeepWorkDayRecord>,
        microObj: JSONObject,
        redemptions: List<RewardRedemptionRecord>
    ): Int {
        var microSum = 0
        val dKeys = microObj.keys()
        while (dKeys.hasNext()) {
            val dk = dKeys.next()
            val dayObj = microObj.optJSONObject(dk) ?: continue
            val iKeys = dayObj.keys()
            while (iKeys.hasNext()) {
                microSum += dayObj.optInt(iKeys.next(), 0).coerceAtLeast(0)
            }
        }
        val focusHours = records.values.sumOf { it.completedHours.size + it.fitnessHours.size + it.restHours.size }
        return focusHours * 10 + microSum + redemptions.size * 2
    }

    /**
     * 安全合并远端快照到本地（绝不以空数据清空老数据）。
     * 返回 Pair(本地是否有变化, 是否需要把本地更全的数据回推给云端)
     */
    @Synchronized
    private fun mergeRemoteSnapshot(
        context: Context,
        settings: FocusSettings,
        remote: JSONObject,
        sourceTag: String
    ): Pair<Boolean, Boolean> {
        val myDeviceId = getDeviceId(context)
        val remoteDeviceId = remote.optString("deviceId", "")
        if (remoteDeviceId.isNotBlank() && remoteDeviceId == myDeviceId) {
            return false to false
        }

        // 读取当前本地数据
        val localDeepWork = DeepWorkStore.loadAll(context)
        val localMicro = IdleMicroActionStore.exportAllJson(context)
        val localRedemptions = FocusRewardStore.loadRecords(context)
        val localDeleted = loadDeletedRewardIds(context)
        val localWeight = computeDataWeight(localDeepWork, localMicro, localRedemptions)

        // 解析远端删除墓碑
        val remoteDeleted = mutableSetOf<String>()
        val delArr = remote.optJSONArray("deletedRewardIds")
        if (delArr != null) {
            for (i in 0 until delArr.length()) {
                val id = delArr.optString(i)
                if (id.isNotBlank()) remoteDeleted.add(id)
            }
        }
        val mergedDeleted = LinkedHashSet<String>().apply {
            addAll(localDeleted)
            addAll(remoteDeleted)
        }
        if (mergedDeleted.size > localDeleted.size) {
            saveDeletedRewardIds(context, mergedDeleted)
        }

        // 解析远端记分板
        val remoteDeepWork = parseDeepWorkMap(remote.optJSONObject("deepWorkDays"))
        val remoteMicro = remote.optJSONObject("idleMicroDaily") ?: JSONObject()
        val remoteRedemptions = parseRedemptionList(remote.optJSONArray("redemptions"))
        val remoteWeight = computeDataWeight(remoteDeepWork, remoteMicro, remoteRedemptions)

        // 保护：如果远端是完全空白的新设备，而本机有数据（如 OPPO A3），绝不覆盖本地，并要求回推本机数据！
        if (remoteWeight == 0 && localWeight > 0) {
            updateUi {
                it.copy(
                    lastSyncTime = nowTimeStr(),
                    lastSyncSummary = "$sourceTag 检测到远端为空，已保护本机数据并回传"
                )
            }
            return false to true
        }

        var changed = false

        // 1. 合并记分板（按日期并集，绝不丢失已有天/已有专注格）
        val mergedDeepWork = localDeepWork.toMutableMap()
        remoteDeepWork.forEach { (dateKey, rRec) ->
            val lRec = mergedDeepWork[dateKey]
            if (lRec == null) {
                val filteredLogs = rRec.completedLogs.filterNot { it.id in mergedDeleted }
                mergedDeepWork[dateKey] = rRec.copy(completedLogs = filteredLogs)
                changed = true
            } else {
                val mFocus = lRec.completedHours + rRec.completedHours
                val mFit = (lRec.fitnessHours + rRec.fitnessHours) - mFocus
                val mRest = (lRec.restHours + rRec.restHours) - mFocus - mFit
                val mEvents = lRec.completedEventIds + rRec.completedEventIds
                val logMap = LinkedHashMap<String, DeepWorkLogEntry>()
                (lRec.completedLogs + rRec.completedLogs).forEach { entry ->
                    if (entry.id !in mergedDeleted) {
                        val k = entry.id.ifBlank { "${entry.title}_${entry.timeRange}" }
                        logMap[k] = entry
                    }
                }
                val mLogs = logMap.values.toList()
                val mLabels = LinkedHashMap<Int, String>().apply {
                    putAll(rRec.hourLabels)
                    putAll(lRec.hourLabels)
                }
                val mMilestone = when {
                    mLogs.isNotEmpty() -> mLogs.map { it.title.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
                    lRec.milestone.length >= rRec.milestone.length -> lRec.milestone
                    else -> rRec.milestone
                }
                val mergedRec = lRec.copy(
                    completedHours = mFocus,
                    fitnessHours = mFit,
                    restHours = mRest,
                    completedEventIds = mEvents,
                    completedLogs = mLogs,
                    hourLabels = mLabels,
                    milestone = mMilestone
                )
                if (mergedRec != lRec) {
                    mergedDeepWork[dateKey] = mergedRec
                    changed = true
                }
            }
        }
        if (changed) {
            DeepWorkStore.saveAll(context, mergedDeepWork)
        }

        // 2. 合并喝水/微行动每日次数（每日每项取 max，绝不归零）
        val mergedMicro = JSONObject(localMicro.toString())
        var microChanged = false
        val rDayKeys = remoteMicro.keys()
        while (rDayKeys.hasNext()) {
            val dk = rDayKeys.next()
            val rDay = remoteMicro.optJSONObject(dk) ?: continue
            val lDay = mergedMicro.optJSONObject(dk) ?: JSONObject()
            val rItemKeys = rDay.keys()
            while (rItemKeys.hasNext()) {
                val ik = rItemKeys.next()
                val rv = rDay.optInt(ik, 0)
                val lv = lDay.optInt(ik, 0)
                if (rv > lv) {
                    lDay.put(ik, rv)
                    microChanged = true
                }
            }
            mergedMicro.put(dk, lDay)
        }
        if (microChanged) {
            IdleMicroActionStore.importMergedJson(context, mergedMicro)
            changed = true
        }

        // 3. 合并奖励兑换记录（按 ID 去重并集，过滤已撤销 ID）
        val recMap = LinkedHashMap<String, RewardRedemptionRecord>()
        (localRedemptions + remoteRedemptions).forEach { r ->
            if (r.id.isNotBlank() && r.id !in mergedDeleted) {
                recMap[r.id] = r
            }
        }
        val mergedRedemptions = recMap.values.sortedByDescending { it.timestampMs }
        if (mergedRedemptions != localRedemptions) {
            FocusRewardStore.saveRecords(context, mergedRedemptions)
            changed = true
        }

        // 4. 周目标同步
        val remoteWeekGoal = remote.optInt("weekGoal", 0)
        if (remoteWeekGoal in 1..105 && remoteWeekGoal != DeepWorkStore.loadWeekGoal(context) && remoteWeight >= localWeight) {
            DeepWorkStore.saveWeekGoal(context, remoteWeekGoal)
            changed = true
        }

        // 4.5 自定义专注币汇率 & 损失厌恶微习惯配置同步
        val remoteRate = remote.optInt("coinsPerHourTenths", 0)
        if (remoteRate in 5..100 && remoteRate != FocusRewardStore.loadCoinsPerHourTenths(context) && remoteWeight >= localWeight) {
            FocusRewardStore.saveCoinsPerHourTenths(context, remoteRate)
            changed = true
        }
        remote.optJSONObject("lossAversion")?.let { laObj ->
            if (LossAversionStore.importMergedConfigJson(context, laObj)) {
                changed = true
            }
        }

        // 5. 手势与核心设置同步（仅当开关打开且远端修改时间更新）
        var updatedSettings: FocusSettings? = null
        val remoteGesturesTs = remote.optLong("gesturesUpdatedAtMs", 0L)
        val localGesturesTs = loadGesturesUpdatedMs(context)
        val gObj = remote.optJSONObject("gestures")
        if (settings.syncIncludeGestures && gObj != null && remoteGesturesTs > localGesturesTs) {
            val maxAct = TouchAction.entries.lastIndex
            val merged = settings.copy(
                motionSensitivity = gObj.optInt("motionSensitivity", settings.motionSensitivity).coerceIn(0, 2),
                pokeUpActionIndex = gObj.optInt("pokeUpActionIndex", settings.pokeUpActionIndex).coerceIn(0, maxAct),
                pokeDownActionIndex = gObj.optInt("pokeDownActionIndex", settings.pokeDownActionIndex).coerceIn(0, maxAct),
                pokeCenterActionIndex = gObj.optInt("pokeCenterActionIndex", settings.pokeCenterActionIndex).coerceIn(0, maxAct),
                rewardPokeUpActionIndex = gObj.optInt("rewardPokeUpActionIndex", settings.rewardPokeUpActionIndex).coerceIn(0, maxAct),
                rewardPokeDownActionIndex = gObj.optInt("rewardPokeDownActionIndex", settings.rewardPokeDownActionIndex).coerceIn(0, maxAct),
                proximityWaveEnabled = gObj.optBoolean("proximityWaveEnabled", settings.proximityWaveEnabled),
                proximityWaveActionIndex = gObj.optInt("proximityWaveActionIndex", settings.proximityWaveActionIndex).coerceIn(0, maxAct),
                deskDoubleTapEnabled = gObj.optBoolean("deskDoubleTapEnabled", settings.deskDoubleTapEnabled),
                deskDoubleTapSensitivity = gObj.optInt("deskDoubleTapSensitivity", settings.deskDoubleTapSensitivity).coerceIn(0, 3),
                deskDoubleTapActionIndex = gObj.optInt("deskDoubleTapActionIndex", settings.deskDoubleTapActionIndex).coerceIn(0, maxAct),
                pokeDoubleUpEnabled = gObj.optBoolean("pokeDoubleUpEnabled", settings.pokeDoubleUpEnabled),
                pokeDoubleUpActionIndex = gObj.optInt("pokeDoubleUpActionIndex", settings.pokeDoubleUpActionIndex).coerceIn(0, maxAct)
            )
            saveGesturesUpdatedMs(context, remoteGesturesTs)
            saveFocusSettings(context, merged)
            currentSettings = merged
            updatedSettings = merged
            changed = true
        }

        // 6. 合并任务栏（含 Google Tasks 实时抓取的任务，按 ID 去重并集，已完成状态保留）
        val remoteTodosArr = remote.optJSONArray("todos")
        if (remoteTodosArr != null && remoteTodosArr.length() > 0) {
            val localTodos = TodoStore.load(context)
            val todoMap = LinkedHashMap<String, TodoItem>()
            localTodos.forEach { todoMap[it.id] = it }
            var todosChanged = false
            for (i in 0 until remoteTodosArr.length()) {
                val to = remoteTodosArr.optJSONObject(i) ?: continue
                val id = to.optString("id", "")
                val title = to.optString("title", "").trim()
                if (id.isBlank() || title.isBlank()) continue
                val mins = to.optInt("minutes", 25).coerceIn(1, 300)
                val rDone = to.optBoolean("done", false)
                val existing = todoMap[id]
                if (existing == null) {
                    todoMap[id] = TodoItem(id = id, title = title, minutes = mins, done = rDone)
                    todosChanged = true
                } else if (rDone && !existing.done) {
                    todoMap[id] = existing.copy(done = true)
                    todosChanged = true
                }
            }
            if (todosChanged) {
                TodoStore.save(context, todoMap.values.toList())
                changed = true
            }
        }

        val mergedWeight = computeDataWeight(mergedDeepWork, mergedMicro, mergedRedemptions)
        val needPushBack = mergedWeight > remoteWeight

        if (changed) {
            updateUi {
                it.copy(
                    lastSyncTime = nowTimeStr(),
                    lastSyncSummary = "$sourceTag 已同步最新数据"
                )
            }
            mainHandler.post {
                onRemoteMergedCallback?.invoke(updatedSettings)
            }
        }
        return changed to needPushBack
    }

    private fun parseDeepWorkMap(root: JSONObject?): Map<String, DeepWorkDayRecord> {
        if (root == null) return emptyMap()
        val result = mutableMapOf<String, DeepWorkDayRecord>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val dateKey = keys.next()
            val obj = root.optJSONObject(dateKey) ?: continue
            val hrs = mutableSetOf<Int>()
            obj.optJSONArray("hours")?.let { arr ->
                for (i in 0 until arr.length()) hrs.add(arr.optInt(i))
            }
            val fitHrs = mutableSetOf<Int>()
            obj.optJSONArray("fitnessHours")?.let { arr ->
                for (i in 0 until arr.length()) fitHrs.add(arr.optInt(i))
            }
            val restHrs = mutableSetOf<Int>()
            obj.optJSONArray("restHours")?.let { arr ->
                for (i in 0 until arr.length()) restHrs.add(arr.optInt(i))
            }
            val evIds = mutableSetOf<String>()
            obj.optJSONArray("events")?.let { arr ->
                for (i in 0 until arr.length()) evIds.add(arr.optString(i))
            }
            val logs = mutableListOf<DeepWorkLogEntry>()
            obj.optJSONArray("logs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val lo = arr.optJSONObject(i) ?: continue
                    val title = lo.optString("title", "")
                    if (title.isNotBlank()) {
                        logs.add(
                            DeepWorkLogEntry(
                                id = lo.optString("id", ""),
                                title = title,
                                timeRange = lo.optString("range", ""),
                                isFitness = lo.optBoolean("isFitness", DeepWorkStore.isFitnessTitle(title)),
                                isRest = lo.optBoolean("isRest", false)
                            )
                        )
                    }
                }
            }
            val labels = mutableMapOf<Int, String>()
            obj.optJSONObject("hourLabels")?.let { lblObj ->
                val lk = lblObj.keys()
                while (lk.hasNext()) {
                    val k = lk.next()
                    k.toIntOrNull()?.let { hInt -> labels[hInt] = lblObj.optString(k, "") }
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
        return result
    }

    private fun parseRedemptionList(arr: JSONArray?): List<RewardRedemptionRecord> {
        if (arr == null) return emptyList()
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
        return list
    }

    // ==================== AES-256-GCM 端到端加密 ====================

    private fun sha256Bytes(input: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    }

    private fun sha256Hex(input: String): String {
        return sha256Bytes(input).joinToString("") { "%02x".format(it) }
    }

    private fun topicForPassphrase(passphrase: String): String {
        val hash = sha256Hex("focusflow_mqtt_topic_v1:${passphrase.trim()}").take(24)
        return "focusflow/sync/v1/$hash"
    }

    private fun syncKeyForSupabase(passphrase: String): String {
        val clean = passphrase.trim()
        return if (clean.isBlank()) "default_sync_room" else "ff_${sha256Hex("ff_supa_key:$clean").take(20)}"
    }

    private fun encryptPayload(plainJson: String, passphrase: String): String {
        val clean = passphrase.trim()
        if (clean.isBlank()) return plainJson
        val keyBytes = sha256Bytes("focusflow_aes_key_v1:$clean")
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return "ENC1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptPayload(raw: String, passphrase: String): String? {
        return try {
            if (!raw.startsWith("ENC1:")) {
                if (raw.trimStart().startsWith("{")) raw else null
            } else {
                val clean = passphrase.trim()
                if (clean.isBlank()) return null
                val combined = Base64.decode(raw.removePrefix("ENC1:"), Base64.NO_WRAP)
                if (combined.size <= 12) return null
                val iv = combined.copyOfRange(0, 12)
                val cipherBytes = combined.copyOfRange(12, combined.size)
                val keyBytes = sha256Bytes("focusflow_aes_key_v1:$clean")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    // ==================== 双通道推送 ====================

    private suspend fun pushNowInternal(context: Context, settings: FocusSettings, reason: String): String {
        val snapshotJson = buildLocalSnapshotJson(context, settings).toString()
        val encoded = encryptPayload(snapshotJson, settings.syncPassphrase)
        val results = mutableListOf<String>()

        if (settings.syncMqttEnabled && settings.syncPassphrase.isNotBlank()) {
            val topic = topicForPassphrase(settings.syncPassphrase)
            val ok = publishMqttRetained(topic, encoded.toByteArray(Charsets.UTF_8))
            if (ok) {
                results.add("MQTT 秒推成功")
            } else {
                results.add("MQTT 重连中")
            }
        }

        if (settings.syncSupabaseEnabled && isSupabaseConfigured(settings)) {
            val ok = pushToSupabaseOnce(settings, encoded)
            if (ok) {
                results.add("Supabase 已备份")
            } else {
                results.add("Supabase 上传失败")
            }
        }

        val summary = if (results.isEmpty()) {
            "未开启同步通道"
        } else {
            "$reason：${results.joinToString(" · ")}"
        }
        updateUi { it.copy(lastSyncTime = nowTimeStr(), lastSyncSummary = summary) }
        return summary
    }

    // ==================== 方案一：纯 Kotlin MQTT 3.1.1 实时长连接 ====================

    private fun stopMqttEngine() {
        mqttJob?.cancel()
        mqttJob = null
        closeMqttSocketQuietly()
    }

    private fun closeMqttSocketQuietly() {
        synchronized(mqttWriteLock) {
            activeMqttOut = null
            try {
                activeMqttSocket?.close()
            } catch (_: Exception) {
            }
            activeMqttSocket = null
        }
    }

    private fun restartMqttEngine(context: Context, settings: FocusSettings) {
        stopMqttEngine()
        if (!settings.syncMqttEnabled) return
        val pass = settings.syncPassphrase.trim()
        if (pass.isBlank()) {
            updateUi { it.copy(mqttStatus = "请先填写同步暗号") }
            return
        }
        val host = settings.syncMqttHost.trim().ifBlank { "broker.emqx.io" }
        val port = settings.syncMqttPort.coerceIn(1, 65535)
        val topic = topicForPassphrase(pass)
        val clientId = "ff_${getDeviceId(context)}_${(System.currentTimeMillis() % 10000)}"

        mqttJob = scope.launch {
            var backoffMs = 2000L
            while (isActive) {
                var pingJob: Job? = null
                try {
                    updateUi { it.copy(mqttStatus = "正在连接 $host…") }
                    val socket = Socket()
                    socket.connect(InetSocketAddress(host, port), 8000)
                    socket.soTimeout = 70_000
                    val out = socket.getOutputStream()
                    val inp = DataInputStream(socket.getInputStream())

                    // 1. 发送 CONNECT (MQTT 3.1.1, CleanSession=1, KeepAlive=45s)
                    out.write(buildMqttConnectPacket(clientId, keepAliveSec = 45))
                    out.flush()

                    // 2. 读取 CONNACK
                    val ackType = inp.readUnsignedByte()
                    val ackLen = readMqttRemainingLength(inp)
                    val ackBody = ByteArray(ackLen)
                    inp.readFully(ackBody)
                    if ((ackType and 0xF0) != 0x20 || ackBody.size < 2 || ackBody[1].toInt() != 0) {
                        throw IllegalStateException("CONNACK 拒绝")
                    }

                    synchronized(mqttWriteLock) {
                        activeMqttSocket = socket
                        activeMqttOut = out
                    }

                    // 3. 订阅专属加密房间（自动收到云端保留的最后一条 Retained 快照）
                    synchronized(mqttWriteLock) {
                        out.write(buildMqttSubscribePacket(packetId = 1, topic = topic))
                        out.flush()
                    }

                    backoffMs = 2000L
                    updateUi { it.copy(mqttStatus = "已连接（0.5~2秒实时同步）") }

                    // 3.5 连接成功后 1.5 秒：若本机已有专注/喝水/余额数据，自动上云一次（绝不上传空数据），让 OPPO A3 升级后零操作直接备份到云端
                    launch {
                        delay(1500L)
                        val dw = DeepWorkStore.loadAll(context)
                        val mc = IdleMicroActionStore.exportAllJson(context)
                        val rw = FocusRewardStore.loadRecords(context)
                        if (computeDataWeight(dw, mc, rw) > 0) {
                            val snap = buildLocalSnapshotJson(context, currentSettings).toString()
                            val enc = encryptPayload(snap, currentSettings.syncPassphrase)
                            val ok = publishMqttRetained(topic, enc.toByteArray(Charsets.UTF_8))
                            if (ok) {
                                updateUi {
                                    it.copy(
                                        lastSyncTime = nowTimeStr(),
                                        lastSyncSummary = "已自动将本机数据备份到云端"
                                    )
                                }
                            }
                        }
                    }

                    // 4. 启动 30 秒心跳保活
                    pingJob = launch {
                        while (isActive) {
                            delay(30_000L)
                            val ok = sendMqttRaw(byteArrayOf(0xC0.toByte(), 0x00))
                            if (!ok) break
                        }
                    }

                    // 5. 持续读取实时推送消息
                    while (isActive) {
                        val header = inp.readUnsignedByte()
                        val remLen = readMqttRemainingLength(inp)
                        val body = ByteArray(remLen)
                        if (remLen > 0) inp.readFully(body)

                        val packetType = (header and 0xF0) shr 4
                        if (packetType == 3) { // PUBLISH
                            val qos = (header and 0x06) shr 1
                            if (body.size >= 2) {
                                val topicLen = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
                                var offset = 2 + topicLen
                                if (qos > 0) offset += 2 // skip packetId
                                if (offset <= body.size) {
                                    val payloadStr = String(body, offset, body.size - offset, Charsets.UTF_8)
                                    val decrypted = decryptPayload(payloadStr, currentSettings.syncPassphrase)
                                    if (!decrypted.isNullOrBlank()) {
                                        val remoteObj = try { JSONObject(decrypted) } catch (_: Exception) { null }
                                        if (remoteObj != null) {
                                            val (_, needPushBack) = mergeRemoteSnapshot(
                                                context = context,
                                                settings = currentSettings,
                                                remote = remoteObj,
                                                sourceTag = "MQTT 实时"
                                            )
                                            if (needPushBack) {
                                                val mergedJson = buildLocalSnapshotJson(context, currentSettings).toString()
                                                val enc = encryptPayload(mergedJson, currentSettings.syncPassphrase)
                                                publishMqttRetained(topic, enc.toByteArray(Charsets.UTF_8))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    updateUi { it.copy(mqttStatus = "重连中（${backoffMs / 1000}秒后重试）") }
                } finally {
                    pingJob?.cancel()
                    closeMqttSocketQuietly()
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    private fun publishMqttRetained(topic: String, payload: ByteArray): Boolean {
        val packet = buildMqttPublishPacket(topic, payload, retain = true)
        return sendMqttRaw(packet)
    }

    private fun sendMqttRaw(bytes: ByteArray): Boolean {
        return synchronized(mqttWriteLock) {
            val out = activeMqttOut ?: return@synchronized false
            try {
                out.write(bytes)
                out.flush()
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun buildMqttConnectPacket(clientId: String, keepAliveSec: Int): ByteArray {
        val varHeader = ByteArrayOutputStream()
        writeMqttUtf8(varHeader, "MQTT")
        varHeader.write(0x04) // MQTT 3.1.1
        varHeader.write(0x02) // Clean Session
        varHeader.write((keepAliveSec shr 8) and 0xFF)
        varHeader.write(keepAliveSec and 0xFF)
        writeMqttUtf8(varHeader, clientId)
        val payload = varHeader.toByteArray()
        return wrapMqttPacket(0x10, payload)
    }

    private fun buildMqttSubscribePacket(packetId: Int, topic: String): ByteArray {
        val body = ByteArrayOutputStream()
        body.write((packetId shr 8) and 0xFF)
        body.write(packetId and 0xFF)
        writeMqttUtf8(body, topic)
        body.write(0x00) // QoS 0
        return wrapMqttPacket(0x82, body.toByteArray())
    }

    private fun buildMqttPublishPacket(topic: String, payload: ByteArray, retain: Boolean): ByteArray {
        val body = ByteArrayOutputStream()
        writeMqttUtf8(body, topic)
        body.write(payload)
        val header = if (retain) 0x31 else 0x30 // QoS 0 + Retain
        return wrapMqttPacket(header, body.toByteArray())
    }

    private fun writeMqttUtf8(out: ByteArrayOutputStream, text: String) {
        val b = text.toByteArray(Charsets.UTF_8)
        out.write((b.size shr 8) and 0xFF)
        out.write(b.size and 0xFF)
        out.write(b)
    }

    private fun wrapMqttPacket(headerByte: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(body.size + 6)
        out.write(headerByte)
        var len = body.size
        do {
            var digit = len % 128
            len /= 128
            if (len > 0) digit = digit or 0x80
            out.write(digit)
        } while (len > 0)
        out.write(body)
        return out.toByteArray()
    }

    private fun readMqttRemainingLength(inp: DataInputStream): Int {
        var multiplier = 1
        var value = 0
        while (true) {
            val encodedByte = inp.read()
            if (encodedByte == -1) throw EOFException("MQTT stream closed")
            value += (encodedByte and 127) * multiplier
            if ((encodedByte and 128) == 0) break
            multiplier *= 128
            if (multiplier > 128 * 128 * 128) throw IllegalStateException("Malformed remaining length")
        }
        return value
    }

    // ==================== 方案二：Supabase 免费云数据库 REST 同步 ====================

    private fun restartSupabaseEngine(context: Context, settings: FocusSettings) {
        supabasePollJob?.cancel()
        if (!settings.syncSupabaseEnabled) return
        if (!isSupabaseConfigured(settings)) {
            updateUi { it.copy(supabaseStatus = "请填写 URL 和 Key") }
            return
        }
        supabasePollJob = scope.launch {
            updateUi { it.copy(supabaseStatus = "连接 Supabase 中…") }
            while (isActive) {
                pullFromSupabaseOnce(context, currentSettings, forceApply = false)
                delay(6000L)
            }
        }
    }

    private fun pullFromSupabaseOnce(context: Context, settings: FocusSettings, forceApply: Boolean): Boolean {
        if (!isSupabaseConfigured(settings)) return false
        val baseUrl = settings.syncSupabaseUrl.trim().trimEnd('/')
        val apiKey = settings.syncSupabaseKey.trim()
        val syncKey = syncKeyForSupabase(settings.syncPassphrase)
        val encodedKey = URLEncoder.encode(syncKey, "UTF-8")
        val endpoint = "$baseUrl/rest/v1/focusflow_sync?sync_key=eq.$encodedKey&select=payload,updated_at"

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("apikey", apiKey)
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                updateUi { it.copy(supabaseStatus = "连接异常 (HTTP $code)") }
                return false
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            updateUi { it.copy(supabaseStatus = "已连接（每 6 秒同步 + 云端备份）") }
            if (arr.length() == 0) {
                // 云端尚无记录：如果本机有数据，自动首次上传保护数据
                val snap = buildLocalSnapshotJson(context, settings).toString()
                val enc = encryptPayload(snap, settings.syncPassphrase)
                pushToSupabaseOnce(settings, enc)
                return true
            }
            val row = arr.optJSONObject(0) ?: return false
            val remoteTs = row.optLong("updated_at", 0L)
            val prefs = context.getSharedPreferences(PREF_SYNC_META, Context.MODE_PRIVATE)
            val lastSeenTs = prefs.getLong(KEY_LAST_REMOTE_SUPA_TS, 0L)
            if (!forceApply && remoteTs > 0L && remoteTs == lastSeenTs) {
                return true
            }
            val rawPayload = row.optString("payload", "")
            val decrypted = decryptPayload(rawPayload, settings.syncPassphrase) ?: return false
            val remoteObj = JSONObject(decrypted)
            prefs.edit().putLong(KEY_LAST_REMOTE_SUPA_TS, remoteTs).apply()
            val (_, needPushBack) = mergeRemoteSnapshot(context, settings, remoteObj, sourceTag = "Supabase 云端")
            if (needPushBack) {
                val mergedSnap = buildLocalSnapshotJson(context, settings).toString()
                val enc = encryptPayload(mergedSnap, settings.syncPassphrase)
                pushToSupabaseOnce(settings, enc)
            }
            true
        } catch (_: Exception) {
            updateUi { it.copy(supabaseStatus = "网络波动，自动重试中") }
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun pushToSupabaseOnce(settings: FocusSettings, encodedPayload: String): Boolean {
        if (!isSupabaseConfigured(settings)) return false
        val baseUrl = settings.syncSupabaseUrl.trim().trimEnd('/')
        val apiKey = settings.syncSupabaseKey.trim()
        val syncKey = syncKeyForSupabase(settings.syncPassphrase)
        val endpoint = "$baseUrl/rest/v1/focusflow_sync"

        val bodyObj = JSONObject().apply {
            put("sync_key", syncKey)
            put("payload", encodedPayload)
            put("updated_at", System.currentTimeMillis())
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("apikey", apiKey)
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "resolution=merge-duplicates")
            }
            conn.outputStream.use { it.write(bodyObj.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                updateUi { it.copy(supabaseStatus = "已连接（云端已最新备份）") }
                true
            } else {
                updateUi { it.copy(supabaseStatus = "写入失败 (HTTP $code)") }
                false
            }
        } catch (_: Exception) {
            updateUi { it.copy(supabaseStatus = "上传遇阻，稍后自动重试") }
            false
        } finally {
            conn?.disconnect()
        }
    }

    const val SUPABASE_SETUP_SQL: String =
        "create table if not exists focusflow_sync (\n" +
        "  sync_key text primary key,\n" +
        "  payload text not null,\n" +
        "  updated_at bigint not null\n" +
        ");\n" +
        "alter table focusflow_sync disable row level security;"
}
