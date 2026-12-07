package com.pocketforge.app.domain.model

import kotlinx.serialization.Serializable

enum class SkillCategory(val label: String) {
    SYSTEM_PROMPT("System Prompt"),
    CODING_RULE("Coding Rule"),
    CONTEXT_TEMPLATE("Context Template");

    companion object {
        fun fromName(value: String?): SkillCategory =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: CODING_RULE
    }
}

data class PromptSkill(
    val id: String,
    val title: String,
    val category: SkillCategory,
    val tags: List<String>,
    val content: String,
    val isAutoInjected: Boolean = false,
    val updatedAt: Long
)

@Serializable
data class ExportedSkillDto(
    val id: String,
    val title: String,
    val category: String,
    val tags: List<String> = emptyList(),
    val content: String,
    val isAutoInjected: Boolean = false,
    val updatedAt: Long = 0L
)

@Serializable
data class SkillExportBundle(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val skills: List<ExportedSkillDto>
)

data class TemplateContextVariables(
    val repoFullName: String? = null,
    val branch: String? = null,
    val filePath: String? = null,
    val filePreview: String? = null,
    val selection: String? = null
)

data class SkillImportResult(
    val importedSkills: List<PromptSkill>,
    val warnings: List<String>
)
