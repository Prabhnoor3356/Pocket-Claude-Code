package com.pocketforge.app.data.repository

import com.pocketforge.app.data.local.DefaultSeeds
import com.pocketforge.app.data.local.PromptSkillDao
import com.pocketforge.app.data.local.PromptSkillEntity
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillImportResult
import com.pocketforge.app.domain.parser.SkillSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PromptSkillRepository(
    private val promptSkillDao: PromptSkillDao
) {
    val skills: Flow<List<PromptSkill>> = promptSkillDao.observeSkills().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun ensureSeeded() {
        if (promptSkillDao.count() == 0) {
            val seeds = DefaultSeeds.starterSkills().map { PromptSkillEntity.fromDomain(it) }
            promptSkillDao.upsertSkills(seeds)
        }
    }

    suspend fun upsertSkill(skill: PromptSkill) {
        promptSkillDao.upsertSkill(
            PromptSkillEntity.fromDomain(skill.copy(updatedAt = System.currentTimeMillis()))
        )
    }

    suspend fun deleteSkill(id: String) {
        promptSkillDao.deleteSkill(id)
    }

    fun exportAsJson(skills: List<PromptSkill>): String = SkillSerializer.exportToJson(skills)

    fun exportAsMarkdown(skills: List<PromptSkill>): String = SkillSerializer.exportToMarkdown(skills)

    suspend fun importFromJson(rawJson: String): SkillImportResult {
        val result = SkillSerializer.importFromJson(rawJson)
        if (result.importedSkills.isNotEmpty()) {
            promptSkillDao.upsertSkills(result.importedSkills.map { PromptSkillEntity.fromDomain(it) })
        }
        return result
    }

    suspend fun importFromMarkdown(rawMarkdown: String): SkillImportResult {
        val result = SkillSerializer.importFromMarkdown(rawMarkdown)
        if (result.importedSkills.isNotEmpty()) {
            promptSkillDao.upsertSkills(result.importedSkills.map { PromptSkillEntity.fromDomain(it) })
        }
        return result
    }
}
