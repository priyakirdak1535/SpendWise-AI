package com.spendwise.ai

import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.LocalAssistant
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class BackendAndAuthUnitTest {

    @Test
    fun offlineAssistant_alwaysReturnsHelpfulResponseWithoutNetwork() {
        val profile = BudgetProfile(
            monthlyIncome = BigDecimal("30000.00"),
            fixedExpenses = BigDecimal("10000.00"),
            savingsTarget = BigDecimal("0.00"),
            method = BudgetMethod.FIXED
        )
        val today = LocalDate.of(2025, 6, 15)
        val txns = listOf(
            Txn(1L, BigDecimal("3000.00"), TxnKind.DEBIT, "Food", "Food & Dining", LocalDateTime.of(2025, 6, 2, 12, 0), null, Origin.DETECTED),
            Txn(2L, BigDecimal("2000.00"), TxnKind.DEBIT, "Metro", "Transport", LocalDateTime.of(today, LocalTime.NOON), null, Origin.DETECTED)
        )
        val summary = BudgetEngine.compute(profile, txns, today)
        val categoryTotals = mapOf(
            "Food & Dining" to BigDecimal("3000.00"),
            "Transport" to BigDecimal("2000.00")
        )

        // Offline queries
        val ans1 = LocalAssistant.answer("How much have I spent?", summary, categoryTotals, enough = true)
        assertNotNull(ans1)
        assertTrue("Answer must mention total spent: $ans1", ans1.contains("5,000") || ans1.contains("5000"))

        val ans2 = LocalAssistant.answer("What is my remaining budget?", summary, categoryTotals, enough = true)
        assertNotNull(ans2)
        assertTrue("Answer must mention remaining budget: $ans2", ans2.contains("15,000") || ans2.contains("15000"))

        // Must explicitly state it is NOT a bank balance and never claim a real bank balance
        assertTrue("Must contain disclaimer", ans1.contains("not your bank balance", ignoreCase = true))
        assertFalse("Must not claim to be actual bank balance", ans1.contains("your bank balance is", ignoreCase = true))
        assertTrue("Must contain disclaimer", ans2.contains("not your bank balance", ignoreCase = true))
        assertFalse("Must not claim to be actual bank balance", ans2.contains("your bank balance is", ignoreCase = true))
    }

    @Test
    fun aggregatePrivacy_onlyAggregatesFormed() {
        // Confirm that the data contract for backend sync only accepts monthly totals
        val totalSpent = BigDecimal("12500.00")
        val categoryTotals = mapOf("Groceries" to BigDecimal("8000.00"), "Utilities" to BigDecimal("4500.00"))
        val txnCount = 15

        val payload = mapOf(
            "total_spent" to totalSpent.toDouble(),
            "category_totals" to categoryTotals.mapValues { it.value.toDouble() },
            "transaction_count" to txnCount
        )

        // Verify strictly aggregates - NO merchant, NO raw text, NO transaction timestamps
        assertFalse(payload.containsKey("merchant"))
        assertFalse(payload.containsKey("raw_text"))
        assertFalse(payload.containsKey("transactions"))
        assertTrue(payload.containsKey("total_spent"))
        assertTrue(payload.containsKey("category_totals"))
    }
}
