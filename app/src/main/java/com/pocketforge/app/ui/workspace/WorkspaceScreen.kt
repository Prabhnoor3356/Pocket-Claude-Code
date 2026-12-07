package com.pocketforge.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketforge.app.R
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TaskProfileKind
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import com.pocketforge.app.ui.components.BudgetAlertBanner
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.components.copyTextToClipboard
import com.pocketforge.app.ui.theme.LocalForgeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    viewModel: WorkspaceViewModel,
    onNavigateToDiffs: () -> Unit,
    onNavigateToVault: () -> Unit,
    onNavigateToGitHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerTextFlow.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showSessionMenu by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var pendingCodeApply by remember { mutableStateOf<ParsedCodeBlock?>(null) }

    val displayedMessages = remember(uiState.messages, uiState.streamingMessage) {
        if (uiState.streamingMessage != null) {
            uiState.messages + uiState.streamingMessage!!
        } else {
            uiState.messages
        }
    }

    // Only scroll smoothly when a new message is added (avoids 60Hz animation churn during SSE streaming)
    LaunchedEffect(displayedMessages.size) {
        if (displayedMessages.isNotEmpty()) {
            listState.scrollToItem(displayedMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Top Controls: Session + Model Profile + Repo Context
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                OutlinedButton(
                    onClick = { showSessionMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = uiState.activeSession?.title ?: "Chat",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showSessionMenu,
                    onDismissRequest = { showSessionMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("New Chat Session") },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        onClick = {
                            showSessionMenu = false
                            viewModel.createNewSession()
                        }
                    )
                    HorizontalDivider()
                    uiState.sessions.forEach { session ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = session.title,
                                    fontWeight = if (session.id == uiState.activeSession?.id) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    }
                                )
                            },
                            trailingIcon = {
                                if (uiState.sessions.size > 1) {
                                    IconButton(
                                        onClick = {
                                            showSessionMenu = false
                                            viewModel.deleteSession(session.id)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            onClick = {
                                showSessionMenu = false
                                viewModel.selectSession(session.id)
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Clear Current Messages") },
                        onClick = {
                            showSessionMenu = false
                            viewModel.clearActiveSessionHistory()
                        }
                    )
                }
            }

            Box {
                val activeProfile = uiState.activeProfile
                val hasKey = uiState.providerConfigs
                    .firstOrNull { it.provider == activeProfile?.provider }
                    ?.hasApiKey == true

                FilledTonalButton(
                    onClick = { showProfileMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            if (activeProfile?.kind == TaskProfileKind.REASONING) {
                                R.drawable.ic_brain
                            } else {
                                R.drawable.ic_bolt
                            }
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = activeProfile?.name ?: "Model",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (!hasKey && activeProfile != null) {
                        Spacer(Modifier.width(6.dp))
                        StatusPill(
                            text = "Add Key",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                DropdownMenu(
                    expanded = showProfileMenu,
                    onDismissRequest = { showProfileMenu = false }
                ) {
                    uiState.profiles.forEach { profile ->
                        val configured = uiState.providerConfigs.firstOrNull { it.provider == profile.provider }?.hasApiKey == true
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text("${profile.name} (${profile.kind.label})", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${profile.provider.displayName} • ${profile.modelId}" +
                                            if (configured) "" else " • Needs API Key",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (configured) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                            },
                            onClick = {
                                showProfileMenu = false
                                viewModel.switchProfile(profile.id)
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Manage Keys & Models in Vault") },
                        onClick = {
                            showProfileMenu = false
                            onNavigateToVault()
                        }
                    )
                }
            }

            AssistChip(
                onClick = onNavigateToGitHub,
                shape = RoundedCornerShape(12.dp),
                label = {
                    val repo = uiState.activeRepo
                    val label = if (repo != null) {
                        "${repo.name}@${uiState.activeBranch ?: repo.defaultBranch}" +
                            if (uiState.stagedChangesCount > 0) " (${uiState.stagedChangesCount})" else ""
                    } else {
                        "Connect GitHub"
                    }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            )
        }

        uiState.budgetStatus?.let { budget ->
            BudgetAlertBanner(budgetStatus = budget, onOpenVault = onNavigateToVault)
        }

        uiState.statusBanner?.let { banner ->
            DismissibleBanner(
                message = banner,
                onDismiss = viewModel::dismissBanner
            )
        }

        // Active Skills Injection Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { showTemplateDialog = true },
                label = { Text("Templates") }
            )
            if (uiState.activeFile != null) {
                AssistChip(
                    onClick = viewModel::attachActiveFileContext,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_attach),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(uiState.activeFile!!.path.substringAfterLast('/')) }
                )
            }
            val sessionSkillIds = uiState.activeSession?.activeSkillIds?.toSet().orEmpty()
            uiState.allSkills
                .filter { it.category != SkillCategory.CONTEXT_TEMPLATE }
                .forEach { skill ->
                    val selected = skill.id in sessionSkillIds || skill.isAutoInjected
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.toggleSkill(skill.id) },
                        label = { Text(skill.title, maxLines = 1) }
                    )
                }
        }

        // Conversation or Friendly Welcome State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (displayedMessages.isEmpty()) {
                WelcomeWorkspacePane(
                    hasAnyApiKey = uiState.providerConfigs.any { it.hasApiKey },
                    hasGitHubRepo = uiState.activeRepo != null,
                    activeFileName = uiState.activeFile?.path?.substringAfterLast('/'),
                    onOpenVault = onNavigateToVault,
                    onOpenGitHub = onNavigateToGitHub,
                    onPickStarterPrompt = viewModel::updateComposerText
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(displayedMessages, key = { it.id }) { message ->
                        ChatMessageCard(
                            message = message,
                            onCopyAll = {
                                copyTextToClipboard(context, "Pocket Claude Message", message.content)
                            },
                            onOpenInDiffViewer = {
                                viewModel.openMessageArtifactsInViewer(message, onNavigateToDiffs)
                            },
                            onApplyDiff = { diffFile ->
                                viewModel.applyDiffDirectly(diffFile)
                            },
                            onRequestStageCodeBlock = { block ->
                                val hint = block.filePathHint
                                if (!hint.isNullOrBlank()) {
                                    viewModel.applyCodeBlockDirectly(block, hint)
                                } else {
                                    pendingCodeApply = block
                                }
                            }
                        )
                    }
                }
            }
        }

        if (uiState.isSending) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Isolated Composer (typing only recomposes this small Row)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = composerText,
                onValueChange = viewModel::updateComposerText,
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.isCtrlPressed || event.isMetaPressed) &&
                            event.key == Key.Enter
                        ) {
                            viewModel.sendPrompt()
                            true
                        } else {
                            false
                        }
                    },
                placeholder = { Text("Message Pocket Claude...") },
                maxLines = 5,
                shape = RoundedCornerShape(18.dp)
            )

            if (uiState.isSending) {
                FilledIconButton(
                    onClick = viewModel::stopStreaming,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop),
                        contentDescription = "Stop streaming",
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                val isBlocked = uiState.budgetStatus?.isBlocked == true
                FilledIconButton(
                    onClick = viewModel::sendPrompt,
                    enabled = composerText.isNotBlank() && !isBlocked
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
                }
            }
        }
    }

    if (showTemplateDialog) {
        val templates = uiState.allSkills.filter { it.category == SkillCategory.CONTEXT_TEMPLATE }
        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            title = { Text("Insert Context Template") },
            text = {
                if (templates.isEmpty()) {
                    Text("No context templates found. Create one in the Skills tab.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        templates.forEach { skill ->
                            Surface(
                                onClick = {
                                    viewModel.injectTemplateIntoComposer(skill)
                                    showTemplateDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(skill.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = skill.content.take(120),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplateDialog = false }) { Text("Close") }
            }
        )
    }

    pendingCodeApply?.let { block ->
        var targetPath by remember(block.id) {
            mutableStateOf(uiState.activeFile?.path ?: "src/NewFile.${block.language.ifBlank { "txt" }}")
        }
        AlertDialog(
            onDismissRequest = { pendingCodeApply = null },
            title = { Text("Stage Code Block") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the repository path where this code block should be staged:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = targetPath,
                        onValueChange = { targetPath = it },
                        singleLine = true,
                        label = { Text("File path") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applyCodeBlockDirectly(block, targetPath)
                        pendingCodeApply = null
                    }
                ) {
                    Text("Stage File")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCodeApply = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeWorkspacePane(
    hasAnyApiKey: Boolean,
    hasGitHubRepo: Boolean,
    activeFileName: String?,
    onOpenVault: () -> Unit,
    onOpenGitHub: () -> Unit,
    onPickStarterPrompt: (String) -> Unit
) {
    val forgeColors = LocalForgeColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Image(
            painter = painterResource(R.drawable.ic_brand_mark),
            contentDescription = "Pocket Claude Logo",
            modifier = Modifier.size(54.dp)
        )
        Text(
            text = "Pocket Claude",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Code with Claude, OpenAI, DeepSeek, or OpenRouter—review diffs and ship GitHub PRs right from your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        if (!hasAnyApiKey) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Quick Setup (2 Steps)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "1. Add an encrypted API key for Anthropic, OpenAI, DeepSeek, or OpenRouter in Vault.\n2. Optionally connect a GitHub PAT to browse files, apply diffs, and run cloud APK builds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenVault, modifier = Modifier.weight(1f)) {
                            Text("Open Vault")
                        }
                        OutlinedButton(onClick = onOpenGitHub, modifier = Modifier.weight(1f)) {
                            Text("Connect GitHub")
                        }
                    }
                }
            }
        } else {
            val starters = listOf(
                "Explain file" to (if (activeFileName != null) "Explain how `$activeFileName` works and suggest improvements." else "Explain how to structure a clean Kotlin MVVM repository."),
                "Unified diff" to "Propose minimal changes as a unified ```diff patch.",
                "Bug & security audit" to "Review this code for subtle bugs, race conditions, and security issues.",
                "Write unit tests" to "Write thorough JUnit unit tests covering edge cases."
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                starters.forEach { (title, prompt) ->
                    Surface(
                        onClick = { onPickStarterPrompt(prompt) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, forgeColors.subtleBorder),
                        modifier = Modifier.widthIn(min = 150.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!hasGitHubRepo) {
                OutlinedButton(onClick = onOpenGitHub) {
                    Text("Link a GitHub Repository (Optional)")
                }
            }
        }
    }
}

@Composable
private fun ChatMessageCard(
    message: ChatMessage,
    onCopyAll: () -> Unit,
    onOpenInDiffViewer: () -> Unit,
    onApplyDiff: (ParsedDiffFile) -> Unit,
    onRequestStageCodeBlock: (ParsedCodeBlock) -> Unit
) {
    val isUser = message.role == ChatRole.USER
    val forgeColors = LocalForgeColors.current
    var showReasoning by remember(message.id) { mutableStateOf(false) }

    val artifacts = remember(message.id, message.isStreaming) {
        if (!isUser && !message.isStreaming) {
            DiffAndCodeParser.parseMarkdownResponse(message.content, message.id.take(6))
        } else {
            null
        }
    }

    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 340.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        return
    }

    val containerColor = if (message.isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = message.provider?.displayName ?: "Pocket Claude",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    val modelId = message.modelId
                    if (!modelId.isNullOrBlank()) {
                        StatusPill(
                            text = modelId,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (message.isStreaming) {
                        StatusPill(
                            text = "Streaming...",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (message.inputTokens > 0 || message.outputTokens > 0) {
                        val estMark = if (message.isUsageEstimated) "~" else ""
                        Text(
                            text = "$estMark${message.inputTokens}/${message.outputTokens} • $${"%.4f".format(message.costUsd)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onCopyAll, modifier = Modifier.size(28.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = "Copy message",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            val reasoningText = message.reasoningContent
            if (!reasoningText.isNullOrBlank()) {
                Surface(
                    onClick = { showReasoning = !showReasoning },
                    color = forgeColors.codeElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, forgeColors.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_brain),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Reasoning (${reasoningText.length} chars)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Icon(
                                imageVector = if (showReasoning) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        AnimatedVisibility(visible = showReasoning || message.isStreaming) {
                            Text(
                                text = reasoningText,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = message.content.ifBlank { if (message.isStreaming) "..." else "" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )

            if (artifacts != null && !artifacts.isEmpty) {
                HorizontalDivider(color = forgeColors.subtleBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onOpenInDiffViewer,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_diff),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Inspect (${artifacts.diffs.size} diff, ${artifacts.codeBlocks.size} code)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    artifacts.diffs.forEach { diff ->
                        OutlinedButton(
                            onClick = { onApplyDiff(diff) },
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Apply ${diff.displayPath.substringAfterLast('/')} (+${diff.additions}/-${diff.deletions})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    artifacts.codeBlocks.forEach { block ->
                        OutlinedButton(
                            onClick = { onRequestStageCodeBlock(block) },
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_code),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Stage ${block.filePathHint?.substringAfterLast('/') ?: block.language}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}
