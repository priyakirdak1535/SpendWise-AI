package com.spendwise.ai.core

import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

data class UnusualAlert(val txn: Txn, val reasons: List<String>)

/**
 * On-device statistical check (robust z-score on log amounts, per category). It needs at least 8 other
 * transactions in the category and ALWAYS states a reason. It flags "unusual compared with your history",
 * not fraud. (The backend can add an Isolation Forest score; this check works fully offline.)
 */
object UnusualSpending {
    const val DISCLAIMER = "Flagged because it differs from your usual pattern. This is not confirmed fraud - check it against your own records."
    private const val MIN_HISTORY = 8
    private const val Z_LIMIT = 3.5
    private const val MAD_FLOOR = 0.2

    private fun median(v: List<Double>): Double {
        val s = v.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }

    fun detect(all: List<Txn>, today: LocalDate, windowDays: Long = 7): List<UnusualAlert> {
        val debits = all.filter { it.kind == TxnKind.DEBIT && it.amount.signum() > 0 }
        val byCat = debits.groupBy { it.category }
        val from = today.minusDays(windowDays - 1)
        val alerts = mutableListOf<UnusualAlert>()
        for (t in debits) {
            val d = t.at.toLocalDate()
            if (d.isBefore(from) || d.isAfter(today)) continue
            // history excludes the transaction itself so one outlier cannot hide itself
            val hist = byCat[t.category].orEmpty().filter { it.id != t.id }.map { ln(it.amount.toDouble()) }
            if (hist.size < MIN_HISTORY) continue
            val med = median(hist)
            val mad = maxOf(median(hist.map { abs(it - med) }), MAD_FLOOR)
            val a = t.amount.toDouble()
            val z = 0.6745 * (ln(a) - med) / mad
            if (z > Z_LIMIT) {
                val typical = exp(med)
                val ratio = a / typical
                val ratioText = String.format("%.1f", ratio)
                val typicalText = String.format("%,.0f", typical)
                alerts += UnusualAlert(
                    t,
                    listOf("Amount is about ${ratioText}x your usual ${t.category} spend (typical about ₹$typicalText)."),
                )
            }
        }
        return alerts.sortedByDescending { it.txn.at }
    }

    /** Sample rows are only analysed when the user has chosen to include sample data. */
    fun eligible(all: List<Txn>, includeSample: Boolean): List<Txn> =
        if (includeSample) all else all.filter { it.origin != Origin.DEMO }
}
