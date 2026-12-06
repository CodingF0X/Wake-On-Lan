package com.example.wakeonlan.network

import com.example.wakeonlan.domain.WolFailure
import com.example.wakeonlan.domain.WolTarget
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.DatagramSocketImpl
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketAddress
import java.net.SocketException

class UdpWolRepositoryTest {
    private val testDispatcher = StandardTestDispatcher()

    @Test
    fun `Ipv4SubnetMatcher matches same subnet and detects local or broadcast addresses`() {
        val local = byteArrayOf(192.toByte(), 168.toByte(), 1.toByte(), 42)
        val sameSubnet = byteArrayOf(192.toByte(), 168.toByte(), 1.toByte(), 255.toByte())
        val otherSubnet = byteArrayOf(192.toByte(), 168.toByte(), 2.toByte(), 255.toByte())

        assertTrue(Ipv4SubnetMatcher.matches(local, 24, sameSubnet))
        assertFalse(Ipv4SubnetMatcher.matches(local, 24, otherSubnet))
        assertTrue(Ipv4SubnetMatcher.matches(local, 16, otherSubnet))

        assertTrue(Ipv4SubnetMatcher.isLocalOrBroadcast(sameSubnet))
        assertTrue(
            Ipv4SubnetMatcher.isLocalOrBroadcast(
                byteArrayOf(255.toByte(), 255.toByte(), 255.toByte(), 255.toByte()),
            ),
        )
        assertFalse(Ipv4SubnetMatcher.isLocalOrBroadcast(byteArrayOf(8, 8, 8, 8)))
    }

    @Test
    fun `sendMagicPacket falls back to next LAN endpoint when first attempt throws EPERM`() =
        runTest(testDispatcher) {
            val localIp = InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1.toByte(), 42))
            val boundLabels = mutableListOf<String>()
            val sentPackets = mutableListOf<DatagramPacket>()
            var attempt = 0

            val fakeProvider = object : LocalNetworkProvider {
                override fun resolveUdpEndpoints(destinationIpv4Bytes: ByteArray): List<LocalSocketEndpoint> =
                    listOf(
                        LocalSocketEndpoint(
                            label = "lan-ip",
                            localIpv4 = localIp,
                            isLanTransport = true,
                            bindUdpSocket = { boundLabels += "lan-ip" },
                        ),
                        LocalSocketEndpoint(
                            label = "lan-net",
                            localIpv4 = null,
                            isLanTransport = true,
                            bindUdpSocket = { boundLabels += "lan-net" },
                        ),
                    )
            }

            val repo = UdpWolRepository(
                ioDispatcher = testDispatcher,
                networkProvider = fakeProvider,
                socketFactory = {
                    RecordingDatagramSocket(
                        onSend = { packet ->
                            attempt++
                            sentPackets += packet
                        },
                    )
                },
                boundSocketFactory = { _ ->
                    RecordingDatagramSocket(
                        onSend = {
                            attempt++
                            throw SocketException("sendto failed: EPERM (Operation not permitted)")
                        },
                    )
                },
            )

            val result = repo.sendMagicPacket(
                WolTarget(
                    name = "Home Server",
                    macAddress = "02:4A:9F:3C:7E:11",
                    broadcastIp = "192.168.1.255",
                    port = 9,
                ),
            )

            assertTrue(result.isSuccess)
            assertEquals(2, attempt)
            assertEquals(listOf("lan-ip", "lan-net"), boundLabels)
            assertEquals(1, sentPackets.size)
            assertEquals(MagicPacketBuilder.PACKET_SIZE, sentPackets.single().length)
            assertArrayEquals(
                MagicPacketBuilder.build("02:4A:9F:3C:7E:11"),
                sentPackets.single().data.copyOf(sentPackets.single().length),
            )
        }

    @Test
    fun `sendMagicPacket maps blocked private broadcast to NoNetwork when no LAN or VPN exists`() =
        runTest(testDispatcher) {
            val noLanProvider = object : LocalNetworkProvider {
                override fun hasLanOrVpnNetwork(): Boolean = false
            }

            val repo = UdpWolRepository(
                ioDispatcher = testDispatcher,
                networkProvider = noLanProvider,
                socketFactory = {
                    RecordingDatagramSocket(
                        onSend = {
                            throw SocketException("sendto failed: EPERM (Operation not permitted)")
                        },
                    )
                },
            )

            val result = repo.sendMagicPacket(
                WolTarget(
                    name = "Home Server",
                    macAddress = "02:4A:9F:3C:7E:11",
                    broadcastIp = "192.168.1.255",
                    port = 9,
                ),
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is WolFailure.NoNetwork)
        }

    @Test
    fun `sendMagicPacket maps blocked private broadcast to PermissionDenied when local network permission is missing`() =
        runTest(testDispatcher) {
            val missingPermProvider = object : LocalNetworkProvider {
                override fun hasLanOrVpnNetwork(): Boolean = true
                override fun hasLocalNetworkPermission(): Boolean = false
            }

            val repo = UdpWolRepository(
                ioDispatcher = testDispatcher,
                networkProvider = missingPermProvider,
                socketFactory = {
                    RecordingDatagramSocket(
                        onSend = {
                            throw SocketException("sendto failed: EPERM (Operation not permitted)")
                        },
                    )
                },
            )

            val result = repo.sendMagicPacket(
                WolTarget(
                    name = "Home Server",
                    macAddress = "02:4A:9F:3C:7E:11",
                    broadcastIp = "192.168.1.255",
                    port = 9,
                ),
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is WolFailure.PermissionDenied)
        }

    @Test
    fun `sendMagicPacket uses default unbound socket once when provider returns VPN default first`() =
        runTest(testDispatcher) {
            var defaultSendCount = 0
            var nonMatchingLanTried = false

            val vpnProvider = object : LocalNetworkProvider {
                override fun resolveUdpEndpoints(destinationIpv4Bytes: ByteArray): List<LocalSocketEndpoint> =
                    listOf(
                        LocalSocketEndpoint(label = "default-vpn", localIpv4 = null, isLanTransport = true),
                        LocalSocketEndpoint(
                            label = "remote-wifi",
                            localIpv4 = null,
                            isLanTransport = true,
                            bindUdpSocket = { nonMatchingLanTried = true },
                        ),
                    )
            }

            val repo = UdpWolRepository(
                ioDispatcher = testDispatcher,
                networkProvider = vpnProvider,
                socketFactory = {
                    RecordingDatagramSocket(
                        onSend = {
                            defaultSendCount++
                        },
                    )
                },
            )

            val result = repo.sendMagicPacket(
                WolTarget(
                    name = "Home Server",
                    macAddress = "02:4A:9F:3C:7E:11",
                    broadcastIp = "192.168.1.255",
                    port = 9,
                ),
            )

            assertTrue(result.isSuccess)
            assertEquals(1, defaultSendCount)
            assertFalse(nonMatchingLanTried)
        }

    private class RecordingDatagramSocket(
        private val onSend: (DatagramPacket) -> Unit,
    ) : DatagramSocket(NoOpDatagramSocketImpl()) {
        override fun setBroadcast(on: Boolean) = Unit

        override fun send(p: DatagramPacket) {
            onSend(p)
        }

        override fun close() = Unit
    }

    private class NoOpDatagramSocketImpl : DatagramSocketImpl() {
        override fun create() = Unit
        override fun bind(lport: Int, laddr: InetAddress?) = Unit
        override fun send(p: DatagramPacket?) = Unit
        override fun peek(i: InetAddress?): Int = 0
        override fun peekData(p: DatagramPacket?): Int = 0
        override fun receive(p: DatagramPacket?) = Unit
        @Deprecated("Deprecated in Java")
        override fun setTTL(ttl: Byte) = Unit
        @Deprecated("Deprecated in Java")
        override fun getTTL(): Byte = 0
        override fun setTimeToLive(ttl: Int) = Unit
        override fun getTimeToLive(): Int = 0
        override fun join(inetaddr: InetAddress?) = Unit
        override fun leave(inetaddr: InetAddress?) = Unit
        override fun joinGroup(mcastaddr: SocketAddress?, netIf: NetworkInterface?) = Unit
        override fun leaveGroup(mcastaddr: SocketAddress?, netIf: NetworkInterface?) = Unit
        override fun close() = Unit
        override fun getOption(optID: Int): Any = Unit
        override fun setOption(optID: Int, value: Any?) = Unit
    }
}
