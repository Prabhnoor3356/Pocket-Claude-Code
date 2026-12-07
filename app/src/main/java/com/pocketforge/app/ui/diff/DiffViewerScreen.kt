package com.pocketforge.app.ui.diff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketforge.app.domain.model.DiffViewMode
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.EmptyStateCard
import com.pocketforge.app.ui.components.SideBySideDiffCanvas
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.components.SyntaxHighlightedCodeCanvas
import com.pocketforge.app.ui.components.UnifiedDiffCanvas
import com.pocketforge.app.ui.components.copyTextToClipboard
import com.pocketforge.app.ui.theme.LocalForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerScreen(
    uiState: DiffViewerUiState,
    viewModel: DiffViewerViewModel,
    searchFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val forgeColors = LocalForgeColors.current
    var showPasteDialog by remember { mutableStateOf(false) }
    var stageCodeBlockDialog by remember { mutableStateOf<ParsedCodeBlock?>(null) }

    val diffListState = rememberLazyListState()

    val selectedDiff = uiState.filteredDiffs.getOrNull(uiState.selectedDiffIndex)
    val selectedCode = uiState.filteredCodeBlocks.getOrNull(uiState.selectedCodeIndex)

    // Scroll to focused hunk when user navigates hunks with buttons or shortcuts
    LaunchedEffect(selectedDiff?.id, uiState.focusedHunkIndex) {
        if (selectedDiff != null && selectedDiff.hunks.isNotEmpty()) {
            var lineOffset = 0
            for (i in 0 until uiState.focusedHunkIndex.coerceAtMost(selectedDiff.hunks.lastIndex)) {
                lineOffset += selectedDiff.hunks[i].lines.size
            }
            diffListState.animateScrollToItem(lineOffset.coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.sourceLabel,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${uiState.allDiffs.size} diff file(s) • ${uiState.allCodeBlocks.size} code block(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (uiState.stagedCount > 0) {
                    FilledTonalButton(
                        onClick = viewModel::loadStagedChanges,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Staged (${uiState.stagedCount})", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = { showPasteDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Parse Snippet", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        uiState.feedbackMessage?.let { msg ->
            DismissibleBanner(message = msg, onDismiss = viewModel::dismissFeedback)
        }

        // Filter & Search bar (Ctrl+F / Ctrl+K focusable)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFocusRequester),
                singleLine = true,
                placeholder = { Text("Filter files or search diff (Ctrl+F)...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                }
            )
            FilterChip(
                selected = uiState.softWrap,
                onClick = viewModel::toggleSoftWrap,
                leadingIcon = { Icon(Icons.Rounded.WrapText, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Wrap") }
            )
        }

        // View Mode + Status Filter + Hunk navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SingleChoiceSegmentedButtonRow {
                DiffViewMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = uiState.viewMode == mode,
                        onClick = { viewModel.setViewMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = DiffViewMode.entries.size)
                    ) {
                        Text(mode.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (uiState.viewMode != DiffViewMode.CODE_BLOCKS) {
                FilterChip(
                    selected = uiState.statusFilter == null,
                    onClick = { viewModel.setStatusFilter(null) },
                    label = { Text("All") }
                )
                FileChangeStatus.entries.forEach { st ->
                    FilterChip(
                        selected = uiState.statusFilter == st,
                        onClick = {
                            viewModel.setStatusFilter(if (uiState.statusFilter == st) null else st)
                        },
                        label = { Text(st.label) }
                    )
                }
            }
        }

        // Main Viewer Body (Adaptive Split Pane on tablets/DeX vs Stacked on phones)
        if (uiState.viewMode == DiffViewMode.CODE_BLOCKS) {
            if (uiState.filteredCodeBlocks.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.Difference,
                    title = "No Code Blocks Loaded",
                    subtitle = "Send a coding prompt in Workspace, open a file in GitHub Bridge, or tap 'Parse Snippet' above."
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.filteredCodeBlocks.forEachIndexed { idx, block ->
                        FilterChip(
                            selected = idx == uiState.selectedCodeIndex,
                            onClick = { viewModel.selectCodeBlock(idx) },
                            label = {
                                Text(block.filePathHint ?: "${block.language} #${idx + 1}")
                            }
                        )
                    }
                }

                selectedCode?.let { block ->
                    SyntaxHighlightedCodeCanvas(
                        codeBlock = block,
                        softWrap = uiState.softWrap,
                        onCopy = {
                            copyTextToClipboard(context, "Code Block", block.code)
                        },
                        onApply = {
                            val hint = block.filePathHint
                            if (!hint.isNullOrBlank()) {
                                viewModel.applyCodeBlock(block, hint)
                            } else {
                                stageCodeBlockDialog = block
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            if (uiState.filteredDiffs.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.Difference,
                    title = "No Unified Diffs Loaded",
                    subtitle = "AI unified diffs, GitHub PR diffs, and Staged Changes appear here. Switch to 'Code' above for plain code blocks or paste a diff."
                )
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isWide = maxWidth >= 780.dp

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Left file tree pane
                            Surface(
                                modifier = Modifier
                                    .width(240.dp)
                                    .fillMaxHeight(),
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, forgeColors.subtleBorder)
                            ) {
                                LazyColumn(
                                    contentPadding = PaddingValues(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    itemsIndexed(uiState.filteredDiffs) { idx, diff ->
                                        val selected = idx == uiState.selectedDiffIndex
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.selectDiffFile(idx) },
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    text = diff.displayPath,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${diff.status.label} • +${diff.additions} / -${diff.deletions}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Right diff canvas
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedDiff?.let { diff ->
                                    DiffFileActionHeader(
                                        diff = diff,
                                        focusedHunk = uiState.focusedHunkIndex,
                                        onPrevHunk = { viewModel.jumpHunk(-1) },
                                        onNextHunk = { viewModel.jumpHunk(1) },
                                        onCopyPatch = { copyTextToClipboard(context, diff.displayPath, diff.rawPatch) },
                                        onApplyDiff = { viewModel.applyDiff(diff) }
                                    )
                                    if (uiState.viewMode == DiffViewMode.SIDE_BY_SIDE) {
                                        SideBySideDiffCanvas(
                                            diffFile = diff,
                                            softWrap = uiState.softWrap,
                                            listState = diffListState,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        UnifiedDiffCanvas(
                                            diffFile = diff,
                                            softWrap = uiState.softWrap,
                                            focusedHunkIndex = uiState.focusedHunkIndex,
                                            listState = diffListState,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Mobile portrait / compact layout
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.filteredDiffs.forEachIndexed { idx, diff ->
                                    FilterChip(
                                        selected = idx == uiState.selectedDiffIndex,
                                        onClick = { viewModel.selectDiffFile(idx) },
                                        label = {
                                            Text("${diff.displayPath.substringAfterLast('/')} (+${diff.additions}/-${diff.deletions})")
                                        }
                                    )
                                }
                            }

                            selectedDiff?.let { diff ->
                                DiffFileActionHeader(
                                    diff = diff,
                                    focusedHunk = uiState.focusedHunkIndex,
                                    onPrevHunk = { viewModel.jumpHunk(-1) },
                                    onNextHunk = { viewModel.jumpHunk(1) },
                                    onCopyPatch = { copyTextToClipboard(context, diff.displayPath, diff.rawPatch) },
                                    onApplyDiff = { viewModel.applyDiff(diff) }
                                )

                                if (uiState.viewMode == DiffViewMode.SIDE_BY_SIDE) {
                                    SideBySideDiffCanvas(
                                        diffFile = diff,
                                        softWrap = uiState.softWrap,
                                        listState = diffListState,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    UnifiedDiffCanvas(
                                        diffFile = diff,
                                        softWrap = uiState.softWrap,
                                        focusedHunkIndex = uiState.focusedHunkIndex,
                                        listState = diffListState,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        var pasted by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Parse Diff or Code Snippet") },
            text = {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                    maxLines = 12,
                    placeholder = { Text("Paste markdown response, ```diff block, or raw unified diff...") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.inspectRawSnippet(pasted)
                        showPasteDialog = false
                    }
                ) {
                    Text("Inspect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }

    stageCodeBlockDialog?.let { block ->
        var targetPath by remember(block.id) { mutableStateOf("app/NewFile.${block.language.ifBlank { "txt" }}") }
        AlertDialog(
            onDismissRequest = { stageCodeBlockDialog = null },
            title = { Text("Stage Code Block") },
            text = {
                OutlinedTextField(
                    value = targetPath,
                    onValueChange = { targetPath = it },
                    label = { Text("Target repository file path") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applyCodeBlock(block, targetPath)
                        stageCodeBlockDialog = null
                    }
                ) {
                    Text("Stage")
                }
            },
            dismissButton = {
                TextButton(onClick = { stageCodeBlockDialog = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DiffFileActionHeader(
    diff: com.pocketforge.app.domain.model.ParsedDiffFile,
    focusedHunk: Int,
    onPrevHunk: () -> Unit,
    onNextHunk: () -> Unit,
    onCopyPatch: () -> Unit,
    onApplyDiff: () -> Unit
) {
    val forgeColors = LocalForgeColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, forgeColors.subtleBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                StatusPill(
                    text = diff.status.label,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = diff.displayPath,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (diff.hunks.size > 1) {
                    IconButton(onClick = onPrevHunk, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous hunk", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "${focusedHunk + 1}/${diff.hunks.size}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    IconButton(onClick = onNextHunk, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next hunk", modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onCopyPatch, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy patch", modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalButton(
                    onClick = onApplyDiff,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Apply", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
