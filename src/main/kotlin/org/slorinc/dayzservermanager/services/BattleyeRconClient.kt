package org.slorinc.dayzservermanager.services

import org.apache.logging.log4j.kotlin.Logging
import org.slorinc.dayzservermanager.configurations.properties.RconProperties
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.retry.RetryCallback
import org.springframework.retry.support.RetryTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import jakarta.annotation.PreDestroy

@Service
class BattleyeRconClient(
    private val rconProperties: RconProperties
) : Logging {

    private val address = InetAddress.getByName(rconProperties.host)
    private val socket = DatagramSocket().apply {
        soTimeout = SOCKET_TIMEOUT_MILLIS
        connect(address, rconProperties.port)
    }
    private val sequenceNumber = AtomicInteger(0)
    private val commandResponses = ConcurrentHashMap<Int, ByteArray>()
    private val pendingCommandResponses = ConcurrentHashMap.newKeySet<Int>()
    private val messageResponses = ConcurrentHashMap<Int, String>()
    private val loginResponseStatuses = LinkedBlockingQueue<Int>()
    private val retryTemplate = RetryTemplate.builder()
        .exponentialBackoff(250, 2.5, 5000)
        .maxAttempts(5)
        .retryOn(NoSuchElementException::class.java)
        .build()

    @EventListener(ApplicationReadyEvent::class)
    fun onStartUp() {
        login()
    }

    @Scheduled(initialDelay = 40000, fixedDelay = 40000)
    @Synchronized
    fun keepAlive() {
        logger.debug("Sending keep-alive command.")
        val keepAliveSeqNum = incrementAndGetSequenceNumber()
        try {
            executeCommandAndAwait("", keepAliveSeqNum)
        } catch (e: RconUnavailableException) {
            logger.warn("Keep-alive response timed out. Reconnecting.")
            login()
        }
    }

    @Scheduled(fixedDelay = 200)
    fun receivePacket() {
        if (socket.isClosed) return

        val buffer = ByteArray(MAX_PACKET_LENGTH)
        val receivedPacket = DatagramPacket(buffer, buffer.size)
        try {
            socket.receive(receivedPacket)
        } catch (e: SocketTimeoutException) {
            return
        } catch (e: SocketException) {
            if (socket.isClosed) return
            throw e
        }

        if (receivedPacket.address != address || receivedPacket.port != rconProperties.port) {
            logger.warn("Discarding RCON packet from an unexpected endpoint.")
            return
        }

        val packet = try {
            RconPacketCodec.decode(receivedPacket.data, receivedPacket.length)
        } catch (e: IllegalArgumentException) {
            logger.warn("Discarding malformed RCON packet: ${e.message}")
            return
        }

        when (packet.type) {
            RconPacketType.LOGIN -> loginResponseStatuses.offer(packet.sequenceNumber)
            RconPacketType.COMMAND -> {
                if (pendingCommandResponses.contains(packet.sequenceNumber)) {
                    commandResponses[packet.sequenceNumber] = packet.payload
                } else {
                    logger.debug("Ignoring unsolicited RCON command response.")
                }
            }
            RconPacketType.MESSAGE -> {
                val message = String(packet.payload, StandardCharsets.US_ASCII)
                messageResponses[packet.sequenceNumber] = message
                acknowledgeMessage(packet.sequenceNumber)
            }
        }
    }

    @Synchronized
    fun getPlayerCount(): Int {
        val seqNum = incrementAndGetSequenceNumber()
        val payload = String(executeCommandAndAwait("players", seqNum), StandardCharsets.US_ASCII)
        val match = PLAYER_COUNT_REGEX.find(payload)
            ?: throw RconProtocolException("RCON response did not contain a player count")
        val playerCount = match.groupValues[1].toIntOrNull()
            ?: throw RconProtocolException("RCON returned an invalid player count")

        logger.trace("Player count response parsed: $playerCount")
        return playerCount
    }

    @Synchronized
    fun login() {
        loginResponseStatuses.clear()
        val loginPacket = RconPacketCodec.login(rconProperties.password)
        logger.debug("Sending RCON login packet (${loginPacket.size} bytes).")

        val status = try {
            retryTemplate.execute(
                RetryCallback<Int, NoSuchElementException> {
                    sendPacket(loginPacket)
                    loginResponseStatuses.poll()
                        ?: throw NoSuchElementException("RCON login response has not arrived")
                }
            )
        } catch (e: NoSuchElementException) {
            throw RconUnavailableException("RCON login response timed out", e)
        }

        if (status != LOGIN_SUCCESS) {
            throw RconAuthenticationException()
        }
        sequenceNumber.set(0)
        logger.info("RCON login successful.")
    }

    fun incrementAndGetSequenceNumber(): Int =
        sequenceNumber.getAndUpdate { (it + 1) and SEQUENCE_NUMBER_MASK }

    fun getMessageResponse(sequenceNumber: Int): String =
        messageResponses.remove(sequenceNumber)
            ?: throw NoSuchElementException("No RCON message response for sequence $sequenceNumber")

    @PreDestroy
    fun closeSocket() {
        socket.close()
    }

    private fun acknowledgeMessage(sequenceNumber: Int) {
        val packet = RconPacketCodec.acknowledgement(sequenceNumber)
        sendPacket(packet)
        logger.debug("Acknowledged RCON message for sequence $sequenceNumber.")
    }

    private fun executeCommandAndAwait(command: String, sequenceNumber: Int): ByteArray {
        commandResponses.remove(sequenceNumber)
        pendingCommandResponses.add(sequenceNumber)
        return try {
            awaitCommandResponse(sequenceNumber, RconPacketCodec.command(sequenceNumber, command))
        } finally {
            pendingCommandResponses.remove(sequenceNumber)
            commandResponses.remove(sequenceNumber)
        }
    }

    private fun awaitCommandResponse(sequenceNumber: Int, requestPacket: ByteArray): ByteArray =
        try {
            retryTemplate.execute(
                RetryCallback<ByteArray, NoSuchElementException> {
                    sendPacket(requestPacket)
                    logger.debug("RCON command sent for sequence $sequenceNumber (${requestPacket.size} bytes).")
                    commandResponses.remove(sequenceNumber)
                        ?: throw NoSuchElementException("RCON response has not arrived")
                }
            )
        } catch (e: NoSuchElementException) {
            throw RconUnavailableException("RCON server did not respond", e)
        }

    private fun sendPacket(packet: ByteArray) {
        try {
            socket.send(DatagramPacket(packet, packet.size, address, rconProperties.port))
        } catch (e: IOException) {
            throw RconUnavailableException("Could not send RCON packet", e)
        }
    }

    companion object {
        private const val SOCKET_TIMEOUT_MILLIS = 200
        private const val MAX_PACKET_LENGTH = 65_507
        private const val SEQUENCE_NUMBER_MASK = 0x0F
        private const val LOGIN_SUCCESS = 1
        private val PLAYER_COUNT_REGEX = "^\\((\\d+)".toRegex(RegexOption.MULTILINE)
    }
}
