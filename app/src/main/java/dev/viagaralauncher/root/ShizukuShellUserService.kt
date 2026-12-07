// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root

import android.content.Context
import android.os.Process
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Isolated service executed inside Shizuku's privileged daemon process (ADB UID 2000 or UID 0).
 * Keeps zero direct reflection or hidden-API hacks and works reliably across R8 minification.
 */
class ShizukuShellUserService : IShizukuShellService.Stub {

    @Suppress("unused")
    constructor(context: Context) : super()

    constructor() : super()

    override fun runCommand(command: String, timeoutMs: Long): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            runCatching { process.outputStream.close() }

            val outputBuilder = StringBuilder()
            val readerThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(4096)
                        var n: Int
                        while (reader.read(buffer).also { n = it } != -1) {
                            outputBuilder.append(buffer, 0, n)
                        }
                    }
                }
            }.apply { start() }

            val effectiveTimeout = timeoutMs.coerceIn(500L, 60_000L)
            val finished = process.waitFor(effectiveTimeout, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(500L)
                return "$PREFIX_TIMEOUT\n${outputBuilder}"
            }

            readerThread.join(1000L)
            val exitCode = process.exitValue()
            "EXIT:$exitCode\n${outputBuilder}"
        } catch (t: Throwable) {
            "EXIT:-1\n${t.message ?: t.javaClass.simpleName}"
        }
    }

    override fun destroy() {
        Process.killProcess(Process.myPid())
        exitProcess(0)
    }

    companion object {
        const val PREFIX_TIMEOUT = "TIMEOUT"
    }
}
