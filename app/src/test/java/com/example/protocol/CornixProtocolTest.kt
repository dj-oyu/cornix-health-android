package com.example.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class CornixProtocolTest {

    private fun ledConfig(chargeBrightness: Int?): List<Int> =
        CornixProtocol.cmdSetLedConfig(40, 0x05, chargeBrightness = chargeBrightness).take(6).map { it.toInt() and 0xFF }

    @Test
    fun `charging lamp brightness is sent plus one, and zero keeps it`() {
        fun expect(charge: Int?, byte: Int) =
            assertArrayEquals(intArrayOf(0xF0, 0x05, 40, 0x05, 0, byte), ledConfig(charge).toIntArray())

        expect(null, 0)
        expect(0, 1)
        expect(100, 101)
        expect(150, 101)
    }
}
