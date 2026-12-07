package com.pocketforge.app.ui.skills

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketforge.app.R
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.ui.components.DismissibleBanner
import com.pocketforge.app.ui.components.EmptyStateCard
import com.pocketforge.app.ui.components.StatusPill
import com.pocketforge.app.ui.components.copyTextToClipboard
import com.pocketforge.app.ui.theme.LocalForgeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillsScreen(
    viewModel: SkillsViewModel,
    searchFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showImportExportMenu by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<PromptSkill?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }
    var previewSkill by remember { mutableStateOf<PromptSkill?>(null) }
    var showPasteImportDialog by remember { mutableStateOf<Boolean?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildExportJson().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildExportMarkdown().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) viewModel.importJson(content)
        }
    }

    val importMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) viewModel.importMarkdown(content)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingSkill = null
                    showCreateEditor = true
                }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Prompt / Skill")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Prompts, Rules & Skills",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${uiState.allSkills.size} saved • Toggle to inject into active chat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    OutlinedButton(
                        onClick = { showImportExportMenu = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import / Export", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(
                        expanded = showImportExportMenu,
                        onDismissRequest = { showImportExportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Export JSON File") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_upload), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                exportJsonLauncher.launch("pocketclaude-skills.json")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Markdown File") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_upload), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                exportMdLauncher.launch("pocketclaude-skills.md")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy JSON to Clipboard") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                copyTextToClipboard(context, "Pocket Claude Skills JSON", viewModel.buildExportJson())
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy Markdown to Clipboard") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                copyTextToClipboard(context, "Pocket Claude Skills Markdown", viewModel.buildExportMarkdown())
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Import JSON File") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import Markdown File") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showImportExportMenu = false
                                importMdLauncher.launch(arrayOf("text/markdown", "text/plain"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Paste JSON to Import") },
                            onClick = {
                                showImportExportMenu = false
                                showPasteImportDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Paste Markdown to Import") },
                            onClick = {
                                showImportExportMenu = false
                                showPasteImportDialog = false
                            }
                        )
                    }
                }
            }

            uiState.statusBanner?.let { msg ->
                DismissibleBanner(message = msg, onDismiss = viewModel::dismissBanner)
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Search prompts, rules, or tags...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = uiState.selectedCategory == null,
                    onClick = { viewModel.setCategoryFilter(null) },
                    label = { Text("All") }
                )
                SkillCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = uiState.selectedCategory == cat,
                        onClick = {
                            viewModel.setCategoryFilter(if (uiState.selectedCategory == cat) null else cat)
                        },
                        label = { Text(cat.label) }
                    )
                }
            }

            if (uiState.availableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.availableTags.forEach { tag ->
                        FilterChip(
                            selected = uiState.selectedTag == tag,
                            onClick = { viewModel.setTagFilter(tag) },
                            label = { Text("#$tag") }
                        )
                    }
                }
            }

            if (uiState.filteredSkills.isEmpty()) {
                EmptyStateCard(
                    iconRes = R.drawable.ic_bookmarks,
                    title = "No Matching Skills",
                    subtitle = "Create reusable system prompts, coding rules, or {{repo}}/{{file_path}} context templates using the + button."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 76.dp)
                ) {
                    items(uiState.filteredSkills, key = { it.id }) { skill ->
                        val isInjected = skill.id in uiState.activeSessionSkillIds || skill.isAutoInjected
                        SkillCard(
                            skill = skill,
                            isInjectedInSession = isInjected,
                            onToggleSessionInjection = { viewModel.toggleSessionInjection(skill.id) },
                            onPreview = { previewSkill = skill },
                            onEdit = {
                                editingSkill = skill
                                showCreateEditor = true
                            },
                            onDelete = { viewModel.deleteSkill(skill) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateEditor) {
        SkillEditorDialog(
            initialSkill = editingSkill,
            onDismiss = { showCreateEditor = false },
            onSave = { title, cat, tags, content, autoInject ->
                viewModel.saveSkill(
                    existingId = editingSkill?.id,
                    title = title,
                    category = cat,
                    tagsCsv = tags,
                    content = content,
                    isAutoInjected = autoInject
                )
                showCreateEditor = false
            }
        )
    }

    previewSkill?.let { skill ->
        val rendered = remember(skill, uiState.contextVariables) {
            viewModel.renderSkillPreview(skill)
        }
        AlertDialog(
            onDismissRequest = { previewSkill = null },
            title = { Text("Rendered Preview: ${skill.title}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = rendered,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewSkill = null }) { Text("Close") }
            }
        )
    }

    showPasteImportDialog?.let { isJson ->
        var rawInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteImportDialog = null },
            title = { Text(if (isJson) "Import Skills from JSON" else "Import Skills from Markdown") },
            text = {
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    minLines = 6,
                    maxLines = 12,
                    placeholder = { Text(if (isJson) "{\"skills\": [...]}" else "## My Skill\n...") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isJson) viewModel.importJson(rawInput) else viewModel.importMarkdown(rawInput)
                        showPasteImportDialog = null
                    }
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteImportDialog = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillCard(
    skill: PromptSkill,
    isInjectedInSession: Boolean,
    onToggleSessionInjection: () -> Unit,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val forgeColors = LocalForgeColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = skill.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = skill.category.label,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (skill.isAutoInjected) {
                            StatusPill(
                                text = "Auto-Inject",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                Switch(
                    checked = isInjectedInSession,
                    onCheckedChange = { onToggleSessionInjection() }
                )
            }

            Text(
                text = skill.content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            if (skill.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    skill.tags.forEach { tag ->
                        StatusPill(
                            text = "#$tag",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onPreview) {
                    Icon(
                        painter = painterResource(R.drawable.ic_visibility),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }
                TextButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SkillEditorDialog(
    initialSkill: PromptSkill?,
    onDismiss: () -> Unit,
    onSave: (title: String, category: SkillCategory, tagsCsv: String, content: String, autoInject: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initialSkill?.title.orEmpty()) }
    var category by remember { mutableStateOf(initialSkill?.category ?: SkillCategory.CODING_RULE) }
    var tagsCsv by remember { mutableStateOf(initialSkill?.tags?.joinToString(", ").orEmpty()) }
    var content by remember { mutableStateOf(initialSkill?.content.orEmpty()) }
    var autoInject by remember { mutableStateOf(initialSkill?.isAutoInjected ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSkill == null) "Create Prompt / Skill" else "Edit Skill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkillCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = tagsCsv,
                    onValueChange = { tagsCsv = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Tap variable to insert:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("{{repo}}", "{{branch}}", "{{file_path}}", "{{file_preview}}").forEach { variable ->
                        AssistChip(
                            onClick = { content = "$content $variable".trimStart() },
                            label = { Text(variable, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Prompt / Rule / Template Content") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = autoInject,
                        onCheckedChange = { autoInject = it }
                    )
                    Text("Auto-inject into every session", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, category, tagsCsv, content, autoInject) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
