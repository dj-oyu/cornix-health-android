package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BleDeviceCandidate
import com.example.model.BleStatus
import com.example.model.CORNIX_COLS
import com.example.model.CORNIX_ENCODER_COUNT
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CORNIX_ROWS
import com.example.model.CornixKeymap
import com.example.model.EncoderMapping
import com.example.model.TelemetrySnapshot
import com.example.protocol.CornixProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real Android BLE GATT client for Cornix keyboard:
 * - Discovers paired & advertising Cornix BLE devices
 * - Reads & subscribes to Standard BLE Battery Service (0x180F / 0x2A19)
 * - Probes Vial BLE HID Service (0x1812 / 0x2A4D) for live custom telemetry & keymap reads when exposed
 */
class CornixBleManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gattTxMutex = Mutex()

    private val _bleStatus = MutableStateFlow(BleStatus())
    val bleStatus: StateFlow<BleStatus> = _bleStatus.asStateFlow()

    private val _telemetry = MutableSharedFlow<TelemetrySnapshot>(replay = 1, extraBufferCapacity = 16)
    val telemetry: SharedFlow<TelemetrySnapshot> = _telemetry.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var batteryChar: BluetoothGattCharacteristic? = null
    private var vialNotifyChar: BluetoothGattCharacteristic? = null
    private var vialWriteChar: BluetoothGattCharacteristic? = null
    private var pendingVialResponse: CompletableDeferred<ByteArray>? = null
    private var scanStopJob: Job? = null

    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        val bt = adapter
        if (bt == null) {
            _bleStatus.update { it.copy(isBluetoothAvailable = false, isBluetoothEnabled = false) }
            return
        }
        val enabled = bt.isEnabled
        if (!hasBlePermissions()) {
            _bleStatus.update {
                it.copy(
                    isBluetoothAvailable = true,
                    isBluetoothEnabled = enabled,
                )
            }
            return
        }

        val bonded = runCatching { bt.bondedDevices.orEmpty() }.getOrDefault(emptySet())
            .filter { dev ->
                val name = dev.name.orEmpty()
                dev.type != BluetoothDevice.DEVICE_TYPE_CLASSIC ||
                    name.contains("cornix", ignoreCase = true)
            }
            .map { dev ->
                BleDeviceCandidate(
                    name = dev.name?.takeIf { it.isNotBlank() } ?: "BLE デバイス",
                    address = dev.address,
                    rssi = null,
                    isBonded = true,
                )
            }
            .sortedByDescending { it.name.contains("cornix", ignoreCase = true) }

        _bleStatus.update { state ->
            val merged = (bonded + state.discoveredDevices).distinctBy { it.address }
                .sortedWith(
                    compareByDescending<BleDeviceCandidate> { it.name.contains("cornix", ignoreCase = true) }
                        .thenByDescending { it.isBonded },
                )
            state.copy(
                isBluetoothAvailable = true,
                isBluetoothEnabled = enabled,
                discoveredDevices = merged,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val bt = adapter
        if (bt == null) {
            _bleStatus.update { it.copy(isBluetoothAvailable = false, error = "Bluetooth 非対応端末です") }
            return
        }
        if (!bt.isEnabled) {
            _bleStatus.update { it.copy(isBluetoothEnabled = false, error = "端末の Bluetooth をオンにしてください") }
            return
        }
        if (!hasBlePermissions()) {
            _bleStatus.update { it.copy(error = "Bluetooth 権限が必要です") }
            return
        }

        refreshBondedDevices()
        val scanner = bt.bluetoothLeScanner ?: run {
            _bleStatus.update { it.copy(error = "BLE スキャナーを利用できません") }
            return
        }

        stopScan()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(null, settings, scanCallback)
            _bleStatus.update { it.copy(isScanning = true, error = null) }
            scanStopJob = scope.launch {
                delay(10_000L)
                stopScan()
            }
        }.onFailure { err ->
            _bleStatus.update { it.copy(isScanning = false, error = "スキャン開始失敗: ${err.message}") }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanStopJob?.cancel()
        scanStopJob = null
        if (hasBlePermissions()) {
            runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        }
        _bleStatus.update { it.copy(isScanning = false) }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName
                ?: runCatching { device.name }.getOrNull()
                ?: return
            if (name.isBlank()) return

            val isCornix = name.contains("cornix", ignoreCase = true)
            val hasHidOrBat = result.scanRecord?.serviceUuids.orEmpty().any {
                it.uuid == CornixProtocol.UUID_HID_SERVICE || it.uuid == CornixProtocol.UUID_BATTERY_SERVICE
            }
            if (!isCornix && !hasHidOrBat) return

            val candidate = BleDeviceCandidate(
                name = name,
                address = device.address,
                rssi = result.rssi,
                isBonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            )
            _bleStatus.update { state ->
                val list = state.discoveredDevices.filterNot { it.address == candidate.address } + candidate
                val sorted = list.sortedWith(
                    compareByDescending<BleDeviceCandidate> { it.name.contains("cornix", ignoreCase = true) }
                        .thenByDescending { it.isBonded }
                        .thenByDescending { it.rssi ?: Int.MIN_VALUE },
                )
                state.copy(discoveredDevices = sorted)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _bleStatus.update { it.copy(isScanning = false, error = "BLE スキャン失敗 (code=$errorCode)") }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        if (!hasBlePermissions()) {
            _bleStatus.update { it.copy(error = "Bluetooth 接続権限が必要です") }
            return
        }
        val bt = adapter ?: return
        stopScan()
        disconnect()

        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: run {
            _bleStatus.update { it.copy(error = "デバイスアドレスが無効です") }
            return
        }

        val name = runCatching { device.name }.getOrNull() ?: "Cornix"
        _bleStatus.update {
            it.copy(
                isConnecting = true,
                isConnected = false,
                deviceName = name,
                deviceAddress = address,
                error = null,
            )
        }

        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        val current = gatt
        gatt = null
        batteryChar = null
        vialNotifyChar = null
        vialWriteChar = null
        pendingVialResponse?.cancel()
        pendingVialResponse = null
        if (current != null && hasBlePermissions()) {
            runCatching { current.disconnect() }
            runCatching { current.close() }
        }
        _bleStatus.update {
            it.copy(
                isConnecting = false,
                isConnected = false,
                hasVialGatt = false,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBatteryNow() {
        if (!hasBlePermissions()) return
        val g = gatt ?: return
        val bat = batteryChar
        if (bat != null) {
            runCatching { g.readCharacteristic(bat) }
        }
        if (vialWriteChar != null && vialNotifyChar != null) {
            scope.launch {
                val resp = transactVialOverBle(CornixProtocol.cmdGetHealth())
                if (resp != null) {
                    CornixProtocol.parseTelemetryPacket(resp)?.let { _telemetry.emit(it) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun readKeymapOverBle(): Result<CornixKeymap> = runCatching {
        if (gatt == null || vialWriteChar == null || vialNotifyChar == null) {
            error("BLE Vial サービスが利用できません（USB OTG 接続または .vil 読込をご利用ください）")
        }

        val layerResp = transactVialOverBle(CornixProtocol.cmdViaGetLayerCount())
            ?: error("BLE 経由でのレイヤー数取得がタイムアウトしました")
        val layerCount = (layerResp[1].toInt() and 0xFF).coerceIn(1, CORNIX_LAYER_COUNT)

        val totalBytes = layerCount * CORNIX_ROWS * CORNIX_COLS * 2
        val raw = ByteArray(totalBytes)
        var offset = 0
        while (offset < totalBytes) {
            val chunk = minOf(28, totalBytes - offset)
            val resp = transactVialOverBle(CornixProtocol.cmdViaGetKeymapBuffer(offset, chunk))
                ?: error("BLE 経由でのキーマップ読込に失敗しました (offset=$offset)")
            System.arraycopy(resp, 4, raw, offset, chunk)
            offset += chunk
        }

        val layers = List(CORNIX_LAYER_COUNT) { l ->
            List(CORNIX_ROWS) { r ->
                List(CORNIX_COLS) { c ->
                    if (l >= layerCount) {
                        0x0001
                    } else {
                        val idx = ((l * CORNIX_ROWS + r) * CORNIX_COLS + c) * 2
                        ((raw[idx].toInt() and 0xFF) shl 8) or (raw[idx + 1].toInt() and 0xFF)
                    }
                }
            }
        }

        val encoders = List(CORNIX_LAYER_COUNT) { l ->
            List(CORNIX_ENCODER_COUNT) { encIdx ->
                val resp = transactVialOverBle(CornixProtocol.cmdVialGetEncoder(l, encIdx))
                if (resp != null && resp.size >= 4) {
                    EncoderMapping(
                        ccw = ((resp[0].toInt() and 0xFF) shl 8) or (resp[1].toInt() and 0xFF),
                        cw = ((resp[2].toInt() and 0xFF) shl 8) or (resp[3].toInt() and 0xFF),
                    )
                } else {
                    EncoderMapping()
                }
            }
        }

        CornixKeymap(
            sourceLabel = "Cornix 実機 (BLE Vial)",
            layers = layers,
            encoders = encoders,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun sendCommandOverBle(packet: ByteArray): Boolean {
        val resp = transactVialOverBle(packet) ?: return false
        CornixProtocol.parseTelemetryPacket(resp)?.let { _telemetry.emit(it) }
        return true
    }

    @SuppressLint("MissingPermission")
    private suspend fun transactVialOverBle(packet: ByteArray): ByteArray? = gattTxMutex.withLock {
        val g = gatt ?: return@withLock null
        val writeChar = vialWriteChar ?: return@withLock null
        if (!hasBlePermissions()) return@withLock null

        val deferred = CompletableDeferred<ByteArray>()
        pendingVialResponse = deferred

        val writeOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(
                writeChar,
                packet,
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            writeChar.value = packet
            @Suppress("DEPRECATION")
            writeChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            g.writeCharacteristic(writeChar)
        }
        if (!writeOk) {
            pendingVialResponse = null
            return@withLock null
        }

        val result = withTimeoutOrNull(1_500L) { deferred.await() }
        if (pendingVialResponse === deferred) pendingVialResponse = null
        result
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _bleStatus.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = true,
                        error = null,
                    )
                }
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                batteryChar = null
                vialNotifyChar = null
                vialWriteChar = null
                _bleStatus.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = false,
                        hasVialGatt = false,
                        error = if (status != BluetoothGatt.GATT_SUCCESS) "BLE 切断 (status=$status)" else null,
                    )
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _bleStatus.update { it.copy(error = "GATT サービス検出失敗 ($status)") }
                return
            }

            // 1. Standard Battery Service (0x180F -> 0x2A19)
            val batService = g.getService(CornixProtocol.UUID_BATTERY_SERVICE)
            val batLevel = batService?.getCharacteristic(CornixProtocol.UUID_BATTERY_LEVEL_CHAR)
            batteryChar = batLevel

            // 2. Discover Vial HID Service (0x1812 with both notify & write 0x2A4D characteristics)
            val hidServices = g.services.filter { it.uuid == CornixProtocol.UUID_HID_SERVICE }
            for (svc in hidServices) {
                val reports = svc.characteristics.filter { it.uuid == CornixProtocol.UUID_HID_REPORT_CHAR }
                val notifyC = reports.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                }
                val writeC = reports.firstOrNull {
                    (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                }
                // VialService has exactly 2 report characteristics (input notify + output write)
                if (reports.size == 2 && notifyC != null && writeC != null) {
                    vialNotifyChar = notifyC
                    vialWriteChar = writeC
                }
            }

            _bleStatus.update { it.copy(hasVialGatt = vialNotifyChar != null && vialWriteChar != null) }

            scope.launch {
                if (batLevel != null) {
                    enableNotification(g, batLevel)
                    delay(250)
                    runCatching { g.readCharacteristic(batLevel) }
                }
                vialNotifyChar?.let { vChar ->
                    delay(250)
                    enableNotification(g, vChar)
                    delay(250)
                    val snapBytes = transactVialOverBle(CornixProtocol.cmdGetHealth())
                    if (snapBytes != null) {
                        CornixProtocol.parseTelemetryPacket(snapBytes)?.let { _telemetry.emit(it) }
                    }
                }
            }
        }

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                @Suppress("DEPRECATION")
                handleCharacteristicData(characteristic, characteristic.value ?: ByteArray(0))
            }
        }

        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleCharacteristicData(characteristic, value)
            }
        }

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            handleCharacteristicData(characteristic, characteristic.value ?: ByteArray(0))
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicData(characteristic, value)
        }
    }

    private fun handleCharacteristicData(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
    ) {
        when (characteristic.uuid) {
            CornixProtocol.UUID_BATTERY_LEVEL_CHAR -> {
                val pct = value.firstOrNull()?.let { it.toInt() and 0xFF }?.coerceIn(0, 100) ?: return
                _bleStatus.update {
                    it.copy(
                        batteryPercent = pct,
                        batteryUpdatedAt = timeFormatter.format(Date()),
                    )
                }
            }
            CornixProtocol.UUID_HID_REPORT_CHAR -> {
                pendingVialResponse?.complete(value)
                CornixProtocol.parseTelemetryPacket(value)?.let { snap ->
                    scope.launch { _telemetry.emit(snap) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotification(g: BluetoothGatt, char: BluetoothGattCharacteristic) {
        if (!hasBlePermissions()) return
        g.setCharacteristicNotification(char, true)
        val cccd = char.getDescriptor(CornixProtocol.UUID_CCCD) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            runCatching { g.writeDescriptor(cccd) }
        }
    }
}
