package com.example.scanner

data class VendorInfo(val name: String, val isIspOem: Boolean)

object OuiVendorLookup {
  private val ouiMap: Map<String, VendorInfo> =
    mapOf(
      // QEMU / Android Emulator virtual router
      "52:54:00" to VendorInfo("QEMU / Virtual Gateway", false),
      "02:00:00" to VendorInfo("Virtual / Locally Administered", false),
      // ISP-locked CPE / ONT manufacturers
      "00:1E:10" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "00:25:9E" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "00:46:4B" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "28:6E:D4" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "48:46:FB" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "70:72:3C" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "AC:85:3D" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "D4:6A:A8" to VendorInfo("Huawei Technologies (ISP CPE)", true),
      "00:19:C6" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "00:22:93" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "34:4B:50" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "54:22:F8" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "78:96:82" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "9C:D2:4B" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "D4:37:D7" to VendorInfo("ZTE Corporation (ISP CPE)", true),
      "00:1F:9F" to VendorInfo("Technicolor / Thomson (ISP CPE)", true),
      "00:26:44" to VendorInfo("Technicolor / Thomson (ISP CPE)", true),
      "10:13:31" to VendorInfo("Technicolor / Vantiva (ISP CPE)", true),
      "58:98:35" to VendorInfo("Technicolor / Vantiva (ISP CPE)", true),
      "C4:EA:1D" to VendorInfo("Technicolor / Vantiva (ISP CPE)", true),
      "00:19:70" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "18:62:2C" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "44:D4:54" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "68:A3:78" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "A4:3E:51" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "E4:5D:51" to VendorInfo("Sagemcom Broadband (ISP CPE)", true),
      "00:23:69" to VendorInfo("Sercomm / Cisco-Linksys", true),
      "2C:30:33" to VendorInfo("Sercomm Corporation (ISP CPE)", true),
      "48:57:02" to VendorInfo("Sercomm Corporation (ISP CPE)", true),
      "70:4F:57" to VendorInfo("Sercomm Corporation (ISP CPE)", true),
      "90:1A:CA" to VendorInfo("Sercomm Corporation (ISP CPE)", true),
      "00:08:27" to VendorInfo("MitraStar / Askey (ISP CPE)", true),
      "60:31:97" to VendorInfo("MitraStar Technology (ISP CPE)", true),
      "B4:A5:AC" to VendorInfo("MitraStar Technology (ISP CPE)", true),
      "E0:41:36" to VendorInfo("MitraStar Technology (ISP CPE)", true),
      "00:15:A3" to VendorInfo("Arris Group (ISP Cable Modem)", true),
      "00:1D:CE" to VendorInfo("Arris Group (ISP Cable Modem)", true),
      "20:3D:66" to VendorInfo("Arris Group (ISP Cable Modem)", true),
      "80:C6:AB" to VendorInfo("Arris Group (ISP Cable Modem)", true),
      "B0:77:AC" to VendorInfo("Arris / CommScope (ISP CPE)", true),
      "00:26:5A" to VendorInfo("Hitron Technologies (ISP CPE)", true),
      "5C:B0:66" to VendorInfo("Hitron Technologies (ISP CPE)", true),
      "C8:6C:87" to VendorInfo("Hitron Technologies (ISP CPE)", true),
      "00:1E:69" to VendorInfo("Nokia / Alcatel-Lucent ONT", true),
      "30:B5:C2" to VendorInfo("FiberHome Telecommunication (ISP ONT)", true),
      "A0:F4:79" to VendorInfo("FiberHome Telecommunication (ISP ONT)", true),
      // Consumer / Prosumer Routers
      "00:27:19" to VendorInfo("TP-Link Technologies", false),
      "14:CC:20" to VendorInfo("TP-Link Technologies", false),
      "50:C7:BF" to VendorInfo("TP-Link Technologies", false),
      "60:E3:27" to VendorInfo("TP-Link Technologies", false),
      "98:DA:C4" to VendorInfo("TP-Link Technologies", false),
      "B0:95:75" to VendorInfo("TP-Link Technologies", false),
      "C0:25:E9" to VendorInfo("TP-Link Technologies", false),
      "E8:DE:27" to VendorInfo("TP-Link Technologies", false),
      "00:1E:8C" to VendorInfo("ASUSTek Computer", false),
      "04:92:26" to VendorInfo("ASUSTek Computer", false),
      "1C:87:2C" to VendorInfo("ASUSTek Computer", false),
      "2C:FD:A1" to VendorInfo("ASUSTek Computer", false),
      "50:46:5D" to VendorInfo("ASUSTek Computer", false),
      "AC:9E:17" to VendorInfo("ASUSTek Computer", false),
      "F8:32:E4" to VendorInfo("ASUSTek Computer", false),
      "00:1F:33" to VendorInfo("Netgear", false),
      "20:4E:7F" to VendorInfo("Netgear", false),
      "44:94:FC" to VendorInfo("Netgear", false),
      "9C:3D:CF" to VendorInfo("Netgear", false),
      "C4:04:15" to VendorInfo("Netgear", false),
      "00:0C:42" to VendorInfo("MikroTik Routerboard", false),
      "4C:5E:0C" to VendorInfo("MikroTik Routerboard", false),
      "6C:3B:6B" to VendorInfo("MikroTik Routerboard", false),
      "B8:69:F4" to VendorInfo("MikroTik Routerboard", false),
      "DC:2C:6E" to VendorInfo("MikroTik Routerboard", false),
      "00:27:22" to VendorInfo("Ubiquiti Inc.", false),
      "18:E8:29" to VendorInfo("Ubiquiti Inc.", false),
      "24:5A:4C" to VendorInfo("Ubiquiti Inc.", false),
      "74:83:C2" to VendorInfo("Ubiquiti Inc.", false),
      "F0:9F:C2" to VendorInfo("Ubiquiti Inc.", false),
      "00:1B:11" to VendorInfo("D-Link Corporation", false),
      "1C:7E:E5" to VendorInfo("D-Link Corporation", false),
      "C8:BE:19" to VendorInfo("D-Link Corporation", false),
      "00:18:F8" to VendorInfo("Cisco-Linksys", false),
      "14:91:82" to VendorInfo("Belkin / Linksys", false),
      "C0:56:27" to VendorInfo("Belkin / Linksys", false),
      "28:6C:07" to VendorInfo("Xiaomi Communications", false),
      "34:CE:00" to VendorInfo("Xiaomi Communications", false),
      "64:09:80" to VendorInfo("Xiaomi Communications", false),
      "C8:3A:35" to VendorInfo("Tenda Technology", false),
      "D8:32:14" to VendorInfo("Tenda Technology", false),
      "54:AF:97" to VendorInfo("Google / Nest WiFi", false),
      "F4:F5:D8" to VendorInfo("Google / Nest WiFi", false),
    )

  fun lookup(macAddress: String?): VendorInfo {
    if (macAddress.isNullOrBlank()) return VendorInfo("Desconocido", false)
    val normalized = macAddress.trim().uppercase().replace("-", ":")
    if (normalized.length < 8) return VendorInfo("Desconocido", false)
    val prefix = normalized.substring(0, 8)
    ouiMap[prefix]?.let { return it }

    // Locally administered bit check (2nd hex digit in 2, 6, A, E)
    val secondChar = normalized.getOrNull(1)
    if (secondChar in listOf('2', '6', 'A', 'E')) {
      return VendorInfo("MAC Virtual / Privada (LAA)", false)
    }
    return VendorInfo("Fabricante OUI ($prefix)", false)
  }
}
