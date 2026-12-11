package com.rollyboy.laptopkey.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class LaptopConfig(
    val deviceName: String = "My Laptop",
    val networkLabel: String = "Home Wi-Fi",
    val macAddress: String = "",
    val broadcastIp: String = "255.255.255.255",
    val laptopIp: String = "",
    val companionPort: Int = 8765,
    val pairingSecret: String = "",
    val windowsUsername: String = "",
    val windowsPassword: String = "",
    val requireBiometric: Boolean = true,
    val touchpadSensitivity: Float = 1.6f
)

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<LaptopConfig> = _config.asStateFlow()

    init {
        if (_config.value.pairingSecret.isBlank()) {
            val generated = generatePairingSecret()
            saveConfig(_config.value.copy(pairingSecret = generated))
        }
    }

    private fun loadConfig(): LaptopConfig {
        return LaptopConfig(
            deviceName = prefs.getString(KEY_DEVICE_NAME, "My Laptop") ?: "My Laptop",
            networkLabel = prefs.getString(KEY_NETWORK_LABEL, "Home Wi-Fi") ?: "Home Wi-Fi",
            macAddress = prefs.getString(KEY_MAC_ADDRESS, "") ?: "",
            broadcastIp = prefs.getString(KEY_BROADCAST_IP, "255.255.255.255") ?: "255.255.255.255",
            laptopIp = prefs.getString(KEY_LAPTOP_IP, "") ?: "",
            companionPort = prefs.getInt(KEY_COMPANION_PORT, 8765),
            pairingSecret = decryptString(prefs.getString(KEY_PAIRING_SECRET, null)),
            windowsUsername = decryptString(prefs.getString(KEY_WINDOWS_USERNAME, null)),
            windowsPassword = decryptString(prefs.getString(KEY_WINDOWS_PASSWORD, null)),
            requireBiometric = prefs.getBoolean(KEY_REQUIRE_BIOMETRIC, true),
            touchpadSensitivity = prefs.getFloat(KEY_TOUCHPAD_SENSITIVITY, 1.6f).coerceIn(0.6f, 3.5f)
        )
    }

    fun saveConfig(newConfig: LaptopConfig) {
        prefs.edit()
            .putString(KEY_DEVICE_NAME, newConfig.deviceName.trim().ifBlank { "My Laptop" })
            .putString(KEY_NETWORK_LABEL, newConfig.networkLabel.trim().ifBlank { "Home Wi-Fi" })
            .putString(KEY_MAC_ADDRESS, newConfig.macAddress.trim().uppercase())
            .putString(KEY_BROADCAST_IP, newConfig.broadcastIp.trim().ifBlank { "255.255.255.255" })
            .putString(KEY_LAPTOP_IP, newConfig.laptopIp.trim())
            .putInt(KEY_COMPANION_PORT, newConfig.companionPort.coerceIn(1, 65535))
            .putString(KEY_PAIRING_SECRET, encryptString(newConfig.pairingSecret.trim()))
            .putString(KEY_WINDOWS_USERNAME, encryptString(newConfig.windowsUsername.trim()))
            .putString(KEY_WINDOWS_PASSWORD, encryptString(newConfig.windowsPassword))
            .putBoolean(KEY_REQUIRE_BIOMETRIC, newConfig.requireBiometric)
            .putFloat(KEY_TOUCHPAD_SENSITIVITY, newConfig.touchpadSensitivity.coerceIn(0.6f, 3.5f))
            .apply()
        _config.value = loadConfig()
    }

    fun generatePairingSecret(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptString(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decryptString(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val PREFS_NAME = "laptop_key_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "laptop_key_master_aes"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_NETWORK_LABEL = "network_label"
        private const val KEY_MAC_ADDRESS = "mac_address"
        private const val KEY_BROADCAST_IP = "broadcast_ip"
        private const val KEY_LAPTOP_IP = "laptop_ip"
        private const val KEY_COMPANION_PORT = "companion_port"
        private const val KEY_PAIRING_SECRET = "pairing_secret"
        private const val KEY_WINDOWS_USERNAME = "windows_username"
        private const val KEY_WINDOWS_PASSWORD = "windows_password"
        private const val KEY_REQUIRE_BIOMETRIC = "require_biometric"
        private const val KEY_TOUCHPAD_SENSITIVITY = "touchpad_sensitivity"
    }
}
