package com.pocketforge.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ProviderConfigState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VaultHealth(
    val isHardwareEncrypted: Boolean,
    val statusMessage: String
)

@Suppress("DEPRECATION")
class EncryptedVaultDataSource(context: Context) {

    private val prefsName = "pocketforge_encrypted_vault_v1"

    private val _vaultHealth = MutableStateFlow(
        VaultHealth(
            isHardwareEncrypted = true,
            statusMessage = "Android Keystore AES-256-GCM active"
        )
    )
    val vaultHealth: StateFlow<VaultHealth> = _vaultHealth.asStateFlow()

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appContext,
                prefsName,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (primaryError: Exception) {
            // Attempt clean recreation if Keystore entry was invalidated by OS reset/backup
            try {
                appContext.deleteSharedPreferences(prefsName)
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                _vaultHealth.value = VaultHealth(
                    isHardwareEncrypted = true,
                    statusMessage = "Vault key rotated after Keystore recovery (${primaryError.javaClass.simpleName})"
                )
                EncryptedSharedPreferences.create(
                    appContext,
                    prefsName,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (fallbackError: Exception) {
                _vaultHealth.value = VaultHealth(
                    isHardwareEncrypted = false,
                    statusMessage = "Keystore unavailable (${fallbackError.javaClass.simpleName}); check device lock screen."
                )
                appContext.getSharedPreferences("${prefsName}_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    fun getApiKey(provider: AiProvider): String =
        prefs.getString(apiKeyPref(provider), "").orEmpty()

    fun setApiKey(provider: AiProvider, key: String) {
        val trimmed = key.trim()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(apiKeyPref(provider)) else putString(apiKeyPref(provider), trimmed)
        }.apply()
        bumpRevision()
    }

    fun getCustomBaseUrl(provider: AiProvider): String =
        prefs.getString(baseUrlPref(provider), "").orEmpty()

    fun setCustomBaseUrl(provider: AiProvider, baseUrl: String) {
        val trimmed = baseUrl.trim()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(baseUrlPref(provider)) else putString(baseUrlPref(provider), trimmed)
        }.apply()
        bumpRevision()
    }

    fun getGitHubPat(): String = prefs.getString(KEY_GITHUB_PAT, "").orEmpty()

    fun setGitHubPat(token: String) {
        val trimmed = token.trim()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(KEY_GITHUB_PAT) else putString(KEY_GITHUB_PAT, trimmed)
        }.apply()
        bumpRevision()
    }

    fun getProviderConfig(provider: AiProvider): ProviderConfigState {
        val apiKey = getApiKey(provider)
        val customUrl = getCustomBaseUrl(provider)
        val effective = customUrl.ifBlank { provider.defaultBaseUrl }
        val isValid = effective.startsWith("https://", ignoreCase = true) ||
            effective.startsWith("http://localhost", ignoreCase = true) ||
            effective.startsWith("http://127.0.0.1", ignoreCase = true) ||
            effective.startsWith("http://10.0.2.2", ignoreCase = true)
        return ProviderConfigState(
            provider = provider,
            hasApiKey = apiKey.isNotBlank(),
            maskedApiKey = maskSecret(apiKey),
            customBaseUrl = customUrl,
            effectiveBaseUrl = effective,
            isValidBaseUrl = isValid
        )
    }

    fun clearAllSecrets() {
        prefs.edit().clear().apply()
        bumpRevision()
    }

    private fun bumpRevision() {
        _revision.value = _revision.value + 1L
    }

    private fun apiKeyPref(provider: AiProvider) = "provider_key_${provider.id}"
    private fun baseUrlPref(provider: AiProvider) = "provider_url_${provider.id}"

    companion object {
        private const val KEY_GITHUB_PAT = "github_personal_access_token"

        fun maskSecret(secret: String): String {
            val trimmed = secret.trim()
            if (trimmed.isEmpty()) return "Not configured"
            if (trimmed.length <= 10) return "••••${trimmed.takeLast(2)}"
            return "${trimmed.take(6)}••••${trimmed.takeLast(4)}"
        }
    }
}
