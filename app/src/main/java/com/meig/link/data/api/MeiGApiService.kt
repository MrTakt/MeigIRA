package com.meig.link.data.api

import com.meig.link.data.model.BlockHostRequest
import com.meig.link.data.model.ClientRssiResponse
import com.meig.link.data.model.DataSwitchRequest
import com.meig.link.data.model.HostsInfoResponse
import com.meig.link.data.model.LanguageRequest
import com.meig.link.data.model.LoginInfoResponse
import com.meig.link.data.model.LoginRequest
import com.meig.link.data.model.MgdbRequest
import com.meig.link.data.model.MgdbResponse
import com.meig.link.data.model.RoamSwitchRequest
import com.meig.link.data.model.SimpleRetcodeResponse
import com.meig.link.data.model.UpnpConfigRequest
import com.meig.link.data.model.WpsConnectRequest
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST

/**
 * Seluruh endpoint di bawah ini terverifikasi langsung dari tangkapan HAR MeiG 5G CPE (`192.168.1.1.har`).
 */
interface MeiGApiService {

    @GET("goform/x_csrf_token")
    suspend fun fetchCsrfToken(): ResponseBody

    @Headers("Content-Type: application/x-mgdata")
    @POST("goform/sync")
    suspend fun sync(@Body body: RequestBody): ResponseBody

    @POST("goform/login")
    suspend fun login(@Body request: LoginRequest): SimpleRetcodeResponse

    @POST("goform/get_login_info")
    suspend fun getLoginInfo(): LoginInfoResponse

    @POST("goform/get_mgdb_params")
    suspend fun getPublicMgdbParams(@Body request: MgdbRequest): MgdbResponse

    @POST("goform/set_current_language")
    suspend fun setLanguage(@Body request: LanguageRequest): SimpleRetcodeResponse

    @POST("config/global/config.xml")
    suspend fun getGlobalConfigXml(): ResponseBody

    @POST("action/get_mgdb_params")
    suspend fun getMgdbParams(@Body request: MgdbRequest): MgdbResponse

    @POST("action/router_get_hosts_info")
    suspend fun getHostsInfo(): HostsInfoResponse

    @POST("action/wifi_get_client_rssi")
    suspend fun getClientRssi(): ClientRssiResponse

    @POST("action/mnet_get_ca_list")
    suspend fun getCaList(): MgdbResponse

    @POST("action/wifi_set_basic_params")
    suspend fun setWifiBasicParams(@Body params: Map<String, String>): SimpleRetcodeResponse

    @POST("action/router_set_hosts_block_sta_params")
    suspend fun setHostBlockStatus(@Body request: BlockHostRequest): SimpleRetcodeResponse

    @POST("action/dialup_set_dataswitch")
    suspend fun setDataSwitch(@Body request: DataSwitchRequest): SimpleRetcodeResponse

    @POST("action/dialup_set_roamswitch")
    suspend fun setRoamSwitch(@Body request: RoamSwitchRequest): SimpleRetcodeResponse

    @POST("action/router_set_upnp_cfg_params")
    suspend fun setUpnpConfig(@Body request: UpnpConfigRequest): SimpleRetcodeResponse

    @POST("action/wifi_wps_connect")
    suspend fun startWpsConnect(@Body request: WpsConnectRequest): SimpleRetcodeResponse

    @POST("action/statistics_clear_dsflow")
    suspend fun clearDataStatistics(@Body empty: Map<String, String> = emptyMap()): SimpleRetcodeResponse

    @GET("action/reboot")
    suspend fun reboot(): SimpleRetcodeResponse

    @POST("action/logout")
    suspend fun logout(): SimpleRetcodeResponse
}
