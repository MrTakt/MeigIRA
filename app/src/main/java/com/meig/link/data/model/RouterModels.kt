package com.meig.link.data.model

import com.google.gson.annotations.SerializedName

data class MgdbRequest(
    val keys: List<String>
)

data class MgdbResponse(
    val retcode: Int = -1,
    val data: Map<String, Any?>? = null
)

data class SimpleRetcodeResponse(
    val retcode: Int = -1
)

data class LoginRequest(
    val username: String,
    val password: String
)

data class LoginInfoResponse(
    val retcode: Int = -1,
    val loginStatus: Int = 0,
    val loginAlias: String? = null,
    @SerializedName("login_ipaddr") val loginIpAddr: String? = null,
    @SerializedName("login_mac") val loginMac: String? = null
)

data class HostsInfoResponse(
    val retcode: Int = -1,
    val data: HostsInfoData? = null
)

data class HostsInfoData(
    @SerializedName("rt_hosts_count") val count: Int = 0,
    @SerializedName("rt_hosts_list") val list: List<HostDto> = emptyList()
)

data class HostDto(
    @SerializedName("rt_hosts_type") val type: String = "",
    @SerializedName("rt_hosts_hostname") val hostname: String = "",
    @SerializedName("rt_hosts_mac") val mac: String = "",
    @SerializedName("rt_hosts_ip") val ip: String = "",
    @SerializedName("rt_hosts_wifi_ap_index") val wifiApIndex: Int = 0,
    @SerializedName("rt_hosts_ssid") val ssid: String = "",
    @SerializedName("rt_hosts_uptime") val uptimeSec: Long = 0,
    @SerializedName("rt_hosts_online_time") val onlineTime: String = "",
    @SerializedName("rt_hosts_lease_time") val leaseTimeSec: Long = 0,
    @SerializedName("rt_hosts_block_status") val blockStatus: String = "unblock"
)

data class ClientRssiResponse(
    val retcode: Int = -1,
    val data: ClientRssiData? = null
)

data class ClientRssiData(
    @SerializedName("wifi_rssi_count") val count: Int = 0,
    @SerializedName("wifi_rssi_list") val list: List<ClientRssiDto> = emptyList()
)

data class ClientRssiDto(
    @SerializedName("mac_addr") val macAddr: String = "",
    val rssi: Int = -100,
    @SerializedName("wifi_band") val wifiBand: String = ""
)

data class BlockHostRequest(
    @SerializedName("rt_obj_opt_type") val optType: String,
    @SerializedName("rt_obj_value_info") val valueInfo: String
)

data class DataSwitchRequest(
    @SerializedName("dialup_dataswitch") val dataSwitch: String
)

data class RoamSwitchRequest(
    @SerializedName("dialup_roamswitch") val roamSwitch: String
)

data class UpnpConfigRequest(
    @SerializedName("rt_upnp_switch") val upnpSwitch: String
)

data class WpsConnectRequest(
    @SerializedName("wifi_wps_mode") val mode: String = "pbc",
    @SerializedName("wifi_wps_pin_value") val pinValue: String? = null
)

data class LanguageRequest(
    val language: String
)

// Domain UI Models
data class RfMetrics(
    val rsrpDbm: Float? = null,
    val rsrqDb: Float? = null,
    val sinrDb: Float? = null,
    val rssiDbm: Float? = null,
    val band: String = "-",
    val pci: String = "-",
    val cellId: String = "-"
)

data class ConnectedDevice(
    val hostname: String,
    val ip: String,
    val mac: String,
    val type: String,
    val ssid: String,
    val band: String,
    val rssiDbm: Int?,
    val uptimeSec: Long,
    val isBlocked: Boolean
)

data class WifiBandConfig(
    val index: Int,
    val freqLabel: String,
    val enabled: Boolean,
    val ssid: String,
    val password: String,
    val security: String,
    val isVisible: Boolean,
    val maxClients: Int,
    val channel: String,
    val bandwidth: String
)

data class RouterDashboardState(
    val deviceTitle: String = "5G CPE",
    val operatorName: String = "-",
    val networkMode: String = "nr5g",
    val signalLevel: String = "-",
    val simStatus: String = "-",
    val dialupStatus: String = "disconnected",
    val internetMode: String = "mobile_data",
    val roamingStatus: String = "off",
    val caStatus: String = "off",
    val wifiWorkStatus: String = "open",
    val dataSwitchOn: Boolean = true,
    val roamSwitchOn: Boolean = false,
    val upnpEnabled: Boolean = false,
    val smsUnreadCount: Int = 0,
    val fotaStatus: String = "",
    val uptimeSec: Long = 0,
    val wanIp: String = "-",
    val lanGateway: String = "192.168.1.1",
    val dhcpRange: String = "192.168.1.100 - 192.168.1.200",
    val dnsServers: String = "-",
    val txBytesPerSec: Long = 0,
    val rxBytesPerSec: Long = 0,
    val totalDataUsedBytes: Long = 0,
    val dailyUsageBytes: List<Long> = emptyList(),
    val languageCode: String = "id_id",
    val rfMetrics: RfMetrics = RfMetrics(),
    val devices: List<ConnectedDevice> = emptyList(),
    val wifi5g: WifiBandConfig = WifiBandConfig(0, "5G", false, "", "", "wpa_wpa2", true, 16, "36", "40M"),
    val wifi24g: WifiBandConfig = WifiBandConfig(1, "2.4G", true, "", "", "wpa_wpa2", true, 16, "11", "20M"),
    val wpsStatus: String = "wps_idle",
    val isDemoMode: Boolean = false
)
