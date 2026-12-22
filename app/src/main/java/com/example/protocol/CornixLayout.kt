package com.example.protocol

import com.example.model.CORNIX_COLS
import com.example.model.CORNIX_ENCODER_COUNT
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CORNIX_ROWS
import com.example.model.ComboEntry
import com.example.model.CornixKeycapGeometry
import com.example.model.CornixKeymap
import com.example.model.EncoderMapping
import com.example.model.TapDanceEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Physical Cornix split keyboard layout derived directly from `firmware/vial.json`
 * and default keymap from `firmware/keyboard.toml`.
 */
object CornixLayout {

    /**
     * Exact KLE coordinates parsed from `firmware/vial.json`.
     * Total horizontal span: 0.0 .. 14.5 units, vertical span: 0.0 .. 5.2 units.
     * Encoders are positioned cleanly in the inner split area above the thumb clusters.
     */
    val physicalKeys: List<CornixKeycapGeometry> = buildList {
        // --- Row 0 (Left: rows 0, Right: row 4) ---
        add(key(0, 0, x = 0.0f, y = 0.50f))
        add(key(0, 1, x = 1.0f, y = 0.50f))
        add(key(0, 2, x = 2.0f, y = 0.25f))
        add(key(0, 3, x = 3.0f, y = 0.00f))
        add(key(0, 4, x = 4.0f, y = 0.25f))
        add(key(0, 5, x = 5.0f, y = 0.50f))

        add(key(4, 5, x = 8.5f, y = 0.50f, right = true))
        add(key(4, 4, x = 9.5f, y = 0.30f, right = true))
        add(key(4, 3, x = 10.5f, y = 0.00f, right = true))
        add(key(4, 2, x = 11.5f, y = 0.33f, right = true))
        add(key(4, 1, x = 12.5f, y = 0.50f, right = true))
        add(key(4, 0, x = 13.5f, y = 0.50f, right = true))

        // --- Row 1 (Left: row 1, Right: row 5) ---
        add(key(1, 0, x = 0.0f, y = 1.50f))
        add(key(1, 1, x = 1.0f, y = 1.50f))
        add(key(1, 2, x = 2.0f, y = 1.25f))
        add(key(1, 3, x = 3.0f, y = 1.00f))
        add(key(1, 4, x = 4.0f, y = 1.25f))
        add(key(1, 5, x = 5.0f, y = 1.50f))

        add(key(5, 5, x = 8.5f, y = 1.50f, right = true))
        add(key(5, 4, x = 9.5f, y = 1.30f, right = true))
        add(key(5, 3, x = 10.5f, y = 1.00f, right = true))
        add(key(5, 2, x = 11.5f, y = 1.33f, right = true))
        add(key(5, 1, x = 12.5f, y = 1.50f, right = true))
        add(key(5, 0, x = 13.5f, y = 1.50f, right = true))

        // --- Row 2 (Left: row 2 + inner 2,6; Right: inner 5,6 + row 6) ---
        add(key(2, 0, x = 0.0f, y = 2.50f))
        add(key(2, 1, x = 1.0f, y = 2.50f))
        add(key(2, 2, x = 2.0f, y = 2.25f))
        add(key(2, 3, x = 3.0f, y = 2.00f))
        add(key(2, 4, x = 4.0f, y = 2.25f))
        add(key(2, 5, x = 5.0f, y = 2.50f))
        add(key(2, 6, x = 6.0f, y = 2.00f))

        add(key(5, 6, x = 7.5f, y = 2.00f, right = true))
        add(key(6, 5, x = 8.5f, y = 2.50f, right = true))
        add(key(6, 4, x = 9.5f, y = 2.30f, right = true))
        add(key(6, 3, x = 10.5f, y = 2.00f, right = true))
        add(key(6, 2, x = 11.5f, y = 2.33f, right = true))
        add(key(6, 1, x = 12.5f, y = 2.50f, right = true))
        add(key(6, 0, x = 13.5f, y = 2.50f, right = true))

        // --- Row 3 Bottom + Angled Thumb Clusters ---
        add(key(3, 0, x = 0.0f, y = 3.50f))
        add(key(3, 1, x = 1.0f, y = 3.50f))
        add(key(3, 2, x = 2.0f, y = 3.25f))
        add(key(3, 3, x = 3.5f, y = 3.58f))
        add(
            CornixKeycapGeometry(
                id = "3,4",
                row = 3,
                col = 4,
                x = 4.5f,
                y = 3.70f,
                rotationDeg = 11.93f,
                rx = 5.0f,
                ry = 4.75f,
                isRightHalf = false,
            ),
        )
        add(
            CornixKeycapGeometry(
                id = "3,5",
                row = 3,
                col = 5,
                x = 5.5f,
                y = 3.70f,
                rotationDeg = 23.0f,
                rx = 5.0f,
                ry = 4.75f,
                isRightHalf = false,
            ),
        )

        add(
            CornixKeycapGeometry(
                id = "7,5",
                row = 7,
                col = 5,
                x = 8.0f,
                y = 3.70f,
                rotationDeg = -23.0f,
                rx = 9.5f,
                ry = 4.75f,
                isRightHalf = true,
            ),
        )
        add(
            CornixKeycapGeometry(
                id = "7,4",
                row = 7,
                col = 4,
                x = 9.0f,
                y = 3.70f,
                rotationDeg = -11.93f,
                rx = 9.5f,
                ry = 4.75f,
                isRightHalf = true,
            ),
        )
        add(key(7, 3, x = 10.0f, y = 3.58f, right = true))
        add(key(7, 2, x = 11.5f, y = 3.25f, right = true))
        add(key(7, 1, x = 12.5f, y = 3.50f, right = true))
        add(key(7, 0, x = 13.5f, y = 3.50f, right = true))
    }

    private fun key(row: Int, col: Int, x: Float, y: Float, right: Boolean = false) =
        CornixKeycapGeometry(
            id = "$row,$col",
            row = row,
            col = col,
            x = x,
            y = y,
            isRightHalf = right,
        )

    /**
     * Built-in Cornix keymap derived from `firmware/keyboard.toml`:
     * - L0: Exact base layer from `firmware/keyboard.toml` (with MO layer keys on inner thumbs)
     * - L1: Numbers / Numpad reference layer
     * - L2: Arrow & Navigation reference layer
     * - L3: Symbols reference layer
     * - L4: Function & Cornix Bluetooth/USB control keys (BT0..BT2, Next/Prev BT, Switch, Clear)
     * - L5..L9: Transparent layers (ready to be overwritten by live Vial read or `.vil` import)
     */
    fun defaultCornixKeymap(): CornixKeymap {
        val layers = MutableList(CORNIX_LAYER_COUNT) {
            MutableList(CORNIX_ROWS) { MutableList(CORNIX_COLS) { 0x0001 } } // KC_TRNS
        }

        fun setRow(layer: Int, row: Int, vararg codes: String) {
            codes.forEachIndexed { col, name ->
                if (col < CORNIX_COLS) {
                    layers[layer][row][col] = KeycodeDecoder.parseQmkString(name)
                }
            }
        }

        // L0: Base layer matching firmware/keyboard.toml
        setRow(0, 0, "KC_ESC", "KC_Q", "KC_W", "KC_E", "KC_R", "KC_T", "KC_NO")
        setRow(0, 1, "KC_TAB", "KC_A", "KC_S", "KC_D", "KC_F", "KC_G", "KC_NO")
        setRow(0, 2, "KC_LSFT", "KC_Z", "KC_X", "KC_C", "KC_V", "KC_B", "KC_NO")
        setRow(0, 3, "KC_LCTL", "KC_LGUI", "KC_LALT", "MO(1)", "KC_SPC", "MO(2)", "KC_NO")

        setRow(0, 4, "KC_BSPC", "KC_P", "KC_O", "KC_I", "KC_U", "KC_Y", "KC_NO")
        setRow(0, 5, "KC_QUOT", "KC_SCLN", "KC_L", "KC_K", "KC_J", "KC_H", "KC_NO")
        setRow(0, 6, "KC_RSFT", "KC_SLSH", "KC_DOT", "KC_COMM", "KC_M", "KC_N", "KC_NO")
        setRow(0, 7, "KC_RCTL", "KC_APP", "KC_RALT", "MO(4)", "KC_ENT", "MO(3)", "KC_NO")

        // L1: Numbers
        setRow(1, 0, "KC_GRV", "KC_1", "KC_2", "KC_3", "KC_4", "KC_5", "KC_NO")
        setRow(1, 1, "KC_TRNS", "KC_F1", "KC_F2", "KC_F3", "KC_F4", "KC_F5", "KC_NO")
        setRow(1, 4, "KC_DEL", "KC_0", "KC_9", "KC_8", "KC_7", "KC_6", "KC_NO")
        setRow(1, 5, "KC_EQL", "KC_MINS", "KC_P6", "KC_P5", "KC_P4", "KC_PPLS", "KC_NO")
        setRow(1, 6, "KC_TRNS", "KC_PSLS", "KC_P3", "KC_P2", "KC_P1", "KC_PAST", "KC_NO")

        // L2: Arrows / Navigation
        setRow(2, 4, "KC_DEL", "KC_PGUP", "KC_UP", "KC_HOME", "KC_TRNS", "KC_TRNS", "KC_NO")
        setRow(2, 5, "KC_TRNS", "KC_PGDN", "KC_RGHT", "KC_DOWN", "KC_LEFT", "KC_END", "KC_NO")

        // L3: Symbols
        setRow(3, 0, "KC_TILD", "KC_EXLM", "KC_AT", "KC_HASH", "KC_DLR", "KC_PERC", "KC_NO")
        setRow(3, 4, "KC_BSLS", "KC_RPRN", "KC_LPRN", "KC_ASTR", "KC_AMPR", "KC_CIRC", "KC_NO")
        setRow(3, 5, "KC_PIPE", "KC_COLN", "KC_RCBR", "KC_LCBR", "KC_PLUS", "KC_UNDS", "KC_NO")
        setRow(3, 6, "KC_TRNS", "KC_QUES", "KC_RBRC", "KC_LBRC", "KC_RABK", "KC_LABK", "KC_NO")

        // L4: Function / Cornix BLE & Output Control
        setRow(4, 0, "QK_BOOT", "BT0", "BT1", "BT2", "SWITCH", "NEXT_BT", "KC_NO")
        setRow(4, 1, "KC_TRNS", "KC_F1", "KC_F2", "KC_F3", "KC_F4", "PREV_BT", "KC_NO")
        setRow(4, 2, "KC_TRNS", "CLR_BT", "CLR_PEER", "KC_TRNS", "KC_TRNS", "KC_TRNS", "KC_NO")
        setRow(4, 4, "KC_MUTE", "KC_F12", "KC_F11", "KC_F10", "KC_F9", "KC_F8", "KC_NO")
        setRow(4, 5, "KC_VOLU", "KC_VOLD", "KC_MPLY", "KC_MNXT", "KC_MPRV", "KC_F7", "KC_NO")

        val encoders = List(CORNIX_LAYER_COUNT) { layer ->
            if (layer == 0) {
                listOf(
                    EncoderMapping(ccw = 0x4E, cw = 0x4B), // PgDn / PgUp (keyboard.toml)
                    EncoderMapping(ccw = 0xA9, cw = 0xAA), // VolUp / VolDown (keyboard.toml)
                )
            } else {
                listOf(
                    EncoderMapping(ccw = 0x01, cw = 0x01),
                    EncoderMapping(ccw = 0x01, cw = 0x01),
                )
            }
        }

        return CornixKeymap(
            sourceLabel = "標準レイアウト (keyboard.toml)",
            layers = layers,
            encoders = encoders,
            tapDances = emptyList(),
            combos = emptyList(),
        )
    }

    /** Parse a Vial backup `.vil` JSON file exported from Vial / vial.rocks. */
    fun parseVilJson(jsonText: String, fileName: String = "Imported .vil"): Result<CornixKeymap> {
        return runCatching {
            val root = Json.parseToJsonElement(jsonText) as? JsonObject
                ?: error("JSON オブジェクトではありません")

            val layoutElem = root["layout"] as? JsonArray
                ?: error("Vial の layout 配列が見つかりません")

            val layers = MutableList(CORNIX_LAYER_COUNT) {
                MutableList(CORNIX_ROWS) { MutableList(CORNIX_COLS) { 0 } }
            }

            layoutElem.forEachIndexed { layerIdx, layerJson ->
                if (layerIdx >= CORNIX_LAYER_COUNT) return@forEachIndexed
                val rowArr = layerJson as? JsonArray ?: return@forEachIndexed
                rowArr.forEachIndexed { rowIdx, rowJson ->
                    if (rowIdx >= CORNIX_ROWS) return@forEachIndexed
                    val colArr = rowJson as? JsonArray ?: return@forEachIndexed
                    colArr.forEachIndexed { colIdx, keyElem ->
                        if (colIdx >= CORNIX_COLS) return@forEachIndexed
                        layers[layerIdx][rowIdx][colIdx] = parseJsonKeycode(keyElem)
                    }
                }
            }

            val encoders = MutableList(CORNIX_LAYER_COUNT) {
                MutableList(CORNIX_ENCODER_COUNT) { EncoderMapping() }
            }
            (root["encoder_layout"] as? JsonArray)?.forEachIndexed { layerIdx, layerJson ->
                if (layerIdx >= CORNIX_LAYER_COUNT) return@forEachIndexed
                val encArr = layerJson as? JsonArray ?: return@forEachIndexed
                encArr.forEachIndexed { encIdx, pairJson ->
                    if (encIdx >= CORNIX_ENCODER_COUNT) return@forEachIndexed
                    val pair = pairJson as? JsonArray ?: return@forEachIndexed
                    val ccw = pair.getOrNull(0)?.let(::parseJsonKeycode) ?: 0
                    val cw = pair.getOrNull(1)?.let(::parseJsonKeycode) ?: 0
                    encoders[layerIdx][encIdx] = EncoderMapping(ccw = ccw, cw = cw)
                }
            }

            val tapDances = mutableListOf<TapDanceEntry>()
            (root["tap_dance"] as? JsonArray)?.forEachIndexed { idx, entryJson ->
                val arr = entryJson as? JsonArray ?: return@forEachIndexed
                val onTap = arr.getOrNull(0)?.let(::parseJsonKeycode) ?: 0
                val onHold = arr.getOrNull(1)?.let(::parseJsonKeycode) ?: 0
                val onDouble = arr.getOrNull(2)?.let(::parseJsonKeycode) ?: 0
                val onTapHold = arr.getOrNull(3)?.let(::parseJsonKeycode) ?: 0
                val term = (arr.getOrNull(4) as? JsonPrimitive)?.intOrNull ?: 250
                if (onTap != 0 || onHold != 0 || onDouble != 0 || onTapHold != 0) {
                    tapDances += TapDanceEntry(idx, onTap, onHold, onDouble, onTapHold, term)
                }
            }

            val combos = mutableListOf<ComboEntry>()
            (root["combo"] as? JsonArray)?.forEachIndexed { idx, entryJson ->
                val arr = entryJson as? JsonArray ?: return@forEachIndexed
                if (arr.size >= 5) {
                    val triggers = (0 until 4).mapNotNull { i ->
                        val kc = parseJsonKeycode(arr[i])
                        if (kc != 0) kc else null
                    }
                    val output = parseJsonKeycode(arr[4])
                    if (triggers.isNotEmpty() && output != 0) {
                        combos += ComboEntry(idx, triggers, output)
                    }
                }
            }

            CornixKeymap(
                sourceLabel = "Vial ファイル ($fileName)",
                layers = layers,
                encoders = encoders,
                tapDances = tapDances,
                combos = combos,
                updatedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    private fun parseJsonKeycode(elem: JsonElement): Int {
        val prim = elem as? JsonPrimitive ?: return 0
        prim.intOrNull?.let { return if (it < 0) 0 else it and 0xFFFF }
        return KeycodeDecoder.parseQmkString(prim.content)
    }
}
