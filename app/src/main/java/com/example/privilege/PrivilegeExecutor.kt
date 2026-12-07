package com.example.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import com.example.BuildConfig
import com.example.model.ActivePrivilege
import com.example.model.PrivilegeSource
import com.example.model.PrivilegeStatus
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

data class ShellCommandResult(
  val exitCode: Int,
  val stdout: String,
  val stderr: String,
  val privilegeUsed: ActivePrivilege,
)

class PrivilegeExecutor(private val context: Context) {

  private val _privilegeStatus = MutableStateFlow(PrivilegeStatus())
  val privilegeStatus: StateFlow<PrivilegeStatus> = _privilegeStatus.asStateFlow()

  private var boundBinder: IBinder? = null
  private val bindMutex = Mutex()
  private var cachedRootAvailable: Boolean? = null
  private var cachedRootDetail: String = "No verificado"

  private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refreshStatus(false) }
  private val binderDeadListener = Shizuku.OnBinderDeadListener {
    boundBinder = null
    refreshStatus(false)
  }
  private val permissionResultListener =
    Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
      if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
        refreshStatus(false)
      }
    }

  init {
    try {
      Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
      Shizuku.addBinderDeadListener(binderDeadListener)
      Shizuku.addRequestPermissionResultListener(permissionResultListener)
    } catch (_: Throwable) {
      // Shizuku provider may not be active in unit test environments
    }
  }

  fun release() {
    try {
      Shizuku.removeBinderReceivedListener(binderReceivedListener)
      Shizuku.removeBinderDeadListener(binderDeadListener)
      Shizuku.removeRequestPermissionResultListener(permissionResultListener)
    } catch (_: Throwable) {
    }
  }

  fun refreshStatus(probeRoot: Boolean = true): PrivilegeStatus {
    val shizukuInstalled = isPackageInstalled("moe.shizuku.privileged.api")
    val shizukuRunning =
      try {
        Shizuku.pingBinder()
      } catch (_: Throwable) {
        false
      }
    val shizukuGranted =
      if (shizukuRunning) {
        try {
          Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
          false
        }
      } else {
        false
      }
    val shizukuUid =
      if (shizukuRunning && shizukuGranted) {
        try {
          Shizuku.getUid()
        } catch (_: Throwable) {
          null
        }
      } else {
        null
      }

    if (probeRoot || cachedRootAvailable == null) {
      val (isRoot, detail) = detectRootSync()
      cachedRootAvailable = isRoot
      cachedRootDetail = detail
    }

    val updated =
      PrivilegeStatus(
        shizukuInstalled = shizukuInstalled,
        shizukuRunning = shizukuRunning,
        shizukuPermissionGranted = shizukuGranted,
        shizukuUid = shizukuUid,
        rootAvailable = cachedRootAvailable ?: false,
        rootDetail = cachedRootDetail,
      )
    _privilegeStatus.value = updated
    return updated
  }

  fun requestShizukuPermission(): Boolean {
    return try {
      if (!Shizuku.pingBinder()) return false
      if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
        refreshStatus(false)
        return true
      }
      Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
      true
    } catch (_: Throwable) {
      false
    }
  }

  fun openShizukuApp(): Boolean {
    return try {
      val launchIntent =
        context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
          ?: return false
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(launchIntent)
      true
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun checkRootExplicitly(): PrivilegeStatus =
    withContext(Dispatchers.IO) {
      val (hasRoot, detail) = probeSuCommand()
      cachedRootAvailable = hasRoot
      cachedRootDetail = detail
      refreshStatus(probeRoot = false)
    }

  suspend fun resolveActivePrivilege(preferred: PrivilegeSource): ActivePrivilege =
    withContext(Dispatchers.IO) {
      val status = refreshStatus(probeRoot = preferred != PrivilegeSource.SHIZUKU)
      when (preferred) {
        PrivilegeSource.SHIZUKU -> {
          if (status.shizukuRunning && status.shizukuPermissionGranted) {
            if (status.shizukuUid == 0) ActivePrivilege.SHIZUKU_ROOT else ActivePrivilege.SHIZUKU_ADB
          } else {
            ActivePrivilege.STANDARD_UNPRIVILEGED
          }
        }
        PrivilegeSource.ROOT -> {
          val (hasRoot, detail) = probeSuCommand()
          cachedRootAvailable = hasRoot
          cachedRootDetail = detail
          refreshStatus(probeRoot = false)
          if (hasRoot) ActivePrivilege.ROOT_SU else ActivePrivilege.STANDARD_UNPRIVILEGED
        }
        PrivilegeSource.AUTO -> {
          if (status.shizukuRunning && status.shizukuPermissionGranted) {
            if (status.shizukuUid == 0) ActivePrivilege.SHIZUKU_ROOT else ActivePrivilege.SHIZUKU_ADB
          } else {
            val (hasRoot, detail) = probeSuCommand()
            cachedRootAvailable = hasRoot
            cachedRootDetail = detail
            refreshStatus(probeRoot = false)
            if (hasRoot) ActivePrivilege.ROOT_SU else ActivePrivilege.STANDARD_UNPRIVILEGED
          }
        }
      }
    }

  suspend fun runShell(command: String, privilege: ActivePrivilege): ShellCommandResult =
    withContext(Dispatchers.IO) {
      when (privilege) {
        ActivePrivilege.SHIZUKU_ROOT,
        ActivePrivilege.SHIZUKU_ADB -> {
          val binder = getOrBindShizukuService()
          if (binder != null && binder.pingBinder()) {
            execViaShizukuBinder(binder, command, privilege)
          } else {
            execLocalShell(command, ActivePrivilege.STANDARD_UNPRIVILEGED)
          }
        }
        ActivePrivilege.ROOT_SU -> execSuShell(command)
        ActivePrivilege.STANDARD_UNPRIVILEGED ->
          execLocalShell(command, ActivePrivilege.STANDARD_UNPRIVILEGED)
      }
    }

  private suspend fun getOrBindShizukuService(): IBinder? =
    bindMutex.withLock {
      val current = boundBinder
      if (current != null && current.pingBinder()) return current

      if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
        return null
      }

      val args =
        Shizuku.UserServiceArgs(
          ComponentName(BuildConfig.APPLICATION_ID, ShizukuShellUserService::class.java.name)
        )
          .daemon(false)
          .processNameSuffix("metro_shell")
          .debuggable(BuildConfig.DEBUG)
          .version(BuildConfig.VERSION_CODE)

      val binder =
        withTimeoutOrNull(4_000L) {
          suspendCancellableCoroutine<IBinder?> { cont ->
            val connection =
              object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                  boundBinder = service
                  if (cont.isActive) cont.resume(service)
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                  boundBinder = null
                }
              }
            try {
              Shizuku.bindUserService(args, connection)
            } catch (_: Throwable) {
              if (cont.isActive) cont.resume(null)
            }
          }
        }
      binder
    }

  private fun execViaShizukuBinder(
    binder: IBinder,
    command: String,
    privilege: ActivePrivilege,
  ): ShellCommandResult {
    val data = Parcel.obtain()
    val reply = Parcel.obtain()
    return try {
      data.writeInterfaceToken(ShizukuShellUserService.DESCRIPTOR)
      data.writeString(command)
      val ok = binder.transact(ShizukuShellUserService.TRANSACTION_EXEC, data, reply, 0)
      if (!ok) {
        ShellCommandResult(-1, "", "Transacción Shizuku fallida", privilege)
      } else {
        reply.readException()
        val exit = reply.readInt()
        val stdout = reply.readString().orEmpty()
        val stderr = reply.readString().orEmpty()
        ShellCommandResult(exit, stdout, stderr, privilege)
      }
    } catch (e: Exception) {
      boundBinder = null
      ShellCommandResult(-1, "", e.message ?: "Error IPC Shizuku", privilege)
    } finally {
      data.recycle()
      reply.recycle()
    }
  }

  private fun execSuShell(command: String): ShellCommandResult {
    return try {
      val process = ProcessBuilder("su", "-c", command).start()
      readProcessOutput(process, ActivePrivilege.ROOT_SU)
    } catch (e: Exception) {
      ShellCommandResult(-1, "", e.message ?: "Error ejecutando su", ActivePrivilege.ROOT_SU)
    }
  }

  private fun execLocalShell(command: String, privilege: ActivePrivilege): ShellCommandResult {
    return try {
      val process = ProcessBuilder("sh", "-c", command).start()
      readProcessOutput(process, privilege)
    } catch (e: Exception) {
      ShellCommandResult(-1, "", e.message ?: "Error ejecutando sh", privilege)
    }
  }

  private fun readProcessOutput(process: Process, privilege: ActivePrivilege): ShellCommandResult {
    val stdout = StringBuilder()
    val stderr = StringBuilder()
    val outThread = Thread {
      BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
        reader.forEachLine { stdout.appendLine(it) }
      }
    }
    val errThread = Thread {
      BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
        reader.forEachLine { stderr.appendLine(it) }
      }
    }
    outThread.start()
    errThread.start()
    val done = process.waitFor(7, TimeUnit.SECONDS)
    if (!done) {
      process.destroyForcibly()
      outThread.join(400)
      errThread.join(400)
      return ShellCommandResult(-1, stdout.toString().trim(), "Timeout de comando", privilege)
    }
    outThread.join(400)
    errThread.join(400)
    return ShellCommandResult(
      exitCode = process.exitValue(),
      stdout = stdout.toString().trim(),
      stderr = stderr.toString().trim(),
      privilegeUsed = privilege,
    )
  }

  private fun detectRootSync(): Pair<Boolean, String> {
    val suPaths =
      listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
      )
    val foundPath = suPaths.firstOrNull { File(it).exists() }
    return if (foundPath != null) {
      probeSuCommand()
    } else {
      false to "Binario su no detectado"
    }
  }

  private fun probeSuCommand(): Pair<Boolean, String> {
    return try {
      val process = ProcessBuilder("su", "-c", "id").start()
      val result = readProcessOutput(process, ActivePrivilege.ROOT_SU)
      if (result.exitCode == 0 && result.stdout.contains("uid=0")) {
        true to "Root activo (${result.stdout.lines().firstOrNull().orEmpty()})"
      } else {
        false to (result.stderr.ifBlank { "Permiso su denegado o no disponible" })
      }
    } catch (_: Exception) {
      false to "Binario su no disponible"
    }
  }

  private fun isPackageInstalled(packageName: String): Boolean {
    return try {
      context.packageManager.getPackageInfo(packageName, 0)
      true
    } catch (_: Throwable) {
      false
    }
  }

  companion object {
    private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
  }
}
