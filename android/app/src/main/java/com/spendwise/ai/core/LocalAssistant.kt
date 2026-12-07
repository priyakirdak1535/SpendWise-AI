package com.spendwise.ai.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Deterministic, offline assistant. Every number comes from [BudgetSummary] / category totals computed by
 * [BudgetEngine]. Nothing is sent anywhere. Mirrors backend/app/ai_guard.py wording and intents.
 */
object LocalAssistant {
    const val FOOTER = "Based only on transactions the app detected or you entered; this is not your bank balance."
    private const val MIN_DAYS_DATA = 5

    private val intents: List<Pair<Regex, String>> = listOf(
        Regex("balance", RegexOption.IGNORE_CASE) to "balance",
        Regex("\\b(forecast|project|end of (the )?month|will i|going to)\\b", RegexOption.IGNORE_CASE) to "forecast",
        Regex("\\b(save|saving|reduce|cut|tips?|advice|overspend|spend less)\\b", RegexOption.IGNORE_CASE) to "tips",
        Regex("\\b(top|most|biggest|largest|category|categories)\\b", RegexOption.IGNORE_CASE) to "top",
        Regex("\\b(daily|today|per day|a day|allowance)\\b", RegexOption.IGNORE_CASE) to "daily",
        Regex("\\b(left|remaining|remain|spent|spend|used|budget)\\b", RegexOption.IGNORE_CASE) to "remaining",
    )

    val suggestions = listOf(
        "How much budget do I have left?",
        "What is my daily allowance?",
        "Which category costs me the most?",
        "Will I stay within budget this month?",
        "How can I save?",
    )

    fun hasEnoughData(daysWithData: Int, s: BudgetSummary) = daysWithData >= MIN_DAYS_DATA && s.totalSpent.signum() > 0

    private fun top(cats: Map<String, BigDecimal>) = cats.maxByOrNull { it.value }

    private fun share(part: BigDecimal, total: BigDecimal): BigDecimal =
        if (total.signum() > 0) part.multiply(BigDecimal(100)).divide(total, 1, RoundingMode.HALF_UP) else BigDecimal.ZERO

    fun insight(s: BudgetSummary, cats: Map<String, BigDecimal>, enough: Boolean): String {
        if (!enough) return "There is not enough spending data yet for a reliable insight. Keep adding or detecting transactions and check back in a few days."
        val parts = mutableListOf("You have used ${s.percentUsed}% of your ${BudgetLabels.AVAILABLE} (${s.totalSpent.inr()} of ${s.availableBudget.inr()}).")
        if (s.overspent) parts += "You are ${s.remainingBudget.negate().inr()} over budget for this month."
        else parts += "${BudgetLabels.REMAINING} is ${s.remainingBudget.inr()}, about ${s.recommendedDailyAllowance.inr()} a day for the next ${s.daysRemaining} days."
        top(cats)?.let { (name, amt) ->
            parts += "Your largest category is $name at ${amt.inr()} (${share(amt, s.totalSpent)}% of spending)."
        }
        val over = s.projectedOvershoot
        if (over != null && over.signum() > 0) parts += "At your current pace you may finish about ${over.inr()} over budget."
        return parts.joinToString(" ")
    }

    fun tips(s: BudgetSummary, cats: Map<String, BigDecimal>, enough: Boolean): List<String> {
        if (!enough) return listOf("Not enough data yet to suggest specific savings.")
        val out = mutableListOf<String>()
        val cut = s.requiredDailyReduction
        val over = s.projectedOvershoot
        if (cut != null && over != null && over.signum() > 0)
            out += "To stay within budget, aim to spend about ${cut.inr()} less per day than your recent pace."
        top(cats)?.let { (name, amt) ->
            if (share(amt, s.totalSpent) >= BigDecimal(35))
                out += "$name is a large share of your spending - the most effective place to look for savings."
        }
        if (s.overspent) out += "Review recent transactions for one-off purchases, or adjust your savings target for this month."
        return out.ifEmpty { listOf("Spending looks in line with your budget so far.") }
    }

    fun answer(question: String, s: BudgetSummary, cats: Map<String, BigDecimal>, enough: Boolean): String {
        val intent = intents.firstOrNull { it.first.containsMatchIn(question) }?.second ?: "help"
        if (intent == "balance")
            return "I can't see your bank balance. I can only show the calculated ${BudgetLabels.REMAINING} from your budget and the transactions this app knows about."
        if (!enough && intent != "help") return "There is not enough data yet to answer that reliably. $FOOTER"
        val body = when (intent) {
            "remaining" -> "You have spent ${s.totalSpent.inr()} of your ${s.availableBudget.inr()} ${BudgetLabels.AVAILABLE}; ${BudgetLabels.REMAINING}: ${s.remainingBudget.inr()}."
            "daily" -> "${BudgetLabels.DAILY} is ${s.recommendedDailyAllowance.inr()}. You have spent ${s.todaySpent.inr()} today with ${s.daysRemaining} days left including today."
            "top" -> top(cats)?.let { "Your largest category is ${it.key} at ${it.value.inr()}." } ?: "No category data yet."
            "forecast" -> s.projectedTotal?.let { "At your current pace the month may total about ${it.inr()} (a rough estimate)." } ?: "Not enough days of data for a forecast yet."
            "tips" -> tips(s, cats, enough).joinToString(" ")
            else -> "I can answer questions about your remaining budget, daily allowance, top category, month-end forecast, and ways to save - using only the verified figures in your budget."
        }
        return "$body $FOOTER"
    }
}
