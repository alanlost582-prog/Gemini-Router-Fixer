package com.example.model

enum class PrivilegeSource {
  AUTO,
  SHIZUKU,
  ROOT,
}

enum class ActivePrivilege(val label: String) {
  SHIZUKU_ROOT("SHIZUKU (UID 0 / ROOT)"),
  SHIZUKU_ADB("SHIZUKU (UID 2000 / ADB)"),
  ROOT_SU("ROOT NATIVO (SU)"),
  STANDARD_UNPRIVILEGED("MODO ESTÁNDAR (SIN ROOT/SHIZUKU)"),
}

enum class IssueCategory {
  MODIFIABLE,
  PERMANENT,
}

enum class IssueSeverity(val weight: Int, val label: String) {
  CRITICAL(25, "CRÍTICO"),
  HIGH(16, "ALTO"),
  MEDIUM(10, "MEDIO"),
  LOW(5, "BAJO"),
  INFO(0, "INFO"),
}

data class RouterIssue(
  val id: String,
  val category: IssueCategory,
  val severity: IssueSeverity,
  val title: String,
  val summary: String,
  val technicalEvidence: String,
  val remediationOrReason: String,
  val affectedComponent: String,
  val requiresPrivilegedProbe: Boolean = false,
)

data class PortProbeResult(
  val port: Int,
  val serviceName: String,
  val isOpen: Boolean,
  val riskNote: String,
)

data class RouterTelemetry(
  val gatewayIp: String = "",
  val gatewayMac: String = "No disponible",
  val routerVendor: String = "Desconocido",
  val isIspOemVendor: Boolean = false,
  val httpServerBanner: String = "Sin respuesta HTTP",
  val httpTitle: String = "",
  val adminPanelUrl: String? = null,
  val localIp: String = "",
  val subnetPrefixLength: Int = 24,
  val interfaceName: String = "",
  val ssid: String = "No disponible",
  val bssid: String = "No disponible",
  val frequencyMhz: Int = 0,
  val channel: Int = 0,
  val channelWidthMhz: Int = 20,
  val wifiStandard: String = "Desconocido",
  val securityType: String = "Desconocido",
  val wpsEnabled: Boolean? = null,
  val pmfSupported: Boolean? = null,
  val rssiDbm: Int? = null,
  val linkSpeedMbps: Int? = null,
  val dnsServers: List<String> = emptyList(),
  val gatewayDnsMs: Long? = null,
  val externalDnsMs: Long? = null,
  val gatewayPingAvgMs: Double? = null,
  val gatewayPacketLossPct: Int? = null,
  val mtu: Int? = null,
  val ipv6GlobalAvailable: Boolean = false,
  val upnpExposed: Boolean = false,
  val upnpLocation: String? = null,
  val cgnatDetected: Boolean = false,
  val doubleNatDetected: Boolean = false,
  val hop2Ip: String? = null,
  val hop2RttMs: Double? = null,
  val publicIp: String? = null,
  val openPorts: List<PortProbeResult> = emptyList(),
  val overlappingApCount: Int? = null,
  val isCellularOrOffline: Boolean = false,
)

data class RouterScanReport(
  val timestampMillis: Long,
  val privilegeUsed: ActivePrivilege,
  val shizukuUid: Int?,
  val telemetry: RouterTelemetry,
  val modifiableIssues: List<RouterIssue>,
  val permanentIssues: List<RouterIssue>,
  val consoleLogs: List<String>,
  val healthScore: Int,
)

data class PrivilegeStatus(
  val shizukuInstalled: Boolean = false,
  val shizukuRunning: Boolean = false,
  val shizukuPermissionGranted: Boolean = false,
  val shizukuUid: Int? = null,
  val rootAvailable: Boolean = false,
  val rootDetail: String = "No verificado",
)
