package com.spendwise.ai.data

import com.spendwise.ai.data.local.AppDatabase
import com.spendwise.ai.data.local.TransactionEntity
import com.spendwise.ai.data.local.toDomain
import com.spendwise.ai.domain.Txn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.ZoneId

/**
 * Production TransactionRepository backed by encrypted Room + SQLCipher database.
 *
 * Implements:
 * 1. Filtering out sample data unless user explicitly opts in.
 * 2. Storing amounts in integer paise (paise = amount * 100).
 * 3. Physical row deletion and SQLite VACUUM on clearAll().
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RealTransactionRepository(
    private val database: AppDatabase,
    includeSampleFlow: Flow<Boolean>
) : TransactionRepository {

    private val dao = database.transactionDao()

    override val transactions: Flow<List<Txn>> = includeSampleFlow
        .flatMapLatest { includeSample ->
            dao.getAllTransactions(includeSample).map { entities ->
                entities.map { it.toDomain() }
            }
        }
        .flowOn(Dispatchers.IO)

    override suspend fun addManual(t: NewManualTxn): Unit = withContext(Dispatchers.IO) {
        val paise = t.amount.multiply(BigDecimal(100)).longValueExact()
        val atMs = t.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val entity = TransactionEntity(
            amountPaise = paise,
            kind = "debit",
            merchant = t.merchant?.trim()?.takeIf { it.isNotEmpty() },
            category = t.category,
            occurredAtMs = atMs,
            sourcePkg = "manual",
            origin = "manual",
            refHash = null
        )

        dao.insert(entity)
        Unit
    }

    /**
     * Physically removes all transaction records and executes VACUUM
     * to zero out freed database pages.
     */
    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        database.secureVacuum()
    }

    /**
     * Helper for notification pipeline to insert detected transactions.
     */
    suspend fun insertDetected(
        amountPaise: Long,
        kind: String,
        merchant: String?,
        category: String,
        occurredAtMs: Long,
        sourcePkg: String,
        refHash: String?
    ): Long = withContext(Dispatchers.IO) {
        val entity = TransactionEntity(
            amountPaise = amountPaise,
            kind = kind,
            merchant = merchant,
            category = category,
            occurredAtMs = occurredAtMs,
            sourcePkg = sourcePkg,
            origin = "detected",
            refHash = refHash
        )
        dao.insert(entity)
    }

    /**
     * Checks if a transaction with the same reference hash already exists.
     */
    suspend fun isDuplicateRef(refHash: String): Boolean = withContext(Dispatchers.IO) {
        dao.findByRefHash(refHash) != null
    }

    /**
     * Checks for duplicates within a time window (2 minutes) when refHash is absent.
     */
    suspend fun isDuplicateWithinWindow(
        sourcePkg: String,
        amountPaise: Long,
        kind: String,
        timeMs: Long,
        windowMs: Long = 120_000L
    ): Boolean = withContext(Dispatchers.IO) {
        val start = timeMs - windowMs
        val end = timeMs + windowMs
        dao.findDuplicate(sourcePkg, amountPaise, kind, start, end) != null
    }
}

