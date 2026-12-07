package com.pocketforge.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.DiffViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workspaceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pocketforge_preferences"
)

enum class ThemePreference {
    DARK,
    LIGHT,
    SYSTEM
}

class WorkspacePreferencesDataStore(context: Context) {

    private val dataStore = context.applicationContext.workspaceDataStore

    val budgetSettings: Flow<BudgetSettings> = dataStore.data.map { prefs ->
        BudgetSettings(
            monthlySpendLimitUsd = prefs[KEY_SPEND_LIMIT_USD] ?: 15.0,
            monthlyTokenLimit = prefs[KEY_TOKEN_LIMIT] ?: 2_000_000L,
            warningThresholdPercent = prefs[KEY_WARNING_PERCENT] ?: 80,
            enforceHardStop = prefs[KEY_ENFORCE_HARD_STOP] ?: true
        )
    }

    val activeSessionId: Flow<String?> = dataStore.data.map { it[KEY_ACTIVE_SESSION_ID] }

    val preferredDiffViewMode: Flow<DiffViewMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_DIFF_VIEW_MODE]
        DiffViewMode.entries.firstOrNull { it.name == raw } ?: DiffViewMode.UNIFIED
    }

    val softWrapCode: Flow<Boolean> = dataStore.data.map { it[KEY_SOFT_WRAP] ?: false }

    val autoPollActions: Flow<Boolean> = dataStore.data.map { it[KEY_AUTO_POLL_ACTIONS] ?: true }

    val themePreference: Flow<ThemePreference> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEME_PREF]
        ThemePreference.entries.firstOrNull { it.name == raw } ?: ThemePreference.DARK
    }

    val lastRepoFullName: Flow<String?> = dataStore.data.map { it[KEY_LAST_REPO] }
    val lastRepoBranch: Flow<String?> = dataStore.data.map { it[KEY_LAST_BRANCH] }

    suspend fun updateBudgetSettings(settings: BudgetSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_SPEND_LIMIT_USD] = settings.monthlySpendLimitUsd.coerceAtLeast(0.5)
            prefs[KEY_TOKEN_LIMIT] = settings.monthlyTokenLimit.coerceAtLeast(10_000L)
            prefs[KEY_WARNING_PERCENT] = settings.warningThresholdPercent.coerceIn(10, 99)
            prefs[KEY_ENFORCE_HARD_STOP] = settings.enforceHardStop
        }
    }

    suspend fun setActiveSessionId(sessionId: String) {
        dataStore.edit { it[KEY_ACTIVE_SESSION_ID] = sessionId }
    }

    suspend fun setDiffViewMode(mode: DiffViewMode) {
        dataStore.edit { it[KEY_DIFF_VIEW_MODE] = mode.name }
    }

    suspend fun setSoftWrapCode(enabled: Boolean) {
        dataStore.edit { it[KEY_SOFT_WRAP] = enabled }
    }

    suspend fun setAutoPollActions(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_POLL_ACTIONS] = enabled }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        dataStore.edit { it[KEY_THEME_PREF] = theme.name }
    }

    suspend fun setLastRepo(fullName: String?, branch: String?) {
        dataStore.edit { prefs ->
            if (fullName.isNullOrBlank()) prefs.remove(KEY_LAST_REPO) else prefs[KEY_LAST_REPO] = fullName
            if (branch.isNullOrBlank()) prefs.remove(KEY_LAST_BRANCH) else prefs[KEY_LAST_BRANCH] = branch
        }
    }

    private companion object {
        val KEY_SPEND_LIMIT_USD = doublePreferencesKey("budget_spend_limit_usd")
        val KEY_TOKEN_LIMIT = longPreferencesKey("budget_token_limit")
        val KEY_WARNING_PERCENT = intPreferencesKey("budget_warning_percent")
        val KEY_ENFORCE_HARD_STOP = booleanPreferencesKey("budget_enforce_hard_stop")
        val KEY_ACTIVE_SESSION_ID = stringPreferencesKey("active_session_id")
        val KEY_DIFF_VIEW_MODE = stringPreferencesKey("diff_view_mode")
        val KEY_SOFT_WRAP = booleanPreferencesKey("soft_wrap_code")
        val KEY_AUTO_POLL_ACTIONS = booleanPreferencesKey("auto_poll_actions")
        val KEY_THEME_PREF = stringPreferencesKey("theme_preference")
        val KEY_LAST_REPO = stringPreferencesKey("last_repo_full_name")
        val KEY_LAST_BRANCH = stringPreferencesKey("last_repo_branch")
    }
}
