package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BatteryNotifier
import com.example.data.SettingsRepository
import com.example.hardware.CornixBleManager
import com.example.hardware.CornixUsbManager
import com.example.model.AppSettings
import com.example.model.BleStatus
import com.example.model.CORNIX_BT_SLOTS
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CornixKeymap
import com.example.model.TelemetrySnapshot
import com.example.model.UsbStatus
import com.example.protocol.CornixLayout
import com.example.protocol.CornixProtocol
import com.example.ui.theme.CornixColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CornixUiState(
    val usbStatus: UsbStatus = UsbStatus(),
    val bleStatus: BleStatus = BleStatus(),
    val telemetry: TelemetrySnapshot? = null,
    val settings: AppSettings = AppSettings(),
    val keymap: CornixKeymap = CornixLayout.defaultCornixKeymap(),
    val selectedLayer: Int = 0,
    val followActiveLayer: Boolean = true,
    val isLoadingKeymap: Boolean = false,
    val statusNotice: String? = null,
    val lastCheckedAt: String = "--:--:--",
    val showBleSheet: Boolean = false,
) {
    val effectiveLeftBatteryPct: Int?
        get() = telemetry?.leftBatPct ?: bleStatus.batteryPercent

    val effectiveRightBatteryPct: Int?
        get() = telemetry?.rightBatPct

    val canSendHardwareCommands: Boolean
        get() = usbStatus.isHealthConnected || bleStatus.hasAppService

    val canReadLiveKeymap: Boolean
        get() = usbStatus.isVialAvailable || bleStatus.hasAppService
}

class CornixViewModel(application: Application) : AndroidViewModel(application) {

    private val usbManager = CornixUsbManager(application)
    private val bleManager = CornixBleManager(application)
    private val settingsRepo = SettingsRepository(application)
    private val notifier = BatteryNotifier(application)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(CornixUiState())
    val uiState: StateFlow<CornixUiState> = _uiState.asStateFlow()

    /** The keyboard forgets the charging lamp brightness on power-off, so it is sent once per BLE connection */
    private var chargeLampSyncedOverBle = false

    init {
        usbManager.start()
        connectBondedBle()

        viewModelScope.launch {
            val savedKeymap = settingsRepo.loadSavedKeymap()
            _uiState.update { it.copy(keymap = savedKeymap, lastCheckedAt = nowText()) }
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collectLatest { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }

        viewModelScope.launch {
            usbManager.usbStatus.collectLatest { usb ->
                val wasConnected = _uiState.value.usbStatus.isHealthConnected
                _uiState.update { state ->
                    state.copy(
                        usbStatus = usb,
                        telemetry = if (!usb.isHealthConnected && !state.bleStatus.hasAppService) null else state.telemetry,
                        lastCheckedAt = nowText(),
                    )
                }
                if (!wasConnected && usb.isHealthConnected) {
                    syncSavedHardwareConfig()
                }
            }
        }

        viewModelScope.launch {
            bleManager.bleStatus.collectLatest { ble ->
                _uiState.update { state ->
                    state.copy(
                        bleStatus = ble,
                        telemetry = if (!state.usbStatus.isHealthConnected && !ble.hasAppService) null else state.telemetry,
                        lastCheckedAt = nowText(),
                    )
                }
                if (!ble.hasAppService) chargeLampSyncedOverBle = false
                evaluateLowBattery()
            }
        }

        viewModelScope.launch {
            merge(usbManager.telemetry, bleManager.telemetry).collectLatest { snap ->
                _uiState.update { state ->
                    val nextLayer = if (state.followActiveLayer && snap.activeLayer in 0 until CORNIX_LAYER_COUNT) {
                        snap.activeLayer
                    } else {
                        state.selectedLayer
                    }
                    state.copy(
                        telemetry = snap,
                        selectedLayer = nextLayer,
                        lastCheckedAt = nowText(),
                    )
                }
                syncChargeLampOverBle()
                evaluateLowBattery()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        usbManager.stop()
        bleManager.stopScan()
        bleManager.disconnect()
    }

    fun hasBlePermissions(): Boolean = bleManager.hasBlePermissions()
    fun requiredBlePermissions(): Array<String> = bleManager.requiredPermissions()

    fun refreshAll() {
        usbManager.scanAndConnect(requestPermissionIfNeeded = true)
        connectBondedBle()
        bleManager.refreshNow()
        _uiState.update { it.copy(lastCheckedAt = nowText()) }
    }

    /** Shows the paired keyboard without asking the user to pick it. Does nothing without BLE permission. */
    fun connectBondedBle() {
        bleManager.refreshBondedDevices()
        bleManager.connectBondedCornix()
    }

    fun connectUsb() {
        usbManager.scanAndConnect(requestPermissionIfNeeded = true)
    }

    fun openBleSheet() {
        bleManager.refreshBondedDevices()
        _uiState.update { it.copy(showBleSheet = true) }
        if (bleManager.hasBlePermissions()) {
            bleManager.startScan()
        }
    }

    fun closeBleSheet() {
        bleManager.stopScan()
        _uiState.update { it.copy(showBleSheet = false) }
    }

    fun startBleScan() {
        bleManager.startScan()
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectBleDevice(address: String) {
        bleManager.connect(address)
        _uiState.update { it.copy(showBleSheet = false) }
    }

    fun disconnectBle() {
        bleManager.disconnect()
    }

    fun selectLayer(layer: Int) {
        if (layer in 0 until CORNIX_LAYER_COUNT) {
            _uiState.update { it.copy(selectedLayer = layer) }
        }
    }

    fun toggleFollowActiveLayer() {
        _uiState.update { state ->
            val next = !state.followActiveLayer
            val active = state.telemetry?.activeLayer
            state.copy(
                followActiveLayer = next,
                selectedLayer = if (next && active != null && active in 0 until CORNIX_LAYER_COUNT) {
                    active
                } else {
                    state.selectedLayer
                },
            )
        }
    }

    fun readLiveKeymap() {
        if (_uiState.value.isLoadingKeymap) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingKeymap = true, statusNotice = "実機からキーマップを読込中...") }
            val result = when {
                _uiState.value.usbStatus.isVialAvailable -> usbManager.readKeymapOverVial()
                _uiState.value.bleStatus.hasAppService -> bleManager.readKeymapOverBle()
                else -> Result.failure(
                    IllegalStateException("Cornix が未接続です。BLE での読込には health-0.14 以降のファームウェアが必要です。.vil ファイル読込も利用できます"),
                )
            }
            result.onSuccess { km ->
                settingsRepo.saveKeymap(km)
                _uiState.update {
                    it.copy(
                        keymap = km,
                        isLoadingKeymap = false,
                        statusNotice = "実機からキーマップを読み込みました",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingKeymap = false,
                        statusNotice = err.message ?: "キーマップ読込に失敗しました",
                    )
                }
            }
        }
    }

    fun importVilFile(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingKeymap = true, statusNotice = "Vial ファイルを解析中...") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val fileName = resolveFileName(uri) ?: "keymap.vil"
                    val content = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("ファイルを読み込めませんでした")
                    CornixLayout.parseVilJson(content, fileName).getOrThrow()
                }
            }
            result.onSuccess { km ->
                settingsRepo.saveKeymap(km)
                _uiState.update {
                    it.copy(
                        keymap = km,
                        isLoadingKeymap = false,
                        statusNotice = "${km.sourceLabel} を読み込みました",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingKeymap = false,
                        statusNotice = "読込失敗: ${err.message}",
                    )
                }
            }
        }
    }

    fun resetKeymapToDefault() {
        viewModelScope.launch {
            val def = CornixLayout.defaultCornixKeymap()
            settingsRepo.saveKeymap(def)
            _uiState.update {
                it.copy(
                    keymap = def,
                    statusNotice = "標準レイアウト (keyboard.toml) に戻しました",
                )
            }
        }
    }

    fun setOutputMode(mode: Int) {
        dispatchHardwarePacket(CornixProtocol.cmdSetConnectionType(mode))
    }

    fun switchBtProfile(profile: Int) {
        dispatchHardwarePacket(CornixProtocol.cmdSetBleProfile(profile, switchToBle = true))
    }

    fun setCentralDelayMs(ms: Int) {
        val clamped = ms.coerceIn(0, 20)
        updateSettings { it.copy(centralDelayMs = clamped) }
        dispatchHardwarePacket(CornixProtocol.cmdSetCentralDelay(clamped))
    }

    fun setLedBrightness(brightness: Int) {
        val clamped = brightness.coerceIn(0, 100)
        val flags = _uiState.value.settings.ledFlags
        updateSettings { it.copy(ledBrightness = clamped) }
        dispatchHardwarePacket(CornixProtocol.cmdSetLedConfig(clamped, flags, preview = 0))
    }

    fun setChargeBrightness(brightness: Int) {
        val clamped = brightness.coerceIn(0, 100)
        updateSettings { it.copy(chargeBrightness = clamped) }
        dispatchHardwarePacket(chargeLampPacket(clamped))
    }

    /** Changes the charging lamp only: the packet repeats the other LED settings the keyboard has now. */
    private fun chargeLampPacket(brightness: Int): ByteArray {
        val st = _uiState.value
        return CornixProtocol.cmdSetLedConfig(
            brightness = st.telemetry?.ledBrightness ?: st.settings.ledBrightness,
            flags = st.telemetry?.ledFlags ?: st.settings.ledFlags,
            chargeBrightness = brightness,
        )
    }

    private fun syncChargeLampOverBle() {
        val st = _uiState.value
        if (chargeLampSyncedOverBle || st.usbStatus.isHealthConnected || !st.bleStatus.hasAppService) return
        chargeLampSyncedOverBle = true
        viewModelScope.launch {
            val brightness = settingsRepo.settingsFlow.first().chargeBrightness ?: return@launch
            dispatchHardwarePacket(chargeLampPacket(brightness))
        }
    }

    fun toggleLedFlag(bit: Int) {
        val nextFlags = _uiState.value.settings.ledFlags xor bit
        val brightness = _uiState.value.settings.ledBrightness
        updateSettings { it.copy(ledFlags = nextFlags) }
        dispatchHardwarePacket(CornixProtocol.cmdSetLedConfig(brightness, nextFlags, preview = 0))
    }

    fun previewLed(mode: Int) {
        val s = _uiState.value.settings
        dispatchHardwarePacket(CornixProtocol.cmdSetLedConfig(s.ledBrightness, s.ledFlags, preview = mode))
    }

    fun updateBtSlotName(index: Int, name: String) {
        if (index !in 0 until CORNIX_BT_SLOTS) return
        updateSettings { s ->
            val list = s.btNames.toMutableList()
            list[index] = name
            s.copy(btNames = list)
        }
    }

    fun updateLayerName(index: Int, name: String) {
        if (index !in 0 until CORNIX_LAYER_COUNT) return
        updateSettings { s ->
            val list = s.layerNames.toMutableList()
            list[index] = name
            s.copy(layerNames = list)
        }
    }

    fun cycleLayerColor(index: Int) {
        if (index !in 0 until CORNIX_LAYER_COUNT) return
        updateSettings { s ->
            val list = s.layerColors.toMutableList()
            list[index] = (list[index] + 1) % CornixColors.LayerPalette.size
            s.copy(layerColors = list)
        }
    }

    fun toggleLowBatteryNotify(enabled: Boolean) {
        updateSettings { it.copy(notifyLowBattery = enabled) }
    }

    fun updateLowBatteryThreshold(threshold: Int) {
        updateSettings { it.copy(lowBatteryThreshold = threshold.coerceIn(5, 50)) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = updated) }
        viewModelScope.launch { settingsRepo.saveSettings(updated) }
    }

    private fun dispatchHardwarePacket(packet: ByteArray) {
        if (_uiState.value.usbStatus.isHealthConnected) {
            usbManager.sendCommand(packet)
        } else if (_uiState.value.bleStatus.hasAppService) {
            viewModelScope.launch {
                val ok = bleManager.sendCommandOverBle(packet)
                if (!ok) {
                    _uiState.update { it.copy(statusNotice = "BLE 経由のコマンド送信に失敗しました") }
                }
            }
        } else {
            _uiState.update { it.copy(statusNotice = "USB OTG または BLE (health-0.14 以降) で接続すると送信できます") }
        }
    }

    private suspend fun syncSavedHardwareConfig() {
        // The UI state may still hold the defaults right after launch
        val s = settingsRepo.settingsFlow.first()
        usbManager.sendCommand(CornixProtocol.cmdSetCentralDelay(s.centralDelayMs))
        usbManager.sendCommand(
            CornixProtocol.cmdSetLedConfig(s.ledBrightness, s.ledFlags, chargeBrightness = s.chargeBrightness),
        )
    }

    private fun evaluateLowBattery() {
        val st = _uiState.value
        notifier.evaluate(
            enabled = st.settings.notifyLowBattery,
            threshold = st.settings.lowBatteryThreshold,
            leftPct = st.effectiveLeftBatteryPct,
            rightPct = st.effectiveRightBatteryPct,
        )
    }

    private fun resolveFileName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun nowText(): String = timeFmt.format(Date())
}
