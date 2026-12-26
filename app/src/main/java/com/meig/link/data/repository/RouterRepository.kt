package com.meig.link.data.repository

import com.meig.link.data.api.CsrfSessionInterceptor
import com.meig.link.data.api.HashMode
import com.meig.link.data.api.InMemoryCookieJar
import com.meig.link.data.api.LoginHasher
import com.meig.link.data.api.MeiGApiService
import com.meig.link.data.api.RfSignalParser
import com.meig.link.data.api.RouterSessionStore
import com.meig.link.data.model.BlockHostRequest
import com.meig.link.data.model.ConnectedDevice
import com.meig.link.data.model.DataSwitchRequest
import com.meig.link.data.model.LanguageRequest
import com.meig.link.data.model.LoginRequest
import com.meig.link.data.model.MgdbRequest
import com.meig.link.data.model.RfMetrics
import com.meig.link.data.model.RoamSwitchRequest
import com.meig.link.data.model.RouterDashboardState
import com.meig.link.data.model.UpnpConfigRequest
import com.meig.link.data.model.WifiBandConfig
import com.meig.link.data.model.WpsConnectRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class RouterRepository {
    private val cookieJar = InMemoryCookieJar()
    private val sessionStore = RouterSessionStore()
    private var api: MeiGApiService? = null
    private var currentBaseUrl: String = "http://192.168.1.1/"
    var isDemoMode: Boolean = false
        private set

    private fun buildClient(baseUrl: String): MeiGApiService {
        val normalized = baseUrl.trim().removeSuffix("/") + "/"
        if (api != null && currentBaseUrl == normalized) return api!!

        val okHttp = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(CsrfSessionInterceptor(sessionStore))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        currentBaseUrl = normalized
        api = retrofit.create(MeiGApiService::class.java)
        return api!!
    }

    suspend fun login(
        baseUrl: String,
        username: String,
        password: String,
        hashMode: HashMode,
        customUserHex: String? = null,
        customPassHex: String? = null
    ): Result<Unit> = runCatching {
        isDemoMode = false
        sessionStore.clear()
        cookieJar.clear()
        val service = buildClient(baseUrl)

        // 1. Ambil CSRF token awal (jika belum ada)
        service.fetchCsrfToken()

        // 2. Sinkronisasi kunci sementara & rotasi token
        service.sync("".toRequestBody("application/x-mgdata".toMediaType()))

        // 3. Login ke /goform/login
        val hashedUser = LoginHasher.hash(username, hashMode, customUserHex)
        val hashedPass = LoginHasher.hash(password, hashMode, customPassHex)
        val resp = service.login(LoginRequest(hashedUser, hashedPass))
        if (resp.retcode != 0) {
            throw IllegalStateException("Login ditolak oleh router (kode: ${resp.retcode})")
        }
    }

    fun enableDemoMode(): RouterDashboardState {
        isDemoMode = true
        return demoState()
    }

    suspend fun refreshDashboard(): Result<RouterDashboardState> = runCatching {
        if (isDemoMode) return@runCatching demoState()

        val service = api ?: throw IllegalStateException("Belum terhubung ke router.")

        val statusKeys = listOf(
            "fota_curr_istatus", "wifi_work_status", "mnet_sim_status",
            "rt_internet_mode", "mnet_sig_level", "mnet_roam_status",
            "mnet_operator_name", "mnet_sysmode", "dialup_dial_status",
            "sms_unread_count", "rt_eth_conn_info", "mnet_ca_status"
        )
        val rfKeys = listOf(
            "mnet_rsrp", "mnet_rssi", "mnet_rsrq", "mnet_sinr", "mnet_snr",
            "mnet_wnw_pci", "mnet_wnw_band", "mnet_wnw_cellid"
        )
        val trafficKeys = listOf(
            "statistics_tx_bytes_rate", "statistics_rx_bytes_rate",
            "statistics_data_used",
            "statistics_days_ago_0", "statistics_days_ago_1", "statistics_days_ago_2",
            "statistics_days_ago_3", "statistics_days_ago_4", "statistics_days_ago_5",
            "statistics_days_ago_6"
        )
        val sysKeys = listOf(
            "device_uptime", "rt_wwan_conn_info",
            "dialup_dataswitch", "dialup_roamswitch", "rt_upnp_switch",
            "rt_dhcp_v4_gw", "rt_dhcp_v4_start", "rt_dhcp_v4_end", "rt_dhcp_dns_addr",
            "wifi_wps_status"
        )
        val wifiKeys = listOf(
            "wifi_freq_0", "wifi_state_0", "wifi_ssid_0", "wifi_security_0",
            "xmg_wifi_psk_0", "wifi_broadcast_ssid_0", "wifi_max_client_0",
            "wifi_channel_0", "wifi_bandwidth_0",
            "wifi_freq_1", "wifi_state_1", "wifi_ssid_1", "wifi_security_1",
            "xmg_wifi_psk_1", "wifi_broadcast_ssid_1", "wifi_max_client_1",
            "wifi_channel_1", "wifi_bandwidth_1"
        )

        val statusData = service.getMgdbParams(MgdbRequest(statusKeys)).data.toStringMap()
        val rfData = service.getMgdbParams(MgdbRequest(rfKeys)).data.toStringMap()
        val trafficData = service.getMgdbParams(MgdbRequest(trafficKeys)).data.toStringMap()
        val sysData = service.getMgdbParams(MgdbRequest(sysKeys)).data.toStringMap()
        val wifiData = service.getMgdbParams(MgdbRequest(wifiKeys)).data.toStringMap()
        val langData = runCatching {
            service.getPublicMgdbParams(MgdbRequest(listOf("webs_language"))).data.toStringMap()
        }.getOrDefault(emptyMap())

        val hostsResp = runCatching { service.getHostsInfo() }.getOrNull()
        val rssiResp = runCatching { service.getClientRssi() }.getOrNull()

        val rssiByMac = rssiResp?.data?.list.orEmpty().associateBy { it.macAddr.lowercase() }
        val devices = hostsResp?.data?.list.orEmpty().map { host ->
            val rssiItem = rssiByMac[host.mac.lowercase()]
            ConnectedDevice(
                hostname = host.hostname.ifBlank { "Perangkat" },
                ip = host.ip,
                mac = host.mac,
                type = host.type,
                ssid = host.ssid,
                band = rssiItem?.wifiBand?.takeIf { it.isNotBlank() } ?: if (host.wifiApIndex == 0) "5g" else "2.4g",
                rssiDbm = rssiItem?.rssi,
                uptimeSec = host.uptimeSec,
                isBlocked = host.blockStatus.equals("block", ignoreCase = true)
            )
        }

        val networkMode = statusData["mnet_sysmode"].orEmpty().ifBlank { "nr5g" }
        val wwanParts = sysData["rt_wwan_conn_info"].orEmpty().split(",")
        val wanIp = wwanParts.getOrNull(3).orEmpty().ifBlank { "-" }
        val dhcpStart = sysData["rt_dhcp_v4_start"].orEmpty().ifBlank { "192.168.1.100" }
        val dhcpEnd = sysData["rt_dhcp_v4_end"].orEmpty().ifBlank { "192.168.1.200" }

        val dailyUsage = (6 downTo 0).map { day ->
            trafficData["statistics_days_ago_$day"]?.toLongOrNull() ?: 0L
        }

        RouterDashboardState(
            deviceTitle = "5G CPE",
            operatorName = statusData["mnet_operator_name"].orEmpty().ifBlank { "-" },
            networkMode = networkMode,
            signalLevel = statusData["mnet_sig_level"].orEmpty(),
            simStatus = statusData["mnet_sim_status"].orEmpty(),
            dialupStatus = statusData["dialup_dial_status"].orEmpty(),
            internetMode = statusData["rt_internet_mode"].orEmpty(),
            roamingStatus = statusData["mnet_roam_status"].orEmpty(),
            caStatus = statusData["mnet_ca_status"].orEmpty(),
            wifiWorkStatus = statusData["wifi_work_status"].orEmpty(),
            dataSwitchOn = sysData["dialup_dataswitch"].equals("on", ignoreCase = true),
            roamSwitchOn = sysData["dialup_roamswitch"].equals("on", ignoreCase = true),
            upnpEnabled = sysData["rt_upnp_switch"].equals("enable", ignoreCase = true),
            smsUnreadCount = statusData["sms_unread_count"]?.toIntOrNull() ?: 0,
            fotaStatus = statusData["fota_curr_istatus"].orEmpty(),
            uptimeSec = sysData["device_uptime"]?.toLongOrNull() ?: 0L,
            wanIp = wanIp,
            lanGateway = sysData["rt_dhcp_v4_gw"].orEmpty().ifBlank { "192.168.1.1" },
            dhcpRange = "$dhcpStart - $dhcpEnd",
            dnsServers = sysData["rt_dhcp_dns_addr"].orEmpty().ifBlank { "-" },
            txBytesPerSec = trafficData["statistics_tx_bytes_rate"]?.toLongOrNull() ?: 0L,
            rxBytesPerSec = trafficData["statistics_rx_bytes_rate"]?.toLongOrNull() ?: 0L,
            totalDataUsedBytes = trafficData["statistics_data_used"]?.toLongOrNull() ?: 0L,
            dailyUsageBytes = dailyUsage,
            languageCode = langData["webs_language"].orEmpty().ifBlank { "id_id" },
            rfMetrics = RfSignalParser.parse(networkMode, rfData),
            devices = devices,
            wifi5g = WifiBandConfig(
                index = 0,
                freqLabel = "5G",
                enabled = wifiData["wifi_state_0"] == "ap_enable",
                ssid = wifiData["wifi_ssid_0"].orEmpty(),
                password = wifiData["wifi_psk_0"].orEmpty(),
                security = wifiData["wifi_security_0"].orEmpty().ifBlank { "wpa_wpa2" },
                isVisible = wifiData["wifi_broadcast_ssid_0"] != "hidden",
                maxClients = wifiData["wifi_max_client_0"]?.toIntOrNull() ?: 16,
                channel = wifiData["wifi_channel_0"].orEmpty().ifBlank { "36" },
                bandwidth = wifiData["wifi_bandwidth_0"].orEmpty().ifBlank { "40M" }
            ),
            wifi24g = WifiBandConfig(
                index = 1,
                freqLabel = "2.4G",
                enabled = wifiData["wifi_state_1"] == "ap_enable",
                ssid = wifiData["wifi_ssid_1"].orEmpty(),
                password = wifiData["wifi_psk_1"].orEmpty(),
                security = wifiData["wifi_security_1"].orEmpty().ifBlank { "wpa_wpa2" },
                isVisible = wifiData["wifi_broadcast_ssid_1"] != "hidden",
                maxClients = wifiData["wifi_max_client_1"]?.toIntOrNull() ?: 16,
                channel = wifiData["wifi_channel_1"].orEmpty().ifBlank { "11" },
                bandwidth = wifiData["wifi_bandwidth_1"].orEmpty().ifBlank { "20M" }
            ),
            wpsStatus = sysData["wifi_wps_status"].orEmpty().ifBlank { "wps_idle" },
            isDemoMode = false
        )
    }

    suspend fun saveWifiBand(config: WifiBandConfig): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val service = api ?: throw IllegalStateException("Belum terhubung.")
        val i = config.index
        val payload = mapOf(
            "wifi_freq_$i" to if (i == 0) "5g" else "2.4g",
            "wifi_state_$i" to if (config.enabled) "ap_enable" else "ap_disable",
            "wifi_ssid_$i" to config.ssid,
            "wifi_security_$i" to config.security,
            "wifi_psk_$i" to config.password,
            "wifi_broadcast_ssid_$i" to if (config.isVisible) "visible" else "hidden"
        )
        val res = service.setWifiBasicParams(payload)
        if (res.retcode != 0) throw IllegalStateException("Gagal menyimpan Wi-Fi (kode: ${res.retcode})")
    }

    suspend fun setDeviceBlocked(device: ConnectedDevice, block: Boolean): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val service = api ?: throw IllegalStateException("Belum terhubung.")
        val status = if (block) "block" else "unblock"
        val res = service.setHostBlockStatus(
            BlockHostRequest(
                optType = "add",
                valueInfo = "0,${device.mac},${device.hostname},$status"
            )
        )
        if (res.retcode != 0) throw IllegalStateException("Gagal mengubah akses perangkat (kode: ${res.retcode})")
    }

    suspend fun setDataSwitch(enabled: Boolean): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.setDataSwitch(DataSwitchRequest(if (enabled) "on" else "off"))
        if (res.retcode != 0) throw IllegalStateException("Gagal mengubah data seluler.")
    }

    suspend fun setRoamSwitch(enabled: Boolean): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.setRoamSwitch(RoamSwitchRequest(if (enabled) "on" else "off"))
        if (res.retcode != 0) throw IllegalStateException("Gagal mengubah roaming.")
    }

    suspend fun setUpnpEnabled(enabled: Boolean): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.setUpnpConfig(UpnpConfigRequest(if (enabled) "enable" else "disable"))
        if (res.retcode != 0) throw IllegalStateException("Gagal mengubah UPnP.")
    }

    suspend fun startWps(): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.startWpsConnect(WpsConnectRequest(mode = "pbc"))
        if (res.retcode != 0) throw IllegalStateException("Gagal memulai WPS.")
    }

    suspend fun setLanguage(langCode: String): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.setLanguage(LanguageRequest(langCode))
        if (res.retcode != 0) throw IllegalStateException("Gagal mengubah bahasa.")
    }

    suspend fun clearStatistics(): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.clearDataStatistics()
        if (res.retcode != 0) throw IllegalStateException("Gagal mereset statistik data.")
    }

    suspend fun reboot(): Result<Unit> = runCatching {
        if (isDemoMode) return@runCatching
        val res = api!!.reboot()
        if (res.retcode != 0) throw IllegalStateException("Gagal memulai ulang router.")
    }

    suspend fun logout() {
        if (!isDemoMode) {
            runCatching { api?.logout() }
        }
        isDemoMode = false
        sessionStore.clear()
        cookieJar.clear()
    }

    private fun Map<String, Any?>?.toStringMap(): Map<String, String> {
        if (this == null) return emptyMap()
        return mapValues { (_, v) ->
            when (v) {
                null -> ""
                is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
                else -> v.toString()
            }
        }
    }

    private fun demoState(): RouterDashboardState = RouterDashboardState(
        deviceTitle = "5G CPE (Demo)",
        operatorName = "5G Operator",
        networkMode = "nr5g",
        signalLevel = "perfect",
        simStatus = "ready",
        dialupStatus = "connected",
        internetMode = "mobile_data",
        roamingStatus = "off",
        caStatus = "on",
        wifiWorkStatus = "open",
        dataSwitchOn = true,
        roamSwitchOn = false,
        upnpEnabled = true,
        smsUnreadCount = 0,
        fotaStatus = "no new version",
        uptimeSec = 123456L,
        wanIp = "10.20.30.40",
        lanGateway = "192.168.1.1",
        dhcpRange = "192.168.1.100 - 192.168.1.200",
        dnsServers = "94.140.14.14, 94.140.15.15",
        txBytesPerSec = 42_500L,
        rxBytesPerSec = 2_840_000L,
        totalDataUsedBytes = 128_500_000_000L,
        dailyUsageBytes = listOf(
            8_400_000_000L, 12_100_000_000L, 9_800_000_000L,
            15_300_000_000L, 11_600_000_000L, 14_200_000_000L, 10_900_000_000L
        ),
        languageCode = "id_id",
        rfMetrics = RfMetrics(
            rsrpDbm = -82.0f,
            rsrqDb = -11.0f,
            sinrDb = 12.5f,
            rssiDbm = -68.0f,
            band = "n50",
            pci = "137",
            cellId = "DEMO-CELL-01"
        ),
        devices = listOf(
            ConnectedDevice("Laptop-Kerja", "192.168.1.101", "AA:BB:CC:11:22:01", "wifi", "MeiG-5G", "5g", -54, 48200, false),
            ConnectedDevice("Ponsel-Pribadi", "192.168.1.102", "AA:BB:CC:11:22:02", "wifi", "MeiG-2.4G", "2.4g", -61, 18400, false),
            ConnectedDevice("Smart-TV", "192.168.1.103", "AA:BB:CC:11:22:03", "wifi", "MeiG-5G", "5g", -66, 9500, false),
            ConnectedDevice("Tablet-Tamu", "192.168.1.104", "AA:BB:CC:11:22:04", "wifi", "MeiG-2.4G", "2.4g", -73, 2100, true)
        ),
        wifi5g = WifiBandConfig(0, "5G", true, "MeiG-5G", "DemoPass5G", "wpa2_wpa3", true, 16, "36", "80M"),
        wifi24g = WifiBandConfig(1, "2.4G", true, "MeiG-2.4G", "DemoPass24G", "wpa_wpa2", true, 16, "11", "20M"),
        wpsStatus = "wps_idle",
        isDemoMode = true
    )
}
