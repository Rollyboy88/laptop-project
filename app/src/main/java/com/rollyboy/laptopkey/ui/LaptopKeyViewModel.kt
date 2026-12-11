package com.rollyboy.laptopkey.ui

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rollyboy.laptopkey.data.LaptopConfig
import com.rollyboy.laptopkey.data.SettingsRepository
import com.rollyboy.laptopkey.network.CompanionClient
import com.rollyboy.laptopkey.network.CompanionResult
import com.rollyboy.laptopkey.network.LaptopLockState
import com.rollyboy.laptopkey.network.WakeOnLanSender
import com.rollyboy.laptopkey.security.BiometricHelper
import com.rollyboy.laptopkey.security.BiometricResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LaptopKeyUiState(
    val config: LaptopConfig = LaptopConfig(),
    val lockState: LaptopLockState = LaptopLockState.LOCKED,
    val isBusy: Boolean = false,
    val statusDetail: String = "",
    val detectedUsername: String = "",
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val bannerNeedsSettings: Boolean = false,
    val showSettings: Boolean = false,
    val showRemote: Boolean = false,
    val remoteKeyboardOpen: Boolean = false,
    val lastLatencyMs: Long? = null
)

class LaptopKeyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application)

    private val _uiState = MutableStateFlow(
        LaptopKeyUiState(config = repository.config.value)
    )
    val uiState: StateFlow<LaptopKeyUiState> = _uiState.asStateFlow()

    private var wakePollJob: Job? = null

    init {
        viewModelScope.launch {
            repository.config.collect { cfg ->
                _uiState.update { it.copy(config = cfg) }
            }
        }
        refreshStatus(silent = true)
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
        refreshStatus(silent = true)
    }

    fun openMouseRemote() {
        _uiState.update { it.copy(showRemote = true, remoteKeyboardOpen = false) }
        refreshStatus(silent = true)
    }

    fun openKeyboardRemote() {
        _uiState.update { it.copy(showRemote = true, remoteKeyboardOpen = true) }
        refreshStatus(silent = true)
    }

    fun toggleRemoteKeyboard() {
        _uiState.update { it.copy(remoteKeyboardOpen = !it.remoteKeyboardOpen) }
    }

    fun closeRemote() {
        _uiState.update { it.copy(showRemote = false) }
        refreshStatus(silent = true)
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null, bannerNeedsSettings = false) }
    }

    fun generateSecret(): String = repository.generatePairingSecret()

    fun saveConfig(newConfig: LaptopConfig) {
        repository.saveConfig(newConfig)
        showBanner("Settings saved", isError = false)
    }

    fun refreshStatus(silent: Boolean = false) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            _uiState.update {
                it.copy(
                    lockState = LaptopLockState.LOCKED,
                    statusDetail = "Demo ready • Set IP & MAC in Settings",
                    lastLatencyMs = null
                )
            }
            return
        }

        viewModelScope.launch {
            val status = CompanionClient.fetchStatus(
                ip = cfg.laptopIp,
                port = cfg.companionPort,
                secret = cfg.pairingSecret
            )
            _uiState.update {
                it.copy(
                    lockState = status.lockState,
                    statusDetail = status.detail,
                    detectedUsername = status.username.ifBlank { it.detectedUsername },
                    lastLatencyMs = if (status.lockState != LaptopLockState.OFFLINE) status.latencyMs else null
                )
            }
            if (!silent) {
                val msg = when (status.lockState) {
                    LaptopLockState.LOCKED -> "Laptop online (${status.latencyMs}ms) • Locked"
                    LaptopLockState.UNLOCKED -> "Laptop online (${status.latencyMs}ms) • Unlocked"
                    LaptopLockState.OFFLINE -> status.detail.ifBlank { "Laptop offline or companion not running" }
                    LaptopLockState.WAKING -> "Laptop waking up..."
                }
                showBanner(msg, isError = status.lockState == LaptopLockState.OFFLINE)
            }
        }
    }

    fun powerOn() {
        val cfg = repository.config.value
        if (cfg.macAddress.isBlank()) {
            showBanner(
                "Add your laptop MAC address in Settings to send Wake-on-LAN.",
                isError = true,
                needsSettings = true
            )
            return
        }

        wakePollJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, lockState = LaptopLockState.WAKING) }
            when (val res = WakeOnLanSender.sendMagicPacket(cfg.macAddress, cfg.broadcastIp, cfg.laptopIp)) {
                is WakeOnLanSender.Result.Success -> {
                    _uiState.update { it.copy(isBusy = false) }
                    showBanner("Wake-on-LAN sent to ${res.formattedMac}", isError = false)
                    startWakePolling()
                }
                is WakeOnLanSender.Result.Failure -> {
                    _uiState.update { it.copy(isBusy = false, lockState = LaptopLockState.OFFLINE) }
                    showBanner(res.message, isError = true, needsSettings = true)
                }
            }
        }
    }

    private fun startWakePolling() {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) return
        wakePollJob = viewModelScope.launch {
            repeat(8) {
                delay(2500)
                val status = CompanionClient.fetchStatus(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret)
                if (status.lockState != LaptopLockState.OFFLINE) {
                    _uiState.update {
                        it.copy(
                            lockState = status.lockState,
                            statusDetail = status.detail,
                            detectedUsername = status.username.ifBlank { it.detectedUsername },
                            lastLatencyMs = status.latencyMs
                        )
                    }
                    showBanner("${cfg.deviceName} is online!", isError = false)
                    return@launch
                }
            }
            _uiState.update { it.copy(lockState = LaptopLockState.OFFLINE) }
        }
    }

    fun unlockWithFingerprint(activity: FragmentActivity) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            showBanner(
                "Add your laptop IP & Pairing Secret in Settings first.",
                isError = true,
                needsSettings = true
            )
            return
        }

        viewModelScope.launch {
            if (cfg.requireBiometric) {
                when (val auth = BiometricHelper.authenticate(
                    activity = activity,
                    title = "Unlock ${cfg.deviceName}",
                    subtitle = "Touch fingerprint sensor to unlock your laptop"
                )) {
                    BiometricResult.Success -> Unit
                    BiometricResult.Cancelled -> return@launch
                    is BiometricResult.Error -> {
                        showBanner(auth.message, isError = true)
                        return@launch
                    }
                    is BiometricResult.Unavailable -> {
                        showBanner(auth.message, isError = true)
                        return@launch
                    }
                }
            }

            _uiState.update { it.copy(isBusy = true) }
            val result = CompanionClient.sendUnlock(
                ip = cfg.laptopIp,
                port = cfg.companionPort,
                secret = cfg.pairingSecret,
                windowsUsername = cfg.windowsUsername,
                windowsPassword = cfg.windowsPassword
            )
            _uiState.update { it.copy(isBusy = false) }
            when (result) {
                is CompanionResult.Ok -> {
                    _uiState.update {
                        it.copy(lockState = result.lockState ?: LaptopLockState.UNLOCKED)
                    }
                    showBanner(result.message, isError = false)
                }
                is CompanionResult.Error -> {
                    if (result.lockState != null) {
                        _uiState.update { it.copy(lockState = result.lockState) }
                    }
                    showBanner(result.message, isError = true)
                }
            }
        }
    }

    fun unlockWithTypedPassword(password: String) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            showBanner("Set Laptop IP in Settings first.", isError = true, needsSettings = true)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = CompanionClient.sendUnlock(
                ip = cfg.laptopIp,
                port = cfg.companionPort,
                secret = cfg.pairingSecret,
                windowsUsername = cfg.windowsUsername,
                windowsPassword = password
            )
            _uiState.update { it.copy(isBusy = false) }
            when (result) {
                is CompanionResult.Ok -> {
                    _uiState.update {
                        it.copy(lockState = result.lockState ?: LaptopLockState.UNLOCKED)
                    }
                    showBanner(result.message, isError = false)
                }
                is CompanionResult.Error -> {
                    if (result.lockState != null) {
                        _uiState.update { it.copy(lockState = result.lockState) }
                    }
                    showBanner(result.message, isError = true)
                }
            }
        }
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            showBanner("Set Laptop IP in Settings to use Remote Keyboard.", isError = true, needsSettings = true)
            return
        }
        viewModelScope.launch {
            when (val res = CompanionClient.sendText(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret, text)) {
                is CompanionResult.Ok -> Unit
                is CompanionResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun sendKey(keyCode: String) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            showBanner("Set Laptop IP in Settings to send keys.", isError = true, needsSettings = true)
            return
        }
        viewModelScope.launch {
            when (val res = CompanionClient.sendKey(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret, keyCode)) {
                is CompanionResult.Ok -> {
                    if (res.lockState != null) {
                        _uiState.update { it.copy(lockState = res.lockState) }
                    }
                    if (keyCode == "LOCK" || keyCode == "SLEEP") {
                        showBanner(res.message, isError = false)
                    }
                }
                is CompanionResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    fun moveMouse(dx: Int, dy: Int) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank() || (dx == 0 && dy == 0)) return
        viewModelScope.launch {
            CompanionClient.sendMouseMoveUdp(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret, dx, dy)
        }
    }

    fun scrollMouse(dy: Int) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank() || dy == 0) return
        viewModelScope.launch {
            CompanionClient.sendMouseScrollUdp(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret, dy)
        }
    }

    fun clickMouse(button: String, doubleClick: Boolean = false) {
        val cfg = repository.config.value
        if (cfg.laptopIp.isBlank()) {
            showBanner("Set Laptop IP in Settings to use Mouse.", isError = true, needsSettings = true)
            return
        }
        viewModelScope.launch {
            when (val res = CompanionClient.sendMouseClick(cfg.laptopIp, cfg.companionPort, cfg.pairingSecret, button, doubleClick)) {
                is CompanionResult.Ok -> Unit
                is CompanionResult.Error -> showBanner(res.message, isError = true)
            }
        }
    }

    suspend fun testConnection(candidate: LaptopConfig): String {
        val status = CompanionClient.fetchStatus(
            ip = candidate.laptopIp,
            port = candidate.companionPort,
            secret = candidate.pairingSecret
        )
        return when (status.lockState) {
            LaptopLockState.LOCKED -> "Connected to ${status.hostname.ifBlank { candidate.laptopIp }} (${status.latencyMs}ms) • Locked"
            LaptopLockState.UNLOCKED -> "Connected to ${status.hostname.ifBlank { candidate.laptopIp }} (${status.latencyMs}ms) • Unlocked"
            else -> "Offline: ${status.detail}"
        }
    }

    private fun showBanner(message: String, isError: Boolean, needsSettings: Boolean = false) {
        _uiState.update {
            it.copy(
                bannerMessage = message,
                bannerIsError = isError,
                bannerNeedsSettings = needsSettings
            )
        }
    }
}
