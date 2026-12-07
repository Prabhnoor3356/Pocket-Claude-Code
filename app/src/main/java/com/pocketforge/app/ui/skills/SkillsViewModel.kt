package com.pocketforge.app.ui.skills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketforge.app.data.repository.AiChatRepository
import com.pocketforge.app.data.repository.PromptSkillRepository
import com.pocketforge.app.data.repository.WorkspaceStagingRepository
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TemplateContextVariables
import com.pocketforge.app.domain.parser.PromptTemplateRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class SkillsUiState(
    val allSkills: List<PromptSkill> = emptyList(),
    val filteredSkills: List<PromptSkill> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val activeSessionId: String? = null,
    val activeSessionSkillIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val selectedCategory: SkillCategory? = null,
    val selectedTag: String? = null,
    val contextVariables: TemplateContextVariables = TemplateContextVariables(),
    val statusBanner: String? = null
)

class SkillsViewModel(
    private val promptSkillRepository: PromptSkillRepository,
    private val aiChatRepository: AiChatRepository,
    private val stagingRepository: WorkspaceStagingRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<SkillCategory?>(null)
    private val selectedTag = MutableStateFlow<String?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)

    private val sessionMetaFlow = combine(
        aiChatRepository.sessions,
        aiChatRepository.activeSessionId,
        stagingRepository.activeRepo,
        stagingRepository.activeBranch,
        stagingRepository.activeFile
    ) { sessions, activeId, repo, branch, file ->
        val activeSession = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()
        val vars = TemplateContextVariables(
            repoFullName = repo?.fullName,
            branch = branch,
            filePath = file?.path,
            filePreview = file?.content?.take(300)
        )
        Triple(activeSession?.id, activeSession?.activeSkillIds?.toSet().orEmpty(), vars)
    }

    val uiState: StateFlow<SkillsUiState> = combine(
        promptSkillRepository.skills,
        sessionMetaFlow,
        searchQuery,
        selectedCategory,
        combine(selectedTag, statusBanner) { tag, banner -> tag to banner }
    ) { skills, sessionMeta, query, cat, tagAndBanner ->
        val tag = tagAndBanner.first
        val banner = tagAndBanner.second
        val q = query.trim().lowercase()

        val tags = skills.flatMap { it.tags }.distinct().sorted()
        val filtered = skills.filter { skill ->
            val matchCat = cat == null || skill.category == cat
            val matchTag = tag == null || skill.tags.any { it.equals(tag, ignoreCase = true) }
            val matchQuery = q.isEmpty() ||
                skill.title.lowercase().contains(q) ||
                skill.content.lowercase().contains(q) ||
                skill.tags.any { it.lowercase().contains(q) }
            matchCat && matchTag && matchQuery
        }

        SkillsUiState(
            allSkills = skills,
            filteredSkills = filtered,
            availableTags = tags,
            activeSessionId = sessionMeta.first,
            activeSessionSkillIds = sessionMeta.second,
            searchQuery = query,
            selectedCategory = cat,
            selectedTag = tag,
            contextVariables = sessionMeta.third,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SkillsUiState()
    )

    fun setSearchQuery(q: String) {
        searchQuery.value = q
    }

    fun setCategoryFilter(category: SkillCategory?) {
        selectedCategory.value = category
    }

    fun setTagFilter(tag: String?) {
        selectedTag.value = if (selectedTag.value == tag) null else tag
    }

    fun dismissBanner() {
        statusBanner.value = null
    }

    fun saveSkill(
        existingId: String?,
        title: String,
        category: SkillCategory,
        tagsCsv: String,
        content: String,
        isAutoInjected: Boolean
    ) {
        if (title.isBlank() || content.isBlank()) {
            statusBanner.value = "Title and content are required."
            return
        }
        val parsedTags = tagsCsv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()

        viewModelScope.launch {
            val skill = PromptSkill(
                id = existingId ?: UUID.randomUUID().toString(),
                title = title.trim(),
                category = category,
                tags = parsedTags,
                content = content.trim(),
                isAutoInjected = isAutoInjected,
                updatedAt = System.currentTimeMillis()
            )
            promptSkillRepository.upsertSkill(skill)
            statusBanner.value = "Saved skill '${skill.title}'."
        }
    }

    fun deleteSkill(skill: PromptSkill) {
        viewModelScope.launch {
            promptSkillRepository.deleteSkill(skill.id)
            statusBanner.value = "Deleted '${skill.title}'."
        }
    }

    fun toggleSessionInjection(skillId: String) {
        val sessionId = uiState.value.activeSessionId ?: return
        viewModelScope.launch {
            aiChatRepository.toggleSkillForSession(sessionId, skillId)
        }
    }

    fun renderSkillPreview(skill: PromptSkill): String =
        PromptTemplateRenderer.renderTemplate(skill.content, uiState.value.contextVariables)

    fun buildExportJson(): String = promptSkillRepository.exportAsJson(uiState.value.allSkills)

    fun buildExportMarkdown(): String = promptSkillRepository.exportAsMarkdown(uiState.value.allSkills)

    fun importJson(rawJson: String) {
        viewModelScope.launch {
            val result = promptSkillRepository.importFromJson(rawJson)
            statusBanner.value = buildString {
                append("Imported ${result.importedSkills.size} skill(s) from JSON.")
                if (result.warnings.isNotEmpty()) {
                    append(" (${result.warnings.first()})")
                }
            }
        }
    }

    fun importMarkdown(rawMarkdown: String) {
        viewModelScope.launch {
            val result = promptSkillRepository.importFromMarkdown(rawMarkdown)
            statusBanner.value = buildString {
                append("Imported ${result.importedSkills.size} skill(s) from Markdown.")
                if (result.warnings.isNotEmpty()) {
                    append(" (${result.warnings.first()})")
                }
            }
        }
    }
}
