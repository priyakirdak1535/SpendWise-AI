package com.spendwise.ai.core

import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Kotlin port of budget_engine/engine.py (the tested reference). Keep the two in lock-step: the unit tests in
 * app/src/test mirror the Python test vectors.
 *
 * Every figure is a CALCULATED budget - never a bank balance - and the labels below must be used verbatim.
 */
object BudgetLabels {
    const val AVAILABLE = "Available Spending Budget"
    const val REMAINING = "Remaining Budget"
    const val DAILY = "Recommended Daily Allowance"
    const val DISCLAIMER =
        "Calculated from the income, fixed expenses and savings target you entered and the transactions this app " +
            "detected or you added. It is not your bank balance and may miss transactions that produced no notification."
}

data class BudgetSummary(
    val method: BudgetMethod,
    val availableBudget: BigDecimal,
    val baseAvailable: BigDecimal,
    val rollover: BigDecimal,
    val totalSpent: BigDecimal,
    val remainingBudget: BigDecimal,
    val daysRemaining: Int,
    val recommendedDailyAllowance: BigDecimal,
    val dailyAllowanceLive: BigDecimal,
    val todaySpent: BigDecimal,
    val remainingToday: BigDecimal,
    val percentUsed: BigDecimal,
    val projectedTotal: BigDecimal?,
    val projectedOvershoot: BigDecimal?,
    val requiredDailyReduction: BigDecimal?,
    val overspent: Boolean,
    val warnings: List<String>,
)

object BudgetEngine {
    private fun m(x: BigDecimal): BigDecimal = x.setScale(2, RoundingMode.HALF_UP)
    private val ZERO: BigDecimal = BigDecimal.ZERO.setScale(2)

    /** Default: sample (demo) data is excluded, exactly like the reference implementation. */
    val DEFAULT_ORIGINS: Set<Origin> = setOf(Origin.DETECTED, Origin.MANUAL)

    fun signedSpend(t: Txn): BigDecimal = when (t.kind) {
        TxnKind.DEBIT -> t.amount
        TxnKind.REFUND, TxnKind.REVERSAL -> t.amount.negate()
        TxnKind.CREDIT -> ZERO
    }

    fun totalSpending(txns: List<Txn>, from: LocalDate, to: LocalDate, origins: Set<Origin>): BigDecimal {
        var total = BigDecimal.ZERO
        for (t in txns) {
            val d = t.at.toLocalDate()
            if (t.origin in origins && !d.isBefore(from) && !d.isAfter(to)) total += signedSpend(t)
        }
        return m(total.max(BigDecimal.ZERO))
    }

    fun categoryTotals(txns: List<Txn>, from: LocalDate, to: LocalDate, origins: Set<Origin>): Map<String, BigDecimal> {
        val out = LinkedHashMap<String, BigDecimal>()
        for (t in txns) {
            val d = t.at.toLocalDate()
            if (t.origin in origins && !d.isBefore(from) && !d.isAfter(to)) {
                out[t.category] = (out[t.category] ?: BigDecimal.ZERO) + signedSpend(t)
            }
        }
        return out.mapValues { m(it.value.max(BigDecimal.ZERO)) }.filterValues { it.signum() != 0 }
    }

    fun availableMonthlyBudget(income: BigDecimal, fixed: BigDecimal, savings: BigDecimal): BigDecimal {
        require(income.signum() >= 0 && fixed.signum() >= 0 && savings.signum() >= 0) { "values must be >= 0" }
        return m(m(income) - m(fixed) - m(savings))
    }

    fun rolloverAmount(prevAvailable: BigDecimal, prevSpent: BigDecimal, carryOverspend: Boolean = true): BigDecimal {
        val diff = m(prevAvailable) - m(prevSpent)
        return if (diff.signum() < 0 && !carryOverspend) ZERO else m(diff)
    }

    /** Unspent (+) or overspent (-) amount for the month before [today]'s month, or null when no prior-month history exists. */
    fun previousMonthUnspent(profile: BudgetProfile, txns: List<Txn>, today: LocalDate, origins: Set<Origin>): BigDecimal? {
        val prev = YearMonth.from(today).minusMonths(1)
        val hasPrevData = txns.any {
            val d = it.at.toLocalDate()
            it.origin in origins && !d.isBefore(prev.atDay(1)) && !d.isAfter(prev.atEndOfMonth())
        }
        if (!hasPrevData) return null
        val spent = totalSpending(txns, prev.atDay(1), prev.atEndOfMonth(), origins)
        val avail = availableMonthlyBudget(profile.monthlyIncome, profile.fixedExpenses, profile.savingsTarget)
        return rolloverAmount(avail, spent)
    }

    fun compute(
        profile: BudgetProfile,
        txns: List<Txn>,
        today: LocalDate,
        origins: Set<Origin> = DEFAULT_ORIGINS,
    ): BudgetSummary {
        val ym = YearMonth.from(today)
        val spent = totalSpending(txns, ym.atDay(1), ym.atEndOfMonth(), origins)
        val todaySp = totalSpending(txns, today, today, origins).min(spent)
        val prevUnspent = if (profile.method == BudgetMethod.ROLLOVER)
            previousMonthUnspent(profile, txns, today, origins) else null
        return computeFromTotals(profile, spent, todaySp, today, prevUnspent)
    }

    fun computeFromTotals(
        profile: BudgetProfile,
        totalSpent: BigDecimal,
        todaySpent: BigDecimal,
        today: LocalDate,
        prevMonthUnspent: BigDecimal?,
    ): BudgetSummary {
        val warnings = mutableListOf<String>()
        val base = availableMonthlyBudget(profile.monthlyIncome, profile.fixedExpenses, profile.savingsTarget)
        if (base.signum() < 0) warnings += "Fixed expenses plus savings target exceed income."

        var rollover = ZERO
        if (profile.method == BudgetMethod.ROLLOVER) {
            if (prevMonthUnspent == null) warnings += "No previous-month data; rollover treated as 0."
            else rollover = m(prevMonthUnspent)
        }
        val available = m(base + rollover)
        val spent = m(totalSpent)
        val todaySp = m(todaySpent)
        require(spent.signum() >= 0 && todaySp.signum() >= 0 && todaySp <= spent) { "inconsistent spending totals" }

        val ym = YearMonth.from(today)
        val daysInMonth = ym.lengthOfMonth()
        val daysRemaining = daysInMonth - today.dayOfMonth + 1          // includes today (>= 1)
        val remaining = m(available - spent)
        val overspent = remaining.signum() < 0
        if (overspent) warnings += "You have spent more than the available budget for this month."

        val days = BigDecimal(daysRemaining)
        val live = m(remaining.max(BigDecimal.ZERO).divide(days, 10, RoundingMode.HALF_UP))
        // literal formula evaluated at the START of today, so the allowance does not shrink as today's spending grows
        val daily = m((remaining + todaySp).max(BigDecimal.ZERO).divide(days, 10, RoundingMode.HALF_UP))
        val remainingToday = m(daily - todaySp)
        val pct = if (available.signum() > 0)
            spent.multiply(BigDecimal(100)).divide(available, 1, RoundingMode.HALF_UP) else BigDecimal("0.0")

        var projected: BigDecimal? = null
        var overshoot: BigDecimal? = null
        var requiredCut: BigDecimal? = null
        val completed = today.dayOfMonth - 1
        if (completed >= 3) {
            val rate = (spent - todaySp).divide(BigDecimal(completed), 10, RoundingMode.HALF_UP)
            projected = m((spent - todaySp) + rate.multiply(BigDecimal(daysInMonth - completed)))
            overshoot = m((projected - available).max(BigDecimal.ZERO))
            if (rate > daily) requiredCut = m(rate - daily)
        } else if (profile.method == BudgetMethod.FORECAST) {
            warnings += "Not enough days of data for a forecast yet."
        }

        return BudgetSummary(
            method = profile.method, availableBudget = available, baseAvailable = base, rollover = rollover,
            totalSpent = spent, remainingBudget = remaining, daysRemaining = daysRemaining,
            recommendedDailyAllowance = daily, dailyAllowanceLive = live, todaySpent = todaySp,
            remainingToday = remainingToday, percentUsed = pct, projectedTotal = projected,
            projectedOvershoot = overshoot, requiredDailyReduction = requiredCut,
            overspent = overspent, warnings = warnings,
        )
    }
}
