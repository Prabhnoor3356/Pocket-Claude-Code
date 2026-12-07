package com.pocketforge.app.data.local

import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ModelCatalogItem
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TaskProfileKind

object DefaultSeeds {

    val modelCatalog: List<ModelCatalogItem> = listOf(
        // Anthropic
        ModelCatalogItem(AiProvider.ANTHROPIC, "claude-3-5-haiku-latest", "Claude 3.5 Haiku", TaskProfileKind.FAST, 0.80, 4.00),
        ModelCatalogItem(AiProvider.ANTHROPIC, "claude-3-7-sonnet-latest", "Claude 3.7 Sonnet", TaskProfileKind.REASONING, 3.00, 15.00),
        ModelCatalogItem(AiProvider.ANTHROPIC, "claude-sonnet-4-20250514", "Claude Sonnet 4", TaskProfileKind.REASONING, 3.00, 15.00),
        ModelCatalogItem(AiProvider.ANTHROPIC, "claude-opus-4-20250514", "Claude Opus 4", TaskProfileKind.REASONING, 15.00, 75.00),

        // OpenAI
        ModelCatalogItem(AiProvider.OPENAI, "gpt-4o-mini", "GPT-4o Mini", TaskProfileKind.FAST, 0.15, 0.60),
        ModelCatalogItem(AiProvider.OPENAI, "gpt-4o", "GPT-4o", TaskProfileKind.CUSTOM, 2.50, 10.00),
        ModelCatalogItem(AiProvider.OPENAI, "o3-mini", "o3-mini (Reasoning)", TaskProfileKind.REASONING, 1.10, 4.40),
        ModelCatalogItem(AiProvider.OPENAI, "o4-mini", "o4-mini (Reasoning)", TaskProfileKind.REASONING, 1.10, 4.40),

        // DeepSeek
        ModelCatalogItem(AiProvider.DEEPSEEK, "deepseek-chat", "DeepSeek V3 Chat", TaskProfileKind.FAST, 0.27, 1.10),
        ModelCatalogItem(AiProvider.DEEPSEEK, "deepseek-reasoner", "DeepSeek R1 Reasoner", TaskProfileKind.REASONING, 0.55, 2.19),

        // OpenRouter
        ModelCatalogItem(AiProvider.OPENROUTER, "qwen/qwen-2.5-coder-32b-instruct", "Qwen 2.5 Coder 32B", TaskProfileKind.FAST, 0.18, 0.18),
        ModelCatalogItem(AiProvider.OPENROUTER, "anthropic/claude-3.7-sonnet", "Claude 3.7 Sonnet (OR)", TaskProfileKind.REASONING, 3.00, 15.00),
        ModelCatalogItem(AiProvider.OPENROUTER, "deepseek/deepseek-r1", "DeepSeek R1 (OR)", TaskProfileKind.REASONING, 0.55, 2.19),
        ModelCatalogItem(AiProvider.OPENROUTER, "google/gemini-2.5-pro", "Gemini 2.5 Pro (OR)", TaskProfileKind.REASONING, 1.25, 10.00)
    )

    val starterProfiles: List<ModelProfile> = listOf(
        ModelProfile(
            id = "profile_fast_edit",
            name = "Fast Edit",
            kind = TaskProfileKind.FAST,
            provider = AiProvider.DEEPSEEK,
            modelId = "deepseek-chat",
            tagline = "Low-latency, low-cost patches and quick refactors",
            maxTokens = 2048,
            temperature = 0.2,
            inputCostPerMillionUsd = 0.27,
            outputCostPerMillionUsd = 1.10,
            thinkingBudgetTokens = null
        ),
        ModelProfile(
            id = "profile_deep_reasoning",
            name = "Deep Reasoning",
            kind = TaskProfileKind.REASONING,
            provider = AiProvider.ANTHROPIC,
            modelId = "claude-3-7-sonnet-latest",
            tagline = "Architecture planning, multi-file diffs, and security reviews",
            maxTokens = 8192,
            temperature = 1.0,
            inputCostPerMillionUsd = 3.00,
            outputCostPerMillionUsd = 15.00,
            thinkingBudgetTokens = 2048
        ),
        ModelProfile(
            id = "profile_openai_quick",
            name = "OpenAI Mini",
            kind = TaskProfileKind.FAST,
            provider = AiProvider.OPENAI,
            modelId = "gpt-4o-mini",
            tagline = "Balanced low-cost edits via OpenAI API",
            maxTokens = 2048,
            temperature = 0.2,
            inputCostPerMillionUsd = 0.15,
            outputCostPerMillionUsd = 0.60,
            thinkingBudgetTokens = null
        )
    )

    fun starterSkills(nowMs: Long = System.currentTimeMillis()): List<PromptSkill> = listOf(
        PromptSkill(
            id = "skill_unified_diff_contract",
            title = "Unified Diff Output Contract",
            category = SkillCategory.SYSTEM_PROMPT,
            tags = listOf("diff", "patch", "mobile-first"),
            content = """
                When editing existing files, prefer valid unified diffs inside ```diff fences using --- a/<path> and +++ b/<path> headers with 3 lines of surrounding context so PocketForge can apply them cleanly to the staged branch.
                When creating a brand-new file, use a fenced block with the file path in the fence info (e.g., ```kotlin:path/to/File.kt).
                Keep explanations concise and focus on non-obvious tradeoffs.
            """.trimIndent(),
            isAutoInjected = true,
            updatedAt = nowMs
        ),
        PromptSkill(
            id = "skill_kotlin_compose_mvvm",
            title = "Kotlin & Jetpack Compose Clean MVVM",
            category = SkillCategory.CODING_RULE,
            tags = listOf("kotlin", "compose", "mvvm"),
            content = """
                Follow clean Android MVVM + Repository separation:
                - Keep domain parsers and state transformations pure Kotlin for JVM unit testing.
                - Use unidirectional data flow with StateFlow and immutable UI state.
                - Avoid blocking the main thread; run network and I/O on Dispatchers.IO.
                - Prefer small, single-purpose composable functions with explicit Modifier parameters.
            """.trimIndent(),
            isAutoInjected = false,
            updatedAt = nowMs
        ),
        PromptSkill(
            id = "skill_code_review_checklist",
            title = "Security & Code Review Checklist",
            category = SkillCategory.CODING_RULE,
            tags = listOf("review", "security", "ci"),
            content = """
                Review the provided diff or file for:
                1. Secret/token leakage in logs, URLs, or plain preferences.
                2. Race conditions, coroutine cancellation leaks, and missing error handling.
                3. Edge cases around nullability, empty inputs, and network timeouts.
                4. Minimal, surgical fix proposals as unified diffs.
            """.trimIndent(),
            isAutoInjected = false,
            updatedAt = nowMs
        ),
        PromptSkill(
            id = "skill_repo_context_template",
            title = "GitHub Repo Context Injector",
            category = SkillCategory.CONTEXT_TEMPLATE,
            tags = listOf("github", "context", "template"),
            content = """
                Target Repository: {{repo}} (branch: {{branch}})
                Active File: {{file_path}}
                ```
                {{file_preview}}
                ```
                Please inspect the snippet above and propose minimal, ready-to-apply changes.
            """.trimIndent(),
            isAutoInjected = false,
            updatedAt = nowMs
        )
    )
}
