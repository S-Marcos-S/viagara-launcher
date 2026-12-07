// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemTaskTelemetryTest {

    @Test
    fun parseCpuTimeToMsHandlesSecondsMinutesHoursAndDays() {
        assertEquals(1_010L, SystemTaskInspector.parseCpuTimeToMs("0:01.01"))
        assertEquals(3_135_180L, SystemTaskInspector.parseCpuTimeToMs("52:15.18"))
        assertEquals(5_775_220L, SystemTaskInspector.parseCpuTimeToMs("01:36:15.22"))
        assertEquals(93_784_500L, SystemTaskInspector.parseCpuTimeToMs("1-02:03:04.50"))
    }

    @Test
    fun parseProcStatExtractsPidCommWithSpacesAndTicks() {
        val line = "1234 (My Helper Thread) R 1 1 0 0 -1 4194304 100 0 10 0 150 50 0 0 20 0 4 0 987654 123456 200"
        val parsed = SystemTaskInspector.parseProcStat(line)
        assertNotNull(parsed)
        assertEquals(1234, parsed!!.pid)
        assertEquals("My Helper Thread", parsed.comm)
        assertEquals("R", parsed.state)
        assertEquals(200L, parsed.totalCpuTicks)
        assertEquals(987654L, parsed.starttimeTicks)
    }

    @Test
    fun extractForegroundPackagesAndParseSectionsWorkCleanly() {
        val raw = """
            ===ACTIVITIES===
              topResumedActivity=ActivityRecord{1234 u0 com.whatsapp/.HomeActivity t42}
              mCurrentFocus=Window{987 u0 com.spotify.music/com.spotify.music.MainActivity}
            ===PS===
            PID USER S RSS %MEM TIME ARGS
            400 u0_a100 S 102400 2.5 0:10.00 com.whatsapp
        """.trimIndent()

        val sections = SystemTaskInspector.parseSections(raw)
        val fgPkgs = SystemTaskInspector.extractForegroundPackages(sections["ACTIVITIES"] ?: "")
        assertTrue(fgPkgs.contains("com.whatsapp"))
        assertTrue(fgPkgs.contains("com.spotify.music"))
    }

    @Test
    fun parsePsLinesComputesNormalizedInstantaneousCpuDeltaAcrossCores() {
        SystemTaskInspector.processCpuHistory.clear()
        val psHeader = "PID USER S RSS %MEM TIME ARGS"
        val statSample1 = mapOf(
            777 to SystemTaskInspector.ProcStatInfo(
                pid = 777,
                comm = "com.demo.app",
                state = "S",
                utimeTicks = 100L,
                stimeTicks = 0L,
                starttimeTicks = 500L,
            )
        )
        // First sample establishes baseline -> cpuPercent null
        val first = SystemTaskInspector.parsePsLines(
            psText = "$psHeader\n777 u0_a55 S 51200 1.2 0:01.00 com.demo.app",
            procStatMap = statSample1,
            coresCount = 4,
            nowRealtime = 10_000L,
            clkTck = 100L,
        )
        assertEquals(1, first.size)
        assertNull(first[0].cpuPercent)
        assertEquals(50.0, first[0].rssMb!!, 0.01)

        // Second sample 1000ms later with +400ms total CPU ticks across 4 cores -> 10.0%
        val statSample2 = mapOf(
            777 to SystemTaskInspector.ProcStatInfo(
                pid = 777,
                comm = "com.demo.app",
                state = "R",
                utimeTicks = 130L,
                stimeTicks = 10L,
                starttimeTicks = 500L,
            )
        )
        val second = SystemTaskInspector.parsePsLines(
            psText = "$psHeader\n777 u0_a55 R 51200 1.2 0:01.40 com.demo.app",
            procStatMap = statSample2,
            coresCount = 4,
            nowRealtime = 11_000L,
            clkTck = 100L,
        )
        assertEquals(1, second.size)
        assertEquals(10.0, second[0].cpuPercent!!, 0.01)
    }

    @Test
    fun shizukuServiceOutputParserHandlesSuccessEmptyFailureAndTimeout() {
        val okWithBody = ShizukuBridge.parseServiceOutput("EXIT:0\nhello\nworld", "echo hi", 5000L)
        assertTrue(okWithBody.isSuccess)
        assertEquals("hello\nworld", okWithBody.getOrNull())

        val okEmpty = ShizukuBridge.parseServiceOutput("EXIT:0\n", "am force-stop com.example", 5000L)
        assertTrue(okEmpty.isSuccess)
        assertEquals("", okEmpty.getOrNull())

        val failedEmpty = ShizukuBridge.parseServiceOutput("EXIT:13\n", "kill -9 123", 5000L)
        assertTrue(failedEmpty.isFailure)

        val timedOut = ShizukuBridge.parseServiceOutput("${ShizukuShellUserService.PREFIX_TIMEOUT}\npartial", "dumpsys", 5000L)
        assertTrue(timedOut.isFailure)
    }
}
