package com.rollyboy.laptopkey.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WakeOnLanSender {

    sealed class Result {
        data class Success(val targets: List<String>, val formattedMac: String) : Result()
        data class Failure(val message: String) : Result()
    }

    fun parseMacBytes(rawMac: String): ByteArray? {
        val clean = rawMac.trim().replace(":", "").replace("-", "").replace(".", "")
        if (clean.length != 12 || !clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return null
        }
        return ByteArray(6) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    fun formatMac(macBytes: ByteArray): String =
        macBytes.joinToString(":") { "%02X".format(it) }

    suspend fun sendMagicPacket(
        macAddress: String,
        broadcastIp: String = "255.255.255.255",
        laptopIp: String = ""
    ): Result = withContext(Dispatchers.IO) {
        val macBytes = parseMacBytes(macAddress)
            ?: return@withContext Result.Failure(
                "Invalid MAC address. Enter format like AA:BB:CC:DD:EE:FF in Settings."
            )

        val packetBytes = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) {
            packetBytes[i] = 0xFF.toByte()
        }
        for (i in 6 until packetBytes.size step 6) {
            System.arraycopy(macBytes, 0, packetBytes, i, 6)
        }

        val targetHosts = linkedSetOf<String>()
        if (broadcastIp.isNotBlank()) targetHosts.add(broadcastIp.trim())
        targetHosts.add("255.255.255.255")

        // Derive /24 subnet broadcast if laptopIp is IPv4
        val ipParts = laptopIp.trim().split(".")
        if (ipParts.size == 4 && ipParts.all { it.toIntOrNull() in 0..255 }) {
            targetHosts.add("${ipParts[0]}.${ipParts[1]}.${ipParts[2]}.255")
            targetHosts.add(laptopIp.trim())
        }

        val sentTargets = mutableListOf<String>()
        val ports = listOf(9, 7)

        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (host in targetHosts) {
                    val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: continue
                    for (port in ports) {
                        runCatching {
                            val packet = DatagramPacket(packetBytes, packetBytes.size, addr, port)
                            socket.send(packet)
                            if (port == 9) sentTargets.add(host)
                        }
                    }
                }
            }
        }.onFailure { err ->
            return@withContext Result.Failure("Failed to send WoL packet: ${err.message}")
        }

        if (sentTargets.isEmpty()) {
            Result.Failure("No reachable broadcast address. Check Wi-Fi connection.")
        } else {
            Result.Success(sentTargets.distinct(), formatMac(macBytes))
        }
    }
}
