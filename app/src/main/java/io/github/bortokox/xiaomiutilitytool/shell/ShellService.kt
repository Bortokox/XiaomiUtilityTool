package io.github.bortokox.xiaomiutilitytool.shell

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import kotlin.system.exitProcess

/**
 * Hand-written Binder protocol (equivalent to a tiny AIDL interface) shared by
 * the app and the Shizuku user service. Kept AIDL-free so no extra build tools are needed.
 */
object ShellProtocol {
    const val DESCRIPTOR = "io.github.bortokox.xiaomiutilitytool.IShellService"
    const val TRANSACTION_EXEC = IBinder.FIRST_CALL_TRANSACTION + 1

    /** Shizuku calls this transaction code to tear the service down. */
    const val TRANSACTION_DESTROY = 16777115

    data class Result(val exitCode: Int, val output: String) {
        val ok get() = exitCode == 0
    }

    /** Client side: runs [command] through `sh -c` inside the Shizuku process. */
    fun exec(remote: IBinder, command: String): Result {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeString(command)
            remote.transact(TRANSACTION_EXEC, data, reply, 0)
            reply.readException()
            return Result(reply.readInt(), reply.readString().orEmpty())
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}

/**
 * Runs inside the process Shizuku starts for us (uid 2000 "shell" when Shizuku
 * is started via ADB/wireless debugging, or root when started with root).
 * Shizuku instantiates it by reflection through its no-arg constructor.
 */
class ShellService : Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            ShellProtocol.TRANSACTION_EXEC -> {
                data.enforceInterface(ShellProtocol.DESCRIPTOR)
                val cmd = data.readString().orEmpty()
                val result = run(cmd)
                reply?.writeNoException()
                reply?.writeInt(result.exitCode)
                reply?.writeString(result.output)
                return true
            }
            ShellProtocol.TRANSACTION_DESTROY -> {
                reply?.writeNoException()
                exitProcess(0)
            }
            INTERFACE_TRANSACTION -> {
                reply?.writeString(ShellProtocol.DESCRIPTOR)
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun run(cmd: String): ShellProtocol.Result = try {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        ShellProtocol.Result(p.waitFor(), out.trim())
    } catch (t: Throwable) {
        ShellProtocol.Result(-1, t.toString())
    }
}
