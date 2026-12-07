package com.pocketforge.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TaskProfileKind
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import com.pocketforge.app.ui.components.BudgetAlertBanner
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.EmptyStateCard
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.components.copyTextToClipboard
import com.pocketforge.app.ui.theme.LocalForgeColors

@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onNavigateToDiffs: () -> Unit,
    onNavigateToVault: () -> Unit,
    onNavigateToGitHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showSessionMenu by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var pendingCodeApply by remember { mutableStateOf<ParsedCodeBlock?>(null) }

    val displayedMessages = remember(uiState.messages, uiState.streamingMessage) {
        if (uiState.streamingMessage != null) {
            uiState.messages + uiState.streamingMessage
        } else {
            uiState.messages
        }
    }

    LaunchedEffect(displayedMessages.size, uiState.streamingMessage?.content?.length) {
        if (displayedMessages.isNotEmpty()) {
            listState.animateScrollToItem(displayedMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top workspace controls: Session + Model Profile + Repo Context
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = uiState.activeSession?.title ?: "Session",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showSessionMenu,
                    onDismissRequest = { showSessionMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("+ New Coding Session") },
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
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp))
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = if (activeProfile?.kind == TaskProfileKind.REASONING) {
                            Icons.Rounded.Psychology
                        } else {
                            Icons.Rounded.Bolt
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = activeProfile?.name ?: "Select Profile",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (!hasKey && activeProfile != null) {
                        Spacer(Modifier.width(6.dp))
                        StatusPill(
                            text = "No Key",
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
                                            if (configured) "" else " • Missing Key",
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
                        text = { Text("Manage Keys & Profiles in Vault") },
                        onClick = {
                            showProfileMenu = false
                            onNavigateToVault()
                        }
                    )
                }
            }

            AssistChip(
                onClick = onNavigateToGitHub,
                label = {
                    val repo = uiState.activeRepo
                    val label = if (repo != null) {
                        "${repo.name}@${uiState.activeBranch ?: repo.defaultBranch}" +
                            if (uiState.stagedChangesCount > 0) " (${uiState.stagedChangesCount} staged)" else ""
                    } else {
                        "Connect GitHub Repo"
                    }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            )
        }

        // Budget warning / hard-stop banner
        uiState.budgetStatus?.let { budget ->
            BudgetAlertBanner(budgetStatus = budget, onOpenVault = onNavigateToVault)
        }

        // Feedback banner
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
                label = { Text("Insert Template") }
            )
            if (uiState.activeFile != null) {
                AssistChip(
                    onClick = viewModel::attachActiveFileContext,
                    leadingIcon = { Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(uiState.activeFile.path.substringAfterLast('/')) }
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

        // Conversation Messages
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (displayedMessages.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Ready to Code in PocketForge",
                    subtitle = "Switch between Fast Edit and Deep Reasoning profiles, attach a GitHub file, or send a prompt with Ctrl+Enter. Unified diffs and code blocks will appear in-line and in the Diff Viewer.",
                    action = {
                        if (uiState.providerConfigs.none { it.hasApiKey }) {
                            Button(onClick = onNavigateToVault) {
                                Text("Add API Keys in Vault")
                            }
                        }
                    }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(displayedMessages, key = { it.id }) { message ->
                        ChatMessageCard(
                            message = message,
                            onCopyAll = {
                                copyTextToClipboard(context, "AI Message", message.content)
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

        // Streaming indicator
        if (uiState.isSending) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.composerText,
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
                placeholder = { Text("Ask for a diff, refactor, or review... (Ctrl+Enter to send)") },
                maxLines = 5,
                shape = RoundedCornerShape(14.dp)
            )

            if (uiState.isSending) {
                FilledIconButton(
                    onClick = viewModel::stopStreaming,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop streaming")
                }
            } else {
                val isBlocked = uiState.budgetStatus?.isBlocked == true
                FilledIconButton(
                    onClick = viewModel::sendPrompt,
                    enabled = uiState.composerText.isNotBlank() && !isBlocked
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
                                shape = RoundedCornerShape(10.dp),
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
            title = { Text("Stage Code Block to Path") },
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

@Composable
private fun ChatMessageCard(
    message: ChatMessage,
    onCopyAll: () -> Unit,
    onOpenInDiffViewer: () -> Unit,
    onApplyDiff: (com.pocketforge.app.domain.model.ParsedDiffFile) -> Unit,
    onRequestStageCodeBlock: (ParsedCodeBlock) -> Unit
) {
    val isUser = message.role == ChatRole.USER
    val forgeColors = LocalForgeColors.current
    var showReasoning by remember(message.id) { mutableStateOf(false) }

    val artifacts = remember(message.id, message.content, message.isStreaming) {
        if (!isUser && !message.isStreaming) {
            DiffAndCodeParser.parseMarkdownResponse(message.content, message.id.take(6))
        } else {
            null
        }
    }

    val containerColor = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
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
                        text = if (isUser) "You" else (message.provider?.displayName ?: "Assistant"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                    val modelId = message.modelId
                    if (!isUser && !modelId.isNullOrBlank()) {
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
                    if (!isUser && (message.inputTokens > 0 || message.outputTokens > 0)) {
                        val estMark = if (message.isUsageEstimated) "~" else ""
                        Text(
                            text = "$estMark${message.inputTokens}/${message.outputTokens} tok • $${"%.4f".format(message.costUsd)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onCopyAll, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy message", modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Collapsible Reasoning block
            val reasoningText = message.reasoningContent
            if (!reasoningText.isNullOrBlank()) {
                Surface(
                    onClick = { showReasoning = !showReasoning },
                    color = forgeColors.codeElevated,
                    shape = RoundedCornerShape(8.dp),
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
                                    Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Reasoning Trace (${reasoningText.length} chars)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Icon(
                                if (showReasoning) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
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

            // Message text
            Text(
                text = message.content.ifBlank { if (message.isStreaming) "..." else "" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )

            // Parsed Diff & Code Action Strip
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
                        Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(16.dp))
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
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(14.dp))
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
