package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MetroRouterScreen
import com.example.ui.RouterScanViewModel
import com.example.ui.theme.MetroRouterTheme

class MainActivity : ComponentActivity() {

  private val viewModel: RouterScanViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val privilegeStatus by viewModel.privilegeStatus.collectAsStateWithLifecycle()
      val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()

      MetroRouterTheme(
        darkHighContrast = userPrefs.darkHighContrast,
        accent = userPrefs.accent,
      ) {
        MetroRouterScreen(
          uiState = uiState,
          privilegeStatus = privilegeStatus,
          userPrefs = userPrefs,
          onSelectTab = viewModel::selectTab,
          onStartScan = viewModel::startScan,
          onRequestShizuku = viewModel::requestShizukuPermission,
          onOpenShizuku = viewModel::openShizukuApp,
          onCheckRoot = viewModel::checkRootExplicitly,
          onSelectPrivilege = viewModel::setPreferredPrivilege,
          onToggleDark = viewModel::setDarkHighContrast,
          onSelectAccent = viewModel::setAccent,
          onOpenSettings = viewModel::setSettingsDialogVisible,
          onOpenGatewayUrl = { url ->
            runCatching {
              startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
          },
          onShareReport = {
            viewModel.buildExportableSummary()?.let { summary ->
              val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "Reporte MetroRouter")
                  putExtra(Intent.EXTRA_TEXT, summary)
                }
              startActivity(Intent.createChooser(shareIntent, "Exportar reporte MetroRouter"))
            }
          },
          onClearError = viewModel::clearError,
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshPrivileges()
  }
}
