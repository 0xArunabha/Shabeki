package com.kissa.player.data.source

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class SecretCredentials(
    val navidromePassword: String = "",
    val listenBrainzToken: String = "",
    val lastFmApiKey: String = "",
    val lastFmSecret: String = "",
    val lastFmSessionKey: String = ""
)

/**
 * Stores sensitive server passwords and API tokens inside [noBackupDir] (`context.noBackupFilesDir`)
 * so Android Auto Backup / Cloud Backup and device transfers never upload credentials.
 */
class CredentialVault(noBackupDir: File) {

    private val credentialsFile = File(noBackupDir, FILE_NAME)
    private val lock = Any()
    private val _credentials = MutableStateFlow(readFromDisk())
    val credentialsFlow: StateFlow<SecretCredentials> = _credentials.asStateFlow()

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
            val root = JSONObject(credentialsFile.readText(Charsets.UTF_8))
            SecretCredentials(
                navidromePassword = root.optString("navidromePassword"),
                listenBrainzToken = root.optString("listenBrainzToken"),
                lastFmApiKey = root.optString("lastFmApiKey"),
                lastFmSecret = root.optString("lastFmSecret"),
                lastFmSessionKey = root.optString("lastFmSessionKey")
            )
        }.getOrDefault(SecretCredentials())
    }

    private fun writeToDisk(value: SecretCredentials) {
        runCatching {
            credentialsFile.parentFile?.mkdirs()
            val payload = JSONObject().apply {
                put("navidromePassword", value.navidromePassword)
                put("listenBrainzToken", value.listenBrainzToken)
                put("lastFmApiKey", value.lastFmApiKey)
                put("lastFmSecret", value.lastFmSecret)
                put("lastFmSessionKey", value.lastFmSessionKey)
            }.toString()
            val tmp = File(credentialsFile.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (credentialsFile.exists()) credentialsFile.delete()
            if (!tmp.renameTo(credentialsFile)) {
                tmp.copyTo(credentialsFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        const val FILE_NAME = "shabeki_credentials.json"
    }
}
