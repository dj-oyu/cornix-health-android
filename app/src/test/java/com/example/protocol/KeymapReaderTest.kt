package com.example.protocol

import com.example.model.CORNIX_COLS
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.CORNIX_ROWS
import com.example.model.ComboEntry
import com.example.model.EncoderMapping
import com.example.model.TapDanceEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeymapReaderTest {

    /** Answers like the firmware: every keymap word holds its own index. */
    private fun fakeKeyboard(req: ByteArray): ByteArray {
        val resp = req.copyOf()
        fun u8(i: Int) = req[i].toInt() and 0xFF
        fun put(at: Int, vararg bytes: Int) = bytes.forEachIndexed { i, b -> resp[at + i] = b.toByte() }
        when (u8(0)) {
            0x11 -> put(1, CORNIX_LAYER_COUNT)
            0x12 -> {
                val offset = (u8(1) shl 8) or u8(2)
                for (i in 0 until u8(3) step 2) {
                    val word = (offset + i) / 2
                    put(4 + i, word shr 8, word and 0xFF)
                }
            }
            0xFE -> when {
                u8(1) == 0x03 -> put(0, u8(2), 0x10, u8(3), 0x20)
                u8(2) == 0x00 -> put(0, 2, 1)
                u8(2) == 0x01 -> {
                    resp.fill(0)
                    if (u8(3) == 1) put(1, 0x04, 0x00, 0x05, 0x01, 0, 0, 0, 0, 0xFA, 0x00)
                }
                u8(2) == 0x03 -> {
                    resp.fill(0)
                    put(1, 0x04, 0x00, 0x05, 0x00, 0, 0, 0, 0, 0x29, 0x00)
                }
            }
        }
        return resp
    }

    @Test
    fun `reads layers, encoders, tap dances and combos`() = runTest {
        val keymap = KeymapReader.read("test") { fakeKeyboard(it) }

        val lastWord = CORNIX_LAYER_COUNT * CORNIX_ROWS * CORNIX_COLS - 1
        assertEquals(0, keymap.keycodeAt(0, 0, 0))
        assertEquals(CORNIX_COLS + 2, keymap.keycodeAt(0, 1, 2))
        assertEquals(lastWord, keymap.keycodeAt(CORNIX_LAYER_COUNT - 1, CORNIX_ROWS - 1, CORNIX_COLS - 1))
        assertEquals(EncoderMapping(ccw = 0x0310, cw = 0x0120), keymap.encoderAt(3, 1))
        assertEquals(listOf(TapDanceEntry(1, onTap = 0x04, onHold = 0x0105, tappingTermMs = 250)), keymap.tapDances)
        assertEquals(listOf(ComboEntry(0, listOf(0x04, 0x05), 0x29)), keymap.combos)
    }

    @Test
    fun `sends only commands that the firmware accepts from the app`() = runTest {
        KeymapReader.read("test") { req ->
            val a = req[0].toInt() and 0xFF
            val accepted = a == 0x11 || (a == 0x12 && req[3] <= 28) ||
                (a == 0xFE && (req[1].toInt() == 0x03 || (req[1].toInt() == 0x0D && req[2].toInt() in listOf(0, 1, 3))))
            assertTrue("refused: ${req.joinToString()}", accepted)
            fakeKeyboard(req)
        }
    }

    @Test
    fun `ignores a late reply to another request`() {
        val request = CornixProtocol.cmdViaGetKeymapBuffer(56, 28)
        assertTrue(CornixProtocol.isReplyTo(request, fakeKeyboard(request)))
        assertFalse(CornixProtocol.isReplyTo(request, fakeKeyboard(CornixProtocol.cmdViaGetKeymapBuffer(28, 28))))
        assertFalse(CornixProtocol.isReplyTo(request, ByteArray(20)))

        val health = CornixProtocol.cmdGetHealth()
        assertTrue(CornixProtocol.isReplyTo(health, health))
        assertFalse(CornixProtocol.isReplyTo(health, CornixProtocol.cmdSetConnectionType(0)))
    }
}
