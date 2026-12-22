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
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BleDeviceCandidate
import com.example.model.BleStatus
import com.example.model.CornixKeymap
import com.example.model.TelemetrySnapshot
import com.example.protocol.CornixProtocol
import com.example.protocol.KeymapReader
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
 * - Uses the firmware's app service (health-0.14+) for telemetry, commands & keymap reads.
 *   The HID service (0x1812) is not an option: Android refuses it to apps without BLUETOOTH_PRIVILEGED.
 * - Attaches to a bonded Cornix by itself, and again after the link drops
 */
class CornixBleManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = GattOperationQueue()
    private val requestMutex = Mutex()

    private val _bleStatus = MutableStateFlow(BleStatus())
    val bleStatus: StateFlow<BleStatus> = _bleStatus.asStateFlow()

    private val _telemetry = MutableSharedFlow<TelemetrySnapshot>(replay = 1, extraBufferCapacity = 16)
    val telemetry: SharedFlow<TelemetrySnapshot> = _telemetry.asSharedFlow()

    @Volatile
    private var gatt: BluetoothGatt? = null

    @Volatile
    private var requestChar: BluetoothGattCharacteristic? = null

    @Volatile
    private var pendingRequest: PendingRequest? = null

    @Volatile
    private var mtu = DEFAULT_MTU
    private var setupJob: Job? = null
    private var reconnectJob: Job? = null
    @Volatile
    private var disconnectedByUser = false

    /** Devices whose cached service list was already refreshed in this process */
    private val refreshedDevices = mutableSetOf<String>()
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

    /**
     * Attaches to the bonded Cornix, if there is one and nothing is connected yet.
     *
     * A keyboard that is already connected to the phone does not advertise, so scanning can't find it.
     */
    @SuppressLint("MissingPermission")
    fun connectBondedCornix() {
        if (gatt != null || disconnectedByUser || !hasBlePermissions()) return
        val bt = adapter?.takeIf { it.isEnabled } ?: return
        val device = runCatching { bt.bondedDevices.orEmpty() }.getOrDefault(emptySet())
            .firstOrNull { it.name.orEmpty().contains("cornix", ignoreCase = true) }
            ?: return
        openGatt(device, waitForDevice = true)
    }

    fun connect(address: String) {
        if (!hasBlePermissions()) {
            _bleStatus.update { it.copy(error = "Bluetooth 接続権限が必要です") }
            return
        }
        val bt = adapter ?: return
        stopScan()
        disconnectedByUser = false

        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: run {
            _bleStatus.update { it.copy(error = "デバイスアドレスが無効です") }
            return
        }
        openGatt(device, waitForDevice = false)
    }

    /** Disconnects on the user's request; [connectBondedCornix] stays off until they connect again. */
    fun disconnect() {
        disconnectedByUser = true
        closeGatt()
    }

    /**
     * @param waitForDevice true waits as long as needed for the device to connect to this phone,
     * false tries once right away
     */
    @SuppressLint("MissingPermission")
    private fun openGatt(device: BluetoothDevice, waitForDevice: Boolean) {
        closeGatt()
        // connectBondedCornix() runs again when the app returns to the foreground
        if (adapter?.isEnabled != true || !hasBlePermissions()) return
        _bleStatus.update {
            it.copy(
                isConnecting = !waitForDevice,
                isWaitingForDevice = waitForDevice,
                deviceName = runCatching { device.name }.getOrNull() ?: "Cornix",
                deviceAddress = device.address,
                error = null,
            )
        }
        gatt = device.connectGatt(context, waitForDevice, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        reconnectJob?.cancel()
        reconnectJob = null
        val current = gatt
        gatt = null
        endSession()
        if (current != null && hasBlePermissions()) {
            runCatching { current.disconnect() }
            runCatching { current.close() }
        }
        _bleStatus.update {
            it.copy(
                isConnecting = false,
                isWaitingForDevice = false,
                isConnected = false,
                hasAppService = false,
            )
        }
    }

    private fun endSession() {
        setupJob?.cancel()
        setupJob = null
        requestChar = null
        pendingRequest?.reply?.cancel()
        operations.complete(false)
        mtu = DEFAULT_MTU
    }

    fun refreshNow() {
        val g = gatt ?: return
        if (!_bleStatus.value.isConnected) return
        scope.launch {
            readBattery(g)
            if (requestChar != null) sendCommandOverBle(CornixProtocol.cmdGetHealth())
        }
    }

    suspend fun readKeymapOverBle(): Result<CornixKeymap> = runCatching {
        if (requestChar == null) {
            error("BLE でのキーマップ読込には health-0.14 以降のファームウェアが必要です")
        }
        KeymapReader.read("Cornix 実機 (BLE)") { packet ->
            exchange(packet).reply ?: error("BLE 経由でのキーマップ読込に失敗しました")
        }
    }

    /** @return true once the keyboard received the command. Switching the output may drop the link before it replies. */
    suspend fun sendCommandOverBle(packet: ByteArray): Boolean {
        val result = exchange(packet)
        result.reply?.let(CornixProtocol::parseTelemetryPacket)?.let { _telemetry.emit(it) }
        return result.written
    }

    private class PendingRequest(val packet: ByteArray) {
        val reply = CompletableDeferred<ByteArray>()
    }

    private class ExchangeResult(val written: Boolean, val reply: ByteArray?)

    private suspend fun exchange(packet: ByteArray): ExchangeResult = requestMutex.withLock {
        val g = gatt
        val char = requestChar
        if (g == null || char == null) return@withLock ExchangeResult(written = false, reply = null)

        val request = PendingRequest(packet)
        pendingRequest = request
        try {
            if (!operations.run { writeCharacteristic(g, char, packet) }) {
                return@withLock ExchangeResult(written = false, reply = null)
            }
            val reply = withTimeoutOrNull(REPLY_TIMEOUT_MS) {
                // A dropped link cancels only the reply, not the caller
                runCatching { request.reply.await() }.getOrNull()
            }
            ExchangeResult(written = true, reply = reply)
        } finally {
            pendingRequest = null
        }
    }

    /** Subscribes to everything the connected keyboard offers. */
    private suspend fun setUpSession(g: BluetoothGatt) {
        if (!operations.run { discoverServices(g) }) {
            _bleStatus.update { it.copy(error = "GATT サービスを検出できませんでした") }
            return
        }

        // Android caches the services of bonded devices, so after a firmware update it still shows the old list
        if (g.getService(CornixProtocol.UUID_APP_SERVICE) == null &&
            refreshedDevices.add(g.device.address) &&
            refreshServiceCache(g)
        ) {
            delay(CACHE_REFRESH_DELAY_MS)
            operations.run { discoverServices(g) }
        }

        batteryChar(g)?.let { subscribe(g, it) }
        readBattery(g)

        val service = g.getService(CornixProtocol.UUID_APP_SERVICE) ?: return
        val telemetryChar = service.getCharacteristic(CornixProtocol.UUID_APP_TELEMETRY_CHAR)
        val responseChar = service.getCharacteristic(CornixProtocol.UUID_APP_RESPONSE_CHAR)
        val writeChar = service.getCharacteristic(CornixProtocol.UUID_APP_REQUEST_CHAR)
        if (telemetryChar == null || responseChar == null || writeChar == null) return

        operations.run { requestMtu(g) }
        if (mtu < CornixProtocol.APP_MIN_MTU || !subscribe(g, telemetryChar) || !subscribe(g, responseChar)) {
            _bleStatus.update { it.copy(error = "アプリ用の BLE 通信を開始できませんでした (MTU=$mtu)") }
            return
        }

        requestChar = writeChar
        _bleStatus.update { it.copy(hasAppService = true) }
        sendCommandOverBle(CornixProtocol.cmdGetHealth())
    }

    private fun batteryChar(g: BluetoothGatt): BluetoothGattCharacteristic? =
        g.getService(CornixProtocol.UUID_BATTERY_SERVICE)
            ?.getCharacteristic(CornixProtocol.UUID_BATTERY_LEVEL_CHAR)

    private suspend fun readBattery(g: BluetoothGatt) {
        val char = batteryChar(g) ?: return
        operations.run { readCharacteristic(g, char) }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (isStale(g)) return
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _bleStatus.update {
                    it.copy(
                        isConnecting = false,
                        isWaitingForDevice = false,
                        isConnected = true,
                        error = null,
                    )
                }
                setupJob?.cancel()
                setupJob = scope.launch { setUpSession(g) }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                closeGatt()
                reconnectJob = scope.launch {
                    delay(RECONNECT_DELAY_MS)
                    openGatt(g.device, waitForDevice = true)
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = completeOperation(g, status)

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) {
            if (isStale(g)) return
            // Also called when the system changes the MTU on its own
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            operations.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            completeOperation(g, status)

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) = completeOperation(g, status)

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            // Android 13+ calls the overload with the value instead
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            onCharacteristicRead(g, characteristic, characteristic.value ?: ByteArray(0), status)
        }

        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (isStale(g)) return
            if (status == BluetoothGatt.GATT_SUCCESS) handleCharacteristicData(characteristic, value)
            operations.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            onCharacteristicChanged(g, characteristic, characteristic.value ?: ByteArray(0))
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (!isStale(g)) handleCharacteristicData(characteristic, value)
        }

        private fun completeOperation(g: BluetoothGatt, status: Int) {
            if (!isStale(g)) operations.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        /** The first callback can arrive before connectGatt() returns, while [gatt] is still null. */
        private fun isStale(g: BluetoothGatt): Boolean = disconnectedByUser || gatt.let { it != null && it !== g }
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
            CornixProtocol.UUID_APP_TELEMETRY_CHAR ->
                CornixProtocol.parseTelemetryPacket(value)?.let { _telemetry.tryEmit(it) }
            CornixProtocol.UUID_APP_RESPONSE_CHAR ->
                pendingRequest?.takeIf { CornixProtocol.isReplyTo(it.packet, value) }?.reply?.complete(value)
        }
    }

    // Thin wrappers over the GATT API. Each returns whether the operation started; a permission revoked
    // while connected makes them fail instead of crashing.

    @SuppressLint("MissingPermission")
    private fun discoverServices(g: BluetoothGatt): Boolean =
        runCatching { g.discoverServices() }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun requestMtu(g: BluetoothGatt): Boolean =
        runCatching { g.requestMtu(REQUESTED_MTU) }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun readCharacteristic(g: BluetoothGatt, char: BluetoothGattCharacteristic): Boolean =
        runCatching { g.readCharacteristic(char) }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun writeCharacteristic(
        g: BluetoothGatt,
        char: BluetoothGattCharacteristic,
        packet: ByteArray,
    ): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(char, packet, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            char.value = packet
            char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            g.writeCharacteristic(char)
        }
    }.getOrDefault(false)

    private suspend fun subscribe(g: BluetoothGatt, char: BluetoothGattCharacteristic): Boolean =
        operations.run { writeCccd(g, char) }

    @SuppressLint("MissingPermission")
    private fun writeCccd(g: BluetoothGatt, char: BluetoothGattCharacteristic): Boolean = runCatching {
        val cccd = char.getDescriptor(CornixProtocol.UUID_CCCD) ?: return false
        if (!g.setCharacteristicNotification(char, true)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(cccd)
        }
    }.getOrDefault(false)

    /** BluetoothGatt.refresh() is not public. Without it the user has to pair the keyboard again. */
    private fun refreshServiceCache(g: BluetoothGatt): Boolean =
        runCatching { g.javaClass.getMethod("refresh").invoke(g) as Boolean }.getOrDefault(false)

    private companion object {
        const val DEFAULT_MTU = 23
        const val REQUESTED_MTU = 247
        const val REPLY_TIMEOUT_MS = 1_500L
        const val CACHE_REFRESH_DELAY_MS = 600L
        const val RECONNECT_DELAY_MS = 1_000L
    }
}
