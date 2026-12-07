package com.pocketforge.app.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketforge.app.R
import com.pocketforge.app.data.local.DefaultSeeds
import com.pocketforge.app.data.local.ThemePreference
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.BudgetStatusLevel
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.ProviderConfigState
import com.pocketforge.app.domain.model.TaskProfileKind
import com.pocketforge.app.domain.parser.TokenEstimator
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.theme.LocalForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val forgeColors = LocalForgeColors.current
    var editingProvider by remember { mutableStateOf<ProviderConfigState?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showResetUsageDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ModelProfile?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showPatDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            uiState.statusBanner?.let { banner ->
                DismissibleBanner(
                    message = banner,
                    onDismiss = viewModel::dismissBanner,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (uiState.vaultHealth.isHardwareEncrypted) {
                            forgeColors.successText
                        } else {
                            forgeColors.warningText
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypted Key & Model Vault", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = uiState.vaultHealth.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            val usage = uiState.monthlyUsage
            val status = uiState.budgetStatus
            val settings = uiState.budgetSettings

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Monthly Usage & Hard Cap", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Period: ${usage?.yearMonth ?: TokenEstimator.currentYearMonthUtc()} • ${usage?.requestCount ?: 0} req(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showBudgetDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Configure Caps", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    val spendProgress = (status?.spendRatio ?: 0f).coerceIn(0f, 1f)
                    val tokenProgress = (status?.tokenRatio ?: 0f).coerceIn(0f, 1f)
                    val barColor = when (status?.level) {
                        BudgetStatusLevel.EXCEEDED -> MaterialTheme.colorScheme.error
                        BudgetStatusLevel.WARNING -> forgeColors.warningText
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Text(
                        text = "Spend: $${"%.4f".format(usage?.totalCostUsd ?: 0.0)} / $${"%.2f".format(settings.monthlySpendLimitUsd)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(
                        progress = { spendProgress },
                        color = barColor,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Tokens: ${TokenEstimator.formatCompactTokens(usage?.totalTokens ?: 0L)} / ${TokenEstimator.formatCompactTokens(settings.monthlyTokenLimit)}" +
                            " (${TokenEstimator.formatCompactTokens(usage?.totalInputTokens ?: 0L)} in, ${TokenEstimator.formatCompactTokens(usage?.totalOutputTokens ?: 0L)} out)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(
                        progress = { tokenProgress },
                        color = barColor,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (settings.enforceHardStop) {
                                "Hard stop ON at 100% (warns at ${settings.warningThresholdPercent}%)"
                            } else {
                                "Soft warning mode (warns at ${settings.warningThresholdPercent}%)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { showResetUsageDialog = true }) {
                            Text("Reset Month", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        item {
            Text("AI Provider Keys & Custom Endpoints", style = MaterialTheme.typography.titleSmall)
        }

        items(uiState.providerConfigs, key = { it.provider.id }) { cfg ->
            val testState = uiState.testStates[cfg.provider] ?: ConnectionTestState.Idle
            ProviderVaultCard(
                config = cfg,
                testState = testState,
                onEdit = { editingProvider = cfg },
                onTest = { viewModel.testProvider(cfg.provider) },
                onClear = { viewModel.clearProviderKey(cfg.provider) }
            )
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_key),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GitHub Personal Access Token", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = uiState.githubPatMasked,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showPatDialog = true }) {
                        Text(if (uiState.hasGitHubPat) "Update" else "Add PAT")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Per-Task Model Profiles", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = {
                        editingProfile = null
                        showProfileDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Profile", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        items(uiState.profiles, key = { it.id }) { profile ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(
                            if (profile.kind == TaskProfileKind.REASONING) R.drawable.ic_brain else R.drawable.ic_bolt
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(profile.name, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = profile.kind.label,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = "${profile.provider.displayName} • ${profile.modelId}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "$${profile.inputCostPerMillionUsd}/M in • $${profile.outputCostPerMillionUsd}/M out • max ${profile.maxTokens} tok",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        editingProfile = profile
                        showProfileDialog = true
                    }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                    }
                    IconButton(onClick = { viewModel.deleteProfile(profile) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete profile")
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemePreference.entries.forEachIndexed { idx, pref ->
                            SegmentedButton(
                                selected = uiState.themePreference == pref,
                                onClick = { viewModel.setThemePreference(pref) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = ThemePreference.entries.size)
                            ) {
                                Text(pref.name.lowercase().replaceFirstChar { it.uppercase() })
                            }
                        }
                    }
                }
            }
        }
    }

    editingProvider?.let { cfg ->
        var keyInput by remember(cfg.provider) { mutableStateOf("") }
        var showKey by remember(cfg.provider) { mutableStateOf(false) }
        var baseUrlInput by remember(cfg.provider) { mutableStateOf(cfg.customBaseUrl) }

        AlertDialog(
            onDismissRequest = { editingProvider = null },
            title = { Text("Configure ${cfg.provider.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Stored key: ${cfg.maskedApiKey}. Leave key blank to keep your existing key while changing the URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API Key (${cfg.provider.keyHint})") },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    painter = painterResource(if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                    contentDescription = "Toggle key visibility",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text("Custom Base URL (optional)") },
                        placeholder = { Text(cfg.provider.defaultBaseUrl) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveProviderConfig(
                            provider = cfg.provider,
                            apiKey = keyInput.takeIf { it.isNotBlank() },
                            customBaseUrl = baseUrlInput
                        )
                        editingProvider = null
                    }
                ) {
                    Text("Save Encrypted")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingProvider = null }) { Text("Cancel") }
            }
        )
    }

    if (showResetUsageDialog) {
        AlertDialog(
            onDismissRequest = { showResetUsageDialog = false },
            title = { Text("Reset Monthly Usage?") },
            text = { Text("This clears the recorded token and spend totals for the current month.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearMonthlyUsage()
                        showResetUsageDialog = false
                    }
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetUsageDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBudgetDialog) {
        var spendLimitText by remember { mutableStateOf(uiState.budgetSettings.monthlySpendLimitUsd.toString()) }
        var tokenLimitText by remember { mutableStateOf(uiState.budgetSettings.monthlyTokenLimit.toString()) }
        var warnPctText by remember { mutableStateOf(uiState.budgetSettings.warningThresholdPercent.toString()) }
        var hardStop by remember { mutableStateOf(uiState.budgetSettings.enforceHardStop) }

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Monthly Token & Spend Caps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = spendLimitText,
                        onValueChange = { spendLimitText = it },
                        label = { Text("Monthly Spend Limit (USD)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tokenLimitText,
                        onValueChange = { tokenLimitText = it },
                        label = { Text("Monthly Token Limit") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = warnPctText,
                        onValueChange = { warnPctText = it },
                        label = { Text("Warning Threshold (%)") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = hardStop, onCheckedChange = { hardStop = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Enforce hard stop when cap reached", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val next = BudgetSettings(
                            monthlySpendLimitUsd = spendLimitText.toDoubleOrNull() ?: 15.0,
                            monthlyTokenLimit = tokenLimitText.toLongOrNull() ?: 2_000_000L,
                            warningThresholdPercent = warnPctText.toIntOrNull() ?: 80,
                            enforceHardStop = hardStop
                        )
                        viewModel.updateBudgetSettings(next)
                        showBudgetDialog = false
                    }
                ) {
                    Text("Save Limits")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPatDialog) {
        var patInput by remember { mutableStateOf("") }
        var showToken by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPatDialog = false },
            title = { Text("Encrypted GitHub PAT") },
            text = {
                OutlinedTextField(
                    value = patInput,
                    onValueChange = { patInput = it },
                    label = { Text("Personal Access Token") },
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                painter = painterResource(if (showToken) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                contentDescription = "Toggle visibility",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveGitHubPat(patInput)
                        showPatDialog = false
                    }
                ) {
                    Text("Save PAT")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPatDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showProfileDialog) {
        ProfileEditorDialog(
            initial = editingProfile,
            onDismiss = { showProfileDialog = false },
            onSave = { name, kind, provider, modelId, tagline, maxTok, temp, inCost, outCost, thinkBudget ->
                viewModel.saveProfile(
                    existingId = editingProfile?.id,
                    name = name,
                    kind = kind,
                    provider = provider,
                    modelId = modelId,
                    tagline = tagline,
                    maxTokens = maxTok,
                    temperature = temp,
                    inputCostPerMillion = inCost,
                    outputCostPerMillion = outCost,
                    thinkingBudgetTokens = thinkBudget
                )
                showProfileDialog = false
            }
        )
    }
}

@Composable
private fun ProviderVaultCard(
    config: ProviderConfigState,
    testState: ConnectionTestState,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onClear: () -> Unit
) {
    val forgeColors = LocalForgeColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(config.provider.displayName, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            text = if (config.hasApiKey) "Configured" else "Missing Key",
                            containerColor = if (config.hasApiKey) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (config.hasApiKey) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = "Key: ${config.maskedApiKey}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Endpoint: ${config.effectiveBaseUrl}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (config.isValidBaseUrl) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (testState) {
                is ConnectionTestState.Testing -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Verifying key & endpoint...", style = MaterialTheme.typography.labelSmall)
                    }
                }
                is ConnectionTestState.Success -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = forgeColors.successText, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(testState.message, style = MaterialTheme.typography.labelSmall, color = forgeColors.successText)
                    }
                }
                is ConnectionTestState.Error -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(testState.message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                ConnectionTestState.Idle -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(if (config.hasApiKey) "Edit Key / URL" else "Add Key / URL", style = MaterialTheme.typography.labelSmall)
                }
                if (config.hasApiKey) {
                    OutlinedButton(
                        onClick = onTest,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_network_check),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Test", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = onClear) {
                        Text("Clear", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorDialog(
    initial: ModelProfile?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        kind: TaskProfileKind,
        provider: AiProvider,
        modelId: String,
        tagline: String,
        maxTokens: Int,
        temperature: Double,
        inCost: Double,
        outCost: Double,
        thinkingBudget: Int?
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: TaskProfileKind.FAST) }
    var provider by remember { mutableStateOf(initial?.provider ?: AiProvider.DEEPSEEK) }
    var modelId by remember { mutableStateOf(initial?.modelId ?: "deepseek-chat") }
    var tagline by remember { mutableStateOf(initial?.tagline.orEmpty()) }
    var maxTokensText by remember { mutableStateOf((initial?.maxTokens ?: 4096).toString()) }
    var tempText by remember { mutableStateOf((initial?.temperature ?: 0.2).toString()) }
    var inCostText by remember { mutableStateOf((initial?.inputCostPerMillionUsd ?: 0.5).toString()) }
    var outCostText by remember { mutableStateOf((initial?.outputCostPerMillionUsd ?: 1.5).toString()) }
    var thinkingText by remember { mutableStateOf(initial?.thinkingBudgetTokens?.toString().orEmpty()) }

    val presets = remember(provider) {
        DefaultSeeds.modelCatalog.filter { it.provider == provider }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create Model Profile" else "Edit Model Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Task Kind", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TaskProfileKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(k.label) }
                        )
                    }
                }

                Text("Provider", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProvider.entries.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                val firstCatalog = DefaultSeeds.modelCatalog.firstOrNull { it.provider == p }
                                if (firstCatalog != null) {
                                    modelId = firstCatalog.modelId
                                    inCostText = firstCatalog.inputCostPerMillionUsd.toString()
                                    outCostText = firstCatalog.outputCostPerMillionUsd.toString()
                                }
                            },
                            label = { Text(p.displayName) }
                        )
                    }
                }

                if (presets.isNotEmpty()) {
                    Text("Quick Presets:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { item ->
                            AssistChip(
                                onClick = {
                                    modelId = item.modelId
                                    inCostText = item.inputCostPerMillionUsd.toString()
                                    outCostText = item.outputCostPerMillionUsd.toString()
                                    if (name.isBlank()) name = item.label
                                },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxTokensText,
                        onValueChange = { maxTokensText = it },
                        label = { Text("Max Tokens") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tempText,
                        onValueChange = { tempText = it },
                        label = { Text("Temp") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inCostText,
                        onValueChange = { inCostText = it },
                        label = { Text("In $/1M") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outCostText,
                        onValueChange = { outCostText = it },
                        label = { Text("Out $/1M") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (provider == AiProvider.ANTHROPIC) {
                    OutlinedTextField(
                        value = thinkingText,
                        onValueChange = { thinkingText = it },
                        label = { Text("Anthropic Thinking Budget (e.g. 2048)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        kind,
                        provider,
                        modelId,
                        tagline,
                        maxTokensText.toIntOrNull() ?: 4096,
                        tempText.toDoubleOrNull() ?: 0.2,
                        inCostText.toDoubleOrNull() ?: 0.0,
                        outCostText.toDoubleOrNull() ?: 0.0,
                        thinkingText.toIntOrNull()
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
