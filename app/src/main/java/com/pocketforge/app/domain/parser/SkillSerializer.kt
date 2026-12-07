package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.ExportedSkillDto
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.SkillExportBundle
import com.pocketforge.app.domain.model.SkillImportResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

object SkillSerializer {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun exportToJson(skills: List<PromptSkill>, nowMs: Long = System.currentTimeMillis()): String {
        val bundle = SkillExportBundle(
            schemaVersion = 1,
            exportedAtEpochMs = nowMs,
            skills = skills.map { skill ->
                ExportedSkillDto(
                    id = skill.id,
                    title = skill.title,
                    category = skill.category.name,
                    tags = skill.tags,
                    content = skill.content,
                    isAutoInjected = skill.isAutoInjected,
                    updatedAt = skill.updatedAt
                )
            }
        )
        return json.encodeToString(bundle)
    }

    fun importFromJson(rawJson: String, nowMs: Long = System.currentTimeMillis()): SkillImportResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return SkillImportResult(emptyList(), listOf("Empty JSON input."))
        }

        val warnings = mutableListOf<String>()
        val dtos: List<ExportedSkillDto> = try {
            if (trimmed.startsWith("[")) {
                json.decodeFromString<List<ExportedSkillDto>>(trimmed)
            } else {
                json.decodeFromString<SkillExportBundle>(trimmed).skills
            }
        } catch (e: Exception) {
            return SkillImportResult(emptyList(), listOf("Invalid JSON format: ${e.message}"))
        }

        val parsed = dtos.mapNotNull { dto ->
            if (dto.title.isBlank() || dto.content.isBlank()) {
                warnings += "Skipped blank skill entry."
                null
            } else {
                PromptSkill(
                    id = dto.id.ifBlank { UUID.randomUUID().toString() },
                    title = dto.title.trim(),
                    category = SkillCategory.fromName(dto.category),
                    tags = dto.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                    content = dto.content.trim(),
                    isAutoInjected = dto.isAutoInjected,
                    updatedAt = if (dto.updatedAt > 0L) dto.updatedAt else nowMs
                )
            }
        }
        return SkillImportResult(parsed, warnings)
    }

    fun exportToMarkdown(skills: List<PromptSkill>): String {
        return buildString {
            appendLine("# PocketForge Prompts & Skills")
            appendLine()
            skills.forEachIndexed { idx, skill ->
                if (idx > 0) appendLine("\n---\n")
                appendLine("## ${skill.title}")
                appendLine("<!-- pocketforge:id=${skill.id}; category=${skill.category.name}; autoInject=${skill.isAutoInjected} -->")
                appendLine("- **Category:** ${skill.category.name}")
                if (skill.tags.isNotEmpty()) {
                    appendLine("- **Tags:** ${skill.tags.joinToString(", ")}")
                }
                appendLine()
                appendLine("```markdown")
                appendLine(skill.content.trim())
                appendLine("```")
            }
        }.trimEnd() + "\n"
    }

    fun importFromMarkdown(rawMarkdown: String, nowMs: Long = System.currentTimeMillis()): SkillImportResult {
        val normalized = rawMarkdown.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) {
            return SkillImportResult(emptyList(), listOf("Empty Markdown input."))
        }

        val metaCommentRegex = Regex("""<!--\s*pocketforge:([^>]+)-->""")
        val sections = normalized.split(Regex("""(?m)^##\s+"""))
        val imported = mutableListOf<PromptSkill>()
        val warnings = mutableListOf<String>()

        if (sections.size <= 1) {
            // Treat single-heading or plain markdown document as one skill
            val lines = normalized.lines()
            val title = lines.firstOrNull { it.startsWith("# ") }
                ?.removePrefix("# ")?.trim()?.ifBlank { "Imported Skill" }
                ?: "Imported Skill"
            val body = lines.dropWhile { it.startsWith("# ") }.joinToString("\n").trim()
            if (body.isBlank()) {
                return SkillImportResult(emptyList(), listOf("No skill content found in Markdown."))
            }
            return SkillImportResult(
                importedSkills = listOf(
                    PromptSkill(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        category = SkillCategory.CODING_RULE,
                        tags = listOf("imported"),
                        content = body,
                        isAutoInjected = false,
                        updatedAt = nowMs
                    )
                ),
                warnings = emptyList()
            )
        }

        sections.drop(1).forEach { section ->
            val lines = section.lines()
            val title = lines.firstOrNull()?.trim().orEmpty()
            if (title.isBlank()) {
                warnings += "Skipped untitled Markdown section."
                return@forEach
            }
            val rest = lines.drop(1).joinToString("\n")
            var id = UUID.randomUUID().toString()
            var category = SkillCategory.CODING_RULE
            var autoInject = false
            val tags = mutableListOf<String>()

            metaCommentRegex.find(rest)?.groupValues?.getOrNull(1)?.split(";")?.forEach { kv ->
                val parts = kv.trim().split("=", limit = 2)
                if (parts.size == 2) {
                    when (parts[0].trim()) {
                        "id" -> if (parts[1].isNotBlank()) id = parts[1].trim()
                        "category" -> category = SkillCategory.fromName(parts[1].trim())
                        "autoInject" -> autoInject = parts[1].trim().equals("true", ignoreCase = true)
                    }
                }
            }

            rest.lines().forEach { line ->
                val trimmedLine = line.trim()
                when {
                    trimmedLine.startsWith("- **Category:**", ignoreCase = true) -> {
                        val rawCat = trimmedLine.substringAfter(":").trim().removePrefix("**").trim()
                        category = SkillCategory.fromName(rawCat)
                    }
                    trimmedLine.startsWith("- **Tags:**", ignoreCase = true) -> {
                        val rawTags = trimmedLine.substringAfter(":").trim().removePrefix("**").trim()
                        tags += rawTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    }
                }
            }

            val fencedContentMatch = Regex("""```(?:markdown|md|text)?\n([\s\S]*?)```""").find(rest)
            val content = if (fencedContentMatch != null) {
                fencedContentMatch.groupValues[1].trim()
            } else {
                rest.lines()
                    .filterNot {
                        val t = it.trim()
                        t == "---" ||
                            t.startsWith("<!-- pocketforge:") ||
                            t.startsWith("- **Category:**") ||
                            t.startsWith("- **Tags:**")
                    }
                    .joinToString("\n")
                    .trim()
            }

            if (content.isBlank()) {
                warnings += "Skipped '$title' (empty content)."
            } else {
                imported += PromptSkill(
                    id = id,
                    title = title,
                    category = category,
                    tags = tags.distinct(),
                    content = content,
                    isAutoInjected = autoInject,
                    updatedAt = nowMs
                )
            }
        }

        return SkillImportResult(imported, warnings)
    }
}
