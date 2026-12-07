package com.pocketforge.app.domain.parser

import com.pocketforge.app.data.remote.ai.AiUrlHelper
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.BudgetStatusLevel
import com.pocketforge.app.domain.model.MonthlyUsageSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiUrlHelperAndEstimatorTest {

    @Test
    fun `normalizes base URLs without duplicate v1 segments`() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiUrlHelper.resolveChatEndpoint(AiProvider.OPENAI, null)
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiUrlHelper.resolveChatEndpoint(AiProvider.OPENAI, "https://api.openai.com/v1/")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            AiUrlHelper.resolveChatEndpoint(AiProvider.OPENROUTER, null)
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            AiUrlHelper.resolveChatEndpoint(AiProvider.ANTHROPIC, "https://api.anthropic.com")
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiUrlHelper.resolveChatEndpoint(AiProvider.DEEPSEEK, "http://localhost:11434/v1")
        )
    }

    @Test
    fun `evaluates monthly budget warning and hard stop thresholds`() {
        val settings = BudgetSettings(
            monthlySpendLimitUsd = 10.0,
            monthlyTokenLimit = 1_000_000L,
            warningThresholdPercent = 80,
            enforceHardStop = true
        )

        val normalSummary = MonthlyUsageSummary("2026-12", 100_000, 50_000, 2.0, 4, 0, emptyMap())
        val normalStatus = TokenEstimator.evaluateBudget(normalSummary, settings)
        assertEquals(BudgetStatusLevel.NORMAL, normalStatus.level)
        assertFalse(normalStatus.isBlocked)

        val warningSummary = MonthlyUsageSummary("2026-12", 600_000, 250_000, 6.0, 12, 0, emptyMap())
        val warningStatus = TokenEstimator.evaluateBudget(warningSummary, settings)
        assertEquals(BudgetStatusLevel.WARNING, warningStatus.level)
        assertFalse(warningStatus.isBlocked)

        val exceededSummary = MonthlyUsageSummary("2026-12", 700_000, 200_000, 10.25, 20, 0, emptyMap())
        val exceededStatus = TokenEstimator.evaluateBudget(exceededSummary, settings)
        assertEquals(BudgetStatusLevel.EXCEEDED, exceededStatus.level)
        assertTrue(exceededStatus.isBlocked)
    }
}
