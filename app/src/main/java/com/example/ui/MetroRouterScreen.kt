package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.MetroAccent
import com.example.data.MetroUserPrefs
import com.example.model.PrivilegeSource
import com.example.model.PrivilegeStatus
import com.example.model.RouterIssue
import com.example.model.RouterScanReport
import com.example.model.RouterTelemetry
import com.example.ui.components.MetroActionButton
import com.example.ui.components.MetroIssueCard
import com.example.ui.components.MetroPivotBar
import com.example.ui.components.MetroScanProgressBanner
import com.example.ui.components.MetroSettingsDialog
import com.example.ui.components.MetroTile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMetroColors
import kotlinx.coroutines.launch

@Composable
fun MetroRouterScreen(
  uiState: RouterScanUiState,
  privilegeStatus: PrivilegeStatus,
  userPrefs: MetroUserPrefs,
  onSelectTab: (MetroTab) -> Unit,
  onStartScan: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onCheckRoot: () -> Unit,
  onSelectPrivilege: (PrivilegeSource) -> Unit,
  onToggleDark: (Boolean) -> Unit,
  onSelectAccent: (MetroAccent) -> Unit,
  onOpenSettings: (Boolean) -> Unit,
  onOpenGatewayUrl: (String) -> Unit,
  onShareReport: () -> Unit,
  onClearError: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val metro = LocalMetroColors.current

  var hasLocationPerm by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val locationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasLocationPerm = granted
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Permiso Wi-Fi concedido. Ejecuta un escaneo."
          else "Permiso denegado. Usa Shizuku o Root para leer SSID/BSSID."
        )
      }
    }

  BackHandler(enabled = uiState.showSettingsDialog || uiState.selectedTab != MetroTab.OVERVIEW) {
    if (uiState.showSettingsDialog) {
      onOpenSettings(false)
    } else {
      onSelectTab(MetroTab.OVERVIEW)
    }
  }

  if (uiState.showSettingsDialog) {
    MetroSettingsDialog(
      prefs = userPrefs,
      onToggleDark = onToggleDark,
      onSelectPrivilege = onSelectPrivilege,
      onSelectAccent = onSelectAccent,
      onDismiss = { onOpenSettings(false) },
    )
  }

  val copyText: (String) -> Unit = { text ->
    clipboard.setText(AnnotatedString(text))
    scope.launch { snackbarHostState.showSnackbar("Copiado al portapapeles") }
  }

  val modifiableCount = uiState.report?.modifiableIssues?.size ?: 0
  val permanentCount = uiState.report?.permanentIssues?.size ?: 0

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val isWide = maxWidth >= 840.dp

      Column(modifier = Modifier.fillMaxSize()) {
        // Windows 10 Metro Header Bar
        MetroTopBar(
          report = uiState.report,
          onShareReport = onShareReport,
          onOpenSettings = { onOpenSettings(true) },
        )

        if (uiState.isScanning) {
          MetroScanProgressBanner(
            phaseLabel = uiState.scanProgressLabel,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }

        uiState.errorMessage?.let { err ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .background(metro.permanentBg)
                .border(1.dp, metro.strongBorder)
                .clickable { onClearError() }
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = err,
              style = MaterialTheme.typography.bodyMedium,
              color = metro.permanentOnBg,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "OK",
              style = MaterialTheme.typography.labelLarge,
              color = metro.permanentOnBg,
            )
          }
        }

        if (isWide) {
          // Adaptive Tablet / Foldable Layout: Metro NavigationRail + Content Pane
          Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
              modifier = Modifier.border(1.dp, metro.tileBorder),
            ) {
              MetroTab.entries.forEach { tab ->
                val badgeText =
                  when (tab) {
                    MetroTab.MODIFIABLE -> " ($modifiableCount)"
                    MetroTab.PERMANENT -> " ($permanentCount)"
                    else -> ""
                  }
                NavigationRailItem(
                  selected = uiState.selectedTab == tab,
                  onClick = { onSelectTab(tab) },
                  icon = {
                    Icon(
                      imageVector =
                        when (tab) {
                          MetroTab.OVERVIEW -> Icons.Filled.Router
                          MetroTab.MODIFIABLE -> Icons.Filled.Build
                          MetroTab.PERMANENT -> Icons.Filled.Lock
                          MetroTab.CONSOLE -> Icons.Filled.Terminal
                        },
                      contentDescription = tab.label,
                    )
                  },
                  label = {
                    Text(
                      text = "${tab.label}$badgeText",
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors =
                    NavigationRailItemDefaults.colors(
                      indicatorColor = MaterialTheme.colorScheme.primary,
                      selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                      selectedTextColor = MaterialTheme.colorScheme.onBackground,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
              }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
              MetroTabContent(
                uiState = uiState,
                privilegeStatus = privilegeStatus,
                userPrefs = userPrefs,
                hasLocationPerm = hasLocationPerm,
                onSelectTab = onSelectTab,
                onStartScan = onStartScan,
                onRequestShizuku = onRequestShizuku,
                onOpenShizuku = onOpenShizuku,
                onCheckRoot = onCheckRoot,
                onSelectPrivilege = onSelectPrivilege,
                onRequestLocationPerm = {
                  locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                },
                onOpenGatewayUrl = onOpenGatewayUrl,
                onCopyText = copyText,
              )
            }
          }
        } else {
          // Standard Phone Metro Pivot Layout
          MetroPivotBar(
            selectedTab = uiState.selectedTab,
            modifiableCount = modifiableCount,
            permanentCount = permanentCount,
            onSelectTab = onSelectTab,
          )

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            MetroTabContent(
              uiState = uiState,
              privilegeStatus = privilegeStatus,
              userPrefs = userPrefs,
              hasLocationPerm = hasLocationPerm,
              onSelectTab = onSelectTab,
              onStartScan = onStartScan,
              onRequestShizuku = onRequestShizuku,
              onOpenShizuku = onOpenShizuku,
              onCheckRoot = onCheckRoot,
              onSelectPrivilege = onSelectPrivilege,
              onRequestLocationPerm = {
                locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
              },
              onOpenGatewayUrl = onOpenGatewayUrl,
              onCopyText = copyText,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MetroTopBar(
  report: RouterScanReport?,
  onShareReport: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val metro = LocalMetroColors.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "METROROUTER",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = stringResource(R.string.no_account_badge),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (report != null) {
        IconButton(
          onClick = onShareReport,
          modifier =
            Modifier
              .size(48.dp)
              .testTag("export_button")
              .border(1.dp, metro.tileBorder)
              .background(MaterialTheme.colorScheme.surface),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.action_export_report),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      IconButton(
        onClick = onOpenSettings,
        modifier =
          Modifier
            .size(48.dp)
            .testTag("settings_button")
            .border(1.dp, metro.tileBorder)
            .background(MaterialTheme.colorScheme.surface),
      ) {
        Icon(
          imageVector = Icons.Filled.Tune,
          contentDescription = stringResource(R.string.action_settings),
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun MetroTabContent(
  uiState: RouterScanUiState,
  privilegeStatus: PrivilegeStatus,
  userPrefs: MetroUserPrefs,
  hasLocationPerm: Boolean,
  onSelectTab: (MetroTab) -> Unit,
  onStartScan: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onCheckRoot: () -> Unit,
  onSelectPrivilege: (PrivilegeSource) -> Unit,
  onRequestLocationPerm: () -> Unit,
  onOpenGatewayUrl: (String) -> Unit,
  onCopyText: (String) -> Unit,
) {
  when (uiState.selectedTab) {
    MetroTab.OVERVIEW ->
      OverviewTab(
        uiState = uiState,
        privilegeStatus = privilegeStatus,
        userPrefs = userPrefs,
        hasLocationPerm = hasLocationPerm,
        onSelectTab = onSelectTab,
        onStartScan = onStartScan,
        onRequestShizuku = onRequestShizuku,
        onOpenShizuku = onOpenShizuku,
        onCheckRoot = onCheckRoot,
        onSelectPrivilege = onSelectPrivilege,
        onRequestLocationPerm = onRequestLocationPerm,
        onOpenGatewayUrl = onOpenGatewayUrl,
      )
    MetroTab.MODIFIABLE ->
      IssuesListTab(
        categoryLabel = "PROBLEMAS MODIFICABLES (SE PUEDEN CAMBIAR)",
        categorySub =
          "Configuraciones del router o red local que puedes ajustar ahora mismo sin cambiar de equipo ni proveedor.",
        issues = uiState.report?.modifiableIssues.orEmpty(),
        emptyText = stringResource(R.string.empty_issues_modifiable),
        isModifiable = true,
        hasReport = uiState.report != null,
        onCopyText = onCopyText,
      )
    MetroTab.PERMANENT ->
      IssuesListTab(
        categoryLabel = "PROBLEMAS PERMANENTES (HARDWARE / ISP / OEM)",
        categorySub =
          "Limitaciones físicas del chipset, firmware bloqueado por operador o infraestructura externa del ISP (CGNAT, doble NAT superior, EoL).",
        issues = uiState.report?.permanentIssues.orEmpty(),
        emptyText = stringResource(R.string.empty_issues_permanent),
        isModifiable = false,
        hasReport = uiState.report != null,
        onCopyText = onCopyText,
      )
    MetroTab.CONSOLE ->
      ConsoleTab(
        report = uiState.report,
        onCopyText = onCopyText,
      )
  }
}

@Composable
private fun OverviewTab(
  uiState: RouterScanUiState,
  privilegeStatus: PrivilegeStatus,
  userPrefs: MetroUserPrefs,
  hasLocationPerm: Boolean,
  onSelectTab: (MetroTab) -> Unit,
  onStartScan: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onCheckRoot: () -> Unit,
  onSelectPrivilege: (PrivilegeSource) -> Unit,
  onRequestLocationPerm: () -> Unit,
  onOpenGatewayUrl: (String) -> Unit,
) {
  val metro = LocalMetroColors.current
  val report = uiState.report

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 1. Privilege Control Live Tile
    item {
      MetroTile(borderColor = metro.tileBorder) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "PRIVILEGIOS DE ESCANEO (SHIZUKU / ROOT)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Selector AUTO | SHIZUKU | ROOT
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PrivilegeSource.entries.forEach { src ->
            val selected = src == userPrefs.preferredPrivilege
            Surface(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("privilege_${src.name.lowercase()}")
                  .clickable { onSelectPrivilege(src) },
              shape = RectangleShape,
              color =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.background,
              border =
                BorderStroke(
                  if (selected) 2.dp else 1.dp,
                  if (selected) metro.strongBorder else metro.tileBorder,
                ),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
                Text(
                  text = src.name,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onBackground,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Shizuku + Root indicators
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val shizukuText =
            when {
              privilegeStatus.shizukuRunning && privilegeStatus.shizukuPermissionGranted ->
                "SHIZUKU: ACTIVO (UID ${privilegeStatus.shizukuUid ?: "?"})"
              privilegeStatus.shizukuRunning -> "SHIZUKU: REQUIERE PERMISO"
              privilegeStatus.shizukuInstalled -> "SHIZUKU: SERVICIO DETENIDO"
              else -> "SHIZUKU: NO INSTALADO"
            }
          val shizukuColor =
            if (privilegeStatus.shizukuRunning && privilegeStatus.shizukuPermissionGranted) {
              metro.healthyAccent
            } else {
              metro.modifiableAccent
            }

          Box(
            modifier =
              Modifier
                .weight(1f)
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, shizukuColor)
                .padding(8.dp)
          ) {
            Text(
              text = shizukuText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }

          val rootText =
            if (privilegeStatus.rootAvailable) "ROOT: ACTIVO (SU)" else "ROOT: NO DETECTADO"
          val rootColor = if (privilegeStatus.rootAvailable) metro.healthyAccent else metro.tileBorder
          Box(
            modifier =
              Modifier
                .weight(1f)
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, rootColor)
                .padding(8.dp)
          ) {
            Text(
              text = rootText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }
        }

        // Action row for authorizing Shizuku / testing Root / optional Wi-Fi perm
        val needsShizukuAction =
          !privilegeStatus.shizukuRunning || !privilegeStatus.shizukuPermissionGranted
        if (needsShizukuAction || !privilegeStatus.rootAvailable || !hasLocationPerm) {
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (privilegeStatus.shizukuRunning && !privilegeStatus.shizukuPermissionGranted) {
              MetroActionButton(
                text = stringResource(R.string.action_authorize_shizuku),
                onClick = onRequestShizuku,
                modifier = Modifier.weight(1f).testTag("authorize_shizuku_button"),
              )
            } else if (privilegeStatus.shizukuInstalled && !privilegeStatus.shizukuRunning) {
              MetroActionButton(
                text = stringResource(R.string.action_open_shizuku),
                onClick = onOpenShizuku,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
            }

            MetroActionButton(
              text = if (uiState.isCheckingRoot) "PROBANDO…" else stringResource(R.string.action_check_root),
              onClick = onCheckRoot,
              enabled = !uiState.isCheckingRoot,
              containerColor = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f).testTag("check_root_button"),
            )
          }

          if (
            !hasLocationPerm &&
              !privilegeStatus.rootAvailable &&
              !(privilegeStatus.shizukuRunning && privilegeStatus.shizukuPermissionGranted)
          ) {
            Spacer(modifier = Modifier.height(8.dp))
            MetroActionButton(
              text = "PERMITIR LECTURA WI-FI SIN ROOT/SHIZUKU",
              onClick = onRequestLocationPerm,
              icon = Icons.Filled.Wifi,
              containerColor = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }

    // 2. Hero Scan Tile
    item {
      MetroActionButton(
        text =
          when {
            uiState.isScanning -> stringResource(R.string.action_scanning)
            report != null -> stringResource(R.string.action_rescan)
            else -> stringResource(R.string.action_scan_router)
          },
        onClick = onStartScan,
        icon = if (report != null) Icons.Filled.Refresh else Icons.Filled.Radar,
        enabled = !uiState.isScanning,
        modifier = Modifier.fillMaxWidth().testTag("scan_router_button"),
      )
    }

    // 3. Results: Split 2-Category Metro Live Tiles OR Empty State
    if (report == null) {
      item {
        MetroTile(borderColor = metro.strongBorder, borderWidthDp = 1.5f) {
          Text(
            text = stringResource(R.string.empty_scan_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.empty_scan_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .background(metro.modifiableBg)
                  .padding(10.dp)
            ) {
              Text(
                text = "1. MODIFICABLES\nDNS, UPnP, WPS, puertos, cifrado y canal.",
                style = MaterialTheme.typography.labelSmall,
                color = metro.modifiableOnBg,
              )
            }
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .background(metro.permanentBg)
                  .padding(10.dp)
            ) {
              Text(
                text = "2. PERMANENTES\nCGNAT ISP, Doble NAT, firmware OEM y radio hardware.",
                style = MaterialTheme.typography.labelSmall,
                color = metro.permanentOnBg,
              )
            }
          }
        }
      }
    } else {
      // Split Modifiable vs Permanent Big Metro Live Tiles
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetroTile(
            modifier = Modifier.weight(1f).testTag("tile_modifiable_count"),
            backgroundColor = metro.modifiableBg,
            borderColor = metro.strongBorder,
            borderWidthDp = 1.5f,
            onClick = { onSelectTab(MetroTab.MODIFIABLE) },
          ) {
            Text(
              text = stringResource(R.string.label_modifiable_short),
              style = MaterialTheme.typography.labelLarge,
              color = metro.modifiableOnBg,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = report.modifiableIssues.size.toString(),
              style = MaterialTheme.typography.displaySmall,
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 40.sp,
              color = metro.modifiableOnBg,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = stringResource(R.string.label_modifiable_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = metro.modifiableOnBg,
              maxLines = 2,
            )
          }

          MetroTile(
            modifier = Modifier.weight(1f).testTag("tile_permanent_count"),
            backgroundColor = metro.permanentBg,
            borderColor = metro.strongBorder,
            borderWidthDp = 1.5f,
            onClick = { onSelectTab(MetroTab.PERMANENT) },
          ) {
            Text(
              text = stringResource(R.string.label_permanent_short),
              style = MaterialTheme.typography.labelLarge,
              color = metro.permanentOnBg,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = report.permanentIssues.size.toString(),
              style = MaterialTheme.typography.displaySmall,
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 40.sp,
              color = metro.permanentOnBg,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = stringResource(R.string.label_permanent_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = metro.permanentOnBg,
              maxLines = 2,
            )
          }
        }
      }

      // Health Score & Mode Banner Tile
      item {
        val scoreColor =
          when {
            report.healthScore >= 80 -> metro.healthyAccent
            report.healthScore >= 50 -> metro.modifiableAccent
            else -> metro.permanentAccent
          }
        MetroTile(borderColor = scoreColor, borderWidthDp = 2f) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "ÍNDICE DE SEGURIDAD Y TOPOLOGÍA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "${report.healthScore} / 100",
                style = MaterialTheme.typography.displaySmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = scoreColor,
              )
              Text(
                text = "EJECUTADO CON: ${report.privilegeUsed.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            report.telemetry.adminPanelUrl?.let { url ->
              MetroActionButton(
                text = "PANEL",
                onClick = { onOpenGatewayUrl(url) },
                icon = Icons.Filled.OpenInBrowser,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      // Telemetry Grid Tiles
      item {
        TelemetryMatrix(telemetry = report.telemetry)
      }
    }
  }
}

@Composable
private fun TelemetryMatrix(telemetry: RouterTelemetry) {
  val metro = LocalMetroColors.current

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Row 1: Gateway + Vendor
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      MetroTile(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.label_gateway),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = telemetry.gatewayIp.ifBlank { "Sin Gateway" },
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "MAC: ${telemetry.gatewayMac}",
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      MetroTile(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.label_vendor),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = telemetry.routerVendor,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = telemetry.httpServerBanner,
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Row 2: Wi-Fi + DNS
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      MetroTile(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.label_wifi_band),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = telemetry.ssid,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            "${telemetry.wifiStandard} | CH ${if (telemetry.channel > 0) telemetry.channel else "--"}\n${telemetry.securityType}",
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          lineHeight = 15.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      MetroTile(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.label_dns_servers),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = telemetry.dnsServers.joinToString("\n").ifBlank { "No detectado" },
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text =
            "Ping GW: ${telemetry.gatewayPingAvgMs?.let { "%.1f ms".format(it) } ?: "--"} | DNS: ${telemetry.gatewayDnsMs ?: "--"} ms",
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Row 3: NAT / ISP Topology
    MetroTile(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.label_nat_topology),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
          imageVector = Icons.Filled.Dns,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(16.dp),
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          "Local: ${telemetry.localIp.ifBlank { "--" }}/${telemetry.subnetPrefixLength} (${telemetry.interfaceName.ifBlank { "--" }})  |  Salto 2: ${telemetry.hop2Ip ?: "--"}  |  Pública: ${telemetry.publicIp ?: "--"}",
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusBadge(
          label = if (telemetry.cgnatDetected) "CGNAT: SÍ" else "CGNAT: NO",
          isAlert = telemetry.cgnatDetected,
          isPermanent = true,
        )
        StatusBadge(
          label = if (telemetry.upnpExposed) "UPnP: ACTIVO" else "UPnP: CERRADO",
          isAlert = telemetry.upnpExposed,
          isPermanent = false,
        )
        StatusBadge(
          label = if (telemetry.ipv6GlobalAvailable) "IPv6: SÍ" else "IPv6: NO",
          isAlert = false,
          isPermanent = false,
        )
      }
    }

    // Row 4: Port Matrix
    if (telemetry.openPorts.isNotEmpty()) {
      MetroTile(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = stringResource(R.string.label_open_ports),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        val openPorts = telemetry.openPorts.filter { it.isOpen }
        if (openPorts.isEmpty()) {
          Text(
            text = "Ningún puerto administrativo expuesto en ${telemetry.gatewayIp}.",
            style = MaterialTheme.typography.bodyMedium,
            color = metro.healthyAccent,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            openPorts.forEach { port ->
              val isDanger = port.port in listOf(21, 23, 445, 7547)
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .border(
                      1.dp,
                      if (isDanger) metro.permanentAccent else metro.modifiableAccent,
                    )
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${port.port}/${port.serviceName}",
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                  text = port.riskNote,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatusBadge(
  label: String,
  isAlert: Boolean,
  isPermanent: Boolean,
) {
  val metro = LocalMetroColors.current
  val bg =
    when {
      isAlert && isPermanent -> metro.permanentBg
      isAlert -> metro.modifiableBg
      else -> MaterialTheme.colorScheme.surfaceVariant
    }
  val fg =
    when {
      isAlert && isPermanent -> metro.permanentOnBg
      isAlert -> metro.modifiableOnBg
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  Box(
    modifier =
      Modifier
        .background(bg)
        .border(1.dp, if (isAlert) metro.strongBorder else metro.tileBorder)
        .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      color = fg,
    )
  }
}

@Composable
private fun IssuesListTab(
  categoryLabel: String,
  categorySub: String,
  issues: List<RouterIssue>,
  emptyText: String,
  isModifiable: Boolean,
  hasReport: Boolean,
  onCopyText: (String) -> Unit,
) {
  val metro = LocalMetroColors.current
  val accentColor = if (isModifiable) metro.modifiableAccent else metro.permanentAccent

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .border(1.5.dp, accentColor)
            .padding(12.dp)
      ) {
        Text(
          text = categoryLabel,
          style = MaterialTheme.typography.labelLarge,
          color = accentColor,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = categorySub,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (!hasReport) {
      item {
        MetroTile(borderColor = metro.tileBorder) {
          Text(
            text = "Aún no has ejecutado ningún escaneo. Ve a RESUMEN y pulsa ESCANEAR ROUTER.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else if (issues.isEmpty()) {
      item {
        MetroTile(borderColor = metro.healthyAccent, borderWidthDp = 1.5f) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = metro.healthyAccent,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = emptyText,
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    } else {
      items(issues, key = { it.id }) { issue ->
        MetroIssueCard(issue = issue, onCopyText = onCopyText)
      }
    }
  }
}

@Composable
private fun ConsoleTab(
  report: RouterScanReport?,
  onCopyText: (String) -> Unit,
) {
  val metro = LocalMetroColors.current
  LazyColumn(
    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "REGISTRO DE COMANDOS Y SONDAS",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        if (report != null) {
          MetroActionButton(
            text = stringResource(R.string.action_copy),
            onClick = { onCopyText(report.consoleLogs.joinToString("\n")) },
            icon = Icons.Filled.ContentCopy,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    if (report == null) {
      item {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .border(1.dp, metro.tileBorder)
              .padding(14.dp)
        ) {
          Text(
            text = "> Esperando escaneo de router (Shizuku / Root / Sonda local)...",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, metro.tileBorder)
              .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          report.consoleLogs.forEach { line ->
            Text(
              text = line,
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 12.sp,
              lineHeight = 16.sp,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}
