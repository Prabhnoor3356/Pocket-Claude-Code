package com.pocketforge.app.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketforge.app.data.local.ThemePreference
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.repository.VaultRepository
import com.pocketforge.app.data.security.VaultHealth
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.BudgetStatus
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.MonthlyUsageSummary
import com.pocketforge.app.domain.model.ProviderConfigState
import com.pocketforge.app.domain.model.TaskProfileKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val message: String) : ConnectionTestState
    data class Error(val message: String) : ConnectionTestState
}

data class VaultUiState(
    val vaultHealth: VaultHealth = VaultHealth(true, "Initializing..."),
    val providerConfigs: List<ProviderConfigState> = emptyList(),
    val githubPatMasked: String = "Not configured",
    val hasGitHubPat: Boolean = false,
    val profiles: List<ModelProfile> = emptyList(),
    val budgetSettings: BudgetSettings = BudgetSettings(),
    val monthlyUsage: MonthlyUsageSummary? = null,
    val budgetStatus: BudgetStatus? = null,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val testStates: Map<AiProvider, ConnectionTestState> = emptyMap(),
    val statusBanner: String? = null
)

private data class VaultCoreState(
    val health: VaultHealth,
    val configs: List<ProviderConfigState>,
    val patMasked: String,
    val hasPat: Boolean,
    val profiles: List<ModelProfile>
)

private data class VaultUsageState(
    val budgetSettings: BudgetSettings,
    val monthlyUsage: MonthlyUsageSummary,
    val budgetStatus: BudgetStatus,
    val themePreference: ThemePreference
)

class VaultViewModel(
    private val vaultRepository: VaultRepository,
    private val preferencesDataStore: WorkspacePreferencesDataStore
) : ViewModel() {

    private val testStates = MutableStateFlow<Map<AiProvider, ConnectionTestState>>(emptyMap())
    private val statusBanner = MutableStateFlow<String?>(null)

    private val coreFlow = combine(
        vaultRepository.vaultHealth,
        vaultRepository.providerConfigs,
        vaultRepository.githubPatMasked,
        vaultRepository.hasGitHubPat,
        vaultRepository.profiles
    ) { health, configs, patMasked, hasPat, profiles ->
        VaultCoreState(health, configs, patMasked, hasPat, profiles)
    }

    private val usageFlow = combine(
        vaultRepository.budgetSettings,
        vaultRepository.currentMonthUsage,
        vaultRepository.budgetStatus,
        preferencesDataStore.themePreference
    ) { settings, usage, status, theme ->
        VaultUsageState(settings, usage, status, theme)
    }

    val uiState: StateFlow<VaultUiState> = combine(
        coreFlow,
        usageFlow,
        testStates,
        statusBanner
    ) { core, usage, tests, banner ->
        VaultUiState(
            vaultHealth = core.health,
            providerConfigs = core.configs,
            githubPatMasked = core.patMasked,
            hasGitHubPat = core.hasPat,
            profiles = core.profiles,
            budgetSettings = usage.budgetSettings,
            monthlyUsage = usage.monthlyUsage,
            budgetStatus = usage.budgetStatus,
            themePreference = usage.themePreference,
            testStates = tests,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VaultUiState()
    )

    fun saveProviderConfig(provider: AiProvider, apiKey: String?, customBaseUrl: String) {
        if (apiKey != null) {
            vaultRepository.saveApiKey(provider, apiKey)
        }
        vaultRepository.saveCustomBaseUrl(provider, customBaseUrl)
        testStates.update { it + (provider to ConnectionTestState.Idle) }
        statusBanner.value = "Encrypted settings updated for ${provider.displayName}."
    }

    fun clearProviderKey(provider: AiProvider) {
        vaultRepository.saveApiKey(provider, "")
        testStates.update { it + (provider to ConnectionTestState.Idle) }
        statusBanner.value = "Removed API key for ${provider.displayName}."
    }

    fun testProvider(provider: AiProvider) {
        testStates.update { it + (provider to ConnectionTestState.Testing) }
        viewModelScope.launch {
            val res = vaultRepository.testProviderConnection(provider)
            val next = res.fold(
                onSuccess = { ConnectionTestState.Success(it) },
                onFailure = { ConnectionTestState.Error(it.message ?: "Connection failed") }
            )
            testStates.update { it + (provider to next) }
        }
    }

    fun saveGitHubPat(token: String) {
        vaultRepository.saveGitHubPat(token)
        statusBanner.value = if (token.isBlank()) "Cleared GitHub PAT." else "Encrypted GitHub PAT saved."
    }

    fun saveProfile(
        existingId: String?,
        name: String,
        kind: TaskProfileKind,
        provider: AiProvider,
        modelId: String,
        tagline: String,
        maxTokens: Int,
        temperature: Double,
        inputCostPerMillion: Double,
        outputCostPerMillion: Double,
        thinkingBudgetTokens: Int?
    ) {
        if (name.isBlank() || modelId.isBlank()) {
            statusBanner.value = "Profile name and model ID are required."
            return
        }
        viewModelScope.launch {
            vaultRepository.upsertProfile(
                ModelProfile(
                    id = existingId ?: "profile_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    kind = kind,
                    provider = provider,
                    modelId = modelId.trim(),
                    tagline = tagline.trim().ifBlank { "${provider.displayName} • $modelId" },
                    maxTokens = maxTokens.coerceIn(256, 65_536),
                    temperature = temperature.coerceIn(0.0, 2.0),
                    inputCostPerMillionUsd = inputCostPerMillion.coerceAtLeast(0.0),
                    outputCostPerMillionUsd = outputCostPerMillion.coerceAtLeast(0.0),
                    thinkingBudgetTokens = thinkingBudgetTokens?.takeIf { it > 0 }
                )
            )
            statusBanner.value = "Saved profile '$name'."
        }
    }

    fun deleteProfile(profile: ModelProfile) {
        if (uiState.value.profiles.size <= 1) {
            statusBanner.value = "Keep at least one model profile."
            return
        }
        viewModelScope.launch {
            vaultRepository.deleteProfile(profile.id)
            statusBanner.value = "Deleted profile '${profile.name}'."
        }
    }

    fun updateBudgetSettings(settings: BudgetSettings) {
        viewModelScope.launch {
            vaultRepository.updateBudgetSettings(settings)
            statusBanner.value = "Monthly budget limits updated."
        }
    }

    fun clearMonthlyUsage() {
        viewModelScope.launch {
            vaultRepository.clearCurrentMonthUsage()
            statusBanner.value = "Cleared current month usage log."
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesDataStore.setThemePreference(theme)
        }
    }

    fun dismissBanner() {
        statusBanner.value = null
    }
}
