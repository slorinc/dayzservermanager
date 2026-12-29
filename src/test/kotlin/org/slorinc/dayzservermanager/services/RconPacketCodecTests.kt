package org.slorinc.dayzservermanager.services

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets

class RconPacketCodecTests {
    @Test
    fun commandPacketRoundTrips() {
        val payload = "players".toByteArray(StandardCharsets.US_ASCII)
        val encoded = RconPacketCodec.command(7, "players")

        val decoded = RconPacketCodec.decode(encoded, encoded.size)

        assertEquals(RconPacketType.COMMAND, decoded.type)
        assertEquals(7, decoded.sequenceNumber)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun rejectsTruncatedPackets() {
        assertThrows(IllegalArgumentException::class.java) {
            RconPacketCodec.decode(byteArrayOf(0x42, 0x45), 2)
        }
    }

    @Test
    fun rejectsPacketsWithInvalidChecksum() {
        val encoded = RconPacketCodec.command(3, "players")
        encoded[9] = (encoded[9].toInt() xor 0x01).toByte()

        assertThrows(IllegalArgumentException::class.java) {
            RconPacketCodec.decode(encoded, encoded.size)
        }
    }
}
