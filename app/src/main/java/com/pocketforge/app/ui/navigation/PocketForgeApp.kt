package com.pocketforge.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketforge.app.R
import com.pocketforge.app.data.local.ThemePreference
import com.pocketforge.app.di.AppContainer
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
    @DrawableRes val iconRes: Int? = null,
    val iconVector: ImageVector? = null
) {
    WORKSPACE("Chat", iconRes = R.drawable.ic_sparkles),
    DIFFS("Diffs", iconRes = R.drawable.ic_diff),
    SKILLS("Skills", iconRes = R.drawable.ic_bookmarks),
    GITHUB("GitHub", iconRes = R.drawable.ic_branch),
    VAULT("Vault", iconVector = Icons.Rounded.Lock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketForgeApp(
    appContainer: AppContainer
) {
    val themePreference by appContainer.preferencesDataStore.themePreference
        .collectAsStateWithLifecycle(initialValue = ThemePreference.DARK)
    val stagedChanges by appContainer.workspaceStagingRepository.stagedChanges
        .collectAsStateWithLifecycle()
    val inspectorDiffs by appContainer.workspaceStagingRepository.inspectorDiffs
        .collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ForgeTab.WORKSPACE) }
    var showShortcutsDialog by remember { mutableStateOf(false) }

    val diffSearchFocus = remember { FocusRequester() }
    val skillsSearchFocus = remember { FocusRequester() }
    val githubSearchFocus = remember { FocusRequester() }

    // Lazily scoped ViewModels; UI state is collected ONLY inside the active screen
    val viewModelFactory = appContainer.viewModelFactory

    PocketForgeTheme(themePreference = themePreference) {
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
                                else -> currentTab = ForgeTab.DIFFS
                            }
                            true
                        }
                        cmd && keyEvent.key == Key.D -> {
                            currentTab = ForgeTab.DIFFS
                            true
                        }
                        cmd && keyEvent.key == Key.Tab -> {
                            val tabs = ForgeTab.entries
                            val delta = if (keyEvent.isShiftPressed) -1 else 1
                            currentTab = tabs[((currentTab.ordinal + delta) % tabs.size + tabs.size) % tabs.size]
                            true
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft -> {
                            val tabs = ForgeTab.entries
                            currentTab = tabs[(currentTab.ordinal - 1 + tabs.size) % tabs.size]
                            true
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight -> {
                            val tabs = ForgeTab.entries
                            currentTab = tabs[(currentTab.ordinal + 1) % tabs.size]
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
                                    Image(
                                        painter = painterResource(R.drawable.ic_brand_mark),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Pocket Claude",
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
                                if (stagedChanges.isNotEmpty()) {
                                    StatusPill(
                                        text = "${stagedChanges.size} staged",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                                IconButton(onClick = { showShortcutsDialog = true }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_keyboard),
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
                                        ForgeTab.DIFFS -> inspectorDiffs.size
                                        ForgeTab.GITHUB -> stagedChanges.size
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { TabIconWithBadge(tab = tab, badgeCount = badgeCount) },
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
                                    ForgeTab.DIFFS -> inspectorDiffs.size
                                    ForgeTab.GITHUB -> stagedChanges.size
                                    else -> 0
                                }
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { TabIconWithBadge(tab = tab, badgeCount = badgeCount) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                        VerticalDivider(color = forgeColors.subtleBorder)
                    }

                    when (currentTab) {
                        ForgeTab.WORKSPACE -> {
                            val vm: WorkspaceViewModel = viewModel(factory = viewModelFactory)
                            WorkspaceScreen(
                                viewModel = vm,
                                onNavigateToDiffs = { currentTab = ForgeTab.DIFFS },
                                onNavigateToVault = { currentTab = ForgeTab.VAULT },
                                onNavigateToGitHub = { currentTab = ForgeTab.GITHUB },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ForgeTab.DIFFS -> {
                            val vm: DiffViewerViewModel = viewModel(factory = viewModelFactory)
                            DiffViewerScreen(
                                viewModel = vm,
                                searchFocusRequester = diffSearchFocus,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ForgeTab.SKILLS -> {
                            val vm: SkillsViewModel = viewModel(factory = viewModelFactory)
                            SkillsScreen(
                                viewModel = vm,
                                searchFocusRequester = skillsSearchFocus,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ForgeTab.GITHUB -> {
                            val vm: GitHubBridgeViewModel = viewModel(factory = viewModelFactory)
                            GitHubBridgeScreen(
                                viewModel = vm,
                                searchFocusRequester = githubSearchFocus,
                                onNavigateToDiffs = { currentTab = ForgeTab.DIFFS },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ForgeTab.VAULT -> {
                            val vm: VaultViewModel = viewModel(factory = viewModelFactory)
                            VaultScreen(
                                viewModel = vm,
                                modifier = Modifier.weight(1f)
                            )
                        }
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
    tab: ForgeTab,
    badgeCount: Int
) {
    val iconContent: @Composable () -> Unit = {
        when {
            tab.iconRes != null -> Icon(
                painter = painterResource(tab.iconRes),
                contentDescription = tab.label,
                modifier = Modifier.size(22.dp)
            )
            tab.iconVector != null -> Icon(
                imageVector = tab.iconVector,
                contentDescription = tab.label
            )
        }
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(badgeCount.coerceAtMost(99).toString()) }
            }
        ) {
            iconContent()
        }
    } else {
        iconContent()
    }
}
