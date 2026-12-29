package org.slorinc.dayzservermanager.services

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32

internal enum class RconPacketType(val wireValue: Byte) {
    LOGIN(0x00),
    COMMAND(0x01),
    MESSAGE(0x02);

    companion object {
        fun fromWireValue(value: Byte): RconPacketType =
            entries.firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported RCON packet type")
    }
}

internal data class RconPacket(
    val type: RconPacketType,
    val sequenceNumber: Int,
    val payload: ByteArray
)

internal object RconPacketCodec {
    private const val HEADER_LENGTH = 9
    private const val MAX_PACKET_LENGTH = 65_507

    fun login(password: String): ByteArray =
        encode(RconPacketType.LOGIN, 0, password.toByteArray(StandardCharsets.US_ASCII))

    fun command(sequenceNumber: Int, command: String): ByteArray =
        encode(RconPacketType.COMMAND, sequenceNumber, command.toByteArray(StandardCharsets.US_ASCII))

    fun acknowledgement(sequenceNumber: Int): ByteArray =
        encode(RconPacketType.MESSAGE, sequenceNumber, byteArrayOf())

    fun encode(type: RconPacketType, sequenceNumber: Int, payload: ByteArray): ByteArray {
        require(sequenceNumber in 0..255) { "Sequence number must fit in one byte" }
        require(payload.size <= MAX_PACKET_LENGTH - HEADER_LENGTH) { "RCON payload is too large" }

        val packet = ByteArray(HEADER_LENGTH + payload.size)
        packet[0] = 'B'.code.toByte()
        packet[1] = 'E'.code.toByte()
        packet[6] = 0xFF.toByte()
        packet[7] = type.wireValue
        packet[8] = sequenceNumber.toByte()
        payload.copyInto(packet, HEADER_LENGTH)

        val checksum = CRC32().apply { update(packet, 6, packet.size - 6) }.value.toInt()
        ByteBuffer.wrap(packet, 2, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(checksum)
        return packet
    }

    fun decode(packet: ByteArray, length: Int): RconPacket {
        require(length in HEADER_LENGTH..packet.size) { "Invalid RCON packet length" }
        require(packet[0] == 'B'.code.toByte() && packet[1] == 'E'.code.toByte()) {
            "Invalid RCON packet signature"
        }
        require(packet[6] == 0xFF.toByte()) { "Invalid RCON packet marker" }

        val expectedChecksum = ByteBuffer.wrap(packet, 2, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val actualChecksum = CRC32().apply { update(packet, 6, length - 6) }.value.toInt()
        require(actualChecksum == expectedChecksum) { "Invalid RCON packet checksum" }

        val type = RconPacketType.fromWireValue(packet[7])
        val sequenceNumber = packet[8].toInt() and 0xFF
        if (type == RconPacketType.LOGIN) {
            require(sequenceNumber == 0 || sequenceNumber == 1) { "Invalid RCON login status" }
        } else {
            require(sequenceNumber <= 0x0F) { "Invalid RCON sequence number" }
        }

        return RconPacket(type, sequenceNumber, packet.copyOfRange(HEADER_LENGTH, length))
    }
}
