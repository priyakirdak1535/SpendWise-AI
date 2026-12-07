package com.spendwise.ai.domain

import java.math.BigDecimal
import java.time.LocalDateTime

enum class TxnKind { DEBIT, CREDIT, REFUND, REVERSAL }

/** Where a transaction came from. DEMO rows are sample data and are always labelled as such in the UI. */
enum class Origin(val label: String) { DETECTED("Detected"), MANUAL("Manual"), DEMO("Sample") }

/** Stored fields are the minimum: no raw notification text exists anywhere in the model. */
data class Txn(
    val id: Long,
    val amount: BigDecimal,
    val kind: TxnKind,
    val merchant: String?,
    val category: String,
    val at: LocalDateTime,
    val sourceApp: String?,
    val origin: Origin,
)

enum class BudgetMethod(val label: String, val explanation: String) {
    FIXED("Fixed", "The same monthly budget every month."),
    ROLLOVER("Rollover", "Unspent money from last month is added; overspending is deducted."),
    FORECAST("Forecast", "Fixed budget, plus a projection of where this month is heading."),
}

data class BudgetProfile(
    val monthlyIncome: BigDecimal,
    val fixedExpenses: BigDecimal,
    val savingsTarget: BigDecimal,
    val method: BudgetMethod,
)

data class Consents(val sync: Boolean = false, val aiBackend: Boolean = false, val aiExternal: Boolean = false)

data class MonitoringState(
    val enabled: Boolean = false,
    val consentAcknowledged: Boolean = false,
    val permissionGranted: Boolean = false,
) {
    enum class Status { OFF, NEEDS_PERMISSION, ACTIVE }

    val status: Status
        get() = when {
            !enabled || !consentAcknowledged -> Status.OFF
            !permissionGranted -> Status.NEEDS_PERMISSION
            else -> Status.ACTIVE
        }
}

/** Honest, build-level facts shown on the Security screen. Never hard-code "true" for something unbuilt. */
data class SecurityStatus(
    val databaseEncrypted: Boolean,
    val keyInKeystore: Boolean,
    val networkPermissionPresent: Boolean,
    val backendConfigured: Boolean,
    val signedIn: Boolean,
    val buildDescription: String,
)

object Categories {
    val all = listOf(
        "Food & Dining", "Groceries", "Transport", "Fuel", "Shopping", "Bills & Utilities",
        "Entertainment", "Health", "Education", "Travel", "Rent & EMI", "Transfers", "Others",
    )
    const val INCOME = "Income"
}
