package com.example.protocol

import com.example.model.DecodedKey
import com.example.model.KeyCategory

/**
 * Decodes QMK / VIA / Vial 16-bit keycodes (matching firmware/vendor/rmk/src/host/via/keycode_convert.rs)
 * and parses QMK keycode strings from Vial `.vil` backup files.
 */
object KeycodeDecoder {

    private data class BasicKey(
        val label: String,
        val qmk: String,
        val desc: String,
        val category: KeyCategory,
    )

    private val customCornixKeys: Map<Int, BasicKey> = mapOf(
        0x7E00 to BasicKey("BT0", "USER00", "Bluetooth チャンネル 0 へ切替", KeyCategory.CUSTOM_BT),
        0x7E01 to BasicKey("BT1", "USER01", "Bluetooth チャンネル 1 へ切替", KeyCategory.CUSTOM_BT),
        0x7E02 to BasicKey("BT2", "USER02", "Bluetooth チャンネル 2 へ切替", KeyCategory.CUSTOM_BT),
        0x7E03 to BasicKey("Next\nBT", "USER03", "次の Bluetooth チャンネルへ切替", KeyCategory.CUSTOM_BT),
        0x7E04 to BasicKey("Prev\nBT", "USER04", "前の Bluetooth チャンネルへ切替", KeyCategory.CUSTOM_BT),
        0x7E05 to BasicKey("Clr\nBT", "USER05", "現在の BT チャンネルのペアリング情報を消去", KeyCategory.CUSTOM_BT),
        0x7E06 to BasicKey("USB/\nBLE", "USER06", "出力先を USB / BLE 間で切替", KeyCategory.CUSTOM_BT),
        0x7E07 to BasicKey("Clr\nPeer", "USER07", "左右分割スプリットのペアリング情報を消去", KeyCategory.CUSTOM_BT),
    )

    private val basicKeyMap: Map<Int, BasicKey> = buildMap {
        put(0x00, BasicKey("", "KC_NO", "割り当てなし", KeyCategory.NONE))
        put(0x01, BasicKey("▽", "KC_TRNS", "透過 (下位レイヤーを使用)", KeyCategory.TRANSPARENT))

        // Letters A-Z (0x04..0x1D)
        for (i in 0 until 26) {
            val ch = ('A' + i).toString()
            put(0x04 + i, BasicKey(ch, "KC_$ch", "文字 $ch", KeyCategory.ALPHA))
        }

        // Numbers 1-9, 0 (0x1E..0x27)
        val nums = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        nums.forEachIndexed { idx, n ->
            put(0x1E + idx, BasicKey(n, "KC_$n", "数字 $n", KeyCategory.NUMBER))
        }

        // Control & editing
        put(0x28, BasicKey("Ent", "KC_ENT", "Enter", KeyCategory.NAVIGATION))
        put(0x29, BasicKey("Esc", "KC_ESC", "Escape", KeyCategory.NAVIGATION))
        put(0x2A, BasicKey("BkSp", "KC_BSPC", "Backspace", KeyCategory.NAVIGATION))
        put(0x2B, BasicKey("Tab", "KC_TAB", "Tab", KeyCategory.NAVIGATION))
        put(0x2C, BasicKey("Space", "KC_SPC", "Space", KeyCategory.NAVIGATION))

        // Symbols
        put(0x2D, BasicKey("-", "KC_MINS", "ハイフン (- / _)", KeyCategory.SYMBOL))
        put(0x2E, BasicKey("=", "KC_EQL", "イコール (= / +)", KeyCategory.SYMBOL))
        put(0x2F, BasicKey("[", "KC_LBRC", "左角括弧 ([ / {)", KeyCategory.SYMBOL))
        put(0x30, BasicKey("]", "KC_RBRC", "右角括弧 (] / })", KeyCategory.SYMBOL))
        put(0x31, BasicKey("\\", "KC_BSLS", "バックスラッシュ (\\ / |)", KeyCategory.SYMBOL))
        put(0x32, BasicKey("#", "KC_NUHS", "Non-US #", KeyCategory.SYMBOL))
        put(0x33, BasicKey(";", "KC_SCLN", "セミコロン (; / :)", KeyCategory.SYMBOL))
        put(0x34, BasicKey("'", "KC_QUOT", "クォート (' / \")", KeyCategory.SYMBOL))
        put(0x35, BasicKey("`", "KC_GRV", "バッククォート (` / ~)", KeyCategory.SYMBOL))
        put(0x36, BasicKey(",", "KC_COMM", "カンマ (, / <)", KeyCategory.SYMBOL))
        put(0x37, BasicKey(".", "KC_DOT", "ピリオド (. / >)", KeyCategory.SYMBOL))
        put(0x38, BasicKey("/", "KC_SLSH", "スラッシュ (/ / ?)", KeyCategory.SYMBOL))
        put(0x39, BasicKey("Caps", "KC_CAPS", "Caps Lock", KeyCategory.MODIFIER))

        // F1-F12 (0x3A..0x45)
        for (i in 1..12) {
            put(0x39 + i, BasicKey("F$i", "KC_F$i", "ファンクション F$i", KeyCategory.NAVIGATION))
        }

        // System & navigation
        put(0x46, BasicKey("PrtSc", "KC_PSCR", "Print Screen", KeyCategory.NAVIGATION))
        put(0x47, BasicKey("ScrLk", "KC_SCRL", "Scroll Lock", KeyCategory.NAVIGATION))
        put(0x48, BasicKey("Pause", "KC_PAUS", "Pause / Break", KeyCategory.NAVIGATION))
        put(0x49, BasicKey("Ins", "KC_INS", "Insert", KeyCategory.NAVIGATION))
        put(0x4A, BasicKey("Home", "KC_HOME", "Home", KeyCategory.NAVIGATION))
        put(0x4B, BasicKey("PgUp", "KC_PGUP", "Page Up", KeyCategory.NAVIGATION))
        put(0x4C, BasicKey("Del", "KC_DEL", "Delete", KeyCategory.NAVIGATION))
        put(0x4D, BasicKey("End", "KC_END", "End", KeyCategory.NAVIGATION))
        put(0x4E, BasicKey("PgDn", "KC_PGDN", "Page Down", KeyCategory.NAVIGATION))
        put(0x4F, BasicKey("→", "KC_RGHT", "右矢印", KeyCategory.NAVIGATION))
        put(0x50, BasicKey("←", "KC_LEFT", "左矢印", KeyCategory.NAVIGATION))
        put(0x51, BasicKey("↓", "KC_DOWN", "下矢印", KeyCategory.NAVIGATION))
        put(0x52, BasicKey("↑", "KC_UP", "上矢印", KeyCategory.NAVIGATION))

        // Numpad
        put(0x53, BasicKey("NumLk", "KC_NUM", "Num Lock", KeyCategory.NUMBER))
        put(0x54, BasicKey("KP/", "KC_PSLS", "テンキー /", KeyCategory.NUMBER))
        put(0x55, BasicKey("KP*", "KC_PAST", "テンキー *", KeyCategory.NUMBER))
        put(0x56, BasicKey("KP-", "KC_PMNS", "テンキー -", KeyCategory.NUMBER))
        put(0x57, BasicKey("KP+", "KC_PPLS", "テンキー +", KeyCategory.NUMBER))
        put(0x58, BasicKey("KPEnt", "KC_PENT", "テンキー Enter", KeyCategory.NUMBER))
        for (i in 1..9) {
            put(0x58 + i, BasicKey("KP$i", "KC_P$i", "テンキー $i", KeyCategory.NUMBER))
        }
        put(0x62, BasicKey("KP0", "KC_P0", "テンキー 0", KeyCategory.NUMBER))
        put(0x63, BasicKey("KP.", "KC_PDOT", "テンキー .", KeyCategory.NUMBER))
        put(0x64, BasicKey("NUBS", "KC_NUBS", "Non-US \\", KeyCategory.SYMBOL))
        put(0x65, BasicKey("Menu", "KC_APP", "コンテキストメニュー", KeyCategory.MODIFIER))

        // F13-F24 (0x68..0x73)
        for (i in 13..24) {
            put(0x68 + (i - 13), BasicKey("F$i", "KC_F$i", "ファンクション F$i", KeyCategory.NAVIGATION))
        }

        // JIS / International keys
        put(0x87, BasicKey("Ro", "KC_INT1", "JIS ろ (\\_)", KeyCategory.SYMBOL))
        put(0x88, BasicKey("仮名", "KC_INT2", "カタカナ / ひらがな", KeyCategory.MODIFIER))
        put(0x89, BasicKey("¥", "KC_INT3", "JIS ¥ / |", KeyCategory.SYMBOL))
        put(0x8A, BasicKey("変換", "KC_INT4", "変換", KeyCategory.MODIFIER))
        put(0x8B, BasicKey("無変換", "KC_INT5", "無変換", KeyCategory.MODIFIER))
        put(0x90, BasicKey("かな", "KC_LNG1", "かな / IME ON", KeyCategory.MODIFIER))
        put(0x91, BasicKey("英数", "KC_LNG2", "英数 / IME OFF", KeyCategory.MODIFIER))

        // Media / Consumer (QMK basic 0xA5..0xBD)
        put(0xA8, BasicKey("Mute", "KC_MUTE", "消音", KeyCategory.MEDIA))
        put(0xA9, BasicKey("Vol+", "KC_VOLU", "音量アップ", KeyCategory.MEDIA))
        put(0xAA, BasicKey("Vol-", "KC_VOLD", "音量ダウン", KeyCategory.MEDIA))
        put(0xAB, BasicKey("Next", "KC_MNXT", "次の曲", KeyCategory.MEDIA))
        put(0xAC, BasicKey("Prev", "KC_MPRV", "前の曲", KeyCategory.MEDIA))
        put(0xAD, BasicKey("Stop", "KC_MSTP", "停止", KeyCategory.MEDIA))
        put(0xAE, BasicKey("Play", "KC_MPLY", "再生 / 一時停止", KeyCategory.MEDIA))
        put(0xBD, BasicKey("Bri+", "KC_BRIU", "輝度アップ", KeyCategory.MEDIA))
        put(0xBE, BasicKey("Bri-", "KC_BRID", "輝度ダウン", KeyCategory.MEDIA))

        // Modifiers (0xE0..0xE7)
        put(0xE0, BasicKey("LCtl", "KC_LCTL", "Left Control", KeyCategory.MODIFIER))
        put(0xE1, BasicKey("LSft", "KC_LSFT", "Left Shift", KeyCategory.MODIFIER))
        put(0xE2, BasicKey("LAlt", "KC_LALT", "Left Alt", KeyCategory.MODIFIER))
        put(0xE3, BasicKey("LGui", "KC_LGUI", "Left Win / Cmd", KeyCategory.MODIFIER))
        put(0xE4, BasicKey("RCtl", "KC_RCTL", "Right Control", KeyCategory.MODIFIER))
        put(0xE5, BasicKey("RSft", "KC_RSFT", "Right Shift", KeyCategory.MODIFIER))
        put(0xE6, BasicKey("RAlt", "KC_RALT", "Right Alt", KeyCategory.MODIFIER))
        put(0xE7, BasicKey("RGui", "KC_RGUI", "Right Win / Cmd", KeyCategory.MODIFIER))
    }

    private val qmkNameToCode: Map<String, Int> = buildMap {
        basicKeyMap.forEach { (code, info) -> put(info.qmk, code) }
        customCornixKeys.forEach { (code, info) ->
            put(info.qmk, code)
            put("QK_KB_${code - 0x7E00}", code)
        }
        // Common aliases in Vial .vil files & keyboard.toml
        put("KC_ENTER", 0x28)
        put("KC_ESCAPE", 0x29)
        put("KC_BSPACE", 0x2A)
        put("KC_BACKSPACE", 0x2A)
        put("KC_SPACE", 0x2C)
        put("KC_MINUS", 0x2D)
        put("KC_EQUAL", 0x2E)
        put("KC_LBRACKET", 0x2F)
        put("KC_RBRACKET", 0x30)
        put("KC_BSLASH", 0x31)
        put("KC_SCOLON", 0x33)
        put("KC_SEMICOLON", 0x33)
        put("KC_QUOTE", 0x34)
        put("KC_GRAVE", 0x35)
        put("KC_COMMA", 0x36)
        put("KC_SLASH", 0x38)
        put("KC_CAPSLOCK", 0x39)
        put("KC_PSCREEN", 0x46)
        put("KC_DELETE", 0x4C)
        put("KC_RIGHT", 0x4F)
        put("KC_LCTRL", 0xE0)
        put("KC_LSHIFT", 0xE1)
        put("KC_RCTRL", 0xE4)
        put("KC_RSHIFT", 0xE5)
        put("KC_APPLICATION", 0x65)
        put("KC_MENU", 0x65)
        put("KC_AUDIO_VOL_UP", 0xA9)
        put("KC_AUDIO_VOL_DOWN", 0xAA)
        put("KC_AUDIO_MUTE", 0xA8)
        put("KC_MEDIA_PLAY_PAUSE", 0xAE)
        put("KC_MEDIA_NEXT_TRACK", 0xAB)
        put("KC_MEDIA_PREV_TRACK", 0xAC)
        put("KC_LANG1", 0x90)
        put("KC_LANG2", 0x91)
        put("KC_TRANSPARENT", 0x01)
        put("_______", 0x01)
        put("XXXXXXX", 0x00)
        put("KC_GESC", 0x7C16)
        put("QK_GESC", 0x7C16)
        put("CW_TOGG", 0x7C73)
        put("QK_REP", 0x7C79)
        put("TL_LOWR", 0x7C77)
        put("TL_UPPR", 0x7C78)
        put("QK_BOOT", 0x7C00)
        put("RESET", 0x7C00)
        put("BT0", 0x7E00)
        put("BT1", 0x7E01)
        put("BT2", 0x7E02)
        put("NEXT_BT", 0x7E03)
        put("PREV_BT", 0x7E04)
        put("CLR_BT", 0x7E05)
        put("SWITCH", 0x7E06)
        put("CLR_PEER", 0x7E07)
        // Shifted symbols shorthand (LShift + base key = 0x0200 | base)
        put("KC_TILD", 0x0235)
        put("KC_EXLM", 0x021E)
        put("KC_AT", 0x021F)
        put("KC_HASH", 0x0220)
        put("KC_DLR", 0x0221)
        put("KC_PERC", 0x0222)
        put("KC_CIRC", 0x0223)
        put("KC_AMPR", 0x0224)
        put("KC_ASTR", 0x0225)
        put("KC_LPRN", 0x0226)
        put("KC_RPRN", 0x0227)
        put("KC_UNDS", 0x022D)
        put("KC_PLUS", 0x022E)
        put("KC_LCBR", 0x022F)
        put("KC_RCBR", 0x0230)
        put("KC_PIPE", 0x0231)
        put("KC_COLN", 0x0233)
        put("KC_DQUO", 0x0234)
        put("KC_LABK", 0x0236)
        put("KC_RABK", 0x0237)
        put("KC_QUES", 0x0238)
    }

    private val shiftedSymbolLabels: Map<Int, String> = mapOf(
        0x1E to "!", 0x1F to "@", 0x20 to "#", 0x21 to "$", 0x22 to "%",
        0x23 to "^", 0x24 to "&", 0x25 to "*", 0x26 to "(", 0x27 to ")",
        0x2D to "_", 0x2E to "+", 0x2F to "{", 0x30 to "}", 0x31 to "|",
        0x33 to ":", 0x34 to "\"", 0x35 to "~", 0x36 to "<", 0x37 to ">", 0x38 to "?",
    )

    private fun modifierLabel(packed5: Int): String {
        val right = (packed5 and 0x10) != 0
        val ctrl = (packed5 and 0x01) != 0
        val shift = (packed5 and 0x02) != 0
        val alt = (packed5 and 0x04) != 0
        val gui = (packed5 and 0x08) != 0
        if (ctrl && shift && alt && gui) return "Hypr"
        if (ctrl && shift && alt) return "Meh"
        val parts = mutableListOf<String>()
        if (ctrl) parts += if (right) "RCtl" else "Ctl"
        if (shift) parts += if (right) "RSft" else "Sft"
        if (alt) parts += if (right) "RAlt" else "Alt"
        if (gui) parts += if (right) "RGui" else "Gui"
        return parts.joinToString("+").ifEmpty { "Mod" }
    }

    fun decode(keycode: Int): DecodedKey {
        val code = keycode and 0xFFFF

        basicKeyMap[code]?.let {
            return DecodedKey(code, it.label, null, it.qmk, it.desc, it.category)
        }
        customCornixKeys[code]?.let {
            return DecodedKey(code, it.label, "CORNIX", it.qmk, it.desc, it.category)
        }

        // KeyWithModifier: 0x0100..0x1FFF
        if (code in 0x0100..0x1FFF) {
            val modBits = (code ushr 8) and 0x1F
            val baseCode = code and 0xFF
            // Pure Left-Shift + symbol -> show clean shifted character
            if (modBits == 0x02 && shiftedSymbolLabels.containsKey(baseCode)) {
                val sym = shiftedSymbolLabels.getValue(baseCode)
                return DecodedKey(code, sym, null, "LSFT(${basicKeyMap[baseCode]?.qmk ?: baseCode})", "シフト記号 $sym", KeyCategory.SYMBOL)
            }
            val base = basicKeyMap[baseCode]
            val modStr = modifierLabel(modBits)
            return DecodedKey(
                rawCode = code,
                primary = base?.label ?: "0x%02X".format(baseCode),
                secondary = modStr,
                qmkName = "$modStr(${base?.qmk ?: "0x%02X".format(baseCode)})",
                description = "$modStr + ${base?.desc ?: "0x%02X".format(baseCode)}",
                category = KeyCategory.MODIFIER,
            )
        }

        // Mod-Tap: 0x2000..0x3FFF
        if (code in 0x2000..0x3FFF) {
            val modBits = (code ushr 8) and 0x1F
            val tapCode = code and 0xFF
            val base = basicKeyMap[tapCode]
            val modStr = modifierLabel(modBits)
            return DecodedKey(
                rawCode = code,
                primary = base?.label ?: "0x%02X".format(tapCode),
                secondary = modStr,
                qmkName = "${modStr}_T(${base?.qmk ?: tapCode})",
                description = "タップ: ${base?.label ?: tapCode} / 長押し: $modStr",
                category = KeyCategory.MODIFIER,
            )
        }

        // Layer-Tap: 0x4000..0x4FFF
        if (code in 0x4000..0x4FFF) {
            val layer = (code ushr 8) and 0x0F
            val tapCode = code and 0xFF
            val base = basicKeyMap[tapCode]
            return DecodedKey(
                rawCode = code,
                primary = base?.label ?: "0x%02X".format(tapCode),
                secondary = "LT$layer",
                qmkName = "LT($layer, ${base?.qmk ?: tapCode})",
                description = "タップ: ${base?.label ?: tapCode} / 長押し: Layer $layer",
                category = KeyCategory.LAYER,
            )
        }

        // Layer + Modifier: 0x5000..0x51FF
        if (code in 0x5000..0x51FF) {
            val layer = (code ushr 5) and 0x0F
            val modStr = modifierLabel(code and 0x1F)
            return DecodedKey(code, "L$layer", modStr, "LM($layer, $modStr)", "Layer $layer + $modStr", KeyCategory.LAYER)
        }

        // Layer operations: 0x5200..0x52BF
        when (code) {
            in 0x5200..0x521F -> {
                val l = code and 0x0F
                return DecodedKey(code, "TO($l)", "LAYER", "TO($l)", "Layer $l のみ有効化", KeyCategory.LAYER)
            }
            in 0x5220..0x523F -> {
                val l = code and 0x0F
                return DecodedKey(code, "MO($l)", "HOLD", "MO($l)", "押下中のみ Layer $l を有効化", KeyCategory.LAYER)
            }
            in 0x5240..0x525F -> {
                val l = code and 0x0F
                return DecodedKey(code, "DF($l)", "DEF", "DF($l)", "デフォルトレイヤーを $l に変更", KeyCategory.LAYER)
            }
            in 0x5260..0x527F -> {
                val l = code and 0x0F
                return DecodedKey(code, "TG($l)", "TOG", "TG($l)", "Layer $l のオン/オフ切替", KeyCategory.LAYER)
            }
            in 0x5280..0x529F -> {
                val l = code and 0x0F
                return DecodedKey(code, "OSL($l)", "1SHOT", "OSL($l)", "ワンショット Layer $l", KeyCategory.LAYER)
            }
            in 0x52A0..0x52BF -> {
                val modStr = modifierLabel(code and 0x1F)
                return DecodedKey(code, modStr, "OSM", "OSM($modStr)", "ワンショット修飾キー ($modStr)", KeyCategory.MODIFIER)
            }
            in 0x5700..0x57FF -> {
                val idx = code and 0xFF
                return DecodedKey(code, "TD($idx)", "MORSE", "TD($idx)", "Tap Dance / Morse #$idx", KeyCategory.TAP_DANCE)
            }
            in 0x7700..0x771F -> {
                val idx = code and 0x1F
                return DecodedKey(code, "M$idx", "MACRO", "M$idx", "マクロ #$idx", KeyCategory.MACRO)
            }
            0x7C00 -> return DecodedKey(code, "BOOT", "SYS", "QK_BOOT", "ブートローダー起動", KeyCategory.CUSTOM_BT)
            0x7C16 -> return DecodedKey(code, "GEsc", null, "QK_GESC", "Grave Escape (Esc / Shift+`)", KeyCategory.NAVIGATION)
            0x7C73 -> return DecodedKey(code, "CapsW", null, "CW_TOGG", "Caps Word 切替", KeyCategory.MODIFIER)
            0x7C77 -> return DecodedKey(code, "Lower", "TRI", "TL_LOWR", "Tri-Layer Lower", KeyCategory.LAYER)
            0x7C78 -> return DecodedKey(code, "Upper", "TRI", "TL_UPPR", "Tri-Layer Upper", KeyCategory.LAYER)
            0x7C79 -> return DecodedKey(code, "Rep", null, "QK_REP", "直前のキーをリピート", KeyCategory.NAVIGATION)
        }

        return DecodedKey(
            rawCode = code,
            primary = "0x%04X".format(code),
            secondary = null,
            qmkName = "0x%04X".format(code),
            description = "カスタムキーコード (0x%04X)".format(code),
            category = KeyCategory.SYMBOL,
        )
    }

    /** Parse a Vial `.vil` JSON keycode string (or integer) into a 16-bit VIA keycode. */
    fun parseQmkString(raw: String): Int {
        val s = raw.trim()
        if (s.isEmpty() || s == "-1") return 0
        if (s.startsWith("0x", ignoreCase = true)) {
            return s.substring(2).toIntOrNull(16) ?: 0
        }
        s.toIntOrNull()?.let { return it and 0xFFFF }

        qmkNameToCode[s]?.let { return it }

        // Function-like keycodes: LT1(KC_SPC), MO(2), TG(1), TO(0), DF(0), OSL(1), TD(0), M0, LCTL(KC_C), LCTL_T(KC_A)
        val openIdx = s.indexOf('(')
        val closeIdx = s.lastIndexOf(')')
        if (openIdx > 0 && closeIdx > openIdx) {
            val fn = s.substring(0, openIdx).trim()
            val arg = s.substring(openIdx + 1, closeIdx).trim()

            // LTn(key) or LT(n, key)
            if (fn == "LT") {
                val parts = arg.split(',').map { it.trim() }
                if (parts.size == 2) {
                    val layer = parts[0].toIntOrNull() ?: 0
                    val key = parseQmkString(parts[1]) and 0xFF
                    return 0x4000 or ((layer and 0x0F) shl 8) or key
                }
            }
            if (fn.startsWith("LT") && fn.length > 2) {
                val layer = fn.substring(2).toIntOrNull()
                if (layer != null) {
                    val key = parseQmkString(arg) and 0xFF
                    return 0x4000 or ((layer and 0x0F) shl 8) or key
                }
            }

            when (fn) {
                "TO" -> return 0x5200 or ((arg.toIntOrNull() ?: 0) and 0x0F)
                "MO" -> return 0x5220 or ((arg.toIntOrNull() ?: 0) and 0x0F)
                "DF" -> return 0x5240 or ((arg.toIntOrNull() ?: 0) and 0x0F)
                "TG" -> return 0x5260 or ((arg.toIntOrNull() ?: 0) and 0x0F)
                "OSL" -> return 0x5280 or ((arg.toIntOrNull() ?: 0) and 0x0F)
                "TD" -> return 0x5700 or ((arg.toIntOrNull() ?: 0) and 0xFF)
                "OSM" -> return 0x52A0 or parseModMask(arg)
            }

            // Mod-Tap: LCTL_T(KC_A), LSFT_T(...), LALT_T(...), LGUI_T(...), RCTL_T(...), etc.
            if (fn.endsWith("_T")) {
                val modName = fn.removeSuffix("_T")
                val modBits = parseModMask(modName)
                val key = parseQmkString(arg) and 0xFF
                return 0x2000 or ((modBits and 0x1F) shl 8) or key
            }

            // Modifier + Key: LCTL(KC_C), LSFT(KC_1), LALT(KC_TAB), LGUI(KC_L), C(...), S(...), A(...), G(...)
            val modBits = parseModMask(fn)
            if (modBits != 0) {
                val key = parseQmkString(arg) and 0xFF
                return ((modBits and 0x1F) shl 8) or key
            }
        }

        // Macro M0..M31
        if (s.startsWith("M") && s.length in 2..3) {
            val idx = s.substring(1).toIntOrNull()
            if (idx != null && idx in 0..31) return 0x7700 or idx
        }

        // User0..User7
        if (s.startsWith("USER")) {
            val idx = s.substring(4).toIntOrNull()
            if (idx != null && idx in 0..15) return 0x7E00 or idx
        }

        return 0
    }

    private fun parseModMask(name: String): Int = when (name.uppercase()) {
        "LCTL", "C", "MOD_LCTL", "CTL" -> 0x01
        "LSFT", "S", "MOD_LSFT", "SFT" -> 0x02
        "LALT", "A", "MOD_LALT", "ALT" -> 0x04
        "LGUI", "G", "MOD_LGUI", "GUI", "LCMD", "LWIN" -> 0x08
        "RCTL", "MOD_RCTL" -> 0x11
        "RSFT", "MOD_RSFT" -> 0x12
        "RALT", "MOD_RALT" -> 0x14
        "RGUI", "MOD_RGUI", "RCMD", "RWIN" -> 0x18
        "LCS", "C_S" -> 0x03
        "LCA" -> 0x05
        "LSA" -> 0x06
        "MEH" -> 0x07
        "HYPR", "ALL" -> 0x0F
        "RCS" -> 0x13
        "RCA" -> 0x15
        "RSA" -> 0x16
        else -> 0
    }
}
