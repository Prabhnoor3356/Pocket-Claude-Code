package com.pocketforge.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ProviderConfigState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class VaultHealth(
    val isHardwareEncrypted: Boolean,
    val statusMessage: String
)

@Suppress("DEPRECATION")
class EncryptedVaultDataSource(context: Context) {

    private val appContext = context.applicationContext
    private val prefsName = "pocketforge_encrypted_vault_v1"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cache = ConcurrentHashMap<String, String>()
    private val prefsDeferred = CompletableDeferred<SharedPreferences>()

    private val _vaultHealth = MutableStateFlow(
        VaultHealth(
            isHardwareEncrypted = true,
            statusMessage = "Initializing Android Keystore AES-256-GCM..."
        )
    )
    val vaultHealth: StateFlow<VaultHealth> = _vaultHealth.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    init {
        ioScope.launch {
            val loadedPrefs = createEncryptedPrefs(appContext)
            // Populate non-blocking memory cache off the Main Thread
            runCatching {
                loadedPrefs.all.forEach { (k, v) ->
                    if (v is String) cache[k] = v
                }
            }
            prefsDeferred.complete(loadedPrefs)
            bumpRevision()
        }
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            val encrypted = EncryptedSharedPreferences.create(
                context,
                prefsName,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            _vaultHealth.value = VaultHealth(
                isHardwareEncrypted = true,
                statusMessage = "Android Keystore AES-256-GCM active"
            )
            encrypted
        } catch (primaryError: Exception) {
            try {
                context.deleteSharedPreferences(prefsName)
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                _vaultHealth.value = VaultHealth(
                    isHardwareEncrypted = true,
                    statusMessage = "Vault key rotated after Keystore recovery (${primaryError.javaClass.simpleName})"
                )
                EncryptedSharedPreferences.create(
                    context,
                    prefsName,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (fallbackError: Exception) {
                _vaultHealth.value = VaultHealth(
                    isHardwareEncrypted = false,
                    statusMessage = "Keystore unavailable (${fallbackError.javaClass.simpleName}); using private fallback."
                )
                context.getSharedPreferences("${prefsName}_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    suspend fun awaitInitialized() {
        prefsDeferred.await()
    }

    fun getApiKey(provider: AiProvider): String =
        cache[apiKeyPref(provider)].orEmpty()

    fun setApiKey(provider: AiProvider, key: String) {
        val prefKey = apiKeyPref(provider)
        val trimmed = key.trim()
        if (trimmed.isEmpty()) cache.remove(prefKey) else cache[prefKey] = trimmed
        bumpRevision()
        ioScope.launch {
            val prefs = prefsDeferred.await()
            prefs.edit().apply {
                if (trimmed.isEmpty()) remove(prefKey) else putString(prefKey, trimmed)
            }.apply()
        }
    }

    fun getCustomBaseUrl(provider: AiProvider): String =
        cache[baseUrlPref(provider)].orEmpty()

    fun setCustomBaseUrl(provider: AiProvider, baseUrl: String) {
        val prefKey = baseUrlPref(provider)
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) cache.remove(prefKey) else cache[prefKey] = trimmed
        bumpRevision()
        ioScope.launch {
            val prefs = prefsDeferred.await()
            prefs.edit().apply {
                if (trimmed.isEmpty()) remove(prefKey) else putString(prefKey, trimmed)
            }.apply()
        }
    }

    fun getGitHubPat(): String = cache[KEY_GITHUB_PAT].orEmpty()

    fun setGitHubPat(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) cache.remove(KEY_GITHUB_PAT) else cache[KEY_GITHUB_PAT] = trimmed
        bumpRevision()
        ioScope.launch {
            val prefs = prefsDeferred.await()
            prefs.edit().apply {
                if (trimmed.isEmpty()) remove(KEY_GITHUB_PAT) else putString(KEY_GITHUB_PAT, trimmed)
            }.apply()
        }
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
        cache.clear()
        bumpRevision()
        ioScope.launch {
            prefsDeferred.await().edit().clear().apply()
        }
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
