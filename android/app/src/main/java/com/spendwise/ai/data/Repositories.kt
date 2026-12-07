package com.spendwise.ai.data

import android.content.Intent
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Consents
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.SecurityStatus
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import com.spendwise.ai.network.BackendApiClient
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.LocalDateTime

data class NewManualTxn(val amount: BigDecimal, val merchant: String?, val category: String, val at: LocalDateTime)

/**
 * Storage contracts the UI depends on. The data-layer step provides the real implementations (Room + SQLCipher,
 * key in Android Keystore). [DemoTransactionRepository] below is a clearly labelled in-memory stand-in.
 */
interface TransactionRepository {
    val transactions: Flow<List<Txn>>
    suspend fun addManual(t: NewManualTxn)

    /** Must PHYSICALLY delete rows (not hide them). */
    suspend fun clearAll()
}

interface SettingsRepository {
    val profile: Flow<BudgetProfile>
    val consents: Flow<Consents>
    val monitoringEnabled: Flow<Boolean>
    val monitoringConsentAcknowledged: Flow<Boolean>
    val includeSampleData: Flow<Boolean>

    suspend fun saveProfile(p: BudgetProfile)
    suspend fun saveConsents(c: Consents)
    suspend fun setMonitoringEnabled(enabled: Boolean)
    suspend fun acknowledgeMonitoringConsent()
    suspend fun setIncludeSampleData(include: Boolean)

    /** Deletes transactions, budget profile, consents, flags and any cache. */
    suspend fun deleteEverything()
}

interface NotificationAccess {
    fun isGranted(): Boolean
    fun settingsIntent(): Intent
}

interface AppContainer {
    val transactions: TransactionRepository
    val settings: SettingsRepository
    val notificationAccess: NotificationAccess
    val security: SecurityStatus
    val isDemo: Boolean
    val apiClient: BackendApiClient? get() = null
}

internal fun Txn.isSpend() = kind == TxnKind.DEBIT
internal fun Txn.isSample() = origin == Origin.DEMO
