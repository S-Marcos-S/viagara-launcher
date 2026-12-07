// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import dev.viagaralauncher.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeoutException

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY,
}

/**
 * Dual-backend Shizuku controller providing UID 2000 ADB / UID 0 shell execution
 * via [ShizukuShellUserService] without requiring device root.
 */
object ShizukuBridge {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE_PERMISSION = 7401

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var shellService: IShizukuShellService? = null

    @Volatile
    private var pendingBindDeferred: CompletableDeferred<IShizukuShellService?>? = null

    private val bindMutex = Mutex()

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShizukuShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .tag("viagara_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = if (binder != null && binder.isBinderAlive) {
                IShizukuShellService.Stub.asInterface(binder)
            } else {
                null
            }
            shellService = svc
            pendingBindDeferred?.complete(svc)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            pendingBindDeferred?.complete(null)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        appContext?.let { refreshStatus(it) }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        appContext?.let { refreshStatus(it) }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE_PERMISSION) {
                appContext?.let { refreshStatus(it) }
            }
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    runCatching {
                        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                        Shizuku.addBinderDeadListener(binderDeadListener)
                        Shizuku.addRequestPermissionResultListener(permissionResultListener)
                    }
                    initialized = true
                }
            }
        }
        refreshStatus(context.applicationContext)
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean {
        if (!isBinderAlive()) return false
        return runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun isShizukuReady(): Boolean = isBinderAlive() && hasPermission()

    fun isShizukuAccessible(context: Context): Boolean = isBinderAlive() || isShizukuInstalled(context)

    fun getCurrentStatus(context: Context): ShizukuStatus {
        return when {
            isBinderAlive() && hasPermission() -> ShizukuStatus.READY
            isBinderAlive() -> ShizukuStatus.PERMISSION_REQUIRED
            isShizukuInstalled(context) -> ShizukuStatus.NOT_RUNNING
            else -> ShizukuStatus.NOT_INSTALLED
        }
    }

    fun refreshStatus(context: Context): ShizukuStatus {
        appContext = context.applicationContext
        val current = getCurrentStatus(context)
        _status.value = current
        return current
    }

    fun requestPermission(): Boolean {
        if (!isBinderAlive()) return false
        return runCatching {
            if (Shizuku.isPreV11()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                appContext?.let { refreshStatus(it) }
                return true
            }
            Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
            true
        }.getOrDefault(false)
    }

    fun openShizukuApp(context: Context): Boolean {
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private suspend fun getOrBindService(): IShizukuShellService? = bindMutex.withLock {
        val current = shellService
        if (current != null && current.asBinder().isBinderAlive) {
            return@withLock current
        }
        shellService = null
        if (!isShizukuReady()) return@withLock null

        val deferred = CompletableDeferred<IShizukuShellService?>()
        pendingBindDeferred = deferred

        val boundInitiated = runCatching {
            Shizuku.bindUserService(serviceArgs, serviceConnection)
            true
        }.getOrDefault(false)

        if (!boundInitiated) {
            pendingBindDeferred = null
            return@withLock null
        }

        val resolved = withTimeoutOrNull(4500L) {
            deferred.await()
        }
        pendingBindDeferred = null
        resolved
    }

    suspend fun runCommand(command: String, timeoutMs: Long = 5000L): Result<String> = withContext(Dispatchers.IO) {
        if (!isShizukuReady()) {
            return@withContext Result.failure(IllegalStateException("Shizuku is not ready or authorized"))
        }
        runCatching {
            val service = getOrBindService()
                ?: throw IllegalStateException("Failed to bind Shizuku shell UserService")

            val raw = try {
                service.runCommand(command, timeoutMs)
            } catch (_: DeadObjectException) {
                shellService = null
                val rebound = getOrBindService()
                    ?: throw IllegalStateException("Shizuku shell UserService rebind failed")
                rebound.runCommand(command, timeoutMs)
            }

            parseServiceOutput(raw, command, timeoutMs).getOrThrow()
        }
    }

    internal fun parseServiceOutput(raw: String?, command: String, timeoutMs: Long): Result<String> {
        if (raw == null) {
            return Result.failure(IllegalStateException("Null response from Shizuku service"))
        }
        val firstNewline = raw.indexOf('\n')
        val header = if (firstNewline >= 0) raw.substring(0, firstNewline).trim() else raw.trim()
        val body = if (firstNewline >= 0) raw.substring(firstNewline + 1) else ""

        if (header == ShizukuShellUserService.PREFIX_TIMEOUT) {
            return Result.failure(TimeoutException("Shizuku command timed out after ${timeoutMs}ms: $command"))
        }

        val exitCode = if (header.startsWith("EXIT:")) {
            header.removePrefix("EXIT:").toIntOrNull() ?: -1
        } else {
            return Result.success(raw)
        }

        return if (exitCode == 0 || body.isNotBlank()) {
            Result.success(body)
        } else {
            Result.failure(IllegalStateException("Shizuku command failed with exit code $exitCode"))
        }
    }
}
