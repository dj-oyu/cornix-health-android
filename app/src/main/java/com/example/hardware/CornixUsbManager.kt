package com.example.hardware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.CORNIX_COLS
import com.example.model.CORNIX_ENCODER_COUNT
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CORNIX_ROWS
import com.example.model.ComboEntry
import com.example.model.CornixKeymap
import com.example.model.EncoderMapping
import com.example.model.TapDanceEntry
import com.example.model.TelemetrySnapshot
import com.example.model.UsbStatus
import com.example.protocol.CornixProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real Android USB OTG HID client for Cornix (VID 0xE118, PID 0x0001).
 * - Interface 0xFF61:0x61: Dedicated health telemetry & firmware control (32B interrupt IN/OUT)
 * - Interface 0xFF60:0x61: Vial protocol for reading live keymap, encoders, tap dances & combos
 */
class CornixUsbManager(private val context: Context) {

    companion object {
        private const val ACTION_USB_PERMISSION = "com.aistudio.cornix.USB_PERMISSION"
        private const val HID_GET_DESCRIPTOR = 0x06
        private const val HID_REPORT_DESC_TYPE = 0x2200
    }

    private data class HidEndpoints(
        val usbInterface: UsbInterface,
        val epIn: UsbEndpoint,
        val epOut: UsbEndpoint,
    )

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val vialMutex = Mutex()
    private val commandQueue = Channel<ByteArray>(capacity = 32)

    private val _usbStatus = MutableStateFlow(UsbStatus())
    val usbStatus: StateFlow<UsbStatus> = _usbStatus.asStateFlow()

    private val _telemetry = MutableSharedFlow<TelemetrySnapshot>(replay = 1, extraBufferCapacity = 16)
    val telemetry: SharedFlow<TelemetrySnapshot> = _telemetry.asSharedFlow()

    private var workerJob: Job? = null
    private var receiverRegistered = false
    private var activeDevice: UsbDevice? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var healthEndpoints: HidEndpoints? = null
    private var vialEndpoints: HidEndpoints? = null

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val device = extractUsbDevice(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && device != null && isCornixDevice(device)) {
                        openDevice(device)
                    } else {
                        _usbStatus.update {
                            it.copy(
                                hasPermission = false,
                                error = "USB 接続の許可が得られませんでした",
                            )
                        }
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = extractUsbDevice(intent)
                    if (device != null && isCornixDevice(device)) {
                        scanAndConnect(requestPermissionIfNeeded = true)
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = extractUsbDevice(intent)
                    if (device != null && device.deviceId == activeDevice?.deviceId) {
                        closeDevice()
                    }
                }
            }
        }
    }

    fun start() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
        scanAndConnect(requestPermissionIfNeeded = false)
    }

    fun stop() {
        closeDevice()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
    }

    fun scanAndConnect(requestPermissionIfNeeded: Boolean) {
        val mgr = usbManager ?: run {
            _usbStatus.update { it.copy(error = "この端末は USB OTG ホスト機能に対応していません") }
            return
        }
        val cornix = mgr.deviceList.values.firstOrNull(::isCornixDevice)
        if (cornix == null) {
            closeDevice()
            _usbStatus.value = UsbStatus(isAttached = false)
            return
        }

        if (activeDevice?.deviceId == cornix.deviceId && activeConnection != null) {
            sendCommand(CornixProtocol.cmdGetHealth())
            return
        }

        val name = cornix.productName ?: "Cornix (USB)"
        if (mgr.hasPermission(cornix)) {
            openDevice(cornix)
        } else {
            _usbStatus.update {
                it.copy(
                    isAttached = true,
                    hasPermission = false,
                    deviceName = name,
                    error = if (requestPermissionIfNeeded) null else "USB 接続の許可が必要です",
                )
            }
            if (requestPermissionIfNeeded) {
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pi = PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                    flags,
                )
                mgr.requestPermission(cornix, pi)
            }
        }
    }

    fun sendCommand(packet: ByteArray) {
        commandQueue.trySend(packet)
    }

    fun requestHealthNow() {
        sendCommand(CornixProtocol.cmdGetHealth())
    }

    private fun openDevice(device: UsbDevice) {
        closeDevice()
        val mgr = usbManager ?: return
        val conn = mgr.openDevice(device)
        if (conn == null) {
            _usbStatus.update {
                it.copy(
                    isAttached = true,
                    hasPermission = false,
                    error = "USB デバイスを開けませんでした",
                )
            }
            return
        }

        val candidates = mutableListOf<HidEndpoints>()
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass != UsbConstants.USB_CLASS_HID) continue
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_INT) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && epIn == null) epIn = ep
                    if (ep.direction == UsbConstants.USB_DIR_OUT && epOut == null) epOut = ep
                }
            }
            if (epIn != null && epOut != null && epIn.maxPacketSize >= 32) {
                candidates += HidEndpoints(intf, epIn, epOut)
            }
        }

        // Identify Health (0xFF61) and Vial (0xFF60) interfaces via HID Report Descriptor
        var health: HidEndpoints? = null
        var vial: HidEndpoints? = null
        for (cand in candidates) {
            val desc = readHidReportDescriptor(conn, cand.usbInterface.id)
            if (desc != null) {
                if (CornixProtocol.descriptorContainsUsagePage(desc, CornixProtocol.HEALTH_USAGE_PAGE)) {
                    health = cand
                } else if (CornixProtocol.descriptorContainsUsagePage(desc, CornixProtocol.VIAL_USAGE_PAGE)) {
                    vial = cand
                }
            }
        }

        // Fallback to standard RMK composite order: MI_02 = Vial, MI_03 = Health
        if (vial == null && health == null && candidates.isNotEmpty()) {
            if (candidates.size >= 2) {
                vial = candidates[candidates.size - 2]
                health = candidates.last()
            } else {
                vial = candidates.first()
            }
        } else if (health == null && vial == null && candidates.isNotEmpty()) {
            vial = candidates.first()
        }

        val healthClaimed = health != null && conn.claimInterface(health.usbInterface, true)
        activeDevice = device
        activeConnection = conn
        healthEndpoints = if (healthClaimed) health else null
        vialEndpoints = vial

        _usbStatus.value = UsbStatus(
            isAttached = true,
            hasPermission = true,
            isHealthConnected = healthClaimed,
            isVialAvailable = vial != null,
            deviceName = device.productName ?: "Cornix (USB)",
            error = if (!healthClaimed && vial == null) "Cornix の HID インターフェースが見つかりません" else null,
        )

        if (healthClaimed && health != null) {
            startHealthLoop(conn, health)
        } else if (vial != null) {
            // Official V1.12 or single-Vial FW: still try a one-shot 0xF0 probe over Vial
            scope.launch {
                val snap = probeHealthOverVial(conn, vial)
                if (snap != null) {
                    _telemetry.emit(snap)
                }
            }
        }
    }

    private fun startHealthLoop(conn: UsbDeviceConnection, ep: HidEndpoints) {
        workerJob?.cancel()
        workerJob = scope.launch {
            val readBuf = ByteArray(64)
            var lastHeartbeat = 0L

            // Initial immediate health query
            conn.bulkTransfer(ep.epOut, CornixProtocol.cmdGetHealth(), CornixProtocol.REPORT_SIZE, 200)
            lastHeartbeat = System.currentTimeMillis()

            while (isActive) {
                // Flush queued commands
                while (true) {
                    val cmd = commandQueue.tryReceive().getOrNull() ?: break
                    val sent = conn.bulkTransfer(ep.epOut, cmd, cmd.size, 250)
                    if (sent < 0) {
                        _usbStatus.update { it.copy(error = "USB HID コマンド送信エラー") }
                    }
                }

                // 5-second heartbeat poll in addition to 0ms firmware push events
                val now = System.currentTimeMillis()
                if (now - lastHeartbeat >= 5_000L) {
                    lastHeartbeat = now
                    conn.bulkTransfer(ep.epOut, CornixProtocol.cmdGetHealth(), CornixProtocol.REPORT_SIZE, 200)
                }

                // Non-blocking / short-timeout read for pushed telemetry packets
                val n = conn.bulkTransfer(ep.epIn, readBuf, CornixProtocol.REPORT_SIZE, 120)
                if (n > 0) {
                    CornixProtocol.parseTelemetryPacket(readBuf, n)?.let { snap ->
                        _telemetry.emit(snap)
                    }
                } else {
                    delay(20)
                }
            }
        }
    }

    private suspend fun probeHealthOverVial(
        conn: UsbDeviceConnection,
        ep: HidEndpoints,
    ): TelemetrySnapshot? = vialMutex.withLock {
        if (!conn.claimInterface(ep.usbInterface, true)) return@withLock null
        try {
            val req = CornixProtocol.cmdGetHealth()
            val resp = ByteArray(64)
            if (conn.bulkTransfer(ep.epOut, req, req.size, 300) < 0) return@withLock null
            val n = conn.bulkTransfer(ep.epIn, resp, CornixProtocol.REPORT_SIZE, 400)
            if (n > 0) CornixProtocol.parseTelemetryPacket(resp, n) else null
        } finally {
            conn.releaseInterface(ep.usbInterface)
        }
    }

    /**
     * Reads the live Cornix keymap, encoder mappings, tap dances, and combos over USB Vial HID (0xFF60).
     */
    suspend fun readKeymapOverVial(): Result<CornixKeymap> = withContext(Dispatchers.IO) {
        vialMutex.withLock {
            runCatching {
                val conn = activeConnection ?: error("Cornix が USB 接続されていません")
                val ep = vialEndpoints ?: error("Vial HID インターフェースが見つかりません")

                if (!conn.claimInterface(ep.usbInterface, true)) {
                    error("Vial インターフェースの確保に失敗しました")
                }

                try {
                    fun transact(req: ByteArray): ByteArray {
                        val written = conn.bulkTransfer(ep.epOut, req, req.size, 500)
                        if (written < 0) error("Vial 送信に失敗しました")
                        val resp = ByteArray(CornixProtocol.REPORT_SIZE)
                        val read = conn.bulkTransfer(ep.epIn, resp, resp.size, 800)
                        if (read <= 0) error("Vial 応答がタイムアウトしました")
                        return resp
                    }

                    val layerCountResp = transact(CornixProtocol.cmdViaGetLayerCount())
                    val layerCount = (layerCountResp[1].toInt() and 0xFF).coerceIn(1, CORNIX_LAYER_COUNT)

                    val totalKeys = layerCount * CORNIX_ROWS * CORNIX_COLS
                    val totalBytes = totalKeys * 2
                    val rawKeymap = ByteArray(totalBytes)
                    var offset = 0
                    while (offset < totalBytes) {
                        val chunk = minOf(28, totalBytes - offset)
                        val resp = transact(CornixProtocol.cmdViaGetKeymapBuffer(offset, chunk))
                        System.arraycopy(resp, 4, rawKeymap, offset, chunk)
                        offset += chunk
                    }

                    val layers = List(CORNIX_LAYER_COUNT) { l ->
                        List(CORNIX_ROWS) { r ->
                            List(CORNIX_COLS) { c ->
                                if (l >= layerCount) {
                                    0x0001
                                } else {
                                    val idx = ((l * CORNIX_ROWS + r) * CORNIX_COLS + c) * 2
                                    val hi = rawKeymap[idx].toInt() and 0xFF
                                    val lo = rawKeymap[idx + 1].toInt() and 0xFF
                                    (hi shl 8) or lo
                                }
                            }
                        }
                    }

                    // Encoders (2 encoders x layers)
                    val encoders = List(CORNIX_LAYER_COUNT) { l ->
                        List(CORNIX_ENCODER_COUNT) { encIdx ->
                            if (l >= layerCount) {
                                EncoderMapping()
                            } else {
                                val resp = transact(CornixProtocol.cmdVialGetEncoder(l, encIdx))
                                val ccw = ((resp[0].toInt() and 0xFF) shl 8) or (resp[1].toInt() and 0xFF)
                                val cw = ((resp[2].toInt() and 0xFF) shl 8) or (resp[3].toInt() and 0xFF)
                                EncoderMapping(ccw = ccw, cw = cw)
                            }
                        }
                    }

                    // Tap Dance & Combos via Vial dynamic entry op
                    val countsResp = transact(CornixProtocol.cmdVialGetDynamicCounts())
                    val tdCount = (countsResp[0].toInt() and 0xFF).coerceAtMost(32)
                    val comboCount = (countsResp[1].toInt() and 0xFF).coerceAtMost(32)

                    val tapDances = mutableListOf<TapDanceEntry>()
                    for (i in 0 until tdCount) {
                        val resp = transact(CornixProtocol.cmdVialGetTapDance(i))
                        if (resp[0].toInt() == 0) {
                            val onTap = u16Le(resp, 1)
                            val onHold = u16Le(resp, 3)
                            val onDouble = u16Le(resp, 5)
                            val onTapHold = u16Le(resp, 7)
                            val term = u16Le(resp, 9)
                            if (onTap != 0 || onHold != 0 || onDouble != 0 || onTapHold != 0) {
                                tapDances += TapDanceEntry(i, onTap, onHold, onDouble, onTapHold, term)
                            }
                        }
                    }

                    val combos = mutableListOf<ComboEntry>()
                    for (i in 0 until comboCount) {
                        val resp = transact(CornixProtocol.cmdVialGetCombo(i))
                        if (resp[0].toInt() == 0) {
                            val triggers = (0 until 4).mapNotNull { k ->
                                val kc = u16Le(resp, 1 + k * 2)
                                if (kc != 0) kc else null
                            }
                            val output = u16Le(resp, 9)
                            if (triggers.isNotEmpty() && output != 0) {
                                combos += ComboEntry(i, triggers, output)
                            }
                        }
                    }

                    CornixKeymap(
                        sourceLabel = "Cornix 実機 (USB Vial)",
                        layers = layers,
                        encoders = encoders,
                        tapDances = tapDances,
                        combos = combos,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                } finally {
                    conn.releaseInterface(ep.usbInterface)
                }
            }
        }
    }

    private fun closeDevice() {
        workerJob?.cancel()
        workerJob = null
        val conn = activeConnection
        healthEndpoints?.let { runCatching { conn?.releaseInterface(it.usbInterface) } }
        runCatching { conn?.close() }
        activeConnection = null
        activeDevice = null
        healthEndpoints = null
        vialEndpoints = null
        _usbStatus.value = UsbStatus()
    }

    private fun readHidReportDescriptor(conn: UsbDeviceConnection, interfaceId: Int): ByteArray? {
        val buf = ByteArray(256)
        val len = conn.controlTransfer(
            UsbConstants.USB_DIR_IN or UsbConstants.USB_TYPE_STANDARD or 0x01, // Recipient: Interface
            HID_GET_DESCRIPTOR,
            HID_REPORT_DESC_TYPE,
            interfaceId,
            buf,
            buf.size,
            300,
        )
        return if (len > 0) buf.copyOf(len) else null
    }

    private fun u16Le(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private fun isCornixDevice(device: UsbDevice): Boolean =
        device.vendorId == CornixProtocol.CORNIX_VID && device.productId == CornixProtocol.CORNIX_PID

    private fun extractUsbDevice(intent: Intent): UsbDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
}
