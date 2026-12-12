package io.github.bortokox.xiaomiutilitytool.shell

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import io.github.bortokox.xiaomiutilitytool.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.lang.reflect.Method

enum class ShizukuState { NOT_RUNNING, OUTDATED, NO_PERMISSION, CONNECTING, READY, FAILED }

/**
 * Runs shell commands with Shizuku's privileges.
 *
 * Primary backend: Shizuku's remote process API (the server's newProcess). It needs no extra
 * process and is ready as soon as permission is granted. The client method is
 * private in API 13, so it is reached by reflection.
 *
 * Fallback backend: a Shizuku UserService ([ShellService]), with a timeout so the UI
 * never hangs on "Connecting".
 */
object ShizukuShell {
    private const val TAG = "XiaomiUtilityTool"
    private const val REQUEST_CODE = 4242
    private const val BIND_TIMEOUT_MS = 10_000L

    private val _state = MutableStateFlow(ShizukuState.NOT_RUNNING)
    val state: StateFlow<ShizukuState> = _state

    /** Human-readable reason when [state] is FAILED. */
    @Volatile var lastError: String? = null
        private set

    /** Which backend is in use, for display. */
    @Volatile var backendName: String = "-"
        private set

    private val main = Handler(Looper.getMainLooper())

    private val newProcessMethod: Method? by lazy {
        runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java, Array<String>::class.java, String::class.java,
            ).apply { isAccessible = true }
        }.onFailure { Log.w(TAG, "newProcess not available", it) }.getOrNull()
    }

    @Volatile private var useRemoteProcess = false
    @Volatile private var remote: IBinder? = null
    private var bindRequested = false
    private var initialized = false

    private val serviceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("shell")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val bindTimeout = Runnable {
        if (_state.value == ShizukuState.CONNECTING && remote == null) {
            lastError = "Shizuku did not start the helper service within ${BIND_TIMEOUT_MS / 1000}s."
            _state.value = ShizukuState.FAILED
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            main.removeCallbacks(bindTimeout)
            if (binder != null && binder.pingBinder()) {
                remote = binder
                backendName = "user service"
                _state.value = ShizukuState.READY
            } else {
                lastError = "Helper service returned an invalid binder."
                _state.value = ShizukuState.FAILED
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            bindRequested = false
            refresh()
        }
    }

    fun init() {
        if (initialized) return
        initialized = true
        Shizuku.addBinderReceivedListenerSticky { main.post { refresh() } }
        Shizuku.addBinderDeadListener {
            main.post {
                remote = null
                bindRequested = false
                useRemoteProcess = false
                _state.value = ShizukuState.NOT_RUNNING
            }
        }
        Shizuku.addRequestPermissionResultListener { code, _ ->
            if (code == REQUEST_CODE) main.post { refresh() }
        }
    }

    fun refresh() {
        try {
            _state.value = computeState()
        } catch (t: Throwable) {
            Log.e(TAG, "refresh failed", t)
            lastError = t.toString()
            _state.value = ShizukuState.FAILED
        }
    }

    private fun computeState(): ShizukuState {
        if (!Shizuku.pingBinder()) return ShizukuState.NOT_RUNNING
        if (Shizuku.isPreV11() || Shizuku.getVersion() < 11) return ShizukuState.OUTDATED
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return ShizukuState.NO_PERMISSION
        if (useRemoteProcess || remote?.pingBinder() == true) return ShizukuState.READY

        // 1) Preferred: remote process. Make sure it actually works before using it.
        if (newProcessMethod != null) {
            val probe = runRemoteProcess("echo ok")
            if (probe.ok && probe.output.trim() == "ok") {
                useRemoteProcess = true
                backendName = "remote process"
                return ShizukuState.READY
            }
            Log.w(TAG, "remote process probe failed: ${probe.output}")
            lastError = "Remote process failed: ${probe.output}"
        }

        // 2) Fallback: user service with timeout.
        if (!bindRequested) {
            bindRequested = true
            Shizuku.bindUserService(serviceArgs, connection)
            main.postDelayed(bindTimeout, BIND_TIMEOUT_MS)
        }
        return if (_state.value == ShizukuState.FAILED) ShizukuState.FAILED else ShizukuState.CONNECTING
    }

    /** Forget the failed attempt and try both backends again. */
    fun retry() {
        main.removeCallbacks(bindTimeout)
        if (bindRequested) runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
        bindRequested = false
        remote = null
        useRemoteProcess = false
        lastError = null
        _state.value = ShizukuState.NOT_RUNNING
        refresh()
    }

    fun requestPermission() {
        if (Shizuku.pingBinder() && !Shizuku.shouldShowRequestPermissionRationale()) {
            Shizuku.requestPermission(REQUEST_CODE)
        }
    }

    /** True when the user permanently denied the permission ("Deny and don't ask again"). */
    fun permanentlyDenied(): Boolean =
        Shizuku.pingBinder() && Shizuku.shouldShowRequestPermissionRationale()

    /** "adb" or "root", for display. */
    fun backend(): String = runCatching {
        if (Shizuku.getUid() == 0) "root" else "adb"
    }.getOrDefault("?")

    private fun runRemoteProcess(command: String): ShellProtocol.Result = try {
        val m = newProcessMethod ?: error("newProcess unavailable")
        // Group the whole script so stderr of every command is merged (not just the last one);
        // one reader is then enough and the pipe can't deadlock.
        val p = m.invoke(null, arrayOf("sh", "-c", "{ $command\n} 2>&1"), null, null) as Process
        val out = p.inputStream.bufferedReader().use { it.readText() }
        val code = p.waitFor()
        runCatching { p.destroy() }
        ShellProtocol.Result(code, out.trim())
    } catch (t: Throwable) {
        val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
        ShellProtocol.Result(-1, cause.toString())
    }

    suspend fun exec(command: String): ShellProtocol.Result = withContext(Dispatchers.IO) {
        if (useRemoteProcess) return@withContext runRemoteProcess(command)
        val binder = remote ?: return@withContext ShellProtocol.Result(-1, "Shizuku not connected")
        try {
            ShellProtocol.exec(binder, command)
        } catch (t: Throwable) {
            ShellProtocol.Result(-1, t.toString())
        }
    }
}
