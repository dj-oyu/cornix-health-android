package com.example.protocol

import com.example.model.TelemetrySnapshot
import java.util.UUID

/**
 * Protocol definitions verified against Cornix custom RMK firmware (`health-0.14` / `V1.12`):
 * - USB VID 0xE118, PID 0x0001
 * - Telemetry Raw HID interface: Usage Page 0xFF61, Usage 0x61 (32-byte reports)
 * - Vial Raw HID interface: Usage Page 0xFF60, Usage 0x61 (32-byte reports)
 * - BLE Battery Service 0x180F / Battery Level 0x2A19
 * - BLE app service 7d0a5c10-... (health-0.14+). It carries the same 32-byte packets as USB, because
 *   Android keeps the HID service (0x1812) to itself.
 */
object CornixProtocol {
    const val CORNIX_VID = 0xE118
    const val CORNIX_PID = 0x0001

    const val HEALTH_USAGE_PAGE = 0xFF61
    const val VIAL_USAGE_PAGE = 0xFF60
    const val VENDOR_USAGE = 0x61
    const val REPORT_SIZE = 32

    const val HEALTH_MAGIC: Int = 0xF0
    const val CMD_GET_HEALTH: Int = 0x01
    const val CMD_SET_BLE_PROFILE: Int = 0x02
    const val CMD_SET_CONNECTION_TYPE: Int = 0x03
    const val CMD_SET_CENTRAL_DELAY: Int = 0x04
    const val CMD_SET_LED_CONFIG: Int = 0x05

    const val LED_FLAG_BT: Int = 0x01
    const val LED_FLAG_USB: Int = 0x02
    const val LED_FLAG_MOD: Int = 0x04

    // VIA / Vial commands (matches firmware/vendor/rmk/src/host/via/mod.rs & vial.rs)
    const val VIA_GET_PROTOCOL_VERSION: Int = 0x01
    const val VIA_DYNAMIC_KEYMAP_GET_LAYER_COUNT: Int = 0x11
    const val VIA_DYNAMIC_KEYMAP_GET_BUFFER: Int = 0x12
    const val VIA_VIAL_PREFIX: Int = 0xFE

    const val VIAL_GET_KEYBOARD_ID: Int = 0x00
    const val VIAL_GET_ENCODER: Int = 0x03
    const val VIAL_DYNAMIC_ENTRY_OP: Int = 0x0D

    const val VIAL_DYN_GET_NUM_ENTRIES: Int = 0x00
    const val VIAL_DYN_TAP_DANCE_GET: Int = 0x01
    const val VIAL_DYN_COMBO_GET: Int = 0x03

    // Standard BLE GATT UUIDs
    val UUID_BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    val UUID_BATTERY_LEVEL_CHAR: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    val UUID_HID_SERVICE: UUID = UUID.fromString("00001812-0000-1000-8000-00805f9b34fb")
    val UUID_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // Companion app service (firmware/vendor/rmk/src/ble/app_service.rs)
    val UUID_APP_SERVICE: UUID = UUID.fromString("7d0a5c10-3f5b-4c1e-9a52-c0a41f0e5a01")
    val UUID_APP_TELEMETRY_CHAR: UUID = UUID.fromString("7d0a5c11-3f5b-4c1e-9a52-c0a41f0e5a01")
    val UUID_APP_RESPONSE_CHAR: UUID = UUID.fromString("7d0a5c12-3f5b-4c1e-9a52-c0a41f0e5a01")
    val UUID_APP_REQUEST_CHAR: UUID = UUID.fromString("7d0a5c13-3f5b-4c1e-9a52-c0a41f0e5a01")

    /** ATT MTU needed for a 32-byte notification (3-byte header). */
    const val APP_MIN_MTU = REPORT_SIZE + 3

    fun buildPacket(vararg payload: Int): ByteArray {
        val out = ByteArray(REPORT_SIZE)
        val count = minOf(payload.size, REPORT_SIZE)
        for (i in 0 until count) {
            out[i] = (payload[i] and 0xFF).toByte()
        }
        return out
    }

    fun cmdGetHealth(): ByteArray = buildPacket(HEALTH_MAGIC, CMD_GET_HEALTH)

    fun cmdSetBleProfile(profile: Int, switchToBle: Boolean): ByteArray =
        buildPacket(HEALTH_MAGIC, CMD_SET_BLE_PROFILE, profile, if (switchToBle) 1 else 0)

    fun cmdSetConnectionType(mode: Int): ByteArray =
        buildPacket(HEALTH_MAGIC, CMD_SET_CONNECTION_TYPE, mode.coerceIn(0, 2))

    fun cmdSetCentralDelay(ms: Int): ByteArray =
        buildPacket(HEALTH_MAGIC, CMD_SET_CENTRAL_DELAY, ms.coerceIn(0, 20))

    /** @param chargeBrightness brightness of the charging lamp alone (health-0.16+), null keeps the keyboard's value */
    fun cmdSetLedConfig(
        brightness: Int,
        flags: Int,
        preview: Int = 0,
        chargeBrightness: Int? = null,
    ): ByteArray = buildPacket(
        HEALTH_MAGIC,
        CMD_SET_LED_CONFIG,
        brightness.coerceIn(0, 100),
        flags and 0x07,
        preview,
        chargeBrightness?.let { it.coerceIn(0, 100) + 1 } ?: 0,
    )

    fun cmdViaGetLayerCount(): ByteArray = buildPacket(VIA_DYNAMIC_KEYMAP_GET_LAYER_COUNT)

    fun cmdViaGetKeymapBuffer(offsetBytes: Int, sizeBytes: Int): ByteArray = buildPacket(
        VIA_DYNAMIC_KEYMAP_GET_BUFFER,
        (offsetBytes ushr 8) and 0xFF,
        offsetBytes and 0xFF,
        sizeBytes.coerceAtMost(28) and 0xFF,
    )

    fun cmdVialGetEncoder(layer: Int, index: Int): ByteArray = buildPacket(
        VIA_VIAL_PREFIX,
        VIAL_GET_ENCODER,
        layer and 0xFF,
        index and 0xFF,
    )

    fun cmdVialGetDynamicCounts(): ByteArray = buildPacket(
        VIA_VIAL_PREFIX,
        VIAL_DYNAMIC_ENTRY_OP,
        VIAL_DYN_GET_NUM_ENTRIES,
    )

    fun cmdVialGetTapDance(index: Int): ByteArray = buildPacket(
        VIA_VIAL_PREFIX,
        VIAL_DYNAMIC_ENTRY_OP,
        VIAL_DYN_TAP_DANCE_GET,
        index and 0xFF,
    )

    fun cmdVialGetCombo(index: Int): ByteArray = buildPacket(
        VIA_VIAL_PREFIX,
        VIAL_DYNAMIC_ENTRY_OP,
        VIAL_DYN_COMBO_GET,
        index and 0xFF,
    )

    /**
     * Whether [reply] can answer [request], to skip replies that arrive after their request timed out.
     * Vial (0xFE) replies overwrite the header, so those always match.
     */
    fun isReplyTo(request: ByteArray, reply: ByteArray): Boolean {
        if (reply.size != REPORT_SIZE) return false
        val headerSize = when (request[0].toInt() and 0xFF) {
            VIA_VIAL_PREFIX -> 0
            HEALTH_MAGIC -> 2
            VIA_DYNAMIC_KEYMAP_GET_BUFFER -> 4
            else -> 1
        }
        return (0 until headerSize).all { request[it] == reply[it] }
    }

    fun parseTelemetryPacket(raw: ByteArray, length: Int = raw.size): TelemetrySnapshot? {
        val offset = when {
            length >= 22 && (raw[0].toInt() and 0xFF) == HEALTH_MAGIC -> 0
            length >= 23 && (raw[0].toInt() and 0xFF) == 0x00 && (raw[1].toInt() and 0xFF) == HEALTH_MAGIC -> 1
            else -> return null
        }

        fun u8(index: Int): Int =
            if (offset + index < length) raw[offset + index].toInt() and 0xFF else 0

        fun u16Le(index: Int): Int = u8(index) or (u8(index + 1) shl 8)

        fun u32Le(index: Int): Long =
            (u8(index).toLong()) or
                (u8(index + 1).toLong() shl 8) or
                (u8(index + 2).toLong() shl 16) or
                (u8(index + 3).toLong() shl 24)

        val leftPctRaw = u8(7)
        val leftMvRaw = u16Le(8)
        val rightPctRaw = u8(10)
        val rightMvRaw = u16Le(11)
        val flags = u8(16)
        val dataLen = length - offset

        return TelemetrySnapshot(
            protocolVersion = u8(2),
            activeLayer = u8(3),
            defaultLayer = u8(4),
            layerMask = u16Le(5),
            leftBatPct = if (leftPctRaw <= 100) leftPctRaw else null,
            leftBatMv = if (leftMvRaw > 0) leftMvRaw else null,
            rightBatPct = if (rightPctRaw <= 100) rightPctRaw else null,
            rightBatMv = if (rightMvRaw > 0) rightMvRaw else null,
            connMode = u8(13),
            activeBleProfile = u8(14),
            bleProfilesNum = u8(15).coerceAtLeast(3),
            splitConnected = (flags and 0x01) != 0,
            bleHostConnected = (flags and 0x02) != 0,
            usbConfigured = (flags and 0x04) != 0,
            lastStatus = u8(17),
            uptimeSecs = u32Le(18),
            centralDelayMs = if (dataLen > 22) u8(22) else 0,
            ledBrightness = if (dataLen > 23) u8(23) else 50,
            ledFlags = if (dataLen > 24) u8(24) else 0x07,
            morseState = if (dataLen > 25) u8(25) else 0,
            morseIndex = if (dataLen > 26) u8(26) else 0xFF,
            morsePattern = if (dataLen >= 29) u16Le(27) else 1,
            morseRemMs = if (dataLen >= 31) u16Le(29) else 0,
            morseTotalMs = if (dataLen > 31) u8(31) * 2 else 0,
            receivedAtMillis = System.currentTimeMillis(),
        )
    }

    /** Decode RMK MorsePattern (leading 1-bit marks start; following bits 0=・, 1=－). */
    fun formatMorseSymbols(pattern: Int): String {
        if (pattern <= 1) return ""
        val bits = 32 - Integer.numberOfLeadingZeros(pattern and 0xFFFF)
        val sb = StringBuilder()
        var taken = 0
        for (i in (bits - 2) downTo 0) {
            if (taken >= 6) break
            sb.append(if (((pattern ushr i) and 1) != 0) '－' else '・')
            taken++
        }
        return sb.toString()
    }

    /** Check whether a HID Report Descriptor contains a 16-bit vendor Usage Page (0x06, lo, hi). */
    fun descriptorContainsUsagePage(desc: ByteArray, usagePage: Int): Boolean {
        val lo = (usagePage and 0xFF).toByte()
        val hi = ((usagePage ushr 8) and 0xFF).toByte()
        for (i in 0 until desc.size - 2) {
            if (desc[i] == 0x06.toByte() && desc[i + 1] == lo && desc[i + 2] == hi) {
                return true
            }
        }
        return false
    }
}
