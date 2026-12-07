package com.spendwise.ai.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

private val inFormat: NumberFormat = NumberFormat.getInstance(Locale("en", "IN")).apply {
    maximumFractionDigits = 0
    minimumFractionDigits = 0
}
private val inFormat2: NumberFormat = NumberFormat.getInstance(Locale("en", "IN")).apply {
    maximumFractionDigits = 2
    minimumFractionDigits = 2
}

/** "₹1,25,000" (whole rupees, rounded half-up). Negative values show a leading minus. */
fun BigDecimal.inr(): String {
    val r = this.setScale(0, RoundingMode.HALF_UP)
    return (if (r.signum() < 0) "-₹" else "₹") + inFormat.format(r.abs())
}

fun BigDecimal.inr2(): String = (if (signum() < 0) "-₹" else "₹") + inFormat2.format(abs())

/** Parses user input like "1,250.50"; returns null when invalid, negative, non-finite or absurdly large. */
fun parseMoney(input: String, allowZero: Boolean = true): BigDecimal? {
    val cleaned = input.trim().replace(",", "").removePrefix("₹").trim()
    if (cleaned.isEmpty() || cleaned.length > 14) return null
    val v = cleaned.toBigDecimalOrNull() ?: return null
    if (v.signum() < 0 || (!allowZero && v.signum() == 0)) return null
    if (v > BigDecimal("1000000000")) return null
    return v.setScale(2, RoundingMode.HALF_UP)
}
