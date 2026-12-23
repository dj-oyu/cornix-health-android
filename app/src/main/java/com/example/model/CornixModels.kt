package com.example.model

import kotlinx.serialization.Serializable

const val CORNIX_ROWS = 8
const val CORNIX_COLS = 7
const val CORNIX_LAYER_COUNT = 10
const val CORNIX_ENCODER_COUNT = 2
const val CORNIX_BT_SLOTS = 3

@Serializable
data class TelemetrySnapshot(
    val protocolVersion: Int = 1,
    val activeLayer: Int = 0,
    val defaultLayer: Int = 0,
    val layerMask: Int = 0,
    val leftBatPct: Int? = null,
    val leftBatMv: Int? = null,
    val rightBatPct: Int? = null,
    val rightBatMv: Int? = null,
    /** 0 = USB priority, 1 = BLE priority */
    val connMode: Int = 0,
    val activeBleProfile: Int = 0,
    val bleProfilesNum: Int = 5,
    val splitConnected: Boolean = false,
    val bleHostConnected: Boolean = false,
    val usbConfigured: Boolean = false,
    val lastStatus: Int = 0,
    val uptimeSecs: Long = 0,
    val centralDelayMs: Int = 5,
    val ledBrightness: Int = 50,
    val ledFlags: Int = 0x07,
    /** 0 = idle, 1 = Pressed, 2 = Holding, 3 = Released (gap wait), 4 = Executed (held) */
    val morseState: Int = 0,
    /** TD(0..31), or 0xFF for generic TapHold */
    val morseIndex: Int = 0xFF,
    /** Raw RMK MorsePattern (0b1 = empty, then 0=Tap, 1=Hold shifted left) */
    val morsePattern: Int = 1,
    val morseRemMs: Int = 0,
    val morseTotalMs: Int = 0,
    val receivedAtMillis: Long = System.currentTimeMillis(),
)

data class BleDeviceCandidate(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBonded: Boolean = false,
)

data class BleStatus(
    val isBluetoothAvailable: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val isConnecting: Boolean = false,
    /** Attaches as soon as the paired keyboard connects to this phone */
    val isWaitingForDevice: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val batteryPercent: Int? = null,
    val batteryUpdatedAt: String? = null,
    /** The firmware's app service (health-0.14+) is subscribed and ready */
    val hasAppService: Boolean = false,
    val discoveredDevices: List<BleDeviceCandidate> = emptyList(),
    val error: String? = null,
)

data class UsbStatus(
    val isAttached: Boolean = false,
    val hasPermission: Boolean = false,
    val isHealthConnected: Boolean = false,
    val isVialAvailable: Boolean = false,
    val deviceName: String? = null,
    val error: String? = null,
)

enum class KeyCategory {
    ALPHA,
    MODIFIER,
    LAYER,
    NAVIGATION,
    NUMBER,
    SYMBOL,
    MEDIA,
    CUSTOM_BT,
    TAP_DANCE,
    MACRO,
    TRANSPARENT,
    NONE,
}

data class DecodedKey(
    val rawCode: Int,
    val primary: String,
    val secondary: String? = null,
    val qmkName: String,
    val description: String,
    val category: KeyCategory,
)

data class CornixKeycapGeometry(
    val id: String,
    val row: Int,
    val col: Int,
    val x: Float,
    val y: Float,
    val width: Float = 1f,
    val height: Float = 1f,
    val rotationDeg: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val isRightHalf: Boolean = false,
    val isEncoder: Boolean = false,
    val encoderIndex: Int = -1,
    val isClockwise: Boolean = false,
)

@Serializable
data class EncoderMapping(
    val ccw: Int = 0,
    val cw: Int = 0,
)

@Serializable
data class TapDanceEntry(
    val index: Int,
    val onTap: Int = 0,
    val onHold: Int = 0,
    val onDoubleTap: Int = 0,
    val onTapHold: Int = 0,
    val tappingTermMs: Int = 250,
)

@Serializable
data class ComboEntry(
    val index: Int,
    val triggerKeys: List<Int> = emptyList(),
    val outputKey: Int = 0,
)

@Serializable
data class CornixKeymap(
    val sourceLabel: String = "標準レイアウト (keyboard.toml)",
    val layers: List<List<List<Int>>> = emptyList(),
    val encoders: List<List<EncoderMapping>> = emptyList(),
    val tapDances: List<TapDanceEntry> = emptyList(),
    val combos: List<ComboEntry> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun keycodeAt(layer: Int, row: Int, col: Int): Int {
        return layers.getOrNull(layer)?.getOrNull(row)?.getOrNull(col) ?: 0
    }

    fun encoderAt(layer: Int, encoderIndex: Int): EncoderMapping {
        return encoders.getOrNull(layer)?.getOrNull(encoderIndex) ?: EncoderMapping()
    }
}

data class AppSettings(
    val btNames: List<String> = listOf("メイン PC", "サブデバイス 1", "サブデバイス 2"),
    val layerNames: List<String> = listOf(
        "Base",
        "数字",
        "矢印",
        "記号",
        "F / BT",
        "数字ロック",
        "記号ロック",
        "",
        "",
        "",
    ),
    /** 0=Blue, 1=Green, 2=Amber, 3=Purple, 4=Cyan, 5=Red */
    val layerColors: List<Int> = listOf(0, 4, 1, 2, 5, 4, 2, 3, 3, 3),
    val notifyLowBattery: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val centralDelayMs: Int = 5,
    val ledBrightness: Int = 50,
    val ledFlags: Int = 0x07,
    /** Null until set in this app, so that connecting does not override what the PC app set */
    val chargeBrightness: Int? = null,
) {
    fun layerDisplayName(layer: Int): String {
        val name = layerNames.getOrNull(layer)?.trim().orEmpty()
        return if (name.isEmpty()) "L$layer" else "L$layer $name"
    }

    fun layerShortName(layer: Int): String {
        val name = layerNames.getOrNull(layer)?.trim().orEmpty()
        return name.ifEmpty { "L$layer" }
    }
}
