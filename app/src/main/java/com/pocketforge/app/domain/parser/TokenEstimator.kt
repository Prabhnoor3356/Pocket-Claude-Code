package com.pocketforge.app.domain.parser

import com.pocketforge.app.domain.model.BudgetSettings
import com.pocketforge.app.domain.model.BudgetStatus
import com.pocketforge.app.domain.model.BudgetStatusLevel
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.MonthlyUsageSummary
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.math.ceil
import kotlin.math.max

object TokenEstimator {

    fun currentYearMonthUtc(): String = YearMonth.now(ZoneOffset.UTC).toString()

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        // ~3.8 chars per token works well across code + English text
        return max(1, ceil(text.length / 3.8).toInt())
    }

    fun computeCostUsd(
        profile: ModelProfile,
        inputTokens: Int,
        outputTokens: Int
    ): Double {
        val inputCost = (inputTokens / 1_000_000.0) * profile.inputCostPerMillionUsd
        val outputCost = (outputTokens / 1_000_000.0) * profile.outputCostPerMillionUsd
        return inputCost + outputCost
    }

    fun evaluateBudget(
        summary: MonthlyUsageSummary,
        settings: BudgetSettings
    ): BudgetStatus {
        val spendCap = settings.monthlySpendLimitUsd.coerceAtLeast(0.01)
        val tokenCap = settings.monthlyTokenLimit.coerceAtLeast(1L)
        val spendRatio = (summary.totalCostUsd / spendCap).toFloat()
        val tokenRatio = (summary.totalTokens.toDouble() / tokenCap.toDouble()).toFloat()
        val maxRatio = max(spendRatio, tokenRatio)
        val warningRatio = (settings.warningThresholdPercent.coerceIn(10, 99)) / 100f

        val spendExceeded = summary.totalCostUsd >= spendCap
        val tokensExceeded = summary.totalTokens >= tokenCap
        val exceeded = spendExceeded || tokensExceeded

        val level = when {
            exceeded -> BudgetStatusLevel.EXCEEDED
            maxRatio >= warningRatio -> BudgetStatusLevel.WARNING
            else -> BudgetStatusLevel.NORMAL
        }

        val blocked = exceeded && settings.enforceHardStop

        val warningMessage = when {
            blocked -> buildString {
                append("Monthly cap reached")
                if (spendExceeded) {
                    append(" ($${"%.2f".format(summary.totalCostUsd)} / $${"%.2f".format(spendCap)})")
                }
                if (tokensExceeded) {
                    append(" (${formatCompactTokens(summary.totalTokens)} / ${formatCompactTokens(tokenCap)} tokens)")
                }
                append(". Hard stop is active—raise caps or disable hard stop in Vault to continue.")
            }
            exceeded -> "Monthly budget cap exceeded (soft mode active; requests remain enabled)."
            level == BudgetStatusLevel.WARNING -> {
                val pct = (maxRatio * 100).toInt().coerceAtMost(99)
                "Approaching monthly budget limit ($pct% used)."
            }
            else -> null
        }

        return BudgetStatus(
            level = level,
            spendRatio = spendRatio.coerceAtLeast(0f),
            tokenRatio = tokenRatio.coerceAtLeast(0f),
            remainingUsd = (spendCap - summary.totalCostUsd).coerceAtLeast(0.0),
            remainingTokens = (tokenCap - summary.totalTokens).coerceAtLeast(0L),
            isBlocked = blocked,
            warningMessage = warningMessage
        )
    }

    fun formatCompactTokens(tokens: Long): String = when {
        tokens >= 1_000_000L -> "${"%.2f".format(tokens / 1_000_000.0)}M"
        tokens >= 1_000L -> "${"%.1f".format(tokens / 1_000.0)}K"
        else -> tokens.toString()
    }
}
