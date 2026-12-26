package com.meig.link.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meig.link.data.api.HashMode
import com.meig.link.data.model.ConnectedDevice
import com.meig.link.data.model.RouterDashboardState
import com.meig.link.data.model.WifiBandConfig
import com.meig.link.data.repository.RouterRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AppUiState(
    val isAuthenticated: Boolean = false,
    val isLoading: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val dashboard: RouterDashboardState = RouterDashboardState()
)

class MainViewModel(
    private val repository: RouterRepository = RouterRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    fun login(
        gatewayUrl: String,
        username: String,
        password: String,
        hashMode: HashMode,
        customUserHex: String?,
        customPassHex: String?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val res = repository.login(
                baseUrl = gatewayUrl,
                username = username,
                password = password,
                hashMode = hashMode,
                customUserHex = customUserHex,
                customPassHex = customPassHex
            )
            res.onSuccess {
                _uiState.update { it.copy(isAuthenticated = true, isLoading = false, error = null) }
                startPolling()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = err.message ?: "Gagal terhubung ke router."
                    )
                }
            }
        }
    }

    fun enterDemoMode() {
        val demo = repository.enableDemoMode()
        _uiState.update {
            it.copy(
                isAuthenticated = true,
                isLoading = false,
                error = null,
                dashboard = demo
            )
        }
        startPolling()
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                repository.refreshDashboard()
                    .onSuccess { state ->
                        if (repository.isDemoMode) {
                            // Variasi kecil trafik agar grafik mode demo terasa hidup
                            val jitterTx = (30_000L..65_000L).random()
                            val jitterRx = (1_800_000L..4_200_000L).random()
                            _uiState.update { current ->
                                current.copy(
                                    dashboard = current.dashboard.copy(
                                        txBytesPerSec = jitterTx,
                                        rxBytesPerSec = jitterRx,
                                        isDemoMode = true
                                    )
                                )
                            }
                        } else {
                            _uiState.update { it.copy(dashboard = state) }
                        }
                    }
                    .onFailure { err ->
                        if (!repository.isDemoMode) {
                            _uiState.update { it.copy(error = err.message) }
                        }
                    }
                delay(3_000L) // Sama dengan interval polling 3 detik di web UI MeiG
            }
        }
    }

    fun toggleDataSwitch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDataSwitch(enabled)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(dataSwitchOn = enabled),
                            message = if (enabled) "Data seluler diaktifkan" else "Data seluler dimatikan"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun toggleRoamSwitch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setRoamSwitch(enabled)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(roamSwitchOn = enabled),
                            message = if (enabled) "Roaming diaktifkan" else "Roaming dimatikan"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun toggleUpnp(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUpnpEnabled(enabled)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(upnpEnabled = enabled),
                            message = if (enabled) "UPnP diaktifkan" else "UPnP dimatikan"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun saveWifiConfig(config: WifiBandConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.saveWifiBand(config)
                .onSuccess {
                    _uiState.update {
                        val updated = if (config.index == 0) {
                            it.dashboard.copy(wifi5g = config)
                        } else {
                            it.dashboard.copy(wifi24g = config)
                        }
                        it.copy(
                            isLoading = false,
                            dashboard = updated,
                            message = "Pengaturan Wi-Fi ${config.freqLabel} tersimpan"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun toggleBlockDevice(device: ConnectedDevice) {
        val nextBlocked = !device.isBlocked
        viewModelScope.launch {
            repository.setDeviceBlocked(device, nextBlocked)
                .onSuccess {
                    _uiState.update { state ->
                        val updatedDevices = state.dashboard.devices.map { d ->
                            if (d.mac == device.mac) d.copy(isBlocked = nextBlocked) else d
                        }
                        state.copy(
                            dashboard = state.dashboard.copy(devices = updatedDevices),
                            message = if (nextBlocked) "${device.hostname} diblokir" else "Blokir ${device.hostname} dibuka"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun triggerWps() {
        viewModelScope.launch {
            repository.startWps()
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(wpsStatus = "wps_connecting"),
                            message = "WPS aktif. Tekan tombol WPS di perangkat klien."
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun changeLanguage(langCode: String) {
        viewModelScope.launch {
            repository.setLanguage(langCode)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(languageCode = langCode),
                            message = "Bahasa router diperbarui"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun clearStatistics() {
        viewModelScope.launch {
            repository.clearStatistics()
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dashboard = it.dashboard.copy(totalDataUsedBytes = 0L),
                            message = "Statistik penggunaan data direset"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun rebootRouter() {
        viewModelScope.launch {
            repository.reboot()
                .onSuccess {
                    _uiState.update {
                        it.copy(message = "Perintah restart dikirim. Tunggu ±1–2 menit.")
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
        }
    }

    fun logout() {
        pollingJob?.cancel()
        viewModelScope.launch {
            repository.logout()
            _uiState.value = AppUiState()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }
}
