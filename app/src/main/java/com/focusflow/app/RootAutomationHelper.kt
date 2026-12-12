package com.focusflow.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object RootAutomationHelper {

    @Volatile
    private var cachedRoot: Boolean? = null

    @Volatile
    private var dozeWhitelistedOnce: Boolean = false

    const val VPN_SCRIPT_PATH = "/data/adb/modules/a3_focus_vpn_auto/run_vpn_focus.sh"

    suspend fun checkOrRequestRoot(forceCheck: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!forceCheck && cachedRoot == true) return@withContext true
        val (ok, out) = runRootCommand("id", timeoutSec = 10L)
        val granted = ok && out.contains("uid=0")
        cachedRoot = granted
        granted
    }

    suspend fun runRootCommand(command: String, timeoutSec: Long = 15L): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            var process: Process? = null
            try {
                process = ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start()
                val result = withTimeoutOrNull(timeoutSec * 1000L) {
                    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                    val code = process.waitFor()
                    Pair(code == 0, output)
                }
                if (result == null) {
                    process.destroy()
                    return@withContext Pair(false, "命令执行超时")
                }
                result
            } catch (e: Exception) {
                Pair(false, e.message ?: "无法调用 su")
            } finally {
                try {
                    process?.destroy()
                } catch (_: Exception) {
                }
            }
        }

    suspend fun forceRefreshGoogleCalendar(context: Context, useRoot: Boolean) {
        // 1. 触发 Android 系统级日历云端同步（支持所有谷歌账号）
        withContext(Dispatchers.IO) {
            CalendarHelper.requestSystemSync(context)
        }
        // 2. 若已获 Root，执行三联极速同步：关 Doze 休眠 + 刷新 GMS 实时推送心跳 + 强制立即执行 SyncJobService
        if (useRoot) {
            val cmd = buildString {
                if (!dozeWhitelistedOnce) {
                    append("dumpsys deviceidle disable >/dev/null 2>&1; ")
                    append("dumpsys deviceidle whitelist +com.google.android.calendar +com.focusflow.app +com.google.android.gms +com.android.providers.calendar >/dev/null 2>&1; ")
                    dozeWhitelistedOnce = true
                }
                append("am set-standby-bucket com.google.android.calendar active >/dev/null 2>&1; ")
                append("am set-standby-bucket com.google.android.gms active >/dev/null 2>&1; ")
                append("am broadcast -a com.google.android.intent.action.MCS_HEARTBEAT >/dev/null 2>&1; ")
                append("am broadcast -a com.google.android.intent.action.GTALK_HEARTBEAT >/dev/null 2>&1; ")
                append("for jid in \$(dumpsys jobscheduler 2>/dev/null | grep -B 6 'com.android.calendar' | grep -oE 'JOB #1000/[0-9]+' | cut -d/ -f2 | sort -u); do ")
                append("cmd jobscheduler run -f android \$jid >/dev/null 2>&1; done")
            }
            runRootCommand(cmd, timeoutSec = 10L)
        }
        // 3. 立即刷新专注时钟本地日程队列
        withContext(Dispatchers.Main) {
            FocusTimerService.requestRefresh(context)
        }
    }

    suspend fun silentInstallApkAndRelaunch(apkFile: File): Boolean = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() <= 0L) return@withContext false
        val safePath = apkFile.absolutePath.replace("\"", "")
        // 写入独立脚本并用 setsid 脱离旧 App cgroup，避免覆盖安装瞬间被杀导致无法自动跳回专注时钟
        val launchCmd = buildString {
            append("cp -f \"$safePath\" /data/local/tmp/focusflow_ota.apk && chmod 644 /data/local/tmp/focusflow_ota.apk; ")
            append("cat << 'OTA_EOF' > /data/local/tmp/focus_ota_install.sh\n")
            append("#!/system/bin/sh\n")
            append("sleep 1\n")
            append("TMP=/data/local/tmp/focusflow_ota.apk\n")
            append("SIZE=\$(wc -c < \"\$TMP\" 2>/dev/null)\n")
            append("(cat \"\$TMP\" | cmd package install -r -S \"\$SIZE\" >/dev/null 2>&1 || su 2000 -c \"pm install -r \$TMP\" >/dev/null 2>&1 || pm install -r \"\$TMP\" >/dev/null 2>&1)\n")
            append("rm -f \"\$TMP\" /data/local/tmp/focus_ota_install.sh\n")
            append("sleep 2\n")
            append("am start -n com.focusflow.app/.MainActivity >/dev/null 2>&1 || su 2000 -c \"am start -n com.focusflow.app/.MainActivity\" >/dev/null 2>&1 || monkey -p com.focusflow.app -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1\n")
            append("OTA_EOF\n")
            append("chmod 755 /data/local/tmp/focus_ota_install.sh; ")
            append("(setsid sh /data/local/tmp/focus_ota_install.sh >/dev/null 2>&1 < /dev/null &) || (nohup sh /data/local/tmp/focus_ota_install.sh >/dev/null 2>&1 < /dev/null &)")
        }
        val (ok, _) = runRootCommand(launchCmd, timeoutSec = 10L)
        ok
    }

    suspend fun runVpnFocusScript(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val (exists, _) = runRootCommand("[ -f \"$VPN_SCRIPT_PATH\" ] && echo OK", timeoutSec = 5L)
        if (!exists) {
            return@withContext Pair(false, "未检测到模块脚本，请先在 MT 管理器安装定时刷新模块")
        }
        val (ok, msg) = runRootCommand(
            "nohup sh \"$VPN_SCRIPT_PATH\" --manual >/data/local/tmp/focus_vpn.log 2>&1 &",
            timeoutSec = 8L
        )
        if (ok) Pair(true, "已启动 99 加速与专注刷新脚本") else Pair(false, "启动失败：$msg")
    }
}
