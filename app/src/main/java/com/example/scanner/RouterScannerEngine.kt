package com.example.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ActivePrivilege
import com.example.model.IssueCategory
import com.example.model.PortProbeResult
import com.example.model.PrivilegeSource
import com.example.model.RouterScanReport
import com.example.model.RouterTelemetry
import com.example.privilege.PrivilegeExecutor
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

class RouterScannerEngine(
  private val context: Context,
  private val privilegeExecutor: PrivilegeExecutor,
) {

  suspend fun scanRouter(
    preferredPrivilege: PrivilegeSource,
    onProgress: (String) -> Unit,
  ): RouterScanReport =
    withContext(Dispatchers.IO) {
      val logs = mutableListOf<String>()
      fun log(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs += "[$ts] $msg"
      }

      onProgress("Resolviendo privilegios Shizuku / Root…")
      val activePriv = privilegeExecutor.resolveActivePrivilege(preferredPrivilege)
      val privStatus = privilegeExecutor.privilegeStatus.value
      log("Modo de ejecución activo: ${activePriv.label}")

      onProgress("Leyendo interfaz de red y puerta de enlace…")
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      val activeNet = cm.activeNetwork
      val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
      val linkProps = activeNet?.let { cm.getLinkProperties(it) }

      val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
      val hasEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
      val isCellularOnly =
        caps != null &&
          !hasWifi &&
          !hasEthernet &&
          caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)

      var gatewayIp = extractGatewayFromLinkProperties(linkProps).orEmpty()
      var localIp = extractLocalIpv4FromLinkProperties(linkProps).orEmpty()
      var prefixLen = extractPrefixLen(linkProps)
      var ifaceName = linkProps?.interfaceName.orEmpty()
      val dnsList =
        linkProps?.dnsServers?.mapNotNull { it.hostAddress }?.distinct().orEmpty().toMutableList()
      var mtu: Int? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) linkProps?.mtu?.takeIf { it > 0 } else null
      var ipv6Global =
        linkProps?.linkAddresses?.any { addr ->
          val inet = addr.address
          inet is Inet6Address && !inet.isLinkLocalAddress && !inet.isLoopbackAddress
        } == true

      // Privileged ip route / ip addr / ip -6 route
      val routeRes = privilegeExecutor.runShell("ip route show default", activePriv)
      if (routeRes.stdout.isNotBlank()) {
        log("ip route: ${routeRes.stdout.lines().firstOrNull()}")
        if (gatewayIp.isBlank()) {
          Regex("""via\s+(\d+\.\d+\.\d+\.\d+)""").find(routeRes.stdout)?.groupValues?.get(1)?.let {
            gatewayIp = it
          }
        }
        if (ifaceName.isBlank()) {
          Regex("""dev\s+(\S+)""").find(routeRes.stdout)?.groupValues?.get(1)?.let {
            ifaceName = it
          }
        }
      }

      if (localIp.isBlank() && ifaceName.isNotBlank()) {
        val addrRes = privilegeExecutor.runShell("ip -4 addr show dev $ifaceName", activePriv)
        Regex("""inet\s+(\d+\.\d+\.\d+\.\d+)/(\d+)""").find(addrRes.stdout)?.let { m ->
          localIp = m.groupValues[1]
          prefixLen = m.groupValues[2].toIntOrNull() ?: prefixLen
        }
        Regex("""mtu\s+(\d+)""").find(addrRes.stdout)?.groupValues?.get(1)?.toIntOrNull()?.let {
          mtu = it
        }
      }

      if (!ipv6Global) {
        val v6Res = privilegeExecutor.runShell("ip -6 route show default", activePriv)
        if (v6Res.stdout.contains("default via")) {
          ipv6Global = true
          log("ip -6 route: ruta IPv6 por defecto detectada")
        }
      }

      if (dnsList.isEmpty()) {
        val dns1 = privilegeExecutor.runShell("getprop net.dns1", activePriv).stdout.trim()
        val dns2 = privilegeExecutor.runShell("getprop net.dns2", activePriv).stdout.trim()
        listOf(dns1, dns2).filter { it.isNotBlank() && it != "null" }.forEach { dnsList += it }
      }

      // Gateway MAC address via ip neigh / /proc/net/arp
      onProgress("Consultando tabla ARP / MAC del router…")
      var gatewayMac = "No disponible"
      if (gatewayIp.isNotBlank()) {
        val neighRes = privilegeExecutor.runShell("ip neigh show $gatewayIp", activePriv)
        val arpRes = privilegeExecutor.runShell("cat /proc/net/arp", activePriv)
        val macRegex = Regex("""([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}""")
        gatewayMac =
          macRegex.find(neighRes.stdout)?.value?.uppercase()
            ?: arpRes.stdout
              .lines()
              .firstOrNull { it.startsWith("$gatewayIp ") || it.contains(" $gatewayIp ") }
              ?.let { macRegex.find(it)?.value?.uppercase() }
            ?: "No disponible"
        log("Gateway: $gatewayIp | MAC: $gatewayMac | Interfaz: ${ifaceName.ifBlank { "N/D" }}")
      } else {
        log("AVISO: No se detectó puerta de enlace IPv4 activa")
      }

      val vendorInfo = OuiVendorLookup.lookup(gatewayMac)

      // Wi-Fi Inspection (Shizuku/Root dumpsys wifi + fallback WifiManager)
      onProgress("Analizando parámetros Wi-Fi y capacidades…")
      var ssid = "No disponible"
      var bssid = "No disponible"
      var freqMhz = 0
      var channel = 0
      var channelWidthMhz = 20
      var wifiStandard = if (hasEthernet && !hasWifi) "Ethernet Cableado" else "Desconocido"
      var securityType = "Desconocido"
      var wpsEnabled: Boolean? = null
      var pmfSupported: Boolean? = null
      var rssiDbm: Int? = null
      var linkSpeedMbps: Int? = null
      var overlappingApCount: Int? = null

      if (hasWifi || ifaceName.startsWith("wlan")) {
        val wifiSnap = inspectWifiPrivileged(activePriv, ::log)
        if (wifiSnap.ssid.isNotBlank()) ssid = wifiSnap.ssid
        if (wifiSnap.bssid.isNotBlank()) bssid = wifiSnap.bssid
        if (wifiSnap.freqMhz > 0) freqMhz = wifiSnap.freqMhz
        if (wifiSnap.channelWidthMhz > 0) channelWidthMhz = wifiSnap.channelWidthMhz
        if (wifiSnap.wifiStandard.isNotBlank()) wifiStandard = wifiSnap.wifiStandard
        if (wifiSnap.securityType.isNotBlank()) securityType = wifiSnap.securityType
        wpsEnabled = wifiSnap.wpsEnabled
        pmfSupported = wifiSnap.pmfSupported
        rssiDbm = wifiSnap.rssiDbm
        linkSpeedMbps = wifiSnap.linkSpeedMbps
        overlappingApCount = wifiSnap.overlappingApCount

        // Fallback/enrich from standard WifiManager if needed
        enrichFromWifiManager(caps)?.let { wm ->
          if (ssid == "No disponible" && wm.ssid.isNotBlank()) ssid = wm.ssid
          if (bssid == "No disponible" && wm.bssid.isNotBlank()) bssid = wm.bssid
          if (freqMhz == 0 && wm.freqMhz > 0) freqMhz = wm.freqMhz
          if (rssiDbm == null) rssiDbm = wm.rssiDbm
          if (linkSpeedMbps == null) linkSpeedMbps = wm.linkSpeedMbps
          if (wifiStandard == "Desconocido" && wm.wifiStandard.isNotBlank()) {
            wifiStandard = wm.wifiStandard
          }
          if (securityType == "Desconocido" && wm.securityType.isNotBlank()) {
            securityType = wm.securityType
          }
        }
        if (freqMhz > 0) channel = frequencyToChannel(freqMhz)
      }

      // Gateway Ports, HTTP Banner, SSDP UPnP, Ping, DNS, Traceroute/CGNAT
      var openPorts = emptyList<PortProbeResult>()
      var httpBanner = "Sin respuesta HTTP"
      var httpTitle = ""
      var adminUrl: String? = null
      var upnpExposed = false
      var upnpLocation: String? = null
      var gatewayPingAvg: Double? = null
      var gatewayLossPct: Int? = null
      var gatewayDnsMs: Long? = null
      var externalDnsMs: Long? = null
      var hop2Ip: String? = null
      var hop2Rtt: Double? = null
      var cgnatDetected = false
      var doubleNatDetected = false
      var publicIp: String? = null

      if (gatewayIp.isNotBlank()) {
        onProgress("Escaneando puertos de administración y servicios en $gatewayIp…")
        openPorts = probeGatewayPorts(gatewayIp)
        val openListStr = openPorts.filter { it.isOpen }.joinToString { "${it.port}/${it.serviceName}" }
        log("Puertos abiertos en $gatewayIp: ${openListStr.ifBlank { "Ninguno de los probados" }}")

        onProgress("Inspeccionando panel HTTP y SSDP UPnP…")
        val httpOpen = openPorts.any { it.port == 80 && it.isOpen }
        val httpsOpen = openPorts.any { it.port == 443 && it.isOpen }
        val httpAltOpen = openPorts.any { it.port == 8080 && it.isOpen }
        if (httpsOpen) {
          adminUrl = "https://$gatewayIp"
        } else if (httpOpen) {
          adminUrl = "http://$gatewayIp"
        } else if (httpAltOpen) {
          adminUrl = "http://$gatewayIp:8080"
        }

        if (httpOpen || httpAltOpen) {
          val port = if (httpOpen) 80 else 8080
          val (banner, title) = probeHttpBanner(gatewayIp, port)
          httpBanner = banner
          httpTitle = title
          log("HTTP $gatewayIp:$port → Server: $banner | Title: ${title.ifBlank { "N/D" }}")
        }

        val ssdp = probeSsdpUpnp(gatewayIp)
        upnpExposed = ssdp.first
        upnpLocation = ssdp.second
        if (upnpExposed) {
          log("SSDP UPnP detectado: ${upnpLocation ?: "respuesta válida"}")
        }

        onProgress("Midiendo latencia ICMP, DNS y topología NAT/CGNAT…")
        val pingStats = probeGatewayPing(gatewayIp, activePriv)
        gatewayPingAvg = pingStats.first
        gatewayLossPct = pingStats.second
        log("Ping gateway $gatewayIp: avg=${gatewayPingAvg ?: "N/D"} ms, pérdida=${gatewayLossPct ?: "N/D"}%")

        if (openPorts.any { it.port == 53 && it.isOpen } || dnsList.contains(gatewayIp)) {
          gatewayDnsMs = measureRawDnsLatencyMs(gatewayIp)
        }
        externalDnsMs = measureRawDnsLatencyMs("1.1.1.1")
        log("DNS latency → gateway=${gatewayDnsMs ?: "N/D"} ms | 1.1.1.1=${externalDnsMs ?: "N/D"} ms")

        val hop2 = probeTracerouteHop2(activePriv)
        hop2Ip = hop2.first
        hop2Rtt = hop2.second
        if (hop2Ip != null) {
          cgnatDetected = isCgnatIpv4(hop2Ip!!)
          doubleNatDetected = !cgnatDetected && isPrivateIpv4(hop2Ip!!) && hop2Ip != gatewayIp
          log("Salto 2 hacia Internet: $hop2Ip (${hop2Rtt ?: "N/D"} ms) | CGNAT=$cgnatDetected | DobleNAT=$doubleNatDetected")
        }

        publicIp = fetchPublicIp()
        if (publicIp != null) {
          log("IP pública de salida: $publicIp")
        }
      }

      val telemetry =
        RouterTelemetry(
          gatewayIp = gatewayIp,
          gatewayMac = gatewayMac,
          routerVendor = vendorInfo.name,
          isIspOemVendor = vendorInfo.isIspOem,
          httpServerBanner = httpBanner,
          httpTitle = httpTitle,
          adminPanelUrl = adminUrl,
          localIp = localIp,
          subnetPrefixLength = prefixLen,
          interfaceName = ifaceName,
          ssid = ssid,
          bssid = bssid,
          frequencyMhz = freqMhz,
          channel = channel,
          channelWidthMhz = channelWidthMhz,
          wifiStandard = wifiStandard,
          securityType = securityType,
          wpsEnabled = wpsEnabled,
          pmfSupported = pmfSupported,
          rssiDbm = rssiDbm,
          linkSpeedMbps = linkSpeedMbps,
          dnsServers = dnsList,
          gatewayDnsMs = gatewayDnsMs,
          externalDnsMs = externalDnsMs,
          gatewayPingAvgMs = gatewayPingAvg,
          gatewayPacketLossPct = gatewayLossPct,
          mtu = mtu,
          ipv6GlobalAvailable = ipv6Global,
          upnpExposed = upnpExposed,
          upnpLocation = upnpLocation,
          cgnatDetected = cgnatDetected,
          doubleNatDetected = doubleNatDetected,
          hop2Ip = hop2Ip,
          hop2RttMs = hop2Rtt,
          publicIp = publicIp,
          openPorts = openPorts,
          overlappingApCount = overlappingApCount,
          isCellularOrOffline = isCellularOnly || gatewayIp.isBlank(),
        )

      onProgress("Clasificando problemas modificables y permanentes…")
      val (issues, healthScore) = RouterDiagnosticRules.evaluate(telemetry, activePriv)
      val modifiable = issues.filter { it.category == IssueCategory.MODIFIABLE }
      val permanent = issues.filter { it.category == IssueCategory.PERMANENT }
      log(
        "Auditoría finalizada: ${modifiable.size} modificables, ${permanent.size} permanentes (Índice: $healthScore/100)"
      )

      RouterScanReport(
        timestampMillis = System.currentTimeMillis(),
        privilegeUsed = activePriv,
        shizukuUid = privStatus.shizukuUid,
        telemetry = telemetry,
        modifiableIssues = modifiable,
        permanentIssues = permanent,
        consoleLogs = logs,
        healthScore = healthScore,
      )
    }

  private data class WifiSnapshot(
    val ssid: String = "",
    val bssid: String = "",
    val freqMhz: Int = 0,
    val channelWidthMhz: Int = 20,
    val wifiStandard: String = "",
    val securityType: String = "",
    val wpsEnabled: Boolean? = null,
    val pmfSupported: Boolean? = null,
    val rssiDbm: Int? = null,
    val linkSpeedMbps: Int? = null,
    val overlappingApCount: Int? = null,
  )

  private suspend fun inspectWifiPrivileged(
    privilege: ActivePrivilege,
    log: (String) -> Unit,
  ): WifiSnapshot {
    if (privilege == ActivePrivilege.STANDARD_UNPRIVILEGED) return WifiSnapshot()
    val res = privilegeExecutor.runShell("dumpsys wifi", privilege)
    if (res.stdout.isBlank()) return WifiSnapshot()

    val dump = res.stdout
    val wifiInfoLine =
      dump.lines().firstOrNull { it.contains("mWifiInfo") || it.contains("SSID:") && it.contains("BSSID:") }
        ?: ""

    val ssid =
      Regex("""SSID:\s*"?([^",\n]+)"?""").find(wifiInfoLine)?.groupValues?.get(1)?.trim()
        ?.takeIf { it != "<unknown ssid>" && it != "null" }.orEmpty()
    val bssid =
      Regex("""BSSID:\s*([0-9a-fA-F:]{17})""").find(wifiInfoLine)?.groupValues?.get(1)?.uppercase()
        .orEmpty()
    val rssi =
      Regex("""RSSI:\s*(-?\d+)""").find(wifiInfoLine)?.groupValues?.get(1)?.toIntOrNull()
    val linkSpeed =
      Regex("""Link speed:\s*(\d+)\s*Mbps""").find(wifiInfoLine)?.groupValues?.get(1)?.toIntOrNull()
    val freq =
      Regex("""Frequency:\s*(\d+)\s*MHz""").find(wifiInfoLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val stdStr =
      Regex("""Wi-Fi standard:\s*([A-Za-z0-9.\- ]+)""").find(wifiInfoLine)?.groupValues?.get(1)?.trim()
        ?: Regex("""standard=([A-Za-z0-9.\-]+)""").find(wifiInfoLine)?.groupValues?.get(1)?.trim()
        ?: ""

    val mappedStandard =
      when {
        stdStr.contains("11be", true) || stdStr.contains("7") -> "Wi-Fi 7 (802.11be)"
        stdStr.contains("11ax", true) || stdStr.contains("6") -> "Wi-Fi 6 (802.11ax)"
        stdStr.contains("11ac", true) || stdStr.contains("5") -> "Wi-Fi 5 (802.11ac)"
        stdStr.contains("11n", true) || stdStr.contains("4") -> "Wi-Fi 4 (802.11n)"
        stdStr.contains("legacy", true) -> "Legacy (802.11a/b/g)"
        else -> stdStr
      }

    // Parse matching ScanResult line for capabilities ([WPS], [SAE], [WPA2-PSK-CCMP], [MFPC], etc.)
    var wps: Boolean? = null
    var pmf: Boolean? = null
    var sec = ""
    var overlapping = 0

    val scanLines =
      dump.lines().filter {
        it.contains("[") && it.contains("]") && (it.contains("WPA") || it.contains("ESS") || it.contains("WEP") || it.contains("SAE"))
      }

    val targetChannel = if (freq > 0) frequencyToChannel(freq) else -1
    for (line in scanLines) {
      val lineLower = line.lowercase()
      if (bssid.isNotBlank() && lineLower.contains(bssid.lowercase())) {
        wps = line.contains("[WPS]", ignoreCase = true)
        pmf = line.contains("[MFPC]", ignoreCase = true) || line.contains("[MFPR]", ignoreCase = true)
        sec = parseCapabilitiesSecurity(line)
      } else if (targetChannel > 0) {
        val scanFreq = Regex("""\b(24\d\d|5\d\d\d|6\d\d\d)\b""").find(line)?.groupValues?.get(1)?.toIntOrNull()
        if (scanFreq != null && kotlin.math.abs(frequencyToChannel(scanFreq) - targetChannel) <= 2) {
          overlapping++
        }
      }
    }

    if (sec.isBlank()) {
      Regex("""Security type:\s*([^\n,]+)""").find(wifiInfoLine)?.groupValues?.get(1)?.trim()?.let {
        sec = it
      }
    }

    log("dumpsys wifi: SSID=${ssid.ifBlank { "N/D" }} BSSID=${bssid.ifBlank { "N/D" }} ${freq}MHz $mappedStandard")
    return WifiSnapshot(
      ssid = ssid,
      bssid = bssid,
      freqMhz = freq,
      wifiStandard = mappedStandard,
      securityType = sec,
      wpsEnabled = wps,
      pmfSupported = pmf,
      rssiDbm = rssi,
      linkSpeedMbps = linkSpeed,
      overlappingApCount = if (scanLines.isNotEmpty()) overlapping else null,
    )
  }

  private fun parseCapabilitiesSecurity(capsLine: String): String {
    return when {
      capsLine.contains("SAE", ignoreCase = true) -> "WPA3-SAE"
      capsLine.contains("WPA2", ignoreCase = true) && capsLine.contains("TKIP", ignoreCase = true) ->
        "WPA2-PSK (TKIP heredado)"
      capsLine.contains("WPA2", ignoreCase = true) || capsLine.contains("RSN", ignoreCase = true) ->
        "WPA2-PSK (AES/CCMP)"
      capsLine.contains("WPA-PSK", ignoreCase = true) -> "WPA-PSK (Obsoleto)"
      capsLine.contains("WEP", ignoreCase = true) -> "WEP (Inseguro)"
      capsLine.contains("[ESS]") && !capsLine.contains("PSK") && !capsLine.contains("EAP") ->
        "Red Abierta (Sin cifrado)"
      else -> ""
    }
  }

  @Suppress("DEPRECATION")
  private fun enrichFromWifiManager(caps: NetworkCapabilities?): WifiSnapshot? {
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
    val info: WifiInfo? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps?.transportInfo is WifiInfo) {
        caps.transportInfo as WifiInfo
      } else {
        val hasFine =
          ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasFine) wm.connectionInfo else wm.connectionInfo
      }
    if (info == null) return null

    val rawSsid = info.ssid?.removePrefix("\"")?.removeSuffix("\"")?.takeIf {
      it.isNotBlank() && it != "<unknown ssid>"
    }.orEmpty()
    val rawBssid = info.bssid?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" }?.uppercase().orEmpty()
    val std =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        when (info.wifiStandard) {
          ScanResultCompat.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
          ScanResultCompat.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
          ScanResultCompat.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
          ScanResultCompat.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
          ScanResultCompat.WIFI_STANDARD_LEGACY -> "Legacy (802.11a/b/g)"
          else -> ""
        }
      } else {
        ""
      }

    val sec =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (info.currentSecurityType) {
          WifiInfo.SECURITY_TYPE_OPEN -> "Red Abierta"
          WifiInfo.SECURITY_TYPE_WEP -> "WEP (Inseguro)"
          WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK"
          WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE"
          WifiInfo.SECURITY_TYPE_EAP -> "WPA2-Enterprise"
          else -> ""
        }
      } else {
        ""
      }

    return WifiSnapshot(
      ssid = rawSsid,
      bssid = rawBssid,
      freqMhz = info.frequency.takeIf { it > 0 } ?: 0,
      wifiStandard = std,
      securityType = sec,
      rssiDbm = info.rssi.takeIf { it > -120 && it < 0 },
      linkSpeedMbps = info.linkSpeed.takeIf { it > 0 },
    )
  }

  private object ScanResultCompat {
    const val WIFI_STANDARD_LEGACY = 1
    const val WIFI_STANDARD_11N = 4
    const val WIFI_STANDARD_11AC = 5
    const val WIFI_STANDARD_11AX = 6
    const val WIFI_STANDARD_11BE = 8
  }

  private suspend fun probeGatewayPorts(gatewayIp: String): List<PortProbeResult> = coroutineScope {
    val portsToProbe =
      listOf(
        Triple(21, "FTP", "Transferencia sin cifrado"),
        Triple(22, "SSH", "Consola remota"),
        Triple(23, "Telnet", "Administración en texto plano"),
        Triple(53, "DNS", "Resolvedor DNS local"),
        Triple(80, "HTTP", "Panel web sin cifrado"),
        Triple(443, "HTTPS", "Panel web cifrado"),
        Triple(445, "SMB", "Compartición de archivos LAN"),
        Triple(5000, "UPnP", "Servicio UPnP/IGD"),
        Triple(7547, "TR-069", "Gestión remota ISP (CWMP)"),
        Triple(8080, "HTTP-Alt", "Panel web alternativo"),
        Triple(8443, "HTTPS-Alt", "Panel HTTPS alternativo"),
      )

    portsToProbe
      .map { (port, name, note) ->
        async(Dispatchers.IO) {
          val open =
            try {
              Socket().use { socket ->
                socket.connect(InetSocketAddress(gatewayIp, port), 400)
                true
              }
            } catch (_: Exception) {
              false
            }
          PortProbeResult(port, name, open, note)
        }
      }
      .awaitAll()
  }

  private fun probeHttpBanner(gatewayIp: String, port: Int): Pair<String, String> {
    return try {
      val url = URL("http://$gatewayIp:$port/")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 1500
        readTimeout = 1500
        instanceFollowRedirects = false
        requestMethod = "GET"
      }
      val code = conn.responseCode
      val server = conn.getHeaderField("Server")?.trim().orEmpty().ifBlank { "HTTP $code" }
      val body =
        try {
          val stream = if (code < 400) conn.inputStream else conn.errorStream
          stream?.bufferedReader()?.use { it.readText().take(4096) }.orEmpty()
        } catch (_: Exception) {
          ""
        }
      conn.disconnect()
      val title =
        Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
          .find(body)
          ?.groupValues
          ?.get(1)
          ?.replace(Regex("""\s+"""), " ")
          ?.trim()
          .orEmpty()
      server to title
    } catch (e: Exception) {
      "Sin cabecera HTTP" to ""
    }
  }

  private fun probeSsdpUpnp(gatewayIp: String): Pair<Boolean, String?> {
    val mSearch =
      "M-SEARCH * HTTP/1.1\r\n" +
        "HOST: 239.255.255.250:1900\r\n" +
        "MAN: \"ssdp:discover\"\r\n" +
        "MX: 1\r\n" +
        "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n"

    return try {
      DatagramSocket().use { socket ->
        socket.soTimeout = 900
        val payload = mSearch.toByteArray(Charsets.UTF_8)
        // Probe gateway directly on 1900 and multicast SSDP
        socket.send(DatagramPacket(payload, payload.size, InetAddress.getByName(gatewayIp), 1900))
        val buf = ByteArray(2048)
        val recv = DatagramPacket(buf, buf.size)
        socket.receive(recv)
        val text = String(recv.data, 0, recv.length, Charsets.UTF_8)
        val loc =
          Regex("""LOCATION:\s*(\S+)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)
        true to loc
      }
    } catch (_: Exception) {
      false to null
    }
  }

  private suspend fun probeGatewayPing(
    gatewayIp: String,
    privilege: ActivePrivilege,
  ): Pair<Double?, Int?> {
    val res = privilegeExecutor.runShell("ping -c 4 -W 1 $gatewayIp", privilege)
    if (res.stdout.isBlank()) return null to null
    val loss =
      Regex("""(\d+)%\s*packet loss""").find(res.stdout)?.groupValues?.get(1)?.toIntOrNull()
    val avg =
      Regex("""=\s*[\d.]+/([\d.]+)/""").find(res.stdout)?.groupValues?.get(1)?.toDoubleOrNull()
    return avg to loss
  }

  private fun measureRawDnsLatencyMs(dnsServerIp: String): Long? {
    return try {
      // Minimal DNS query for "example.com" A IN
      val query =
        ByteBuffer.allocate(29)
          .putShort(0x1234) // ID
          .putShort(0x0100) // Standard query, recursion desired
          .putShort(1) // QDCOUNT
          .putShort(0) // ANCOUNT
          .putShort(0) // NSCOUNT
          .putShort(0) // ARCOUNT
          .put(7)
          .put("example".toByteArray(Charsets.US_ASCII))
          .put(3)
          .put("com".toByteArray(Charsets.US_ASCII))
          .put(0)
          .putShort(1) // QTYPE A
          .putShort(1) // QCLASS IN
          .array()

      val start = System.nanoTime()
      DatagramSocket().use { sock ->
        sock.soTimeout = 1500
        sock.send(DatagramPacket(query, query.size, InetAddress.getByName(dnsServerIp), 53))
        val resp = ByteArray(512)
        sock.receive(DatagramPacket(resp, resp.size))
      }
      (System.nanoTime() - start) / 1_000_000L
    } catch (_: Exception) {
      null
    }
  }

  private suspend fun probeTracerouteHop2(privilege: ActivePrivilege): Pair<String?, Double?> {
    val res = privilegeExecutor.runShell("ping -c 1 -t 2 -W 2 1.1.1.1", privilege)
    val output = "${res.stdout}\n${res.stderr}"
    val ip =
      Regex("""From\s+(\d+\.\d+\.\d+\.\d+)""", RegexOption.IGNORE_CASE)
        .find(output)
        ?.groupValues
        ?.get(1)
    val rtt =
      Regex("""time=([\d.]+)\s*ms""").find(output)?.groupValues?.get(1)?.toDoubleOrNull()
    return ip to rtt
  }

  private fun fetchPublicIp(): String? {
    return try {
      val conn = (URL("https://api.ipify.org").openConnection() as HttpURLConnection).apply {
        connectTimeout = 2000
        readTimeout = 2000
      }
      val ip =
        if (conn.responseCode == 200) {
          BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText().trim() }
        } else {
          null
        }
      conn.disconnect()
      ip?.takeIf { Regex("""^\d+\.\d+\.\d+\.\d+$""").matches(it) }
    } catch (_: Exception) {
      null
    }
  }

  private fun extractGatewayFromLinkProperties(lp: LinkProperties?): String? {
    if (lp == null) return null
    return lp.routes
      .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
      ?.gateway
      ?.hostAddress
  }

  private fun extractLocalIpv4FromLinkProperties(lp: LinkProperties?): String? {
    if (lp == null) return null
    return lp.linkAddresses.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
  }

  private fun extractPrefixLen(lp: LinkProperties?): Int {
    return lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.prefixLength ?: 24
  }

  private fun frequencyToChannel(freqMhz: Int): Int {
    return when {
      freqMhz == 2484 -> 14
      freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
      freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
      freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
      else -> 0
    }
  }

  companion object {
    fun isCgnatIpv4(ip: String): Boolean {
      val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
      if (parts.size != 4) return false
      return parts[0] == 100 && parts[1] in 64..127
    }

    fun isPrivateIpv4(ip: String): Boolean {
      val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
      if (parts.size != 4) return false
      return when (parts[0]) {
        10 -> true
        172 -> parts[1] in 16..31
        192 -> parts[1] == 168
        else -> false
      }
    }
  }
}
