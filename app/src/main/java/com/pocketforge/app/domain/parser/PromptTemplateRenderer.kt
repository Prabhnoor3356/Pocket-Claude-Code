package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TemplateContextVariables

object PromptTemplateRenderer {

    fun renderTemplate(
        template: String,
        variables: TemplateContextVariables
    ): String {
        val replacements = mapOf(
            "{{repo}}" to (variables.repoFullName ?: "(no repo linked)"),
            "{{branch}}" to (variables.branch ?: "main"),
            "{{file_path}}" to (variables.filePath ?: "(no file selected)"),
            "{{file_preview}}" to (variables.filePreview ?: ""),
            "{{selection}}" to (variables.selection ?: "")
        )
        var rendered = template
        replacements.forEach { (token, value) ->
            rendered = rendered.replace(token, value)
        }
        return rendered.trim()
    }

    fun buildSystemPrompt(
        injectedSkills: List<PromptSkill>,
        variables: TemplateContextVariables
    ): String {
        val systemAndRules = injectedSkills.filter {
            it.category == SkillCategory.SYSTEM_PROMPT || it.category == SkillCategory.CODING_RULE
        }
        val templates = injectedSkills.filter { it.category == SkillCategory.CONTEXT_TEMPLATE }

        return buildString {
            if (systemAndRules.isEmpty()) {
                appendLine("You are PocketForge AI, a concise senior mobile & software engineer.")
                appendLine("When proposing file modifications, output valid unified diffs (```diff) or fenced code blocks with file paths (```lang:path/to/file).")
            } else {
                systemAndRules.forEach { skill ->
                    appendLine("## ${skill.title}")
                    appendLine(renderTemplate(skill.content, variables))
                    appendLine()
                }
            }

            if (templates.isNotEmpty()) {
                appendLine("## Active Workspace Context")
                templates.forEach { skill ->
                    appendLine(renderTemplate(skill.content, variables))
                    appendLine()
                }
            } else if (!variables.repoFullName.isNullOrBlank() || !variables.filePath.isNullOrBlank()) {
                appendLine("## Active Workspace Context")
                variables.repoFullName?.let { appendLine("Repository: $it (branch: ${variables.branch ?: "main"})") }
                variables.filePath?.let { appendLine("Focused File: $it") }
            }
        }.trim()
    }
}
