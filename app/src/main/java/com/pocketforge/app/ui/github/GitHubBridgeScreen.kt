package com.pocketforge.app.ui.github

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketforge.app.domain.model.GitHubWorkflow
import com.pocketforge.app.domain.model.GitHubWorkflowRun
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.EmptyStateCard
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.theme.LocalForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubBridgeScreen(
    uiState: GitHubBridgeUiState,
    viewModel: GitHubBridgeViewModel,
    searchFocusRequester: FocusRequester,
    onNavigateToDiffs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPatDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (uiState.authenticatedUser != null) {
                        "GitHub Bridge • @${uiState.authenticatedUser.login}"
                    } else {
                        "GitHub Remote Workflow Bridge"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = uiState.activeRepo?.let { "${it.fullName} @ ${uiState.activeBranch ?: it.defaultBranch}" }
                        ?: "Select a repository to browse code, stage diffs, or trigger Actions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row {
                IconButton(onClick = { showPatDialog = true }) {
                    Icon(Icons.Rounded.Key, contentDescription = "Configure GitHub PAT")
                }
                if (uiState.hasPat) {
                    IconButton(onClick = {
                        if (uiState.activeRepo != null && uiState.selectedSection == GitHubSection.ACTIONS) {
                            viewModel.refreshActions()
                        } else {
                            viewModel.connectAndLoadRepos()
                        }
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }
            }
        }

        if (uiState.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        uiState.errorBanner?.let { err ->
            DismissibleBanner(message = err, isError = true, onDismiss = viewModel::dismissBanners)
        }
        uiState.statusBanner?.let { msg ->
            DismissibleBanner(message = msg, isError = false, onDismiss = viewModel::dismissBanners)
        }

        if (!uiState.hasPat) {
            EmptyStateCard(
                icon = Icons.Rounded.Key,
                title = "Connect via GitHub Personal Access Token",
                subtitle = "Your PAT stays encrypted in Android Keystore. Grant 'repo' and 'workflow' scopes to browse branches, commit diffs, open PRs, and run cloud APK builds.",
                action = {
                    Button(onClick = { showPatDialog = true }) {
                        Text("Enter Encrypted PAT")
                    }
                }
            )
        } else {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                GitHubSection.entries.forEachIndexed { idx, section ->
                    val label = if (section == GitHubSection.CHANGES && uiState.stagedChanges.isNotEmpty()) {
                        "${section.label} (${uiState.stagedChanges.size})"
                    } else {
                        section.label
                    }
                    SegmentedButton(
                        selected = uiState.selectedSection == section,
                        onClick = { viewModel.selectSection(section) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = GitHubSection.entries.size)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }

            when (uiState.selectedSection) {
                GitHubSection.REPOS -> ReposAndFilesPane(
                    uiState = uiState,
                    viewModel = viewModel,
                    searchFocusRequester = searchFocusRequester,
                    onNavigateToDiffs = onNavigateToDiffs,
                    modifier = Modifier.weight(1f)
                )
                GitHubSection.CHANGES -> StagedChangesAndPrPane(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateToDiffs = onNavigateToDiffs,
                    modifier = Modifier.weight(1f)
                )
                GitHubSection.ACTIONS -> ActionsWorkflowsPane(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showPatDialog) {
        var patInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPatDialog = false },
            title = { Text("GitHub Personal Access Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current token: ${uiState.patMasked}. Enter a new fine-grained or classic PAT with repo + workflow permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("ghp_... or github_pat_...") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAndConnectPat(patInput)
                        showPatDialog = false
                    }
                ) {
                    Text("Save & Connect")
                }
            },
            dismissButton = {
                Row {
                    if (uiState.hasPat) {
                        TextButton(
                            onClick = {
                                viewModel.saveAndConnectPat("")
                                showPatDialog = false
                            }
                        ) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showPatDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun ReposAndFilesPane(
    uiState: GitHubBridgeUiState,
    viewModel: GitHubBridgeViewModel,
    searchFocusRequester: FocusRequester,
    onNavigateToDiffs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val forgeColors = LocalForgeColors.current
    var showBranchMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (uiState.activeRepo == null) {
            OutlinedTextField(
                value = uiState.repoSearchQuery,
                onValueChange = viewModel::setRepoSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search your repositories...") }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.repositories, key = { it.id }) { repo ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectRepository(repo) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, forgeColors.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = repo.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatusPill(
                                    text = if (repo.isPrivate) "Private" else "Public",
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!repo.description.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = repo.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${repo.language ?: "Code"} • default: ${repo.defaultBranch}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else {
            val activeRepo = uiState.activeRepo
            // Active repo toolbar: Switch repo + Branch picker + Compare vs Default
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { viewModel.clearSelectedRepo() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("All Repos", style = MaterialTheme.typography.labelSmall)
                }

                Text(
                    text = activeRepo.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Box {
                    FilledTonalButton(
                        onClick = { showBranchMenu = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(uiState.activeBranch ?: activeRepo.defaultBranch, style = MaterialTheme.typography.labelSmall)
                        Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = showBranchMenu,
                        onDismissRequest = { showBranchMenu = false }
                    ) {
                        uiState.branches.forEach { branch ->
                            DropdownMenuItem(
                                text = { Text(branch.name) },
                                onClick = {
                                    showBranchMenu = false
                                    viewModel.selectBranch(branch.name)
                                }
                            )
                        }
                    }
                }

                val currentBranch = uiState.activeBranch ?: activeRepo.defaultBranch
                if (currentBranch != activeRepo.defaultBranch) {
                    OutlinedButton(
                        onClick = { viewModel.compareBranchWithDefault(currentBranch, onNavigateToDiffs) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compare vs ${activeRepo.defaultBranch}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Repo quick switcher strip if user wants to pick a different repo
            if (uiState.repositories.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.repositories.take(12).forEach { r ->
                        Surface(
                            onClick = { viewModel.selectRepository(r) },
                            color = if (r.fullName == activeRepo.fullName) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = r.name,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Open Pull Requests strip
            if (uiState.pullRequests.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.pullRequests.forEach { pr ->
                        OutlinedButton(
                            onClick = { viewModel.inspectPullRequestDiff(pr, onNavigateToDiffs) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PR #${pr.number}: ${pr.title.take(24)}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = uiState.treeSearchQuery,
                onValueChange = viewModel::setTreeSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Filter repository files (${uiState.treeItems.size})...") }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(uiState.treeItems, key = { it.path }) { item ->
                    val isSelected = uiState.activeFile?.path == item.path
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openFileInViewer(item.path, onNavigateToDiffs) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, forgeColors.subtleBorder.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.path,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.size} B",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StagedChangesAndPrPane(
    uiState: GitHubBridgeUiState,
    viewModel: GitHubBridgeViewModel,
    onNavigateToDiffs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val forgeColors = LocalForgeColors.current
    val baseBranch = uiState.activeBranch ?: uiState.activeRepo?.defaultBranch ?: "main"

    var commitMessage by remember { mutableStateOf("") }
    var createNewBranch by remember { mutableStateOf(true) }
    var targetBranch by remember(baseBranch) { mutableStateOf("ai-patch-${System.currentTimeMillis() % 10000}") }
    var openPullRequest by remember { mutableStateOf(false) }
    var prTitle by remember { mutableStateOf("") }
    var prBody by remember { mutableStateOf("") }

    if (uiState.activeRepo == null) {
        EmptyStateCard(
            icon = Icons.Rounded.CloudUpload,
            title = "No Repository Selected",
            subtitle = "Select a repository in 'Repos & Files' first to commit or open PRs.",
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.stagedChanges.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Difference,
                title = "No Staged Changes",
                subtitle = "Use 'Apply' on any AI unified diff or 'Stage' on a code block in Workspace or Diff Viewer to prepare an atomic multi-file commit."
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Staged Files (${uiState.stagedChanges.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                FilledTonalButton(onClick = { viewModel.inspectStagedDiffs(onNavigateToDiffs) }) {
                    Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Review All Diffs")
                }
            }

            uiState.stagedChanges.forEach { change ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, forgeColors.subtleBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = change.changeType.label,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = change.path,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.unstageFile(change.path) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Unstage")
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Commit & Pull Request", style = MaterialTheme.typography.titleSmall)

                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit message") },
                        placeholder = { Text("feat: apply AI patch") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = createNewBranch,
                            onCheckedChange = {
                                createNewBranch = it
                                if (!it) openPullRequest = false
                            }
                        )
                        Text("Create new branch from '$baseBranch'", style = MaterialTheme.typography.bodySmall)
                    }

                    if (createNewBranch) {
                        OutlinedTextField(
                            value = targetBranch,
                            onValueChange = { targetBranch = it },
                            label = { Text("New branch name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = openPullRequest,
                                onCheckedChange = { openPullRequest = it }
                            )
                            Text("Open Pull Request targeting '$baseBranch'", style = MaterialTheme.typography.bodySmall)
                        }

                        if (openPullRequest) {
                            OutlinedTextField(
                                value = prTitle,
                                onValueChange = { prTitle = it },
                                label = { Text("PR Title (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = prBody,
                                onValueChange = { prBody = it },
                                label = { Text("PR Description") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (openPullRequest && createNewBranch) {
                                viewModel.commitAndOpenPullRequest(
                                    commitMessage = commitMessage,
                                    newBranchName = targetBranch,
                                    baseBranch = baseBranch,
                                    prTitle = prTitle,
                                    prBody = prBody
                                )
                            } else {
                                viewModel.commitStagedChanges(
                                    commitMessage = commitMessage,
                                    targetBranch = if (createNewBranch) targetBranch else baseBranch,
                                    createNewBranch = createNewBranch
                                )
                            }
                        },
                        enabled = commitMessage.isNotBlank() && !uiState.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (openPullRequest) "Commit Branch & Open PR" else "Commit Staged Changes")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ActionsWorkflowsPane(
    uiState: GitHubBridgeUiState,
    viewModel: GitHubBridgeViewModel,
    modifier: Modifier = Modifier
) {
    val forgeColors = LocalForgeColors.current
    val uriHandler = LocalUriHandler.current
    var dispatchWorkflow by remember { mutableStateOf<GitHubWorkflow?>(null) }

    if (uiState.activeRepo == null) {
        EmptyStateCard(
            icon = Icons.Rounded.PlayArrow,
            title = "Select a Repository",
            subtitle = "Choose a repo in 'Repos & Files' to trigger cloud APK builds and monitor GitHub Actions.",
            modifier = modifier
        )
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Workflows (${uiState.workflows.size})", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-poll active", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = uiState.autoPollActions,
                        onCheckedChange = viewModel::toggleAutoPoll
                    )
                }
            }
        }

        items(uiState.workflows, key = { it.id }) { workflow ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, forgeColors.subtleBorder)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(workflow.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = workflow.path,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { dispatchWorkflow = workflow },
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Recent Workflow Runs", style = MaterialTheme.typography.titleSmall)
        }

        items(uiState.workflowRuns, key = { it.id }) { run ->
            WorkflowRunCard(
                run = run,
                isExpanded = uiState.selectedRunId == run.id,
                jobs = if (uiState.selectedRunId == run.id) uiState.selectedRunJobs else emptyList(),
                artifacts = if (uiState.selectedRunId == run.id) uiState.selectedRunArtifacts else emptyList(),
                onInspect = { viewModel.loadRunDetails(run.id) },
                onRerun = { viewModel.rerunWorkflow(run.id) },
                onCancel = { viewModel.cancelWorkflowRun(run.id) },
                onOpenBrowser = {
                    if (run.htmlUrl.isNotBlank()) uriHandler.openUri(run.htmlUrl)
                }
            )
        }
        }
    }

    dispatchWorkflow?.let { wf ->
        var branchRef by remember(wf.id) {
            mutableStateOf(uiState.activeBranch ?: uiState.activeRepo?.defaultBranch ?: "main")
        }
        var inputsRaw by remember(wf.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { dispatchWorkflow = null },
            title = { Text("Dispatch ${wf.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = branchRef,
                        onValueChange = { branchRef = it },
                        label = { Text("Branch / Tag ref") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inputsRaw,
                        onValueChange = { inputsRaw = it },
                        label = { Text("Optional inputs (key=value per line)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedInputs = inputsRaw.lines()
                            .mapNotNull { line ->
                                val parts = line.split("=", limit = 2)
                                if (parts.size == 2 && parts[0].isNotBlank()) {
                                    parts[0].trim() to parts[1].trim()
                                } else null
                            }
                            .toMap()
                        viewModel.triggerWorkflowDispatch(wf, branchRef, parsedInputs)
                        dispatchWorkflow = null
                    }
                ) {
                    Text("Trigger Cloud Build")
                }
            },
            dismissButton = {
                TextButton(onClick = { dispatchWorkflow = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WorkflowRunCard(
    run: GitHubWorkflowRun,
    isExpanded: Boolean,
    jobs: List<com.pocketforge.app.domain.model.GitHubWorkflowJob>,
    artifacts: List<com.pocketforge.app.domain.model.GitHubArtifact>,
    onInspect: () -> Unit,
    onRerun: () -> Unit,
    onCancel: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val forgeColors = LocalForgeColors.current
    val uriHandler = LocalUriHandler.current

    val statusIcon = when {
        run.isActive -> Icons.Rounded.HourglassTop
        run.conclusion == "success" -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.ErrorOutline
    }
    val statusColor = when {
        run.isActive -> forgeColors.warningText
        run.conclusion == "success" -> forgeColors.successText
        else -> MaterialTheme.colorScheme.error
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onInspect() },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${run.runNumber} • ${run.displayTitle}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${run.name} • ${run.headBranch ?: "?"} • ${run.headSha.take(7)} • ${run.conclusion ?: run.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenBrowser, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in Browser", modifier = Modifier.size(16.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onInspect,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(if (isExpanded) "Refresh Details" else "Jobs & Artifacts", style = MaterialTheme.typography.labelSmall)
                }
                if (run.isActive) {
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel", style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    OutlinedButton(
                        onClick = onRerun,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-run", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (isExpanded) {
                HorizontalDivider(color = forgeColors.subtleBorder)
                if (jobs.isNotEmpty()) {
                    Text("Jobs:", style = MaterialTheme.typography.labelMedium)
                    jobs.forEach { job ->
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text(
                                text = "• ${job.name} (${job.conclusion ?: job.status})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            job.steps.forEach { step ->
                                Text(
                                    text = "   ${step.number}. ${step.name} [${step.conclusion ?: step.status}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (artifacts.isNotEmpty()) {
                    Text("Artifacts (APK / Reports):", style = MaterialTheme.typography.labelMedium)
                    artifacts.forEach { art ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${art.name} (${art.sizeInBytes / 1024} KB)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { uriHandler.openUri(run.htmlUrl) }) {
                                Text("Open Run")
                            }
                        }
                    }
                }
            }
        }
    }
}
