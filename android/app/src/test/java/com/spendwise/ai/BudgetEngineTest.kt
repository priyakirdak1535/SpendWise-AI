package com.spendwise.ai

import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.LocalAssistant
import com.spendwise.ai.core.UnusualSpending
import com.spendwise.ai.core.parseMoney
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Mirrors tests/test_budget.py vectors. STATUS: written but NOT executed by the author (no Kotlin toolchain). */
class BudgetEngineTest {
    private fun bd(s: String) = BigDecimal(s).setScale(2)
    private val profile = BudgetProfile(bd("60000"), bd("25000"), bd("10000"), BudgetMethod.FIXED)
    private var nextId = 1L
    private fun tx(amount: String, day: LocalDate, kind: TxnKind = TxnKind.DEBIT, origin: Origin = Origin.DETECTED, cat: String = "Others") =
        Txn(nextId++, BigDecimal(amount), kind, null, cat, LocalDateTime.of(day, LocalTime.NOON), null, origin)

    @Test fun availableBudgetFormula() {
        assertEquals(bd("25000"), BudgetEngine.availableMonthlyBudget(bd("60000"), bd("25000"), bd("10000")))
    }

    @Test fun remainingAndDailyAllowance() {
        val today = LocalDate.of(2025, 6, 11)
        val s = BudgetEngine.compute(profile, listOf(tx("3000", LocalDate.of(2025, 6, 2)), tx("1000", today)), today)
        assertEquals(bd("4000"), s.totalSpent)
        assertEquals(bd("21000"), s.remainingBudget)
        assertEquals(20, s.daysRemaining)
        assertEquals(bd("1050"), s.dailyAllowanceLive)            // 21000 / 20
        assertEquals(bd("1100"), s.recommendedDailyAllowance)     // (21000 + 1000) / 20
        assertEquals(bd("100"), s.remainingToday)
    }

    @Test fun allowanceIsStableDuringTheDay() {
        val today = LocalDate.of(2025, 6, 11)
        val base = listOf(tx("3000", LocalDate.of(2025, 6, 2)))
        val a = BudgetEngine.compute(profile, base, today)
        val b = BudgetEngine.compute(profile, base + tx("400", today), today)
        assertEquals(a.recommendedDailyAllowance, b.recommendedDailyAllowance)
    }

    @Test fun overspentGivesZeroAllowance() {
        val p = profile.copy(monthlyIncome = bd("20000"), fixedExpenses = bd("10000"), savingsTarget = bd("5000"))
        val s = BudgetEngine.compute(p, listOf(tx("7000", LocalDate.of(2025, 6, 3))), LocalDate.of(2025, 6, 10))
        assertTrue(s.overspent)
        assertEquals(bd("-2000"), s.remainingBudget)
        assertEquals(bd("0"), s.recommendedDailyAllowance)
    }

    @Test fun refundsReduceCreditsAndSampleDataDoNotCount() {
        val d = LocalDate.of(2025, 6, 5)
        val txns = listOf(tx("1000", d), tx("300", d, TxnKind.REFUND), tx("5000", d, TxnKind.CREDIT), tx("9999", d, origin = Origin.DEMO))
        assertEquals(bd("700"), BudgetEngine.compute(profile, txns, d).totalSpent)
        assertEquals(bd("10699"), BudgetEngine.compute(profile, txns, d, BudgetEngine.DEFAULT_ORIGINS + Origin.DEMO).totalSpent)
    }

    @Test fun refundCannotMakeSpendingNegative() {
        val d = LocalDate.of(2025, 6, 5)
        assertEquals(bd("0"), BudgetEngine.compute(profile, listOf(tx("900", d, TxnKind.REFUND)), d).totalSpent)
    }

    @Test fun forecastMethod() {
        val p = BudgetProfile(bd("40000"), bd("10000"), bd("10000"), BudgetMethod.FORECAST)   // available 20000
        val today = LocalDate.of(2025, 6, 11)
        val txns = (1..10).map { tx("1000", LocalDate.of(2025, 6, it)) }
        val s = BudgetEngine.compute(p, txns, today)
        assertEquals(bd("30000"), s.projectedTotal)
        assertEquals(bd("10000"), s.projectedOvershoot)
    }

    @Test fun forecastNeedsThreeCompletedDays() {
        val p = profile.copy(method = BudgetMethod.FORECAST)
        val s = BudgetEngine.compute(p, emptyList(), LocalDate.of(2025, 6, 2))
        assertNull(s.projectedTotal)
    }

    @Test fun rolloverAddsPreviousMonthUnspent() {
        val p = profile.copy(method = BudgetMethod.ROLLOVER)
        val txns = listOf(tx("20000", LocalDate.of(2025, 5, 10)))      // 25000 - 20000 = 5000 unspent
        val s = BudgetEngine.compute(p, txns, LocalDate.of(2025, 6, 1))
        assertEquals(bd("30000"), s.availableBudget)
    }

    @Test fun rolloverWithoutPreviousMonthHistoryDoesNotAddPhantomBudget() {
        val p = profile.copy(method = BudgetMethod.ROLLOVER)
        val s = BudgetEngine.compute(p, emptyList(), LocalDate.of(2025, 6, 1))
        assertEquals(bd("25000"), s.availableBudget)
        assertEquals(bd("0"), s.rollover)
    }

    @Test fun labelsNeverClaimBankBalance() {
        val all = listOf(BudgetLabels.AVAILABLE, BudgetLabels.REMAINING, BudgetLabels.DAILY).joinToString(" ").lowercase()
        assertFalse(all.contains("bank balance"))
        assertTrue(BudgetLabels.DISCLAIMER.lowercase().contains("not your bank balance"))
    }

    @Test fun moneyParsing() {
        assertEquals(bd("1250.50"), parseMoney("1,250.50"))
        assertNull(parseMoney("-5")); assertNull(parseMoney("abc")); assertNull(parseMoney(""))
        assertNull(parseMoney("0", allowZero = false)); assertNull(parseMoney("99999999999999"))
    }

    @Test fun assistantRefusesBankBalanceAndInsufficientData() {
        val today = LocalDate.of(2025, 6, 11)
        val s = BudgetEngine.compute(profile, emptyList(), today)
        assertTrue(LocalAssistant.answer("What is my bank balance?", s, emptyMap(), true).contains("can't see your bank balance"))
        assertTrue(LocalAssistant.answer("how much left?", s, emptyMap(), false).contains("not enough data"))
    }

    @Test fun unusualSpendingNeedsHistoryAndStatesReason() {
        val today = LocalDate.of(2025, 6, 20)
        val history = (1..12).map { tx("300", today.minusDays(it.toLong() + 1), cat = "Shopping") }
        val outlier = tx("9000", today, cat = "Shopping")
        val alerts = UnusualSpending.detect(history + outlier, today)
        assertEquals(1, alerts.size)
        assertTrue(alerts[0].reasons[0].contains("usual"))
        assertTrue(UnusualSpending.detect(history.take(3) + outlier, today).isEmpty())
    }
}
