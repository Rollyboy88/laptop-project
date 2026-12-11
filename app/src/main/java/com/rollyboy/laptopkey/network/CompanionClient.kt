package com.rollyboy.laptopkey.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class LaptopLockState {
    OFFLINE,
    LOCKED,
    UNLOCKED,
    WAKING
}

data class CompanionStatus(
    val lockState: LaptopLockState,
    val hostname: String = "",
    val username: String = "",
    val latencyMs: Long = 0L,
    val detail: String = ""
)

sealed class CompanionResult {
    data class Ok(val message: String, val lockState: LaptopLockState? = null) : CompanionResult()
    data class Error(val message: String, val lockState: LaptopLockState? = null) : CompanionResult()
}

sealed class DiscoveryResult {
    data class Found(val ip: String, val status: CompanionStatus) : DiscoveryResult()
    data class SecretMismatch(val ip: String, val message: String) : DiscoveryResult()
    data class NotFound(val searchedNetworks: List<String>) : DiscoveryResult()
}

object CompanionClient {

    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 6500

    private var udpSocket: DatagramSocket? = null
    private var cachedHost: String = ""
    private var cachedAddress: InetAddress? = null
    private var cachedLocalBind: InetAddress? = null

    private fun isLocalLanInterface(iface: NetworkInterface): Boolean {
        if (!iface.isUp || iface.isLoopback || iface.isPointToPoint) return false
        val name = iface.name.lowercase()
        return !name.contains("rmnet") &&
            !name.contains("ccmni") &&
            !name.contains("pdp") &&
            !name.contains("clat") &&
            !name.contains("tun") &&
            !name.contains("ppp")
    }

    /**
     * Lists active local Wi-Fi / Hotspot IPv4 addresses (excluding cellular/VPN).
     */
    fun getLanLocalAddresses(): List<Inet4Address> {
        val result = mutableListOf<Inet4Address>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull()
            ?: return result
        for (iface in interfaces) {
            if (!isLocalLanInterface(iface)) continue
            for (ia in iface.interfaceAddresses) {
                val addr = ia.address as? Inet4Address ?: continue
                if (ia.networkPrefixLength in 8..30) {
                    result.add(addr)
                }
            }
        }
        return result
    }

    /**
     * Finds the local IPv4 address on Wi-Fi or Phone Hotspot whose subnet matches [targetIp].
     * Prevents Android from routing Hotspot/LAN traffic over 5G/LTE cellular interfaces.
     */
    fun findMatchingLocalAddress(targetIp: String): InetAddress? {
        val targetAddr = runCatching { InetAddress.getByName(targetIp.trim()) as? Inet4Address }.getOrNull()
            ?: return null
        val targetInt = ByteBuffer.wrap(targetAddr.address).int

        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull()
            ?: return null

        var prefix24Fallback: InetAddress? = null

        for (iface in interfaces) {
            if (!isLocalLanInterface(iface)) continue
            for (ia in iface.interfaceAddresses) {
                val addr = ia.address as? Inet4Address ?: continue
                val localInt = ByteBuffer.wrap(addr.address).int
                val prefixLen = ia.networkPrefixLength.toInt().coerceIn(8, 30)
                val mask = (-1) shl (32 - prefixLen)
                if ((localInt and mask) == (targetInt and mask)) {
                    return addr
                }
                val mask24 = -0x100
                if (prefix24Fallback == null && (localInt and mask24) == (targetInt and mask24)) {
                    prefix24Fallback = addr
                }
            }
        }
        return prefix24Fallback
    }

    /**
     * Scans active Hotspot / Wi-Fi /24 subnets for a running LaptopKeyAgent on [port].
     */
    suspend fun discoverLaptop(port: Int, secret: String): DiscoveryResult = withContext(Dispatchers.IO) {
        val localAddrs = getLanLocalAddresses()
        if (localAddrs.isEmpty()) {
            return@withContext DiscoveryResult.NotFound(emptyList())
        }

        val searched = mutableListOf<String>()
        val openCandidates = mutableListOf<Pair<String, InetAddress>>()
        val semaphore = Semaphore(48)

        for (localAddr in localAddrs) {
            val bytes = localAddr.address
            val p0 = bytes[0].toInt() and 0xFF
            val p1 = bytes[1].toInt() and 0xFF
            val p2 = bytes[2].toInt() and 0xFF
            val selfLast = bytes[3].toInt() and 0xFF
            val prefix = "$p0.$p1.$p2"
            searched.add("$prefix.0/24")

            val foundHosts = coroutineScope {
                (1..254).filter { it != selfLast }.map { hostOctet ->
                    async {
                        val candidateIp = "$prefix.$hostOctet"
                        semaphore.withPermit {
                            val reachable = runCatching {
                                Socket().use { s ->
                                    s.bind(InetSocketAddress(localAddr, 0))
                                    s.connect(InetSocketAddress(candidateIp, port), 180)
                                    true
                                }
                            }.getOrDefault(false)
                            if (reachable) candidateIp else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            for (ip in foundHosts) {
                openCandidates.add(ip to localAddr)
            }
        }

        if (openCandidates.isEmpty()) {
            return@withContext DiscoveryResult.NotFound(searched)
        }

        var mismatch: DiscoveryResult.SecretMismatch? = null
        for ((ip, localAddr) in openCandidates) {
            val started = System.currentTimeMillis()
            val payload = JSONObject().apply {
                put("action", "status")
                put("ts", System.currentTimeMillis() / 1000L)
            }
            val bodyBytes = encryptEnvelope(payload.toString(), secret).toString().toByteArray(Charsets.UTF_8)
            when (val res = executeHttpOverSocket(ip, port, bodyBytes, localAddr, secret)) {
                is RawResult.Success -> {
                    val elapsed = System.currentTimeMillis() - started
                    val locked = res.json.optBoolean("locked", true)
                    val hostname = res.json.optString("hostname", "")
                    val username = res.json.optString("username", "")
                    return@withContext DiscoveryResult.Found(
                        ip = ip,
                        status = CompanionStatus(
                            lockState = if (locked) LaptopLockState.LOCKED else LaptopLockState.UNLOCKED,
                            hostname = hostname,
                            username = username,
                            latencyMs = elapsed,
                            detail = "Connected"
                        )
                    )
                }
                is RawResult.Failure -> {
                    if (res.message.contains("401") || res.message.contains("secret", ignoreCase = true) || res.message.contains("MAC")) {
                        mismatch = DiscoveryResult.SecretMismatch(ip, res.message)
                    }
                }
            }
        }

        return@withContext mismatch ?: DiscoveryResult.NotFound(searched)
    }

    suspend fun fetchStatus(
        ip: String,
        port: Int,
        secret: String
    ): CompanionStatus = withContext(Dispatchers.IO) {
        if (ip.isBlank() || secret.isBlank()) {
            return@withContext CompanionStatus(
                lockState = LaptopLockState.OFFLINE,
                detail = "Configure Laptop IP & Secret in Settings"
            )
        }
        val started = System.currentTimeMillis()
        val payload = JSONObject().apply {
            put("action", "status")
            put("ts", System.currentTimeMillis() / 1000L)
        }
        return@withContext when (val res = postEncrypted(ip, port, secret, payload)) {
            is RawResult.Success -> {
                val elapsed = System.currentTimeMillis() - started
                val locked = res.json.optBoolean("locked", true)
                val hostname = res.json.optString("hostname", "")
                val username = res.json.optString("username", "")
                val msg = res.json.optString("message", "Connected")
                CompanionStatus(
                    lockState = if (locked) LaptopLockState.LOCKED else LaptopLockState.UNLOCKED,
                    hostname = hostname,
                    username = username,
                    latencyMs = elapsed,
                    detail = msg
                )
            }
            is RawResult.Failure -> {
                CompanionStatus(
                    lockState = LaptopLockState.OFFLINE,
                    detail = res.message
                )
            }
        }
    }

    suspend fun sendUnlock(
        ip: String,
        port: Int,
        secret: String,
        windowsUsername: String,
        windowsPassword: String
    ): CompanionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "unlock")
            put("username", windowsUsername)
            put("password", windowsPassword)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendCommand(ip, port, secret, payload)
    }

    suspend fun sendText(
        ip: String,
        port: Int,
        secret: String,
        text: String
    ): CompanionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "type")
            put("text", text)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendCommand(ip, port, secret, payload)
    }

    suspend fun sendKey(
        ip: String,
        port: Int,
        secret: String,
        keyCode: String
    ): CompanionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "key")
            put("key", keyCode)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendCommand(ip, port, secret, payload)
    }

    suspend fun sendMouseClick(
        ip: String,
        port: Int,
        secret: String,
        button: String,
        doubleClick: Boolean = false
    ): CompanionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "mouse_click")
            put("button", button)
            put("double", doubleClick)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendCommand(ip, port, secret, payload)
    }

    suspend fun sendMouseMoveUdp(
        ip: String,
        port: Int,
        secret: String,
        dx: Int,
        dy: Int
    ) = withContext(Dispatchers.IO) {
        if (ip.isBlank() || secret.isBlank() || (dx == 0 && dy == 0)) return@withContext
        val payload = JSONObject().apply {
            put("action", "mouse_move")
            put("dx", dx)
            put("dy", dy)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendUdpPacket(ip, port, secret, payload)
    }

    suspend fun sendMouseScrollUdp(
        ip: String,
        port: Int,
        secret: String,
        dy: Int
    ) = withContext(Dispatchers.IO) {
        if (ip.isBlank() || secret.isBlank() || dy == 0) return@withContext
        val payload = JSONObject().apply {
            put("action", "mouse_scroll")
            put("dy", dy)
            put("ts", System.currentTimeMillis() / 1000L)
        }
        sendUdpPacket(ip, port, secret, payload)
    }

    private fun sendUdpPacket(
        ip: String,
        port: Int,
        secret: String,
        payload: JSONObject
    ) {
        runCatching {
            val trimmedIp = ip.trim()
            val localBind = findMatchingLocalAddress(trimmedIp)
            if (cachedHost != trimmedIp || cachedAddress == null || cachedLocalBind != localBind) {
                cachedHost = trimmedIp
                cachedAddress = InetAddress.getByName(trimmedIp)
                cachedLocalBind = localBind
                runCatching { udpSocket?.close() }
                udpSocket = if (localBind != null) {
                    DatagramSocket(InetSocketAddress(localBind, 0))
                } else {
                    DatagramSocket()
                }
            }
            val sock = udpSocket ?: DatagramSocket().also { udpSocket = it }
            val bytes = encryptEnvelope(payload.toString(), secret).toString().toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(bytes, bytes.size, cachedAddress, port)
            sock.send(packet)
        }
    }

    private fun sendCommand(
        ip: String,
        port: Int,
        secret: String,
        payload: JSONObject
    ): CompanionResult {
        if (ip.isBlank()) {
            return CompanionResult.Error("Laptop IP not set. Open Settings to configure.")
        }
        if (secret.isBlank()) {
            return CompanionResult.Error("Pairing Secret not set. Open Settings to configure.")
        }
        return when (val res = postEncrypted(ip, port, secret, payload)) {
            is RawResult.Success -> {
                val ok = res.json.optBoolean("ok", false)
                val msg = res.json.optString("message", if (ok) "Done" else "Command rejected")
                val state = if (res.json.has("locked")) {
                    if (res.json.optBoolean("locked", true)) LaptopLockState.LOCKED else LaptopLockState.UNLOCKED
                } else null
                if (ok) CompanionResult.Ok(msg, state) else CompanionResult.Error(msg, state)
            }
            is RawResult.Failure -> CompanionResult.Error(res.message)
        }
    }

    private sealed class RawResult {
        data class Success(val json: JSONObject) : RawResult()
        data class Failure(val message: String) : RawResult()
    }

    private fun postEncrypted(
        ip: String,
        port: Int,
        secret: String,
        payload: JSONObject
    ): RawResult {
        val trimmedIp = ip.trim()
        val bodyBytes = encryptEnvelope(payload.toString(), secret).toString().toByteArray(Charsets.UTF_8)
        val localBind = findMatchingLocalAddress(trimmedIp)

        if (localBind != null) {
            return executeHttpOverSocket(trimmedIp, port, bodyBytes, localBind, secret)
        }
        return executeHttpOverSocket(trimmedIp, port, bodyBytes, null, secret)
    }

    private fun executeHttpOverSocket(
        host: String,
        port: Int,
        bodyBytes: ByteArray,
        localBind: InetAddress?,
        secret: String
    ): RawResult {
        return runCatching {
            Socket().use { socket ->
                if (localBind != null) {
                    socket.bind(InetSocketAddress(localBind, 0))
                }
                socket.soTimeout = READ_TIMEOUT_MS
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)

                val headers = buildString {
                    append("POST /api/command HTTP/1.1\r\n")
                    append("Host: $host:$port\r\n")
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)

                val out = socket.getOutputStream()
                out.write(headers)
                out.write(bodyBytes)
                out.flush()

                val input = socket.getInputStream()
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                while (true) {
                    val n = input.read(chunk)
                    if (n <= 0) break
                    buffer.write(chunk, 0, n)
                }

                val rawResponse = buffer.toString(Charsets.UTF_8.name())
                val sepIdx = rawResponse.indexOf("\r\n\r\n")
                val headerPart: String
                val body: String
                if (sepIdx >= 0) {
                    headerPart = rawResponse.substring(0, sepIdx)
                    body = rawResponse.substring(sepIdx + 4).trim()
                } else {
                    val lfIdx = rawResponse.indexOf("\n\n")
                    if (lfIdx < 0) {
                        return@runCatching RawResult.Failure("Invalid HTTP response from companion")
                    }
                    headerPart = rawResponse.substring(0, lfIdx)
                    body = rawResponse.substring(lfIdx + 2).trim()
                }

                val statusLine = headerPart.lineSequence().firstOrNull()?.trim() ?: ""
                val code = statusLine.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull() ?: 0
                if (code !in 200..299) {
                    return@runCatching RawResult.Failure(
                        "Companion returned HTTP $code${if (body.isNotBlank()) ": $body" else ""}"
                    )
                }

                val responseJson = JSONObject(body)
                if (responseJson.has("ct")) {
                    val decrypted = decryptEnvelope(responseJson, secret)
                        ?: return@runCatching RawResult.Failure("Invalid pairing secret or tampered response.")
                    RawResult.Success(JSONObject(decrypted))
                } else {
                    RawResult.Success(responseJson)
                }
            }
        }.getOrElse { err ->
            val via = localBind?.hostAddress?.let { " via $it" } ?: ""
            RawResult.Failure("${err.message ?: "Unable to reach laptop"}$via")
        }
    }

    private fun sha256(input: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input)

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun keystream(encKey: ByteArray, nonce: ByteArray, length: Int): ByteArray {
        val out = ByteArray(length)
        var offset = 0
        var counter = 0
        while (offset < length) {
            val ctrBytes = ByteBuffer.allocate(4).putInt(counter).array()
            val input = ByteArray(nonce.size + 4)
            System.arraycopy(nonce, 0, input, 0, nonce.size)
            System.arraycopy(ctrBytes, 0, input, nonce.size, 4)
            val block = hmacSha256(encKey, input)
            val copyLen = minOf(block.size, length - offset)
            System.arraycopy(block, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    private fun encryptEnvelope(plaintext: String, secret: String): JSONObject {
        val encKey = sha256(("enc:$secret").toByteArray(Charsets.UTF_8))
        val macKey = sha256(("mac:$secret").toByteArray(Charsets.UTF_8))
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        val stream = keystream(encKey, nonce, plainBytes.size)
        val ct = ByteArray(plainBytes.size) { i ->
            (plainBytes[i].toInt() xor stream[i].toInt()).toByte()
        }
        val macInput = ByteArray(nonce.size + ct.size)
        System.arraycopy(nonce, 0, macInput, 0, nonce.size)
        System.arraycopy(ct, 0, macInput, nonce.size, ct.size)
        val tag = hmacSha256(macKey, macInput)

        return JSONObject().apply {
            put("nonce", nonce.joinToString("") { "%02x".format(it) })
            put("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
            put("tag", tag.joinToString("") { "%02x".format(it) })
        }
    }

    private fun decryptEnvelope(envelope: JSONObject, secret: String): String? {
        val nonceHex = envelope.optString("nonce", "")
        val ctB64 = envelope.optString("ct", "")
        val tagHex = envelope.optString("tag", "")
        if (nonceHex.length != 32 || ctB64.isBlank() || tagHex.length != 64) return null

        val nonce = hexToBytes(nonceHex) ?: return null
        val ct = Base64.decode(ctB64, Base64.NO_WRAP)
        val tag = hexToBytes(tagHex) ?: return null

        val encKey = sha256(("enc:$secret").toByteArray(Charsets.UTF_8))
        val macKey = sha256(("mac:$secret").toByteArray(Charsets.UTF_8))

        val macInput = ByteArray(nonce.size + ct.size)
        System.arraycopy(nonce, 0, macInput, 0, nonce.size)
        System.arraycopy(ct, 0, macInput, nonce.size, ct.size)
        val expectedTag = hmacSha256(macKey, macInput)
        if (!MessageDigest.isEqual(tag, expectedTag)) return null

        val stream = keystream(encKey, nonce, ct.size)
        val plain = ByteArray(ct.size) { i ->
            (ct[i].toInt() xor stream[i].toInt()).toByte()
        }
        return String(plain, Charsets.UTF_8)
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
