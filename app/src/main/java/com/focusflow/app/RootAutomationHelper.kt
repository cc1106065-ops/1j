package com.focusflow.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.NetworkInterface

object RootAutomationHelper {

    @Volatile
    private var cachedRoot: Boolean? = null

    @Volatile
    private var dozeWhitelistedOnce: Boolean = false

    const val VPN_SCRIPT_PATH = "/data/adb/modules/a3_focus_vpn_auto/run_vpn_focus.sh"
    const val ALT_VPN_SCRIPT_PATH = "/storage/emulated/0/.aiui/加速并打开专注.sh"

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

    suspend fun isVpnActive(): Boolean = withContext(Dispatchers.IO) {
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            if (ifaces != null) {
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    val n = iface.name?.lowercase() ?: continue
                    if (iface.isUp && (n.startsWith("tun") || n.startsWith("ppp"))) {
                        return@withContext true
                    }
                }
            }
        } catch (_: Exception) {
        }
        if (cachedRoot == true) {
            val (ok, out) = runRootCommand(
                "ip addr 2>/dev/null | grep -oE 'tun[0-9]+|ppp[0-9]+' | head -n 1",
                timeoutSec = 5L
            )
            if (ok && out.isNotBlank()) return@withContext true
        }
        false
    }

    suspend fun hasVpnScript(): Boolean = withContext(Dispatchers.IO) {
        val (ok, out) = runRootCommand(
            "if [ -f \"$VPN_SCRIPT_PATH\" ] || [ -f \"$ALT_VPN_SCRIPT_PATH\" ]; then echo YES; fi",
            timeoutSec = 5L
        )
        ok && out.contains("YES")
    }

    suspend fun grantCameraPermissionWithRoot(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val safePkg = packageName.replace("\"", "")
        val (ok, _) = runRootCommand(
            "cmd package grant $safePkg android.permission.CAMERA >/dev/null 2>&1 || su 2000 -c \"pm grant $safePkg android.permission.CAMERA\" >/dev/null 2>&1",
            timeoutSec = 6L
        )
        ok
    }

    /**
     * Root 90% 充电保护（防 24 小时插电鼓包）：
     * - 电量 >= maxPercent (90%)：自动暂停充电节点（仅外接供电不继续充）
     * - 电量 <= resumePercent (82%) 或关闭保护开关：恢复正常充电
     * 返回 Pair(当前电量%, 中文状态描述)
     */
    suspend fun applyChargeLimitPolicy(
        enableLimit: Boolean,
        maxPercent: Int = 90,
        resumePercent: Int = 82
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val cmd = buildString {
            append("CAP=\$(cat /sys/class/power_supply/battery/capacity 2>/dev/null | tr -dc '0-9'); ")
            append("if [ -z \"\$CAP\" ]; then echo 'ERR:NO_CAP'; exit 0; fi; ")
            append("set_chg() { ")
            append("  EN=\$1; ")
            append("  for f in /sys/class/power_supply/battery/mmi_charging_enable /sys/class/power_supply/battery/charging_enabled /sys/class/power_supply/battery/battery_charging_enabled /sys/devices/platform/battery/ChargerControl; do ")
            append("    if [ -w \"\$f\" ]; then echo \"\$EN\" > \"\$f\" 2>/dev/null; fi; ")
            append("  done; ")
            append("  if [ -w /sys/class/power_supply/battery/input_suspend ]; then ")
            append("    if [ \"\$EN\" = '0' ]; then echo 1 > /sys/class/power_supply/battery/input_suspend 2>/dev/null; else echo 0 > /sys/class/power_supply/battery/input_suspend 2>/dev/null; fi; ")
            append("  fi; ")
            append("  if [ -w /proc/mtk_battery_cmd/current_cmd ]; then ")
            append("    if [ \"\$EN\" = '0' ]; then echo '0 1' > /proc/mtk_battery_cmd/current_cmd 2>/dev/null; else echo '0 0' > /proc/mtk_battery_cmd/current_cmd 2>/dev/null; fi; ")
            append("  fi; ")
            append("}; ")
            if (!enableLimit) {
                append("set_chg 1; echo \"OK:\$CAP:OFF\"")
            } else {
                append("if [ \"\$CAP\" -ge $maxPercent ]; then set_chg 0; echo \"OK:\$CAP:PAUSED\"; ")
                append("elif [ \"\$CAP\" -le $resumePercent ]; then set_chg 1; echo \"OK:\$CAP:CHARGING\"; ")
                append("else echo \"OK:\$CAP:HOLD\"; fi")
            }
        }
        val (ok, out) = runRootCommand(cmd, timeoutSec = 6L)
        if (!ok || !out.contains("OK:")) {
            return@withContext Pair(-1, "未读取到电池节点（需 Root 权限）")
        }
        val line = out.lineSequence().lastOrNull { it.startsWith("OK:") } ?: return@withContext Pair(-1, "状态解析失败")
        val parts = line.split(":")
        val cap = parts.getOrNull(1)?.toIntOrNull() ?: -1
        val state = parts.getOrNull(2) ?: "HOLD"
        val desc = when (state) {
            "PAUSED" -> "当前电量 ${cap}% · 已达 ${maxPercent}% 暂停充电保护电池"
            "CHARGING" -> "当前电量 ${cap}% · 低于 ${resumePercent}% 恢复补电中"
            "OFF" -> "当前电量 ${cap}% · 充电保护已关闭（正常充电）"
            else -> "当前电量 ${cap}% · 处于安全区间（${resumePercent}%–${maxPercent}%）"
        }
        Pair(cap, desc)
    }

    suspend fun forceRefreshGoogleCalendar(context: Context, useRoot: Boolean) {
        withContext(Dispatchers.IO) {
            CalendarHelper.requestSystemSync(context)
        }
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
                append("for jid in $(dumpsys content 2>/dev/null | grep '\\[com.android.calendar\\]' | grep -v 'PERIODIC' | grep -oE 'JobId=[0-9]+' | cut -d= -f2 | sort -u); do ")
                append("su 2000 -c \"cmd jobscheduler run -f -u 0 android \$jid\" >/dev/null 2>&1 || cmd jobscheduler run -f -u 0 android \$jid >/dev/null 2>&1; done")
            }
            runRootCommand(cmd, timeoutSec = 10L)
        }
        withContext(Dispatchers.Main) {
            FocusTimerService.requestRefresh(context)
        }
    }

    suspend fun silentInstallApkAndRelaunch(apkFile: File): Boolean = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() <= 0L) return@withContext false
        val safePath = apkFile.absolutePath.replace("\"", "")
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
        val (findOk, scriptOut) = runRootCommand(
            "if [ -f \"$VPN_SCRIPT_PATH\" ]; then echo \"$VPN_SCRIPT_PATH\"; elif [ -f \"$ALT_VPN_SCRIPT_PATH\" ]; then echo \"$ALT_VPN_SCRIPT_PATH\"; fi",
            timeoutSec = 5L
        )
        val targetPath = scriptOut.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        if (!findOk || targetPath.isNullOrBlank()) {
            return@withContext Pair(false, "未检测到 99 加速脚本，请先安装自动加速模块")
        }
        val (ok, msg) = runRootCommand(
            "(setsid sh \"$targetPath\" --manual >/data/local/tmp/focus_vpn.log 2>&1 < /dev/null &) || (nohup sh \"$targetPath\" --manual >/data/local/tmp/focus_vpn.log 2>&1 < /dev/null &)",
            timeoutSec = 8L
        )
        if (ok) Pair(true, "已启动 99 手游加速脚本，请稍候…") else Pair(false, "启动失败：$msg")
    }
}
