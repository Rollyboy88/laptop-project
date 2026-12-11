package com.rollyboy.laptopkey.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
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

object CompanionClient {

    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 6500

    private var udpSocket: DatagramSocket? = null
    private var cachedHost: String = ""
    private var cachedAddress: InetAddress? = null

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
            val addr = if (cachedHost == trimmedIp && cachedAddress != null) {
                cachedAddress!!
            } else {
                InetAddress.getByName(trimmedIp).also {
                    cachedHost = trimmedIp
                    cachedAddress = it
                }
            }
            val sock = udpSocket ?: DatagramSocket().also { udpSocket = it }
            val bytes = encryptEnvelope(payload.toString(), secret).toString().toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(bytes, bytes.size, addr, port)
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
        return runCatching {
            val envelope = encryptEnvelope(payload.toString(), secret)
            val url = URL("http://${ip.trim()}:$port/api/command")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(envelope.toString())
                    writer.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                } ?: ""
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
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            RawResult.Failure(err.message ?: "Unable to reach laptop companion")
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
