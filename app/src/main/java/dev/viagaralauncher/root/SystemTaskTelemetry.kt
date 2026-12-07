// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import dev.viagaralauncher.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class ProcessConfidence {
    HIGH,
    MEDIUM,
    LOW,
    UNAVAILABLE,
}

data class TaskProcessItem(
    val pid: Int,
    val packageName: String,
    val processName: String,
    val appName: String,
    val user: String,
    val cpuPercent: Double? = null,
    val ramMb: Double,
    val isForeground: Boolean,
    val isSystemProcess: Boolean = false,
    val appInfo: AppInfo? = null,
    val powerImpact: PowerImpactLevel? = null,
    val estimatedPowerMw: Double? = null,
    val pssMb: Double? = null,
    val rssMb: Double? = null,
    val confidence: ProcessConfidence = ProcessConfidence.HIGH,
)

data class RunningTasksSnapshot(
    val foregroundApps: List<TaskProcessItem> = emptyList(),
    val backgroundApps: List<TaskProcessItem> = emptyList(),
    val systemProcesses: List<TaskProcessItem> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val rootAvailable: Boolean = true,
    val backend: PrivilegeBackend = PrivilegeBackend.NONE,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val isTelemetryLimited: Boolean = false,
    val diagnosticMessage: String? = null,
)

/**
 * Live running process and task collector ported from MAY Task Manager, reusing Viagara Launcher's
 * [AppRootInspector] shell execution with honest non-root ActivityManager PSS fallback.
 */
object SystemTaskInspector {

    data class ProcessKey(val pid: Int, val starttime: Long = 0L, val command: String = "")
    internal data class ProcCpuSnapshot(val cpuTimeMs: Long, val timestampMs: Long, val starttime: Long = 0L)
    internal val processCpuHistory = ConcurrentHashMap<ProcessKey, ProcCpuSnapshot>()

    data class ProcStatInfo(
        val pid: Int,
        val comm: String,
        val state: String,
        val utimeTicks: Long,
        val stimeTicks: Long,
        val starttimeTicks: Long,
    ) {
        val totalCpuTicks: Long get() = utimeTicks + stimeTicks
    }

    internal data class RawProc(
        val pid: Int,
        val user: String,
        val cpuPercent: Double?,
        val memPercent: Double,
        val args: String,
        val rssMb: Double? = null,
        val elapsedStr: String = "",
        val confidence: ProcessConfidence = ProcessConfidence.HIGH,
    )

    /**
     * Parses time strings produced by ps (e.g., "0:01.01", "52:15.18", "01:36:15.22", "1-02:03:04.50")
     * into total milliseconds.
     */
    fun parseCpuTimeToMs(timeStr: String): Long {
        val trimmed = timeStr.trim()
        if (trimmed.isEmpty()) return 0L

        var days = 0L
        var rest = trimmed
        if (rest.contains("-")) {
            val dStr = rest.substringBefore("-")
            days = dStr.toLongOrNull() ?: 0L
            rest = rest.substringAfter("-")
        }

        val parts = rest.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val secParts = parts[2].split(".")
                val s = secParts[0].toLongOrNull() ?: 0L
                val ms = if (secParts.size > 1) {
                    secParts[1].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                } else 0L
                days * 86_400_000L + h * 3_600_000L + m * 60_000L + s * 1_000L + ms
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val secParts = parts[1].split(".")
                val s = secParts[0].toLongOrNull() ?: 0L
                val ms = if (secParts.size > 1) {
                    secParts[1].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                } else 0L
                days * 86_400_000L + m * 60_000L + s * 1_000L + ms
            }
            1 -> {
                val secParts = parts[0].split(".")
                val s = secParts[0].toLongOrNull() ?: 0L
                val ms = if (secParts.size > 1) {
                    secParts[1].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                } else 0L
                days * 86_400_000L + s * 1_000L + ms
            }
            else -> 0L
        }
    }

    /**
     * Parses Linux /proc/<pid>/stat line accurately handling comm fields with spaces or parentheses.
     */
    fun parseProcStat(statContent: String): ProcStatInfo? {
        val lastParen = statContent.lastIndexOf(')')
        if (lastParen < 0) return null
        val firstParen = statContent.indexOf('(')
        val pidStr = statContent.substring(0, if (firstParen > 0) firstParen else statContent.indexOf(' ')).trim()
        val pid = pidStr.toIntOrNull() ?: return null
        val comm = if (firstParen in 0 until lastParen) statContent.substring(firstParen + 1, lastParen) else ""
        val rest = statContent.substring(lastParen + 1).trim()
        val tokens = rest.split(Regex("\\s+"))
        if (tokens.size < 20) return null
        val state = tokens[0]
        val utime = tokens[11].toLongOrNull() ?: 0L
        val stime = tokens[12].toLongOrNull() ?: 0L
        val starttime = tokens[19].toLongOrNull() ?: 0L
        return ProcStatInfo(pid, comm, state, utime, stime, starttime)
    }

    fun resolveClkTck(): Long {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Os.sysconf(OsConstants._SC_CLK_TCK)
            } else 100L
        }.getOrNull()?.takeIf { it > 0L } ?: 100L
    }

    fun parseProcStats(statContent: String): Map<Int, ProcStatInfo> {
        val map = HashMap<Int, ProcStatInfo>()
        statContent.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                parseProcStat(trimmed)?.let { info ->
                    map[info.pid] = info
                }
            }
        }
        return map
    }

    /**
     * Collects and categorizes all running processes into Foreground Apps,
     * Background Apps, and System Processes with live CPU% and RAM usage.
     */
    suspend fun getRunningTasks(
        context: Context,
        installedApps: List<AppInfo>,
    ): RunningTasksSnapshot = withContext(Dispatchers.IO) {
        val appsByPackage = installedApps.associateBy { it.packageName }
        val pm = context.packageManager

        val shizukuStatus = ShizukuBridge.refreshStatus(context)
        val backend = AppRootInspector.activeBackend()
        if (backend == PrivilegeBackend.NONE) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val runningProcs = am?.runningAppProcesses ?: emptyList()
            val fgList = mutableListOf<TaskProcessItem>()
            val bgList = mutableListOf<TaskProcessItem>()

            for (proc in runningProcs) {
                val pkg = proc.pkgList?.firstOrNull() ?: proc.processName.substringBefore(":")
                val matchedApp = appsByPackage[pkg]
                val label = matchedApp?.label ?: runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg)

                val isFg = proc.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                val memInfo = runCatching { am?.getProcessMemoryInfo(intArrayOf(proc.pid)) }.getOrNull()
                val pssMb = memInfo?.firstOrNull()?.totalPss?.let { it / 1024.0 } ?: 0.0

                val item = TaskProcessItem(
                    pid = proc.pid,
                    packageName = pkg,
                    processName = proc.processName,
                    appName = label,
                    user = "app",
                    cpuPercent = null,
                    ramMb = pssMb,
                    isForeground = isFg,
                    isSystemProcess = false,
                    appInfo = matchedApp,
                    pssMb = pssMb,
                    confidence = ProcessConfidence.UNAVAILABLE,
                )
                if (isFg) fgList.add(item) else bgList.add(item)
            }

            return@withContext RunningTasksSnapshot(
                foregroundApps = fgList.sortedByDescending { it.ramMb },
                backgroundApps = bgList.sortedByDescending { it.ramMb },
                systemProcesses = emptyList(),
                timestamp = System.currentTimeMillis(),
                rootAvailable = false,
                backend = PrivilegeBackend.NONE,
                shizukuStatus = shizukuStatus,
                isTelemetryLimited = true,
                diagnosticMessage = when (shizukuStatus) {
                    ShizukuStatus.PERMISSION_REQUIRED ->
                        "Shizuku em execução: toque abaixo para autorizar a leitura completa de processos, CPU e ações."
                    ShizukuStatus.NOT_RUNNING ->
                        "O serviço do Shizuku está parado. Inicie o Shizuku para ver processos, CPU e usar Forçar Parada sem Root."
                    else ->
                        "Sem Root ou Shizuku ativo: exibindo apenas processos acessíveis com memória PSS."
                },
            )
        }

        val shellScript = """
            echo "===ACTIVITIES==="
            dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp"
            dumpsys activity activities 2>/dev/null | grep -E "topResumedActivity|mResumedActivity|visible=true"
            dumpsys activity recents 2>/dev/null | grep -E "Recent #0"
            echo "===PROC_STAT==="
            cat /proc/[0-9]*/stat 2>/dev/null
            echo "===PS==="
            ps -A -o pid,user,s,rss,%mem,time,args 2>/dev/null || ps -o pid,user,s,rss,%mem,time,args 2>/dev/null || ps -A -o PID,USER,S,RSS,%MEM,TIME,ARGS 2>/dev/null || ps -o PID,USER,S,RSS,%MEM,TIME,ARGS 2>/dev/null || ps -A -o pid,user,%cpu,%mem,args 2>/dev/null || ps -o pid,user,%cpu,%mem,args 2>/dev/null || ps -A 2>/dev/null || ps 2>/dev/null
        """.trimIndent()

        val output = AppRootInspector.runSuCommand(shellScript).getOrDefault("")
        val sections = parseSections(output)

        val activitiesText = sections["ACTIVITIES"] ?: ""
        val procStatText = sections["PROC_STAT"] ?: ""
        val psText = sections["PS"] ?: ""

        val foregroundPackages = extractForegroundPackages(activitiesText)
        val procStatMap = parseProcStats(procStatText)
        val clkTck = resolveClkTck()
        val coresCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val nowRealtime = SystemClock.elapsedRealtime()

        val rawList = parsePsLines(
            psText = psText,
            procStatMap = procStatMap,
            coresCount = coresCount,
            nowRealtime = nowRealtime,
            clkTck = clkTck,
        )

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024.0 * 1024.0)

        val foregroundList = mutableListOf<TaskProcessItem>()
        val backgroundList = mutableListOf<TaskProcessItem>()
        val systemList = mutableListOf<TaskProcessItem>()
        val appNameCache = mutableMapOf<String, String>()

        for (proc in rawList) {
            val cmd = proc.args.trim()
            val baseCmd = cmd.substringBefore(" ").substringAfterLast("/")
            val cleanCmd = baseCmd.removeSurrounding("[", "]").removeSurrounding("(", ")")

            val matchedApp = appsByPackage[cleanCmd]
                ?: appsByPackage[cleanCmd.substringBefore(":")]
                ?: appsByPackage.values.firstOrNull { app ->
                    AppRootInspector.isPackageProcess(cmd, app.packageName) ||
                        cleanCmd == app.packageName ||
                        cleanCmd.startsWith("${app.packageName}:")
                }

            if (matchedApp != null) {
                val pkg = matchedApp.packageName
                val isFg = foregroundPackages.contains(pkg)
                val ramMb = proc.rssMb ?: ((proc.memPercent / 100.0) * totalRamMb)
                val (impact, powerMw) = calculatePowerImpact(proc.cpuPercent, isFg)
                val item = TaskProcessItem(
                    pid = proc.pid,
                    packageName = pkg,
                    processName = cleanCmd,
                    appName = matchedApp.label,
                    user = proc.user,
                    cpuPercent = proc.cpuPercent,
                    ramMb = ramMb,
                    isForeground = isFg,
                    isSystemProcess = false,
                    appInfo = matchedApp,
                    powerImpact = impact,
                    estimatedPowerMw = powerMw,
                    rssMb = proc.rssMb,
                    confidence = proc.confidence,
                )
                if (isFg) foregroundList.add(item) else backgroundList.add(item)
            } else {
                val isAppUser = proc.user.startsWith("u0_a") || proc.user.startsWith("u0_i")
                var detectedPkg: String? = null
                if (cleanCmd.contains(".") && !cleanCmd.startsWith("/")) {
                    val potentialPkg = cleanCmd.substringBefore(":")
                    if (potentialPkg.length > 3 && potentialPkg.contains(".")) {
                        detectedPkg = potentialPkg
                    }
                }

                if (detectedPkg != null || isAppUser) {
                    val pkgName = detectedPkg ?: cleanCmd.substringBefore(":")
                    val isFg = foregroundPackages.contains(pkgName)
                    val label = appNameCache.getOrPut(pkgName) {
                        runCatching {
                            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pm.getApplicationInfo(pkgName, PackageManager.ApplicationInfoFlags.of(0))
                            } else {
                                @Suppress("DEPRECATION")
                                pm.getApplicationInfo(pkgName, 0)
                            }
                            pm.getApplicationLabel(info).toString()
                        }.getOrDefault(pkgName)
                    }

                    val ramMb = proc.rssMb ?: ((proc.memPercent / 100.0) * totalRamMb)
                    val (impact, powerMw) = calculatePowerImpact(proc.cpuPercent, isFg)
                    val resolvedAppInfo = appsByPackage[pkgName] ?: AppInfo(
                        componentName = ComponentName(pkgName, ""),
                        label = label,
                    )
                    val item = TaskProcessItem(
                        pid = proc.pid,
                        packageName = pkgName,
                        processName = cleanCmd,
                        appName = label,
                        user = proc.user,
                        cpuPercent = proc.cpuPercent,
                        ramMb = ramMb,
                        isForeground = isFg,
                        isSystemProcess = false,
                        appInfo = resolvedAppInfo,
                        powerImpact = impact,
                        estimatedPowerMw = powerMw,
                        rssMb = proc.rssMb,
                        confidence = proc.confidence,
                    )
                    if (isFg) foregroundList.add(item) else backgroundList.add(item)
                } else {
                    val ramMb = proc.rssMb ?: ((proc.memPercent / 100.0) * totalRamMb)
                    val (impact, powerMw) = calculatePowerImpact(proc.cpuPercent, isForeground = false)
                    systemList.add(
                        TaskProcessItem(
                            pid = proc.pid,
                            packageName = cleanCmd,
                            processName = cleanCmd,
                            appName = cleanCmd,
                            user = proc.user,
                            cpuPercent = proc.cpuPercent,
                            ramMb = ramMb,
                            isForeground = false,
                            isSystemProcess = true,
                            appInfo = null,
                            powerImpact = impact,
                            estimatedPowerMw = powerMw,
                            rssMb = proc.rssMb,
                            confidence = proc.confidence,
                        )
                    )
                }
            }
        }

        val comparator = compareByDescending<TaskProcessItem> { it.cpuPercent ?: -1.0 }.thenByDescending { it.ramMb }
        RunningTasksSnapshot(
            foregroundApps = foregroundList.sortedWith(comparator),
            backgroundApps = backgroundList.sortedWith(comparator),
            systemProcesses = systemList.sortedWith(comparator),
            timestamp = System.currentTimeMillis(),
            rootAvailable = backend == PrivilegeBackend.ROOT,
            backend = backend,
            shizukuStatus = shizukuStatus,
            isTelemetryLimited = false,
        )
    }

    internal fun parsePsLines(
        psText: String,
        procStatMap: Map<Int, ProcStatInfo> = emptyMap(),
        coresCount: Int = 1,
        nowRealtime: Long = SystemClock.elapsedRealtime(),
        clkTck: Long = resolveClkTck(),
    ): List<RawProc> {
        val rawList = mutableListOf<RawProc>()
        val currentKeys = mutableSetOf<ProcessKey>()
        val effectiveCores = coresCount.coerceAtLeast(1)
        val effectiveClkTck = clkTck.coerceAtLeast(1L)

        var pidIdx = 0
        var userIdx = 1
        var stateIdx = -1
        var rssIdx = -1
        var memIdx = -1
        var cpuIdx = -1
        var timeIdx = -1
        var elapsedIdx = -1
        var argsIdx = -1
        var hasHeader = false

        psText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            if (trimmed.startsWith("PID", ignoreCase = true) && !hasHeader) {
                val headerTokens = trimmed.split(Regex("\\s+")).map { it.uppercase(Locale.ROOT) }
                pidIdx = headerTokens.indexOf("PID")
                userIdx = headerTokens.indexOf("USER")
                stateIdx = headerTokens.indexOfFirst { it == "S" || it == "STAT" || it == "STATE" }
                rssIdx = headerTokens.indexOf("RSS")
                memIdx = headerTokens.indexOf("%MEM")
                cpuIdx = headerTokens.indexOf("%CPU")
                timeIdx = headerTokens.indexOfFirst { it == "TIME" || it == "TIME+" }
                elapsedIdx = headerTokens.indexOf("ELAPSED")
                argsIdx = headerTokens.indexOfFirst { it == "ARGS" || it == "COMMAND" || it == "CMD" }
                hasHeader = true
                return@forEach
            }

            val tokens = trimmed.split(Regex("\\s+"))
            if (tokens.size < 4) return@forEach

            val pid = tokens.getOrNull(if (pidIdx >= 0) pidIdx else 0)?.toIntOrNull() ?: return@forEach
            val user = tokens.getOrNull(if (userIdx >= 0) userIdx else 1) ?: "unknown"

            val rssKb = if (rssIdx >= 0 && rssIdx < tokens.size) tokens[rssIdx].toDoubleOrNull() ?: 0.0 else 0.0
            val rssMb = if (rssIdx >= 0 && rssKb > 0.0) rssKb / 1024.0 else null
            val memPercent = if (memIdx >= 0 && memIdx < tokens.size) tokens[memIdx].toDoubleOrNull() ?: 0.0 else 0.0
            val timeStr = if (timeIdx >= 0 && timeIdx < tokens.size) tokens[timeIdx] else null
            val elapsedStr = if (elapsedIdx >= 0 && elapsedIdx < tokens.size) tokens[elapsedIdx] else ""

            val args = if (argsIdx >= 0 && argsIdx < tokens.size) {
                tokens.subList(argsIdx, tokens.size).joinToString(" ")
            } else {
                val maxCol = maxOf(pidIdx, userIdx, stateIdx, rssIdx, memIdx, cpuIdx, timeIdx, elapsedIdx)
                if (maxCol >= 0 && maxCol + 1 < tokens.size) {
                    tokens.drop(maxCol + 1).joinToString(" ")
                } else {
                    tokens.lastOrNull() ?: ""
                }
            }

            val cleanCmd = args.substringBefore(" ").substringAfterLast("/").removeSurrounding("[", "]").removeSurrounding("(", ")")

            val procStat = procStatMap[pid]
            val (cpuTimeMs, starttime) = when {
                procStat != null -> {
                    val ms = (procStat.totalCpuTicks * 1000L) / effectiveClkTck
                    Pair(ms, procStat.starttimeTicks)
                }
                timeStr != null && timeStr.contains(":") -> {
                    Pair(parseCpuTimeToMs(timeStr), 0L)
                }
                else -> Pair(null, 0L)
            }

            val key = ProcessKey(pid, starttime, cleanCmd)
            currentKeys.add(key)

            var cpuPercent: Double? = null
            var confidence = ProcessConfidence.HIGH

            if (cpuTimeMs != null) {
                val prev = processCpuHistory[key]
                processCpuHistory[key] = ProcCpuSnapshot(cpuTimeMs, nowRealtime, starttime)

                if (prev != null) {
                    val deltaCpuMs = cpuTimeMs - prev.cpuTimeMs
                    val deltaWallMs = nowRealtime - prev.timestampMs

                    if (deltaCpuMs < 0L || (prev.starttime != 0L && starttime != 0L && prev.starttime != starttime)) {
                        cpuPercent = null
                        confidence = ProcessConfidence.UNAVAILABLE
                    } else if (deltaWallMs < 20L || deltaWallMs > 60_000L) {
                        cpuPercent = null
                        confidence = ProcessConfidence.UNAVAILABLE
                    } else if (deltaCpuMs == 0L) {
                        cpuPercent = 0.0
                        confidence = ProcessConfidence.HIGH
                    } else {
                        cpuPercent = ((deltaCpuMs.toDouble() / (deltaWallMs * effectiveCores)) * 100.0).coerceIn(0.0, 100.0)
                        confidence = ProcessConfidence.HIGH
                    }
                } else {
                    cpuPercent = null
                    confidence = ProcessConfidence.UNAVAILABLE
                }
            } else {
                cpuPercent = null
                confidence = ProcessConfidence.UNAVAILABLE
            }

            rawList.add(RawProc(pid, user, cpuPercent, memPercent, args, rssMb, elapsedStr, confidence))
        }

        processCpuHistory.keys.retainAll(currentKeys)
        return rawList
    }

    fun calculatePowerImpact(
        cpuPercent: Double?,
        isForeground: Boolean,
    ): Pair<PowerImpactLevel?, Double?> {
        if (cpuPercent == null) {
            return Pair(null, null)
        }
        val level = if (isForeground) {
            when {
                cpuPercent >= 25.0 -> PowerImpactLevel.VERY_HIGH
                cpuPercent >= 10.0 -> PowerImpactLevel.HIGH
                cpuPercent >= 3.0 -> PowerImpactLevel.MEDIUM
                cpuPercent >= 0.5 -> PowerImpactLevel.LOW
                else -> PowerImpactLevel.MINIMAL
            }
        } else {
            when {
                cpuPercent >= 8.0 -> PowerImpactLevel.VERY_HIGH
                cpuPercent >= 3.0 -> PowerImpactLevel.HIGH
                cpuPercent >= 0.8 -> PowerImpactLevel.MEDIUM
                cpuPercent >= 0.1 -> PowerImpactLevel.LOW
                else -> PowerImpactLevel.MINIMAL
            }
        }
        val estimatedMw = (cpuPercent / 100.0) * 2800.0
        return Pair(level, estimatedMw)
    }

    internal fun extractForegroundPackages(text: String): Set<String> {
        val result = mutableSetOf<String>()
        val regex = Regex("([a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)+)/([a-zA-Z0-9_.]+)")
        text.lineSequence().forEach { line ->
            regex.findAll(line).forEach { match ->
                val pkg = match.groupValues[1]
                if (pkg.contains(".") && !pkg.startsWith("android.")) {
                    result.add(pkg)
                }
            }
        }
        return result
    }

    internal fun parseSections(raw: String): Map<String, String> {
        val map = mutableMapOf<String, StringBuilder>()
        var currentSection = ""
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("===") && trimmed.endsWith("===")) {
                currentSection = trimmed.removeSurrounding("===").trim()
                map[currentSection] = StringBuilder()
            } else if (currentSection.isNotEmpty()) {
                map[currentSection]?.appendLine(line)
            }
        }
        return map.mapValues { it.value.toString().trim() }
    }
}
