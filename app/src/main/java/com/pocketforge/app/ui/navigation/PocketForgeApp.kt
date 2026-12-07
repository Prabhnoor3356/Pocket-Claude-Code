package com.pocketforge.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketforge.app.ui.components.ShortcutsCheatSheetDialog
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.diff.DiffViewerScreen
import com.pocketforge.app.ui.diff.DiffViewerViewModel
import com.pocketforge.app.ui.github.GitHubBridgeScreen
import com.pocketforge.app.ui.github.GitHubBridgeViewModel
import com.pocketforge.app.ui.skills.SkillsScreen
import com.pocketforge.app.ui.skills.SkillsViewModel
import com.pocketforge.app.ui.theme.LocalForgeColors
import com.pocketforge.app.ui.theme.PocketForgeTheme
import com.pocketforge.app.ui.vault.VaultScreen
import com.pocketforge.app.ui.vault.VaultViewModel
import com.pocketforge.app.ui.workspace.WorkspaceScreen
import com.pocketforge.app.ui.workspace.WorkspaceViewModel

enum class ForgeTab(
    val label: String,
    val icon: ImageVector
) {
    WORKSPACE("Workspace", Icons.Rounded.AutoAwesome),
    DIFFS("Diffs", Icons.Rounded.Difference),
    SKILLS("Skills", Icons.Rounded.Bookmarks),
    GITHUB("GitHub", Icons.Rounded.Hub),
    VAULT("Vault", Icons.Rounded.Lock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketForgeApp(
    viewModelFactory: ViewModelProvider.Factory
) {
    val workspaceViewModel: WorkspaceViewModel = viewModel(factory = viewModelFactory)
    val diffViewModel: DiffViewerViewModel = viewModel(factory = viewModelFactory)
    val skillsViewModel: SkillsViewModel = viewModel(factory = viewModelFactory)
    val gitHubViewModel: GitHubBridgeViewModel = viewModel(factory = viewModelFactory)
    val vaultViewModel: VaultViewModel = viewModel(factory = viewModelFactory)

    val workspaceState by workspaceViewModel.uiState.collectAsStateWithLifecycle()
    val diffState by diffViewModel.uiState.collectAsStateWithLifecycle()
    val skillsState by skillsViewModel.uiState.collectAsStateWithLifecycle()
    val gitHubState by gitHubViewModel.uiState.collectAsStateWithLifecycle()
    val vaultState by vaultViewModel.uiState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ForgeTab.WORKSPACE) }
    var showShortcutsDialog by remember { mutableStateOf(false) }

    val diffSearchFocus = remember { FocusRequester() }
    val skillsSearchFocus = remember { FocusRequester() }
    val githubSearchFocus = remember { FocusRequester() }

    PocketForgeTheme(themePreference = vaultState.themePreference) {
        val forgeColors = LocalForgeColors.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val cmd = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                    when {
                        cmd && keyEvent.key == Key.One -> {
                            currentTab = ForgeTab.WORKSPACE; true
                        }
                        cmd && keyEvent.key == Key.Two -> {
                            currentTab = ForgeTab.DIFFS; true
                        }
                        cmd && keyEvent.key == Key.Three -> {
                            currentTab = ForgeTab.SKILLS; true
                        }
                        cmd && keyEvent.key == Key.Four -> {
                            currentTab = ForgeTab.GITHUB; true
                        }
                        cmd && keyEvent.key == Key.Five -> {
                            currentTab = ForgeTab.VAULT; true
                        }
                        cmd && (keyEvent.key == Key.F || keyEvent.key == Key.K) -> {
                            when (currentTab) {
                                ForgeTab.DIFFS -> runCatching { diffSearchFocus.requestFocus() }
                                ForgeTab.SKILLS -> runCatching { skillsSearchFocus.requestFocus() }
                                ForgeTab.GITHUB -> runCatching { githubSearchFocus.requestFocus() }
                                else -> {
                                    currentTab = ForgeTab.DIFFS
                                }
                            }
                            true
                        }
                        cmd && keyEvent.key == Key.D -> {
                            currentTab = ForgeTab.DIFFS
                            diffViewModel.toggleUnifiedVsSideBySide()
                            true
                        }
                        cmd && keyEvent.key == Key.Tab -> {
                            if (currentTab == ForgeTab.DIFFS) {
                                diffViewModel.cycleSelectedItem(if (keyEvent.isShiftPressed) -1 else 1)
                            } else {
                                val tabs = ForgeTab.entries
                                val delta = if (keyEvent.isShiftPressed) -1 else 1
                                currentTab = tabs[((currentTab.ordinal + delta) % tabs.size + tabs.size) % tabs.size]
                            }
                            true
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft -> {
                            if (currentTab == ForgeTab.DIFFS) {
                                diffViewModel.jumpHunk(-1)
                            } else {
                                val tabs = ForgeTab.entries
                                currentTab = tabs[(currentTab.ordinal - 1 + tabs.size) % tabs.size]
                            }
                            true
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight -> {
                            if (currentTab == ForgeTab.DIFFS) {
                                diffViewModel.jumpHunk(1)
                            } else {
                                val tabs = ForgeTab.entries
                                currentTab = tabs[(currentTab.ordinal + 1) % tabs.size]
                            }
                            true
                        }
                        cmd && keyEvent.key == Key.Slash -> {
                            showShortcutsDialog = true; true
                        }
                        else -> false
                    }
                }
        ) {
            val useNavigationRail = maxWidth >= 720.dp

            Scaffold(
                topBar = {
                    Column {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "PocketForge",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(
                                        text = currentTab.label,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            },
                            actions = {
                                if (workspaceState.stagedChangesCount > 0) {
                                    StatusPill(
                                        text = "${workspaceState.stagedChangesCount} staged",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                                IconButton(onClick = { showShortcutsDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Keyboard,
                                        contentDescription = "Keyboard Shortcuts"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                        HorizontalDivider(color = forgeColors.subtleBorder)
                    }
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        Column {
                            HorizontalDivider(color = forgeColors.subtleBorder)
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                ForgeTab.entries.forEach { tab ->
                                    val badgeCount = when (tab) {
                                        ForgeTab.DIFFS -> diffState.allDiffs.size
                                        ForgeTab.GITHUB -> gitHubState.stagedChanges.size
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            TabIconWithBadge(icon = tab.icon, label = tab.label, badgeCount = badgeCount)
                                        },
                                        label = { Text(tab.label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Spacer(Modifier.size(8.dp))
                            ForgeTab.entries.forEach { tab ->
                                val badgeCount = when (tab) {
                                    ForgeTab.DIFFS -> diffState.allDiffs.size
                                    ForgeTab.GITHUB -> gitHubState.stagedChanges.size
                                    else -> 0
                                }
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        TabIconWithBadge(icon = tab.icon, label = tab.label, badgeCount = badgeCount)
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                        VerticalDivider(color = forgeColors.subtleBorder)
                    }

                    when (currentTab) {
                        ForgeTab.WORKSPACE -> WorkspaceScreen(
                            uiState = workspaceState,
                            viewModel = workspaceViewModel,
                            onNavigateToDiffs = { currentTab = ForgeTab.DIFFS },
                            onNavigateToVault = { currentTab = ForgeTab.VAULT },
                            onNavigateToGitHub = { currentTab = ForgeTab.GITHUB },
                            modifier = Modifier.weight(1f)
                        )

                        ForgeTab.DIFFS -> DiffViewerScreen(
                            uiState = diffState,
                            viewModel = diffViewModel,
                            searchFocusRequester = diffSearchFocus,
                            modifier = Modifier.weight(1f)
                        )

                        ForgeTab.SKILLS -> SkillsScreen(
                            uiState = skillsState,
                            viewModel = skillsViewModel,
                            searchFocusRequester = skillsSearchFocus,
                            modifier = Modifier.weight(1f)
                        )

                        ForgeTab.GITHUB -> GitHubBridgeScreen(
                            uiState = gitHubState,
                            viewModel = gitHubViewModel,
                            searchFocusRequester = githubSearchFocus,
                            onNavigateToDiffs = { currentTab = ForgeTab.DIFFS },
                            modifier = Modifier.weight(1f)
                        )

                        ForgeTab.VAULT -> VaultScreen(
                            uiState = vaultState,
                            viewModel = vaultViewModel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (showShortcutsDialog) {
            ShortcutsCheatSheetDialog(onDismiss = { showShortcutsDialog = false })
        }
    }
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(badgeCount.coerceAtMost(99).toString()) }
            }
        ) {
            Icon(icon, contentDescription = label)
        }
    } else {
        Icon(icon, contentDescription = label)
    }
}
