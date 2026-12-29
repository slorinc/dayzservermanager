package org.slorinc.dayzservermanager.services

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.slorinc.dayzservermanager.configurations.properties.RconProperties
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class BattleyeRconClientTests {
    @Test
    fun sequenceNumbersRemainUniqueAcrossConcurrentRequestsUntilWraparound() {
        val client = BattleyeRconClient(RconProperties("127.0.0.1", 2305, "test"))
        val executor = Executors.newFixedThreadPool(4)

        try {
            val futures = (1..16).map {
                executor.submit<Int> { client.incrementAndGetSequenceNumber() }
            }

            assertEquals((0..15).toSet(), futures.map { it.get(1, TimeUnit.SECONDS) }.toSet())
            assertEquals(0, client.incrementAndGetSequenceNumber())
        } finally {
            executor.shutdownNow()
            client.closeSocket()
        }
    }

    @Test
    fun loginRetransmitsUntilTheServerResponds() {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress()).apply {
            soTimeout = 5000
        }
        val client = BattleyeRconClient(
            RconProperties("127.0.0.1", server.localPort, "test")
        )
        val receiving = AtomicBoolean(true)
        val requestCount = AtomicInteger()
        val receiverThread = Thread {
            while (receiving.get()) {
                client.receivePacket()
            }
        }.apply {
            isDaemon = true
            start()
        }
        val serverExecutor = Executors.newSingleThreadExecutor()
        val serverTask = serverExecutor.submit {
            val firstRequest = receivePacket(server)
            requestCount.incrementAndGet()
            val secondRequest = receivePacket(server)
            requestCount.incrementAndGet()

            val response = RconPacketCodec.encode(RconPacketType.LOGIN, 1, byteArrayOf())
            server.send(
                DatagramPacket(response, response.size, secondRequest.address, secondRequest.port)
            )
            assertTrue(firstRequest.length > 0)
        }

        try {
            client.login()
            serverTask.get(5, TimeUnit.SECONDS)
            assertEquals(2, requestCount.get())
        } finally {
            receiving.set(false)
            client.closeSocket()
            server.close()
            serverExecutor.shutdownNow()
            receiverThread.join(1000)
        }
    }

    @Test
    fun playerCountCommandRetransmitsAndParsesTheResponse() {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress()).apply {
            soTimeout = 5000
        }
        val client = BattleyeRconClient(
            RconProperties("127.0.0.1", server.localPort, "test")
        )
        val receiving = AtomicBoolean(true)
        val receiverThread = Thread {
            while (receiving.get()) {
                client.receivePacket()
            }
        }.apply {
            isDaemon = true
            start()
        }
        val serverExecutor = Executors.newSingleThreadExecutor()
        val serverTask = serverExecutor.submit {
            val firstRequest = receivePacket(server)
            val secondRequest = receivePacket(server)
            val response = RconPacketCodec.encode(
                RconPacketType.COMMAND,
                0,
                "(12)".toByteArray(StandardCharsets.US_ASCII)
            )
            server.send(
                DatagramPacket(response, response.size, secondRequest.address, secondRequest.port)
            )
            assertTrue(firstRequest.length > 0)
        }

        try {
            assertEquals(12, client.getPlayerCount())
            serverTask.get(5, TimeUnit.SECONDS)
        } finally {
            receiving.set(false)
            client.closeSocket()
            server.close()
            serverExecutor.shutdownNow()
            receiverThread.join(1000)
        }
    }

    @Test
    fun missingCommandResponseBecomesAnExplicitUnavailableError() {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress()).apply {
            soTimeout = 10000
        }
        val client = BattleyeRconClient(
            RconProperties("127.0.0.1", server.localPort, "test")
        )
        val serverExecutor = Executors.newSingleThreadExecutor()
        val serverTask = serverExecutor.submit {
            repeat(5) { receivePacket(server) }
        }

        try {
            val exception = assertThrows(RconUnavailableException::class.java) {
                client.getPlayerCount()
            }
            assertEquals("RCON server did not respond", exception.message)
            serverTask.get(1, TimeUnit.SECONDS)
        } finally {
            client.closeSocket()
            server.close()
            serverExecutor.shutdownNow()
        }
    }

    private fun receivePacket(socket: DatagramSocket): DatagramPacket {
        val request = DatagramPacket(ByteArray(1024), 1024)
        socket.receive(request)
        return request
    }
}
