package com.example

import com.example.model.ActivePrivilege
import com.example.model.IssueCategory
import com.example.model.PortProbeResult
import com.example.model.RouterTelemetry
import com.example.scanner.OuiVendorLookup
import com.example.scanner.RouterDiagnosticRules
import com.example.scanner.RouterScannerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterDiagnosticRulesTest {

  @Test
  fun evaluatesModifiableAndPermanentIssuesSeparately() {
    val telemetry =
      RouterTelemetry(
        gatewayIp = "192.168.1.1",
        gatewayMac = "00:1E:10:AA:BB:CC",
        routerVendor = "Huawei Technologies (ISP CPE)",
        isIspOemVendor = true,
        httpServerBanner = "RomPager/4.07 UPnP/1.0",
        localIp = "192.168.1.50",
        interfaceName = "wlan0",
        ssid = "Casa_24G",
        bssid = "00:1E:10:AA:BB:CD",
        frequencyMhz = 2437,
        channel = 6,
        wifiStandard = "Wi-Fi 4 (802.11n)",
        securityType = "WPA-PSK (Obsoleto)",
        wpsEnabled = true,
        pmfSupported = false,
        dnsServers = listOf("192.168.1.1"),
        gatewayDnsMs = 110L,
        externalDnsMs = 18L,
        gatewayPingAvgMs = 3.2,
        gatewayPacketLossPct = 0,
        ipv6GlobalAvailable = false,
        upnpExposed = true,
        cgnatDetected = true,
        hop2Ip = "100.64.12.1",
        hop2RttMs = 28.0,
        openPorts =
          listOf(
            PortProbeResult(23, "Telnet", true, "Texto plano"),
            PortProbeResult(80, "HTTP", true, "Sin cifrar"),
            PortProbeResult(443, "HTTPS", false, "Cerrado"),
            PortProbeResult(7547, "TR-069", true, "ISP CWMP"),
          ),
      )

    val (issues, score) =
      RouterDiagnosticRules.evaluate(telemetry, ActivePrivilege.SHIZUKU_ADB)

    val modifiable = issues.filter { it.category == IssueCategory.MODIFIABLE }
    val permanent = issues.filter { it.category == IssueCategory.PERMANENT }

    assertTrue(modifiable.any { it.id == "mod_insecure_legacy_ports" })
    assertTrue(modifiable.any { it.id == "mod_http_admin_unencrypted" })
    assertTrue(modifiable.any { it.id == "mod_upnp_enabled" })
    assertTrue(modifiable.any { it.id == "mod_wps_enabled" })
    assertTrue(modifiable.any { it.id == "mod_weak_wifi_security" })
    assertTrue(modifiable.any { it.id == "mod_slow_router_dns" })

    assertTrue(permanent.any { it.id == "perm_cgnat_isp" })
    assertTrue(permanent.any { it.id == "perm_legacy_wifi_hardware" })
    assertTrue(permanent.any { it.id == "perm_no_wpa3_pmf" })
    assertTrue(permanent.any { it.id == "perm_isp_locked_cpe" })
    assertTrue(permanent.any { it.id == "perm_eol_embedded_server" })
    assertFalse(permanent.any { it.id == "perm_unprivileged_visibility" })
    assertTrue(score < 50)
  }

  @Test
  fun identifiesCgnatAndPrivateIpv4RangesAccurately() {
    assertTrue(RouterScannerEngine.isCgnatIpv4("100.64.0.1"))
    assertTrue(RouterScannerEngine.isCgnatIpv4("100.127.255.254"))
    assertFalse(RouterScannerEngine.isCgnatIpv4("100.63.255.254"))
    assertFalse(RouterScannerEngine.isCgnatIpv4("8.8.8.8"))

    assertTrue(RouterScannerEngine.isPrivateIpv4("192.168.0.1"))
    assertTrue(RouterScannerEngine.isPrivateIpv4("10.0.0.1"))
    assertTrue(RouterScannerEngine.isPrivateIpv4("172.16.5.1"))
    assertFalse(RouterScannerEngine.isPrivateIpv4("172.32.0.1"))
  }

  @Test
  fun identifiesIspOemVendorsViaOuiLookup() {
    val huawei = OuiVendorLookup.lookup("00:1e:10:11:22:33")
    assertTrue(huawei.isIspOem)
    assertEquals("Huawei Technologies (ISP CPE)", huawei.name)

    val asus = OuiVendorLookup.lookup("AC:9E:17:01:02:03")
    assertFalse(asus.isIspOem)
  }
}
