package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MetroAccent
import com.example.data.MetroPreferencesRepository
import com.example.data.MetroUserPrefs
import com.example.model.IssueCategory
import com.example.model.PrivilegeSource
import com.example.model.PrivilegeStatus
import com.example.model.RouterScanReport
import com.example.privilege.PrivilegeExecutor
import com.example.scanner.RouterScannerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MetroTab(val label: String) {
  OVERVIEW("RESUMEN"),
  MODIFIABLE("MODIFICABLES"),
  PERMANENT("PERMANENTES"),
  CONSOLE("CONSOLA"),
}

data class RouterScanUiState(
  val selectedTab: MetroTab = MetroTab.OVERVIEW,
  val isScanning: Boolean = false,
  val scanProgressLabel: String = "",
  val report: RouterScanReport? = null,
  val errorMessage: String? = null,
  val isCheckingRoot: Boolean = false,
  val showSettingsDialog: Boolean = false,
)

class RouterScanViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = MetroPreferencesRepository(application)
  private val privilegeExecutor = PrivilegeExecutor(application)
  private val scannerEngine = RouterScannerEngine(application, privilegeExecutor)

  val userPrefs: StateFlow<MetroUserPrefs> =
    prefsRepo.preferences.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = MetroUserPrefs(),
    )

  val privilegeStatus: StateFlow<PrivilegeStatus> = privilegeExecutor.privilegeStatus

  private val _uiState = MutableStateFlow(RouterScanUiState())
  val uiState: StateFlow<RouterScanUiState> = _uiState.asStateFlow()

  init {
    refreshPrivileges()
  }

  override fun onCleared() {
    super.onCleared()
    privilegeExecutor.release()
  }

  fun refreshPrivileges() {
    privilegeExecutor.refreshStatus(probeRoot = true)
  }

  fun selectTab(tab: MetroTab) {
    _uiState.update { it.copy(selectedTab = tab) }
  }

  fun setSettingsDialogVisible(visible: Boolean) {
    _uiState.update { it.copy(showSettingsDialog = visible) }
  }

  fun setDarkHighContrast(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setDarkHighContrast(enabled) }
  }

  fun setPreferredPrivilege(source: PrivilegeSource) {
    viewModelScope.launch { prefsRepo.setPreferredPrivilege(source) }
  }

  fun setAccent(accent: MetroAccent) {
    viewModelScope.launch { prefsRepo.setAccent(accent) }
  }

  fun requestShizukuPermission() {
    val requested = privilegeExecutor.requestShizukuPermission()
    if (!requested) {
      _uiState.update {
        it.copy(
          errorMessage = "Shizuku no está en ejecución. Inicia el servicio Shizuku e inténtalo de nuevo."
        )
      }
    }
  }

  fun openShizukuApp() {
    if (!privilegeExecutor.openShizukuApp()) {
      _uiState.update {
        it.copy(errorMessage = "La app Shizuku no está instalada en este dispositivo.")
      }
    }
  }

  fun checkRootExplicitly() {
    viewModelScope.launch {
      _uiState.update { it.copy(isCheckingRoot = true, errorMessage = null) }
      privilegeExecutor.checkRootExplicitly()
      _uiState.update { it.copy(isCheckingRoot = false) }
    }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  fun startScan() {
    if (_uiState.value.isScanning) return
    val preferred = userPrefs.value.preferredPrivilege
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isScanning = true,
          scanProgressLabel = "Iniciando diagnóstico…",
          errorMessage = null,
        )
      }
      try {
        val report =
          scannerEngine.scanRouter(preferredPrivilege = preferred) { phase ->
            _uiState.update { it.copy(scanProgressLabel = phase) }
          }
        _uiState.update {
          it.copy(
            isScanning = false,
            scanProgressLabel = "",
            report = report,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isScanning = false,
            scanProgressLabel = "",
            errorMessage = "Error durante el escaneo: ${e.message ?: "desconocido"}",
          )
        }
      }
    }
  }

  fun buildExportableSummary(): String? {
    val r = _uiState.value.report ?: return null
    val t = r.telemetry
    return buildString {
      appendLine("=== METROROUTER DIAGNOSTIC REPORT ===")
      appendLine("Privilegio: ${r.privilegeUsed.label}")
      appendLine("Índice de salud: ${r.healthScore}/100")
      appendLine("Gateway: ${t.gatewayIp.ifBlank { "N/D" }} | MAC: ${t.gatewayMac} (${t.routerVendor})")
      appendLine("Wi-Fi: ${t.ssid} | ${t.wifiStandard} | ${t.securityType} | Canal ${t.channel}")
      appendLine("DNS: ${t.dnsServers.joinToString().ifBlank { "N/D" }}")
      appendLine("NAT: CGNAT=${t.cgnatDetected} | DobleNAT=${t.doubleNatDetected} | IP Pública=${t.publicIp ?: "N/D"}")
      appendLine()
      appendLine("--- PROBLEMAS MODIFICABLES (${r.modifiableIssues.size}) ---")
      r.modifiableIssues.forEach { issue ->
        appendLine("[${issue.severity.label}] ${issue.title}")
        appendLine("  Evidencia: ${issue.technicalEvidence}")
        appendLine("  Solución: ${issue.remediationOrReason}")
      }
      appendLine()
      appendLine("--- PROBLEMAS PERMANENTES (${r.permanentIssues.size}) ---")
      r.permanentIssues.forEach { issue ->
        appendLine("[${issue.severity.label}] ${issue.title}")
        appendLine("  Evidencia: ${issue.technicalEvidence}")
        appendLine("  Motivo: ${issue.remediationOrReason}")
      }
      appendLine()
      appendLine("--- CONSOLA ---")
      r.consoleLogs.forEach { appendLine(it) }
    }
  }
}
