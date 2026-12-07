package com.example.scanner

import com.example.model.ActivePrivilege
import com.example.model.IssueCategory
import com.example.model.IssueSeverity
import com.example.model.RouterIssue
import com.example.model.RouterTelemetry
import kotlin.math.max

object RouterDiagnosticRules {

  fun evaluate(
    telemetry: RouterTelemetry,
    privilege: ActivePrivilege,
  ): Pair<List<RouterIssue>, Int> {
    val issues = mutableListOf<RouterIssue>()

    // -------------------------------------------------------------------------
    // 1. MODIFIABLE ISSUES (Se pueden cambiar / configurar)
    // -------------------------------------------------------------------------

    // 1a. Telnet / FTP open on router LAN
    val telnetOpen = telemetry.openPorts.any { it.port == 23 && it.isOpen }
    val ftpOpen = telemetry.openPorts.any { it.port == 21 && it.isOpen }
    if (telnetOpen || ftpOpen) {
      val openNames =
        listOfNotNull(
          if (telnetOpen) "23/Telnet" else null,
          if (ftpOpen) "21/FTP" else null,
        ).joinToString(", ")
      issues +=
        RouterIssue(
          id = "mod_insecure_legacy_ports",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.CRITICAL,
          title = "Protocolos de administración sin cifrado activos ($openNames)",
          summary =
            "El router expone puertos heredados en texto plano que transmiten credenciales sin cifrado en la red local.",
          technicalEvidence = "Puertos TCP abiertos en ${telemetry.gatewayIp}: $openNames",
          remediationOrReason =
            "Entra al panel del router (${telemetry.adminPanelUrl ?: telemetry.gatewayIp}) → Administración / Servicios y desactiva Telnet y FTP. Usa únicamente HTTPS o SSH con clave.",
          affectedComponent = "PUERTOS LAN",
        )
    }

    // 1b. HTTP Admin without HTTPS or plain HTTP exposed
    val httpOpen = telemetry.openPorts.any { it.port == 80 && it.isOpen }
    val httpsOpen = telemetry.openPorts.any { it.port == 443 && it.isOpen }
    val httpAltOpen = telemetry.openPorts.any { it.port == 8080 && it.isOpen }
    if ((httpOpen || httpAltOpen) && !httpsOpen) {
      issues +=
        RouterIssue(
          id = "mod_http_admin_unencrypted",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.MEDIUM,
          title = "Panel web del router solo accesible por HTTP sin cifrar",
          summary =
            "La administración del router responde por HTTP plano (puerto ${if (httpOpen) 80 else 8080}) sin HTTPS (443) disponible.",
          technicalEvidence =
            "HTTP abierto (${telemetry.httpServerBanner}) | HTTPS (443) cerrado",
          remediationOrReason =
            "Activa la gestión por HTTPS en Administración del sistema y restringe el acceso al panel solo desde IP de confianza o cable LAN.",
          affectedComponent = "PANEL WEB",
        )
    }

    // 1c. SMB / File sharing exposed directly on router
    val smbOpen = telemetry.openPorts.any { it.port == 445 && it.isOpen }
    if (smbOpen) {
      issues +=
        RouterIssue(
          id = "mod_smb_exposed",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.HIGH,
          title = "Compartición de archivos SMB (445) expuesta en el router",
          summary =
            "El puerto 445 está activo en la puerta de enlace, ampliando la superficie de ataque local.",
          technicalEvidence = "TCP ${telemetry.gatewayIp}:445 (SMB/CIFS) responde a conexiones",
          remediationOrReason =
            "Si no usas un disco USB compartido en el router, desactiva Samba / Media Server en los ajustes USB del router.",
          affectedComponent = "PUERTOS LAN",
        )
    }

    // 1d. UPnP enabled
    if (telemetry.upnpExposed) {
      issues +=
        RouterIssue(
          id = "mod_upnp_enabled",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.HIGH,
          title = "UPnP (IGD) habilitado en el router",
          summary =
            "Cualquier dispositivo o aplicación en tu Wi-Fi puede abrir puertos entrantes en el firewall automáticamente sin autorización.",
          technicalEvidence =
            "Respuesta SSDP M-SEARCH detectada${telemetry.upnpLocation?.let { " → $it" } ?: ""}",
          remediationOrReason =
            "Ve a Reenvío de puertos / NAT / Avanzado en tu router y desactiva UPnP. Configura port-forwarding manual solo si es indispensable.",
          affectedComponent = "UPnP / FIREWALL",
        )
    }

    // 1e. WPS enabled
    if (telemetry.wpsEnabled == true) {
      issues +=
        RouterIssue(
          id = "mod_wps_enabled",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.HIGH,
          title = "WPS (Wi-Fi Protected Setup) activo en el punto de acceso",
          summary =
            "WPS permite emparejamiento por PIN de 8 dígitos vulnerable a ataques offline/fuerza bruta (Pixie Dust / Reaver).",
          technicalEvidence =
            "Capacidad [WPS] anunciada por BSSID ${telemetry.bssid} (${telemetry.ssid})",
          remediationOrReason =
            "Accede a Configuración Inalámbrica → WPS en el router y desactiva tanto WPS PIN como Push-Button (PBC).",
          affectedComponent = "SEGURIDAD WI-FI",
        )
    }

    // 1f. Weak Wi-Fi Encryption (Open / WEP / WPA1 / TKIP)
    val secUpper = telemetry.securityType.uppercase()
    if (
      secUpper.contains("WEP") ||
        secUpper.contains("ABIERTA") ||
        secUpper.contains("OPEN") ||
        secUpper.contains("TKIP") ||
        (secUpper.contains("WPA-PSK") && !secUpper.contains("WPA2") && !secUpper.contains("WPA3"))
    ) {
      issues +=
        RouterIssue(
          id = "mod_weak_wifi_security",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.CRITICAL,
          title = "Cifrado Wi-Fi débil o heredado (${telemetry.securityType})",
          summary =
            "El cifrado actual puede descifrarse o interceptarse fácilmente con herramientas estándar.",
          technicalEvidence = "Seguridad detectada en ${telemetry.ssid}: ${telemetry.securityType}",
          remediationOrReason =
            "Cambia el modo de seguridad inalámbrica del router a WPA2-PSK (AES/CCMP) o WPA3-SAE y asigna una contraseña de al menos 14 caracteres.",
          affectedComponent = "SEGURIDAD WI-FI",
        )
    }

    // 1g. DNS Slow or Local Gateway DNS Only (ISP DNS / High latency)
    val usesRouterAsDns = telemetry.dnsServers.any { it == telemetry.gatewayIp }
    val gwDnsMs = telemetry.gatewayDnsMs
    val extDnsMs = telemetry.externalDnsMs
    if (usesRouterAsDns && gwDnsMs != null && gwDnsMs > 75L) {
      issues +=
        RouterIssue(
          id = "mod_slow_router_dns",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.MEDIUM,
          title = "Resolución DNS lenta a través del router (${gwDnsMs} ms)",
          summary =
            "El router reenvía consultas DNS a servidores del operador con alta latencia comparado con DNS públicos optimizados.",
          technicalEvidence =
            "DNS activos: ${telemetry.dnsServers.joinToString()} | Tiempo gateway: ${gwDnsMs}ms vs 1.1.1.1: ${extDnsMs ?: "--"}ms",
          remediationOrReason =
            "En Servidor DHCP del router, cambia DNS Primario a 1.1.1.1 (Cloudflare) o 9.9.9.9 (Quad9) y Secundario a 1.0.0.1 / 8.8.8.8.",
          affectedComponent = "DNS / DHCP",
        )
    } else if (usesRouterAsDns && telemetry.dnsServers.size == 1) {
      issues +=
        RouterIssue(
          id = "mod_single_gateway_dns",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.LOW,
          title = "DNS único dependiente del reenviador del router",
          summary =
            "Solo se anuncia la IP del router como DNS; si el caché DNS del router se satura, toda la navegación se detiene.",
          technicalEvidence = "Lista DNS DHCP: ${telemetry.dnsServers.joinToString()}",
          remediationOrReason =
            "Configura al menos dos DNS rápidos y con soporte DNSSEC en el apartado DHCP del router (ej. 1.1.1.1 y 9.9.9.9).",
          affectedComponent = "DNS / DHCP",
        )
    }

    // 1h. 2.4 GHz Channel Congestion or non-orthogonal channel
    if (telemetry.frequencyMhz in 2400..2500) {
      val nonStandardChannel = telemetry.channel !in listOf(1, 6, 11)
      val congested = (telemetry.overlappingApCount ?: 0) >= 3
      if (nonStandardChannel || congested) {
        issues +=
          RouterIssue(
            id = "mod_wifi_channel_congestion",
            category = IssueCategory.MODIFIABLE,
            severity = IssueSeverity.MEDIUM,
            title = "Congestión o canal solapado en 2.4 GHz (Canal ${telemetry.channel})",
            summary =
              if (nonStandardChannel) {
                "El canal ${telemetry.channel} sufre interferencia parcial de canales adyacentes en la banda de 2.4 GHz."
              } else {
                "Se detectaron ${telemetry.overlappingApCount} redes vecinas compitiendo en el mismo espectro."
              },
            technicalEvidence =
              "Frecuencia: ${telemetry.frequencyMhz} MHz | Canal: ${telemetry.channel} | Redes cercanas: ${telemetry.overlappingApCount ?: "N/D"}",
            remediationOrReason =
              "Fija manualmente el canal de 2.4 GHz en 1, 6 u 11 (el menos saturado) con ancho de 20 MHz, o conéctate a la banda de 5 GHz si tu router la tiene activa.",
            affectedComponent = "CANAL WI-FI",
          )
      }
    }

    // 1i. High LAN latency or packet loss to gateway
    val pingAvg = telemetry.gatewayPingAvgMs
    val loss = telemetry.gatewayPacketLossPct
    if ((pingAvg != null && pingAvg > 20.0) || (loss != null && loss > 0)) {
      issues +=
        RouterIssue(
          id = "mod_lan_latency_loss",
          category = IssueCategory.MODIFIABLE,
          severity = if ((loss ?: 0) >= 10) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
          title =
            "Latencia elevada o pérdida de paquetes en enlace local (${pingAvg?.let { "%.1f ms".format(it) } ?: "--"}, ${loss ?: 0}% pérdida)",
          summary =
            "El tráfico entre tu dispositivo y la puerta de enlace sufre retrasos o descartes dentro de la propia red local.",
          technicalEvidence =
            "Ping a ${telemetry.gatewayIp}: promedio ${pingAvg?.let { "%.1f ms".format(it) } ?: "N/D"}, pérdida ${loss ?: 0}%, RSSI ${telemetry.rssiDbm ?: "N/D"} dBm",
          remediationOrReason =
            "Revisa la distancia al router, habilita WMM/QoS, cambia a un canal Wi-Fi más limpio o verifica si hay descargas saturando el buffer del router (Bufferbloat).",
          affectedComponent = "RENDIMIENTO LAN",
        )
    }

    // 1j. Missing IPv6 route
    if (!telemetry.ipv6GlobalAvailable && !telemetry.isCellularOrOffline) {
      issues +=
        RouterIssue(
          id = "mod_ipv6_disabled",
          category = IssueCategory.MODIFIABLE,
          severity = IssueSeverity.INFO,
          title = "Conectividad IPv6 global no activa en la red local",
          summary =
            "La interfaz actual solo dispone de direccionamiento IPv4 (o IPv6 link-local) hacia el router.",
          technicalEvidence = "Sin prefijo IPv6 global en interfaz ${telemetry.interfaceName.ifBlank { "activa" }}",
          remediationOrReason =
            "Verifica en Red WAN/LAN del router si puedes activar IPv6 (SLAAC/DHCPv6-PD). Si tu ISP aún no ofrece IPv6, permanecerá solo IPv4.",
          affectedComponent = "ENRUTAMIENTO IPv6",
        )
    }

    // -------------------------------------------------------------------------
    // 2. PERMANENT ISSUES (Problemas permanentes: Hardware, Firmware OEM o ISP)
    // -------------------------------------------------------------------------

    // 2a. CGNAT detected at ISP level (RFC 6598 100.64.0.0/10)
    if (telemetry.cgnatDetected) {
      issues +=
        RouterIssue(
          id = "perm_cgnat_isp",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.CRITICAL,
          title = "CGNAT (Carrier-Grade NAT) impuesto por el ISP",
          summary =
            "Tu conexión comparte una IPv4 pública con otros clientes del proveedor; el router no recibe tráfico entrante directo desde Internet.",
          technicalEvidence =
            "Salto 2 detectado en rango RFC 6598 (100.64.0.0/10): ${telemetry.hop2Ip ?: "100.64.x.x"} | IP pública: ${telemetry.publicIp ?: "N/D"}",
          remediationOrReason =
            "PERMANENTE EN ROUTER: No se puede desactivar desde la configuración del router. Requiere solicitar al ISP una IPv4 pública dedicada (o contratar IP fija / usar IPv6 / túnel VPN).",
          affectedComponent = "ISP / WAN CGNAT",
        )
    }

    // 2b. Double NAT detected (Private IP on Hop 2)
    if (telemetry.doubleNatDetected && !telemetry.cgnatDetected) {
      issues +=
        RouterIssue(
          id = "perm_double_nat",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.HIGH,
          title = "Doble NAT aguas arriba (Módem/ONT en modo router bloqueado)",
          summary =
            "El siguiente salto fuera de tu router también usa una dirección IP privada, provocando doble traducción de direcciones.",
          technicalEvidence =
            "Salto 1: ${telemetry.gatewayIp} → Salto 2 (privado RFC1918): ${telemetry.hop2Ip}",
          remediationOrReason =
            "PERMANENTE EN ESTE ROUTER: Cambiar ajustes aquí no elimina el NAT superior. Si el salto 2 es una ONT del ISP bloqueada, debes pedir al ISP poner la ONT en modo Bridge.",
          affectedComponent = "TOPOLOGÍA WAN",
        )
    }

    // 2c. Legacy Wi-Fi Hardware Standard (802.11n / Wi-Fi 4 or older, 2.4 GHz only)
    val stdUpper = telemetry.wifiStandard.uppercase()
    if (
      stdUpper.contains("LEGACY") ||
        stdUpper.contains("802.11B") ||
        stdUpper.contains("802.11G") ||
        (stdUpper.contains("WI-FI 4") && telemetry.frequencyMhz in 2400..2500)
    ) {
      issues +=
        RouterIssue(
          id = "perm_legacy_wifi_hardware",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.HIGH,
          title = "Limitación física de radio Wi-Fi (${telemetry.wifiStandard})",
          summary =
            "El punto de acceso opera bajo estándar heredado sin soporte físico para Wi-Fi 5/6/7 ni modulación de alta densidad.",
          technicalEvidence =
            "Estándar reportado por kernel/driver: ${telemetry.wifiStandard} @ ${telemetry.frequencyMhz} MHz (Ancho ${telemetry.channelWidthMhz} MHz)",
          remediationOrReason =
            "PERMANENTE (HARDWARE): El chipset inalámbrico del router no soporta estándares modernos ni canales de 80/160 MHz. Requiere sustituir el equipo.",
          affectedComponent = "RADIO HARDWARE",
        )
    }

    // 2d. Hardware lacks WPA3-SAE / PMF support
    if (
      telemetry.pmfSupported == false &&
        !secUpper.contains("WPA3") &&
        telemetry.ssid != "No disponible" &&
        !secUpper.contains("DESCONOCIDO")
    ) {
      issues +=
        RouterIssue(
          id = "perm_no_wpa3_pmf",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.MEDIUM,
          title = "Sin soporte de hardware/firmware para WPA3-SAE ni PMF",
          summary =
            "El router no anuncia capacidades SAE ni Management Frame Protection (802.11w), dejando la red expuesta a paquetes de desautenticación.",
          technicalEvidence =
            "Capabilities BSSID ${telemetry.bssid}: sin flags [SAE] ni [MFPC/MFPR] en beacon",
          remediationOrReason =
            "PERMANENTE SIN NUEVO FIRMWARE: Muchos routers antiguos o bloqueados por ISP nunca reciben soporte WPA3/PMF; requiere hardware compatible o firmware alternativo (OpenWrt) si el bootloader no está cerrado.",
          affectedComponent = "FIRMWARE / CHIPSET",
        )
    }

    // 2e. ISP-Locked OEM Hardware + TR-069 Remote Management
    val tr069Open = telemetry.openPorts.any { it.port == 7547 && it.isOpen }
    if (telemetry.isIspOemVendor || tr069Open) {
      issues +=
        RouterIssue(
          id = "perm_isp_locked_cpe",
          category = IssueCategory.PERMANENT,
          severity = if (tr069Open) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
          title = "Router OEM gestionado/bloqueado por el ISP${if (tr069Open) " (TR-069 activo)" else ""}",
          summary =
            "El hardware corresponde a un equipo provisto por operador con firmware cerrado y/o puerto de aprovisionamiento remoto TR-069.",
          technicalEvidence =
            "Fabricante OUI: ${telemetry.routerVendor} (${telemetry.gatewayMac}) | Puerto 7547 TR-069: ${if (tr069Open) "ABIERTO" else "Cerrado/Filtrado"}",
          remediationOrReason =
            "PERMANENTE (FIRMWARE ISP): El operador mantiene control del firmware, actualizaciones y políticas TR-069; el usuario no puede flashear firmware libre ni desbloquear funciones ocultas.",
          affectedComponent = "FIRMWARE / OEM",
        )
    }

    // 2f. Obsolete Embedded Web Server Signature (EoL Firmware)
    val bannerLower = telemetry.httpServerBanner.lowercase()
    if (
      bannerLower.contains("rompager") ||
        bannerLower.contains("boa/") ||
        bannerLower.contains("goahead") ||
        bannerLower.contains("micro_httpd")
    ) {
      issues +=
        RouterIssue(
          id = "perm_eol_embedded_server",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.CRITICAL,
          title = "Servidor web embebido obsoleto / EoL (${telemetry.httpServerBanner})",
          summary =
            "El firmware usa una pila HTTP heredada asociada históricamente a routers sin soporte de parches de seguridad.",
          technicalEvidence = "Cabecera HTTP Server de ${telemetry.gatewayIp}: ${telemetry.httpServerBanner}",
          remediationOrReason =
            "PERMANENTE (FIN DE SOPORTE): Estos servidores embebidos suelen formar parte de firmware sin mantenimiento oficial; la única mitigación definitiva es reemplazar el router.",
          affectedComponent = "FIRMWARE / OEM",
        )
    }

    // 2g. Upstream ISP backbone degradation (Hop 2 RTT high while Hop 1 LAN fast)
    val hop2Rtt = telemetry.hop2RttMs
    if (
      pingAvg != null &&
        pingAvg < 8.0 &&
        hop2Rtt != null &&
        hop2Rtt > 55.0
    ) {
      issues +=
        RouterIssue(
          id = "perm_isp_backbone_latency",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.MEDIUM,
          title = "Congestión en primer salto troncal del ISP (${"%.1f".format(hop2Rtt)} ms)",
          summary =
            "Tu red local responde rápido (${"%.1f".format(pingAvg)} ms), pero el nodo de acceso del proveedor presenta alta latencia.",
          technicalEvidence =
            "Salto 1 (${telemetry.gatewayIp}): ${"%.1f".format(pingAvg)} ms → Salto 2 (${telemetry.hop2Ip}): ${"%.1f".format(hop2Rtt)} ms",
          remediationOrReason =
            "PERMANENTE (INFRAESTRUCTURA ISP): Ocurre fuera de tu domicilio (saturación de nodo HFC/GPON o enrutamiento del operador). Ningún ajuste del router local lo reduce.",
          affectedComponent = "RED TRONCAL ISP",
        )
    }

    // 2h. Privilege limitation notice if running without Shizuku or Root
    if (privilege == ActivePrivilege.STANDARD_UNPRIVILEGED) {
      issues +=
        RouterIssue(
          id = "perm_unprivileged_visibility",
          category = IssueCategory.PERMANENT,
          severity = IssueSeverity.INFO,
          title = "Auditoría limitada por falta de acceso Shizuku o Root",
          summary =
            "Android restringe el acceso a tablas ARP (/proc/net/arp), dumpsys wifi, banderas WPS/PMF y métricas de saltos ICMP sin privilegios.",
          technicalEvidence = "Modo actual: ${privilege.label}",
          remediationOrReason =
            "Autoriza Shizuku o concede acceso Root (su) para desbloquear la inspección profunda de router y chipset.",
          affectedComponent = "PERMISOS ANDROID",
          requiresPrivilegedProbe = true,
        )
    }

    // Compute health score (100 minus weighted non-info penalties)
    val totalPenalty =
      issues
        .filter { it.severity != IssueSeverity.INFO }
        .sumOf { it.severity.weight }
    val healthScore = max(0, 100 - totalPenalty)

    val sorted =
      issues.sortedWith(
        compareBy<RouterIssue> { it.severity.ordinal }
          .thenBy { it.category.ordinal }
          .thenBy { it.title }
      )
    return sorted to healthScore
  }
}
