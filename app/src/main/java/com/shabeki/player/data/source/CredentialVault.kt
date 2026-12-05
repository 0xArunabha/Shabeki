package com.shabeki.player.data.source

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SecretCredentials(
    val navidromePassword: String = "",
    val listenBrainzToken: String = "",
    val lastFmApiKey: String = "",
    val lastFmSecret: String = "",
    val lastFmSessionKey: String = ""
)

interface CredentialCipher {
    fun encrypt(plainText: String): ByteArray
    fun decrypt(cipherBytes: ByteArray): String
}

/**
 * Hardware/Keystore-backed AES-256-GCM cipher for encrypting stored credentials on Android.
 * Envelope layout: [1-byte IV length][IV bytes][AES-GCM ciphertext+tag bytes].
 */
private class AndroidKeyStoreCredentialCipher(
    private val keyStore: KeyStore,
    private val alias: String = KEY_ALIAS
) : CredentialCipher {

    override fun encrypt(plainText: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val out = ByteArray(1 + iv.size + encrypted.size)
        out[0] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 1, iv.size)
        System.arraycopy(encrypted, 0, out, 1 + iv.size, encrypted.size)
        return out
    }

    override fun decrypt(cipherBytes: ByteArray): String {
        if (cipherBytes.size < 2) error("Invalid ciphertext envelope")
        val ivLen = cipherBytes[0].toInt() and 0xFF
        if (ivLen <= 0 || cipherBytes.size <= 1 + ivLen) error("Corrupt IV header")
        val iv = cipherBytes.copyOfRange(1, 1 + ivLen)
        val payload = cipherBytes.copyOfRange(1 + ivLen, cipherBytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val existing = (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "shabeki_credential_vault_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        fun createOrNull(): CredentialCipher? = runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER)
            ks.load(null)
            AndroidKeyStoreCredentialCipher(ks)
        }.getOrNull()
    }
}

/**
 * Stores sensitive server passwords and API tokens inside [noBackupDir] (`context.noBackupFilesDir`)
 * so Android Auto Backup / Cloud Backup and device transfers never upload credentials, encrypted
 * via Android Keystore AES-256-GCM when running on device.
 */
class CredentialVault(
    noBackupDir: File,
    private val cipher: CredentialCipher? = AndroidKeyStoreCredentialCipher.createOrNull()
) {

    private val credentialsFile = File(noBackupDir, FILE_NAME)
    private val lock = Any()
    private val _credentials = MutableStateFlow(SecretCredentials())
    val credentialsFlow: StateFlow<SecretCredentials> = _credentials.asStateFlow()

    @Volatile
    private var ciphertextUnreadable: Boolean = false

    init {
        _credentials.value = readFromDisk()
    }

    fun current(): SecretCredentials = _credentials.value

    fun saveNavidromePassword(password: String) {
        update { it.copy(navidromePassword = password) }
    }

    fun saveScrobbleSecrets(
        listenBrainzToken: String,
        lastFmApiKey: String,
        lastFmSecret: String,
        lastFmSessionKey: String
    ) {
        update {
            it.copy(
                listenBrainzToken = listenBrainzToken.trim(),
                lastFmApiKey = lastFmApiKey.trim(),
                lastFmSecret = lastFmSecret.trim(),
                lastFmSessionKey = lastFmSessionKey.trim()
            )
        }
    }

    /**
     * Migrates legacy credentials from DataStore only into empty slots so newer edits win,
     * allowing the caller to remove secret keys from DataStore safely.
     */
    fun migrateLegacyIfMissing(legacy: SecretCredentials) {
        update { cur ->
            SecretCredentials(
                navidromePassword = cur.navidromePassword.ifEmpty { legacy.navidromePassword },
                listenBrainzToken = cur.listenBrainzToken.ifEmpty { legacy.listenBrainzToken.trim() },
                lastFmApiKey = cur.lastFmApiKey.ifEmpty { legacy.lastFmApiKey.trim() },
                lastFmSecret = cur.lastFmSecret.ifEmpty { legacy.lastFmSecret.trim() },
                lastFmSessionKey = cur.lastFmSessionKey.ifEmpty { legacy.lastFmSessionKey.trim() }
            )
        }
    }

    private fun update(transform: (SecretCredentials) -> SecretCredentials) {
        synchronized(lock) {
            val next = transform(_credentials.value)
            writeToDisk(next)
            _credentials.value = next
        }
    }

    private fun readFromDisk(): SecretCredentials {
        if (!credentialsFile.exists() || credentialsFile.length() <= 0L) {
            return SecretCredentials()
        }
        return runCatching {
            val raw = credentialsFile.readText(Charsets.UTF_8)
            val isEncryptedEnvelope = raw.startsWith(ENCRYPTED_PREFIX)
            val jsonText = if (isEncryptedEnvelope) {
                val activeCipher = cipher ?: run {
                    ciphertextUnreadable = true
                    return@runCatching SecretCredentials()
                }
                val cipherBytes = Base64.getDecoder().decode(raw.removePrefix(ENCRYPTED_PREFIX).trim())
                activeCipher.decrypt(cipherBytes)
            } else {
                raw
            }
            val parsed = parseJson(jsonText)
            ciphertextUnreadable = false
            if (!isEncryptedEnvelope && cipher != null) {
                // Transparently upgrade legacy plaintext files to Keystore AES-GCM ciphertext
                writeToDisk(parsed)
            }
            parsed
        }.getOrElse {
            if (credentialsFile.exists() && credentialsFile.length() > 0L) {
                ciphertextUnreadable = true
            }
            SecretCredentials()
        }
    }

    private fun parseJson(jsonText: String): SecretCredentials {
        val root = JSONObject(jsonText)
        return SecretCredentials(
            navidromePassword = root.optString("navidromePassword"),
            listenBrainzToken = root.optString("listenBrainzToken"),
            lastFmApiKey = root.optString("lastFmApiKey"),
            lastFmSecret = root.optString("lastFmSecret"),
            lastFmSessionKey = root.optString("lastFmSessionKey")
        )
    }

    private fun writeToDisk(value: SecretCredentials) {
        if (ciphertextUnreadable) {
            // Preserve existing unreadable ciphertext rather than overwriting with empty credentials
            return
        }
        runCatching {
            credentialsFile.parentFile?.mkdirs()
            val jsonPayload = JSONObject().apply {
                put("navidromePassword", value.navidromePassword)
                put("listenBrainzToken", value.listenBrainzToken)
                put("lastFmApiKey", value.lastFmApiKey)
                put("lastFmSecret", value.lastFmSecret)
                put("lastFmSessionKey", value.lastFmSessionKey)
            }.toString()
            val activeCipher = cipher
            val persisted = if (activeCipher != null) {
                ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(activeCipher.encrypt(jsonPayload))
            } else {
                jsonPayload
            }
            val tmp = File(credentialsFile.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(persisted, Charsets.UTF_8)
            if (credentialsFile.exists()) credentialsFile.delete()
            if (!tmp.renameTo(credentialsFile)) {
                tmp.copyTo(credentialsFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        const val FILE_NAME = "shabeki_credentials.json"
        private const val ENCRYPTED_PREFIX = "SHBK_ENC_V1:"
    }
}
