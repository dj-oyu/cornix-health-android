package com.example.protocol

import com.example.model.CORNIX_COLS
import com.example.model.CORNIX_ENCODER_COUNT
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CORNIX_ROWS
import com.example.model.ComboEntry
import com.example.model.CornixKeymap
import com.example.model.EncoderMapping
import com.example.model.TapDanceEntry

/** Reads the live keymap with Vial commands, over whichever transport [transact] wraps. */
object KeymapReader {

    /** @param transact sends one 32-byte request and returns its 32-byte reply, or throws. */
    suspend fun read(sourceLabel: String, transact: suspend (ByteArray) -> ByteArray): CornixKeymap {
        val layerCount = u8(transact(CornixProtocol.cmdViaGetLayerCount()), 1).coerceIn(1, CORNIX_LAYER_COUNT)

        val totalBytes = layerCount * CORNIX_ROWS * CORNIX_COLS * 2
        val raw = ByteArray(totalBytes)
        var offset = 0
        while (offset < totalBytes) {
            val chunk = minOf(28, totalBytes - offset)
            val resp = transact(CornixProtocol.cmdViaGetKeymapBuffer(offset, chunk))
            System.arraycopy(resp, 4, raw, offset, chunk)
            offset += chunk
        }

        val layers = List(CORNIX_LAYER_COUNT) { l ->
            List(CORNIX_ROWS) { r ->
                List(CORNIX_COLS) { c ->
                    if (l >= layerCount) 0x0001 else u16Be(raw, ((l * CORNIX_ROWS + r) * CORNIX_COLS + c) * 2)
                }
            }
        }

        val encoders = List(CORNIX_LAYER_COUNT) { l ->
            List(CORNIX_ENCODER_COUNT) { encIdx ->
                if (l >= layerCount) {
                    EncoderMapping()
                } else {
                    val resp = transact(CornixProtocol.cmdVialGetEncoder(l, encIdx))
                    EncoderMapping(ccw = u16Be(resp, 0), cw = u16Be(resp, 2))
                }
            }
        }

        val counts = transact(CornixProtocol.cmdVialGetDynamicCounts())
        val tapDanceCount = u8(counts, 0).coerceAtMost(32)
        val comboCount = u8(counts, 1).coerceAtMost(32)

        val tapDances = mutableListOf<TapDanceEntry>()
        for (i in 0 until tapDanceCount) {
            val resp = transact(CornixProtocol.cmdVialGetTapDance(i))
            if (u8(resp, 0) != 0) continue
            val entry = TapDanceEntry(
                index = i,
                onTap = u16Le(resp, 1),
                onHold = u16Le(resp, 3),
                onDoubleTap = u16Le(resp, 5),
                onTapHold = u16Le(resp, 7),
                tappingTermMs = u16Le(resp, 9),
            )
            if (entry.onTap != 0 || entry.onHold != 0 || entry.onDoubleTap != 0 || entry.onTapHold != 0) {
                tapDances += entry
            }
        }

        val combos = mutableListOf<ComboEntry>()
        for (i in 0 until comboCount) {
            val resp = transact(CornixProtocol.cmdVialGetCombo(i))
            if (u8(resp, 0) != 0) continue
            val triggers = (0 until 4).map { k -> u16Le(resp, 1 + k * 2) }.filter { it != 0 }
            val output = u16Le(resp, 9)
            if (triggers.isNotEmpty() && output != 0) {
                combos += ComboEntry(i, triggers, output)
            }
        }

        return CornixKeymap(
            sourceLabel = sourceLabel,
            layers = layers,
            encoders = encoders,
            tapDances = tapDances,
            combos = combos,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    private fun u8(buf: ByteArray, offset: Int): Int = buf[offset].toInt() and 0xFF
    private fun u16Le(buf: ByteArray, offset: Int): Int = u8(buf, offset) or (u8(buf, offset + 1) shl 8)
    private fun u16Be(buf: ByteArray, offset: Int): Int = (u8(buf, offset) shl 8) or u8(buf, offset + 1)
}
