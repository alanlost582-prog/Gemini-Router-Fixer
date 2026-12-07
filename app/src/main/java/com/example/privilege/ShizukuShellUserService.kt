package com.example.privilege

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShizukuShellUserService : Binder() {

  override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
    return when (code) {
      TRANSACTION_EXEC -> {
        data.enforceInterface(DESCRIPTOR)
        val command = data.readString().orEmpty()
        val result = executeShell(command)
        reply?.apply {
          writeNoException()
          writeInt(result.exitCode)
          writeString(result.stdout)
          writeString(result.stderr)
        }
        true
      }
      TRANSACTION_DESTROY -> {
        data.enforceInterface(DESCRIPTOR)
        reply?.writeNoException()
        exitProcess(0)
      }
      else -> super.onTransact(code, data, reply, flags)
    }
  }

  private fun executeShell(command: String): ShellExecResult {
    return try {
      val process = ProcessBuilder("sh", "-c", command).start()
      val stdoutBuilder = StringBuilder()
      val stderrBuilder = StringBuilder()

      val outThread = Thread {
        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
          reader.forEachLine { stdoutBuilder.appendLine(it) }
        }
      }
      val errThread = Thread {
        BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
          reader.forEachLine { stderrBuilder.appendLine(it) }
        }
      }
      outThread.start()
      errThread.start()

      val finished = process.waitFor(8, TimeUnit.SECONDS)
      if (!finished) {
        process.destroyForcibly()
        outThread.join(500)
        errThread.join(500)
        ShellExecResult(-1, stdoutBuilder.toString().trim(), "Timeout ejecutando comando Shizuku")
      } else {
        outThread.join(500)
        errThread.join(500)
        ShellExecResult(
          exitCode = process.exitValue(),
          stdout = stdoutBuilder.toString().trim(),
          stderr = stderrBuilder.toString().trim(),
        )
      }
    } catch (e: Exception) {
      ShellExecResult(-1, "", e.message ?: "Error desconocido en ShizukuUserService")
    }
  }

  private data class ShellExecResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
  )

  companion object {
    const val DESCRIPTOR = "com.example.privilege.IShizukuShellService"
    const val TRANSACTION_EXEC = IBinder.FIRST_CALL_TRANSACTION
    const val TRANSACTION_DESTROY = IBinder.FIRST_CALL_TRANSACTION + 1
  }
}
