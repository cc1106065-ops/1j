package com.focusflow.app

import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Calendar

data class ExternalGoogleTask(
    val externalId: String,
    val title: String,
    val done: Boolean = false,
    val sourceDbName: String = "",
    val sourceTable: String = "",
    val sourceIdCol: String = "",
    val sourceRawId: String = "",
    val sourceDoneCol: String = "",
    val sourceDoneKind: String = "" // "INT" | "BOOL_STR" | "STATUS_STR" | "TIMESTAMP"
)

data class GoogleTasksSyncResult(
    val mergedTodos: List<TodoItem>,
    val addedCount: Int,
    val changed: Boolean,
    val statusText: String
)

/**
 * Google Tasks (com.google.android.apps.tasks) 双向实时同步引擎：
 * - 正向同步（Google Tasks -> FocusFlow）：每 5 秒检测 Tasks 本地数据库与日历 Tasks，新增/勾选/取消勾选自动同步进任务栏。
 * - 反向同步（FocusFlow -> Google Tasks）：在 FocusFlow 任务栏点击圆圈勾选或取消勾选时，自动通过 Root 安全写回
 *   Google Tasks 数据库（保留原 UID/GID/SELinux 上下文并触发同步）；在非 Root 手机（如 K70 Pro）上勾选时，
 *   会通过双机云同步 1 秒传给 OPPO A3，由 OPPO A3 自动代写回 Google Tasks！
 */
object GoogleTasksSyncHelper {
    private const val PREF_NAME = "focus_flow_gtasks_sync"
    const val ROLLING_WINDOW_DAYS = 15

    /** 返回滚动近 15 天窗口：[今天往前14天 00:00:00.000, 今天 23:59:59.999]（含今天共 15 天） */
    fun rolling15DayWindow(): Pair<Long, Long> {
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(ROLLING_WINDOW_DAYS - 1))
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    /** 返回友好日期范围文案，例如 "12/01 - 今日" */
    fun rolling15DayLabel(): String {
        val (startMs, _) = rolling15DayWindow()
        val cal = Calendar.getInstance().apply { timeInMillis = startMs }
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(java.util.Locale.US, "%02d/%02d - 今日", m, d)
    }

    private fun parseFlexibleTimestampMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val s = raw.trim()
        val num = s.toLongOrNull()
        if (num != null && num > 0L) {
            return when {
                num >= 100_000_000_000L -> num // epoch millis
                num in 1_000_000_000L..99_999_999_999L -> num * 1000L // epoch seconds
                num in 20000101L..20991231L -> {
                    val y = (num / 10000L).toInt()
                    val m = ((num % 10000L) / 100L).toInt()
                    val d = (num % 100L).toInt()
                    Calendar.getInstance().apply {
                        set(y, (m - 1).coerceIn(0, 11), d.coerceIn(1, 31), 12, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                }
                else -> 0L
            }
        }
        // ISO date string e.g. 2026-12-15 or 2026-12-15T00:00:00Z
        if (s.length >= 10 && s[4] == '-' && s[7] == '-') {
            val y = s.substring(0, 4).toIntOrNull() ?: return 0L
            val m = s.substring(5, 7).toIntOrNull() ?: return 0L
            val d = s.substring(8, 10).toIntOrNull() ?: return 0L
            return Calendar.getInstance().apply {
                set(y, (m - 1).coerceIn(0, 11), d.coerceIn(1, 31), 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return 0L
    }
    private const val KEY_DISMISSED_IDS = "dismissed_gtask_ids"
    private const val KEY_TASK_META_MAP = "gtask_source_meta_json"
    private const val KEY_LAST_REMOTE_DONE = "gtask_last_remote_done_json"
    private const val TASKS_PKG = "com.google.android.apps.tasks"

    @Volatile
    private var lastRootDbSignature: String = ""

    @Volatile
    private var cachedRootTasks: List<ExternalGoogleTask> = emptyList()

    fun markDismissed(context: Context, todoId: String) {
        if (!todoId.startsWith("gtask_")) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val cur = loadDismissedIds(context).toMutableList()
        if (todoId !in cur) {
            cur.add(0, todoId)
            val arr = JSONArray()
            cur.take(300).forEach { arr.put(it) }
            prefs.edit().putString(KEY_DISMISSED_IDS, arr.toString()).apply()
        }
    }

    private fun loadDismissedIds(context: Context): Set<String> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DISMISSED_IDS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            val out = HashSet<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) out.add(s)
            }
            out
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun saveTaskMetaBatch(context: Context, tasks: Collection<ExternalGoogleTask>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val root = try {
            val raw = prefs.getString(KEY_TASK_META_MAP, null)
            if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
        var dirty = false
        tasks.forEach { t ->
            if (t.sourceDbName.isNotBlank() && t.sourceTable.isNotBlank() && t.sourceIdCol.isNotBlank() && t.sourceDoneCol.isNotBlank()) {
                val obj = JSONObject().apply {
                    put("db", t.sourceDbName)
                    put("table", t.sourceTable)
                    put("idCol", t.sourceIdCol)
                    put("rawId", t.sourceRawId)
                    put("doneCol", t.sourceDoneCol)
                    put("doneKind", t.sourceDoneKind)
                }
                root.put(t.externalId, obj)
                dirty = true
            }
        }
        if (dirty) {
            prefs.edit().putString(KEY_TASK_META_MAP, root.toString()).apply()
        }
    }

    private fun loadLastRemoteDoneMap(context: Context): MutableMap<String, Boolean> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_REMOTE_DONE, null) ?: return mutableMapOf()
        val map = mutableMapOf<String, Boolean>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optBoolean(k, false)
            }
        } catch (_: Exception) {
        }
        return map
    }

    private fun saveLastRemoteDoneMap(context: Context, map: Map<String, Boolean>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_REMOTE_DONE, obj.toString())
            .apply()
    }

    /**
     * 反向同步：当用户在 FocusFlow 任务栏点击圆圈勾选/取消勾选某个 Google Task 时调用。
     * 返回提示文案（null 表示非 Google Task 或无需写回）。
     */
    suspend fun pushToggleToGoogleTasks(
        context: Context,
        todoId: String,
        newDone: Boolean,
        allowRoot: Boolean
    ): String? = withContext(Dispatchers.IO) {
        if (!todoId.startsWith("gtask_")) return@withContext null

        // 记录最新期望状态，防止下一次 5 秒正向轮询把刚点的状态覆盖回去
        val lastMap = loadLastRemoteDoneMap(context)
        lastMap[todoId] = newDone
        saveLastRemoteDoneMap(context, lastMap)

        if (!allowRoot) {
            return@withContext if (newDone) "已标记完成（将经由云同步通知主设备写回 Tasks）" else "已取消完成"
        }

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val rawMeta = prefs.getString(KEY_TASK_META_MAP, null) ?: return@withContext null
        val metaObj = try {
            JSONObject(rawMeta).optJSONObject(todoId)
        } catch (_: Exception) {
            null
        } ?: return@withContext null

        val dbName = metaObj.optString("db")
        val table = metaObj.optString("table")
        val idCol = metaObj.optString("idCol")
        val rawId = metaObj.optString("rawId")
        val doneCol = metaObj.optString("doneCol")
        val doneKind = metaObj.optString("doneKind")
        if (dbName.isBlank() || table.isBlank() || idCol.isBlank() || rawId.isBlank() || doneCol.isBlank()) {
            return@withContext null
        }

        val ok = writeBackCompletionRoot(
            context = context,
            dbName = dbName,
            table = table,
            idCol = idCol,
            rawId = rawId,
            doneCol = doneCol,
            doneKind = doneKind,
            newDone = newDone
        )
        if (ok) {
            // 写回成功后刷新本地签名，避免重复读
            lastRootDbSignature = runSuCapture("ls -la /data/data/$TASKS_PKG/databases 2>/dev/null") ?: ""
            if (newDone) "已反向同步到 Google Tasks（已完成）" else "已反向同步到 Google Tasks（未完成）"
        } else {
            null
        }
    }

    private fun writeBackCompletionRoot(
        context: Context,
        dbName: String,
        table: String,
        idCol: String,
        rawId: String,
        doneCol: String,
        doneKind: String,
        newDone: Boolean
    ): Boolean {
        val dbDir = "/data/data/$TASKS_PKG/databases"
        val targetPath = "$dbDir/$dbName"
        val wbDir = File(context.cacheDir, "gtasks_wb")
        if (!wbDir.exists()) wbDir.mkdirs()

        // 1. 拷贝目标数据库及 WAL/SHM 到临时目录
        val prepCmd = "rm -f ${wbDir.absolutePath}/* 2>/dev/null; " +
            "cp \"$targetPath\" \"${wbDir.absolutePath}/$dbName\" 2>/dev/null; " +
            "cp \"${targetPath}-wal\" \"${wbDir.absolutePath}/${dbName}-wal\" 2>/dev/null; " +
            "cp \"${targetPath}-shm\" \"${wbDir.absolutePath}/${dbName}-shm\" 2>/dev/null; " +
            "chmod 666 ${wbDir.absolutePath}/* 2>/dev/null; echo OK"
        val prepRes = runSuCapture(prepCmd) ?: return false
        if (!prepRes.contains("OK")) return false

        val localDbFile = File(wbDir, dbName)
        if (!localDbFile.exists() || !isSqliteHeader(localDbFile)) return false

        // 2. 用系统原生 SQLiteDatabase 执行参数化安全更新并合并 WAL
        var updatedRows = 0
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(localDbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            val newVal: Any? = when (doneKind) {
                "STATUS_STR" -> if (newDone) "completed" else "needsAction"
                "BOOL_STR" -> if (newDone) "true" else "false"
                "TIMESTAMP" -> if (newDone) System.currentTimeMillis() else 0L
                else -> if (newDone) 1 else 0
            }
            val sql = "UPDATE `$table` SET `$doneCol` = ? WHERE `$idCol` = ?"
            db.execSQL(sql, arrayOf(newVal, rawId))
            db.rawQuery("SELECT changes()", null).use { c ->
                if (c.moveToFirst()) updatedRows = c.getInt(0)
            }
            // 把 WAL 合并进主 db 文件，确保回写干净一致
            try {
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
            return false
        } finally {
            try {
                db?.close()
            } catch (_: Exception) {
            }
        }

        if (updatedRows <= 0) return false

        // 3. 安全回写：记录原属主 -> 停 Tasks 进程防锁库 -> 覆盖 -> 清除旧 WAL/SHM -> 还原属主、权限与 SELinux 上下文
        val pushBackCmd = "ORIG=\$(stat -c '%u:%g' \"$targetPath\" 2>/dev/null); " +
            "am force-stop $TASKS_PKG 2>/dev/null; " +
            "cp \"${localDbFile.absolutePath}\" \"$targetPath\" && " +
            "rm -f \"${targetPath}-wal\" \"${targetPath}-shm\" 2>/dev/null; " +
            "[ -n \"\$ORIG\" ] && chown \"\$ORIG\" \"$targetPath\" 2>/dev/null; " +
            "chmod 660 \"$targetPath\" 2>/dev/null; " +
            "restorecon \"$targetPath\" 2>/dev/null; " +
            "echo WRITE_OK"
        val writeRes = runSuCapture(pushBackCmd) ?: return false
        if (!writeRes.contains("WRITE_OK")) return false

        // 4. 触发谷歌账号同步，让 Google Tasks 尽快把完成状态推向谷歌云端
        triggerGoogleTasksAccountSync(context)
        return true
    }

    private fun triggerGoogleTasksAccountSync(context: Context) {
        try {
            val extras = Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
            val proj = arrayOf(CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.ACCOUNT_TYPE)
            context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                val seen = HashSet<String>()
                val iName = c.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
                val iType = c.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
                while (c.moveToNext()) {
                    val name = if (iName >= 0) c.getString(iName) else null
                    val type = if (iType >= 0) c.getString(iType) else null
                    if (!name.isNullOrBlank() && type == "com.google" && seen.add(name)) {
                        ContentResolver.requestSync(Account(name, type), "com.google.android.apps.tasks", Bundle(extras))
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    // ==================== 正向同步（Google Tasks -> FocusFlow） ====================

    suspend fun pollAndMerge(
        context: Context,
        currentTodos: List<TodoItem>,
        allowRoot: Boolean,
        hasCalendarPerm: Boolean,
        forceReload: Boolean = false
    ): GoogleTasksSyncResult = withContext(Dispatchers.IO) {
        val discovered = LinkedHashMap<String, ExternalGoogleTask>()
        val sources = mutableListOf<String>()

        // 1. Root 直读 Google Tasks App 本地数据库（秒级实时）
        if (allowRoot) {
            val rootTasks = readFromRootTasksApp(context, forceReload)
            if (rootTasks.isNotEmpty()) {
                sources.add("Tasks双向(${rootTasks.size})")
                rootTasks.forEach { t ->
                    val key = stableGTaskId(t.externalId, t.title)
                    discovered[key] = t.copy(externalId = key)
                }
            }
        }

        // 2. 日历 Provider 里的 Tasks / 任务 / 提醒列表（非 Root 机型同样可用）
        if (hasCalendarPerm) {
            val calTasks = readFromCalendarTasks(context)
            if (calTasks.isNotEmpty()) {
                sources.add("日历任务(${calTasks.size})")
                calTasks.forEach { t ->
                    val key = stableGTaskId(t.externalId, t.title)
                    if (key !in discovered) {
                        discovered[key] = t.copy(externalId = key)
                    }
                }
            }
        }

        if (discovered.isNotEmpty()) {
            saveTaskMetaBatch(context, discovered.values)
        }

        val dismissed = loadDismissedIds(context)
        val lastRemoteDone = loadLastRemoteDoneMap(context)
        var lastRemoteDirty = false
        val existingById = currentTodos.associateBy { it.id }
        val existingTitles = currentTodos.map { it.title.trim() }.toHashSet()

        val newlyAdded = mutableListOf<TodoItem>()
        var changed = false

        discovered.values.forEach { ext ->
            if (ext.externalId in dismissed) return@forEach
            val existing = existingById[ext.externalId]
            if (existing == null) {
                if (!ext.done && ext.title.trim() !in existingTitles) {
                    newlyAdded.add(
                        TodoItem(
                            id = ext.externalId,
                            title = ext.title.trim(),
                            minutes = 25,
                            done = false
                        )
                    )
                    existingTitles.add(ext.title.trim())
                    lastRemoteDone[ext.externalId] = ext.done
                    lastRemoteDirty = true
                    changed = true
                }
            }
        }

        val updatedExisting = currentTodos.map { item ->
            val ext = discovered[item.id]
            if (ext != null) {
                val nextTitle = ext.title.trim().ifBlank { item.title }
                val prevRemoteDone = lastRemoteDone[item.id]
                // 仅当 Google Tasks 端的状态相比上次发生了变化时，正向覆盖本地勾选状态（支持正向勾选与正向取消勾选）
                val nextDone = if (prevRemoteDone == null) {
                    lastRemoteDone[item.id] = ext.done
                    lastRemoteDirty = true
                    item.done || ext.done
                } else if (prevRemoteDone != ext.done) {
                    lastRemoteDone[item.id] = ext.done
                    lastRemoteDirty = true
                    ext.done
                } else {
                    item.done
                }
                if (nextTitle != item.title || nextDone != item.done) {
                    changed = true
                    item.copy(title = nextTitle, done = nextDone)
                } else {
                    item
                }
            } else {
                item
            }
        }

        if (lastRemoteDirty) {
            saveLastRemoteDoneMap(context, lastRemoteDone)
        }

        // 滚动 15 天自动淘汰：已成功读到 Tasks 时，把滑出近 15 天窗口的旧 gtask 自动清理（不影响本地手写任务）
        val prunedExisting = if (discovered.isNotEmpty()) {
            val kept = updatedExisting.filter { item ->
                if (!item.id.startsWith("gtask_")) true
                else item.id in discovered
            }
            if (kept.size != updatedExisting.size) changed = true
            kept
        } else {
            updatedExisting
        }

        val merged = if (newlyAdded.isNotEmpty()) newlyAdded + prunedExisting else prunedExisting
        val status = if (sources.isEmpty()) {
            "近15天监听中（${rolling15DayLabel()}）"
        } else {
            "近15天双向(${rolling15DayLabel()})：${sources.joinToString(" + ")}"
        }

        GoogleTasksSyncResult(
            mergedTodos = merged,
            addedCount = newlyAdded.size,
            changed = changed,
            statusText = status
        )
    }

    private fun stableGTaskId(rawId: String, title: String): String {
        val base = if (rawId.isNotBlank()) rawId else title.trim()
        val digest = MessageDigest.getInstance("SHA-256").digest("gtask:$base".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(16)
        return "gtask_$hex"
    }

    // ==================== 通道 1：Root 直读 Google Tasks SQLite ====================

    private fun readFromRootTasksApp(context: Context, forceReload: Boolean): List<ExternalGoogleTask> {
        val dbDir = "/data/data/$TASKS_PKG/databases"
        val sig = runSuCapture("ls -la $dbDir 2>/dev/null") ?: return emptyList()
        if (sig.isBlank()) return emptyList()

        if (!forceReload && sig == lastRootDbSignature && cachedRootTasks.isNotEmpty()) {
            return cachedRootTasks
        }

        val mirrorDir = File(context.cacheDir, "gtasks_mirror")
        if (!mirrorDir.exists()) mirrorDir.mkdirs()

        val copyCmd = "rm -f ${mirrorDir.absolutePath}/* 2>/dev/null; " +
            "cp $dbDir/* ${mirrorDir.absolutePath}/ 2>/dev/null; " +
            "chmod 644 ${mirrorDir.absolutePath}/* 2>/dev/null; echo OK"
        val copyRes = runSuCapture(copyCmd) ?: return cachedRootTasks
        if (!copyRes.contains("OK")) return cachedRootTasks

        val found = LinkedHashMap<String, ExternalGoogleTask>()
        val files = mirrorDir.listFiles() ?: emptyArray()
        for (f in files) {
            if (!f.isFile || f.length() < 1024L) continue
            val name = f.name.lowercase()
            if (name.endsWith("-wal") || name.endsWith("-shm") || name.endsWith("-journal")) continue
            if (!isSqliteHeader(f)) continue
            try {
                parseSqliteForTasks(f, found)
            } catch (_: Exception) {
            }
        }

        lastRootDbSignature = sig
        cachedRootTasks = found.values.toList()
        return cachedRootTasks
    }

    private fun isSqliteHeader(file: File): Boolean {
        return try {
            file.inputStream().use { ins ->
                val buf = ByteArray(16)
                val n = ins.read(buf)
                n >= 15 && String(buf, 0, 15, Charsets.US_ASCII) == "SQLite format 3"
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun parseSqliteForTasks(dbFile: File, out: MutableMap<String, ExternalGoogleTask>) {
        val db = try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (_: Exception) {
            return
        }
        try {
            val tables = mutableListOf<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) {
                    val t = c.getString(0) ?: continue
                    val low = t.lowercase()
                    if (low.startsWith("sqlite_") || low.startsWith("android_") || low.startsWith("room_")) continue
                    tables.add(t)
                }
            }

            for (table in tables) {
                val cols = mutableListOf<String>()
                db.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    while (c.moveToNext()) {
                        if (nameIdx >= 0) cols.add(c.getString(nameIdx))
                    }
                }
                if (cols.isEmpty()) continue
                val lowerMap = cols.associateBy { it.lowercase() }
                val tableLow = table.lowercase()

                val titleCol = lowerMap["title"] ?: lowerMap["task_title"] ?: lowerMap["summary"]
                if (titleCol != null && (tableLow.contains("task") || tableLow.contains("item") || tableLow.contains("todo") || lowerMap.containsKey("completed") || lowerMap.containsKey("status"))) {
                    val idCol = lowerMap["server_id"] ?: lowerMap["task_id"] ?: lowerMap["id"] ?: lowerMap["_id"]
                    val doneCol = lowerMap["completed"] ?: lowerMap["is_completed"] ?: lowerMap["status"]
                    val delCol = lowerMap["deleted"] ?: lowerMap["is_deleted"] ?: lowerMap["hidden"]
                    val dateCol = lowerMap["due_date"] ?: lowerMap["due"] ?: lowerMap["due_millis"]
                        ?: lowerMap["due_time"] ?: lowerMap["scheduled_date"] ?: lowerMap["scheduled_millis"]
                        ?: lowerMap["updated"] ?: lowerMap["last_modified"] ?: lowerMap["modified_time"]
                        ?: lowerMap["created"] ?: lowerMap["created_time"] ?: lowerMap["timestamp"]
                    val (winStartMs, winEndMs) = rolling15DayWindow()

                    val selectCols = listOfNotNull(idCol, titleCol, doneCol, delCol, dateCol).distinct()
                    val sql = "SELECT ${selectCols.joinToString(",") { "`$it`" }} FROM `$table` LIMIT 300"
                    db.rawQuery(sql, null).use { c ->
                        val iId = idCol?.let { c.getColumnIndex(it) } ?: -1
                        val iTitle = c.getColumnIndex(titleCol)
                        val iDone = doneCol?.let { c.getColumnIndex(it) } ?: -1
                        val iDel = delCol?.let { c.getColumnIndex(it) } ?: -1
                        val iDate = dateCol?.let { c.getColumnIndex(it) } ?: -1
                        while (c.moveToNext()) {
                            if (iDate >= 0) {
                                val rawDate = try { c.getString(iDate) } catch (_: Exception) { null }
                                val tsMs = parseFlexibleTimestampMs(rawDate)
                                if (tsMs > 0L && (tsMs < winStartMs || tsMs > winEndMs)) continue
                            }
                            if (iDel >= 0) {
                                val delVal = try { c.getInt(iDel) } catch (_: Exception) { 0 }
                                if (delVal != 0) continue
                            }
                            val title = if (iTitle >= 0) c.getString(iTitle)?.trim().orEmpty() else ""
                            if (title.isBlank() || title.length > 120) continue
                            val idStr = if (iId >= 0) c.getString(iId)?.trim().orEmpty() else ""
                            var isDone = false
                            var doneKind = "INT"
                            if (iDone >= 0) {
                                val rawDone = try { c.getString(iDone)?.trim().orEmpty() } catch (_: Exception) { "" }
                                val doneLow = rawDone.lowercase()
                                when {
                                    doneLow == "completed" || doneLow == "needsaction" -> {
                                        doneKind = "STATUS_STR"
                                        isDone = doneLow == "completed"
                                    }
                                    doneLow == "true" || doneLow == "false" -> {
                                        doneKind = "BOOL_STR"
                                        isDone = doneLow == "true"
                                    }
                                    (rawDone.toLongOrNull() ?: 0L) > 100000L -> {
                                        doneKind = "TIMESTAMP"
                                        isDone = true
                                    }
                                    else -> {
                                        doneKind = if (doneCol?.lowercase() == "status") "STATUS_STR" else "INT"
                                        isDone = rawDone == "1"
                                    }
                                }
                            }
                            val key = idStr.ifBlank { title }
                            out[key] = ExternalGoogleTask(
                                externalId = key,
                                title = title,
                                done = isDone,
                                sourceDbName = dbFile.name,
                                sourceTable = table,
                                sourceIdCol = idCol ?: "",
                                sourceRawId = idStr,
                                sourceDoneCol = doneCol ?: "",
                                sourceDoneKind = doneKind
                            )
                        }
                    }
                    continue
                }

                // 兜底：新版 Google Tasks Room/Protobuf 二进制列解析
                if (tableLow.contains("task")) {
                    val blobCol = lowerMap["task"] ?: lowerMap["proto"] ?: lowerMap["task_proto"]
                        ?: lowerMap["data"] ?: lowerMap["payload"] ?: lowerMap["entity"]
                    val idCol = lowerMap["server_id"] ?: lowerMap["task_id"] ?: lowerMap["id"] ?: lowerMap["_id"]
                    val doneCol = lowerMap["completed"] ?: lowerMap["is_completed"] ?: lowerMap["status"]
                    val delCol = lowerMap["deleted"] ?: lowerMap["is_deleted"]
                    val dateCol = lowerMap["due_date"] ?: lowerMap["due"] ?: lowerMap["due_millis"]
                        ?: lowerMap["due_time"] ?: lowerMap["scheduled_date"] ?: lowerMap["scheduled_millis"]
                        ?: lowerMap["updated"] ?: lowerMap["last_modified"] ?: lowerMap["modified_time"]
                        ?: lowerMap["created"] ?: lowerMap["created_time"] ?: lowerMap["timestamp"]
                    val (winStartMs, winEndMs) = rolling15DayWindow()
                    if (blobCol != null) {
                        val selectCols = listOfNotNull(idCol, blobCol, doneCol, delCol, dateCol).distinct()
                        val sql = "SELECT ${selectCols.joinToString(",") { "`$it`" }} FROM `$table` LIMIT 200"
                        db.rawQuery(sql, null).use { c ->
                            val iId = idCol?.let { c.getColumnIndex(it) } ?: -1
                            val iBlob = c.getColumnIndex(blobCol)
                            val iDone = doneCol?.let { c.getColumnIndex(it) } ?: -1
                            val iDel = delCol?.let { c.getColumnIndex(it) } ?: -1
                            val iDate = dateCol?.let { c.getColumnIndex(it) } ?: -1
                            while (c.moveToNext()) {
                                if (iDate >= 0) {
                                    val rawDate = try { c.getString(iDate) } catch (_: Exception) { null }
                                    val tsMs = parseFlexibleTimestampMs(rawDate)
                                    if (tsMs > 0L && (tsMs < winStartMs || tsMs > winEndMs)) continue
                                }
                                if (iDel >= 0) {
                                    val delVal = try { c.getInt(iDel) } catch (_: Exception) { 0 }
                                    if (delVal != 0) continue
                                }
                                val bytes = try { c.getBlob(iBlob) } catch (_: Exception) { null } ?: continue
                                val title = extractTitleFromProtoBytes(bytes) ?: continue
                                val idStr = if (iId >= 0) c.getString(iId)?.trim().orEmpty() else ""
                                var isDone = false
                                var doneKind = "INT"
                                if (iDone >= 0) {
                                    val rawDone = try { c.getString(iDone)?.trim().orEmpty() } catch (_: Exception) { "" }
                                    val doneLow = rawDone.lowercase()
                                    doneKind = when {
                                        doneLow == "completed" || doneLow == "needsaction" -> "STATUS_STR"
                                        doneLow == "true" || doneLow == "false" -> "BOOL_STR"
                                        (rawDone.toLongOrNull() ?: 0L) > 100000L -> "TIMESTAMP"
                                        else -> "INT"
                                    }
                                    isDone = rawDone == "1" || doneLow == "true" || doneLow == "completed" || (rawDone.toLongOrNull() ?: 0L) > 100000L
                                }
                                val key = idStr.ifBlank { title }
                                out[key] = ExternalGoogleTask(
                                    externalId = key,
                                    title = title,
                                    done = isDone,
                                    sourceDbName = dbFile.name,
                                    sourceTable = table,
                                    sourceIdCol = idCol ?: "",
                                    sourceRawId = idStr,
                                    sourceDoneCol = doneCol ?: "",
                                    sourceDoneKind = doneKind
                                )
                            }
                        }
                    }
                }
            }
        } finally {
            try {
                db.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun extractTitleFromProtoBytes(data: ByteArray): String? {
        var idx = 0
        val candidates = mutableListOf<String>()
        while (idx < data.size) {
            val tag = readVarint(data, idx) ?: break
            idx = tag.second
            val wireType = (tag.first and 0x07).toInt()
            when (wireType) {
                0 -> {
                    val v = readVarint(data, idx) ?: break
                    idx = v.second
                }
                1 -> idx += 8
                2 -> {
                    val lenPair = readVarint(data, idx) ?: break
                    idx = lenPair.second
                    val len = lenPair.first.toInt()
                    if (len < 0 || idx + len > data.size) break
                    if (len in 2..160) {
                        val slice = data.copyOfRange(idx, idx + len)
                        val str = String(slice, Charsets.UTF_8).trim()
                        if (isLikelyTaskTitle(str)) {
                            candidates.add(str)
                        }
                    }
                    idx += len
                }
                5 -> idx += 4
                else -> break
            }
        }
        return candidates.firstOrNull { it.any { ch -> ch.code > 127 } } ?: candidates.firstOrNull()
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (i < data.size && shift < 64) {
            val b = data[i].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            i++
            if ((b and 0x80) == 0) return result to i
            shift += 7
        }
        return null
    }

    private fun isLikelyTaskTitle(s: String): Boolean {
        if (s.length !in 1..80) return false
        if (s.any { it.code < 0x20 && it != '\t' }) return false
        if (s.contains('\uFFFD')) return false
        val low = s.lowercase()
        if (low.startsWith("http") || low.startsWith("com.") || low.contains("@gmail") || low.contains("tasks#")) return false
        if (s.length >= 16 && s.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' || it == '=' }) {
            return false
        }
        return s.any { it.isLetterOrDigit() || it.code > 127 }
    }

    private fun runSuCapture(cmd: String): String? {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val text = p.inputStream.bufferedReader().use { it.readText() }
            p.waitFor()
            text
        } catch (_: Exception) {
            null
        }
    }

    // ==================== 通道 2：无需 Root，读取谷歌日历同步的 Tasks / 任务 ====================

    private fun readFromCalendarTasks(context: Context): List<ExternalGoogleTask> {
        val result = mutableListOf<ExternalGoogleTask>()
        val (winStartMs, winEndMs) = rolling15DayWindow()

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, winStartMs)
        ContentUris.appendId(builder, winEndMs)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.STATUS
        )

        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxCal = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                val idxStatus = cursor.getColumnIndex(CalendarContract.Instances.STATUS)

                while (cursor.moveToNext()) {
                    val calName = if (idxCal >= 0) cursor.getString(idxCal).orEmpty() else ""
                    val low = calName.lowercase()
                    val isTasksCal = low.contains("task") || calName.contains("任务") || low.contains("reminder") || calName.contains("提醒")
                    if (!isTasksCal) continue

                    val status = if (idxStatus >= 0) cursor.getInt(idxStatus) else CalendarContract.Events.STATUS_CONFIRMED
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue

                    val title = if (idxTitle >= 0) cursor.getString(idxTitle)?.trim().orEmpty() else ""
                    if (title.isBlank()) continue
                    val evId = if (idxId >= 0) cursor.getLong(idxId).toString() else title
                    result.add(ExternalGoogleTask(externalId = "cal_$evId", title = title, done = false))
                }
            }
        } catch (_: Exception) {
        }
        return result
    }
}
