package com.pocketforge.app.data.repository

import com.pocketforge.app.data.local.DefaultSeeds
import com.pocketforge.app.data.local.ModelProfileDao
import com.pocketforge.app.data.local.ModelProfileEntity
import com.pocketforge.app.data.local.UsageDao
import com.pocketforge.app.data.local.UsageRecordEntity
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.remote.ai.AiStreamingClient
import com.pocketforge.app.data.security.EncryptedVaultDataSource
import com.pocketforge.app.data.security.VaultHealth
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.BudgetStatus
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.MonthlyUsageSummary
import com.pocketforge.app.domain.model.ProviderConfigState
import com.pocketforge.app.domain.parser.TokenEstimator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.util.UUID

class VaultRepository(
    private val vaultDataSource: EncryptedVaultDataSource,
    private val profileDao: ModelProfileDao,
    private val usageDao: UsageDao,
    private val preferencesDataStore: WorkspacePreferencesDataStore,
    private val aiStreamingClient: AiStreamingClient
) {
    val vaultHealth: StateFlow<VaultHealth> = vaultDataSource.vaultHealth

    val providerConfigs: Flow<List<ProviderConfigState>> = vaultDataSource.revision.map {
        AiProvider.entries.map { provider -> vaultDataSource.getProviderConfig(provider) }
    }

    val githubPatMasked: Flow<String> = vaultDataSource.revision.map {
        EncryptedVaultDataSource.maskSecret(vaultDataSource.getGitHubPat())
    }

    val hasGitHubPat: Flow<Boolean> = vaultDataSource.revision.map {
        vaultDataSource.getGitHubPat().isNotBlank()
    }

    val profiles: Flow<List<ModelProfile>> = profileDao.observeProfiles().map { list ->
        list.map { it.toDomain() }
    }

    val budgetSettings: Flow<BudgetSettings> = preferencesDataStore.budgetSettings

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentMonthUsage: Flow<MonthlyUsageSummary> =
        kotlinx.coroutines.flow.flow { emit(TokenEstimator.currentYearMonthUtc()) }
            .flatMapLatest { yearMonth ->
                usageDao.observeUsageForMonth(yearMonth).map { records ->
                    val totalIn = records.sumOf { it.inputTokens.toLong() }
                    val totalOut = records.sumOf { it.outputTokens.toLong() }
                    val totalCost = records.sumOf { it.costUsd }
                    val estimatedCount = records.count { it.isEstimated }
                    val byProvider = records.groupBy { AiProvider.fromId(it.providerId) }
                        .mapValues { (_, list) -> list.sumOf { it.costUsd } }
                    MonthlyUsageSummary(
                        yearMonth = yearMonth,
                        totalInputTokens = totalIn,
                        totalOutputTokens = totalOut,
                        totalCostUsd = totalCost,
                        requestCount = records.size,
                        estimatedRequestCount = estimatedCount,
                        costByProviderUsd = byProvider
                    )
                }
            }

    val budgetStatus: Flow<BudgetStatus> = combine(
        currentMonthUsage,
        budgetSettings
    ) { summary, settings ->
        TokenEstimator.evaluateBudget(summary, settings)
    }

    suspend fun ensureSeeded() {
        if (profileDao.count() == 0) {
            profileDao.upsertProfiles(DefaultSeeds.starterProfiles.map { ModelProfileEntity.fromDomain(it) })
        }
    }

    suspend fun awaitReady() {
        vaultDataSource.awaitInitialized()
    }

    fun getApiKey(provider: AiProvider): String = vaultDataSource.getApiKey(provider)

    fun getCustomBaseUrl(provider: AiProvider): String = vaultDataSource.getCustomBaseUrl(provider)

    fun getGitHubPat(): String = vaultDataSource.getGitHubPat()

    fun saveApiKey(provider: AiProvider, key: String) {
        vaultDataSource.setApiKey(provider, key)
    }

    fun saveCustomBaseUrl(provider: AiProvider, baseUrl: String) {
        vaultDataSource.setCustomBaseUrl(provider, baseUrl)
    }

    fun saveGitHubPat(token: String) {
        vaultDataSource.setGitHubPat(token)
    }

    suspend fun testProviderConnection(provider: AiProvider): Result<String> {
        vaultDataSource.awaitInitialized()
        return aiStreamingClient.verifyConnection(
            provider = provider,
            apiKey = vaultDataSource.getApiKey(provider),
            customBaseUrl = vaultDataSource.getCustomBaseUrl(provider)
        )
    }

    suspend fun upsertProfile(profile: ModelProfile) {
        profileDao.upsertProfile(ModelProfileEntity.fromDomain(profile))
    }

    suspend fun deleteProfile(profileId: String) {
        profileDao.deleteProfile(profileId)
    }

    suspend fun getProfileById(profileId: String): ModelProfile? {
        return profileDao.getProfileById(profileId)?.toDomain()
    }

    suspend fun updateBudgetSettings(settings: BudgetSettings) {
        preferencesDataStore.updateBudgetSettings(settings)
    }

    suspend fun evaluateCurrentBudget(): BudgetStatus {
        val latestSettings = preferencesDataStore.budgetSettings.first()
        return getBudgetStatusSnapshot(latestSettings)
    }

    suspend fun getBudgetStatusSnapshot(settings: BudgetSettings): BudgetStatus {
        val ym = TokenEstimator.currentYearMonthUtc()
        val records = usageDao.getUsageForMonthOnce(ym)
        val summary = MonthlyUsageSummary(
            yearMonth = ym,
            totalInputTokens = records.sumOf { it.inputTokens.toLong() },
            totalOutputTokens = records.sumOf { it.outputTokens.toLong() },
            totalCostUsd = records.sumOf { it.costUsd },
            requestCount = records.size,
            estimatedRequestCount = records.count { it.isEstimated },
            costByProviderUsd = emptyMap()
        )
        return TokenEstimator.evaluateBudget(summary, settings)
    }

    suspend fun recordUsage(
        profile: ModelProfile,
        inputTokens: Int,
        outputTokens: Int,
        costUsd: Double,
        isEstimated: Boolean
    ) {
        val entity = UsageRecordEntity(
            id = UUID.randomUUID().toString(),
            yearMonth = TokenEstimator.currentYearMonthUtc(),
            providerId = profile.provider.id,
            modelId = profile.modelId,
            profileId = profile.id,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            costUsd = costUsd,
            isEstimated = isEstimated,
            recordedAt = System.currentTimeMillis()
        )
        usageDao.insertUsage(entity)
    }

    suspend fun clearCurrentMonthUsage() {
        usageDao.clearUsageForMonth(TokenEstimator.currentYearMonthUtc())
    }
}
