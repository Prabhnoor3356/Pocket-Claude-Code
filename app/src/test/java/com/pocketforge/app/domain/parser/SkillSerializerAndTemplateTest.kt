package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TemplateContextVariables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillSerializerAndTemplateTest {

    private val sampleSkills = listOf(
        PromptSkill(
            id = "s1",
            title = "Strict Kotlin Rules",
            category = SkillCategory.CODING_RULE,
            tags = listOf("kotlin", "clean"),
            content = "Use immutable data classes and avoid GlobalScope.",
            isAutoInjected = true,
            updatedAt = 123456L
        ),
        PromptSkill(
            id = "s2",
            title = "Repo Context",
            category = SkillCategory.CONTEXT_TEMPLATE,
            tags = listOf("github"),
            content = "Repo: {{repo}} @ {{branch}} | File: {{file_path}}",
            isAutoInjected = false,
            updatedAt = 123457L
        )
    )

    @Test
    fun `json export and import round trip preserves skills`() {
        val exported = SkillSerializer.exportToJson(sampleSkills, nowMs = 999L)
        val imported = SkillSerializer.importFromJson(exported, nowMs = 999L)

        assertTrue(imported.warnings.isEmpty())
        assertEquals(2, imported.importedSkills.size)
        assertEquals("Strict Kotlin Rules", imported.importedSkills[0].title)
        assertEquals(SkillCategory.CODING_RULE, imported.importedSkills[0].category)
        assertTrue(imported.importedSkills[0].isAutoInjected)
        assertEquals(listOf("kotlin", "clean"), imported.importedSkills[0].tags)
    }

    @Test
    fun `markdown export and import round trip preserves metadata`() {
        val md = SkillSerializer.exportToMarkdown(sampleSkills)
        val imported = SkillSerializer.importFromMarkdown(md, nowMs = 999L)

        assertTrue(imported.warnings.isEmpty())
        assertEquals(2, imported.importedSkills.size)
        assertEquals("s1", imported.importedSkills[0].id)
        assertEquals(SkillCategory.CONTEXT_TEMPLATE, imported.importedSkills[1].category)
        assertEquals("Repo: {{repo}} @ {{branch}} | File: {{file_path}}", imported.importedSkills[1].content)
    }

    @Test
    fun `renders template variables and system prompt cleanly`() {
        val vars = TemplateContextVariables(
            repoFullName = "acme/pocketforge",
            branch = "feat/diff-viewer",
            filePath = "app/MainActivity.kt"
        )
        val prompt = PromptTemplateRenderer.buildSystemPrompt(sampleSkills, vars)

        assertTrue(prompt.contains("Strict Kotlin Rules"))
        assertTrue(prompt.contains("Repo: acme/pocketforge @ feat/diff-viewer | File: app/MainActivity.kt"))
    }
}
