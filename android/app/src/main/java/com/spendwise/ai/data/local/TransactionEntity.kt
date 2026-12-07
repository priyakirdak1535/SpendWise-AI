package com.spendwise.ai.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Local Room Entity mirroring database/android_local_schema.sql.
 *
 * DESIGN CONSTRAINTS:
 * 1. Amounts are stored as integer paise (Long) to eliminate floating-point drift.
 * 2. Absolutely NO column exists for raw notification text.
 * 3. Unique index on ref_hash ensures cross-app deduplication.
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["ref_hash"], unique = true, name = "ux_txn_ref"),
        Index(value = ["occurred_at_ms"], name = "ix_txn_time"),
        Index(value = ["source_pkg", "amount_paise", "kind", "occurred_at_ms"], name = "ix_txn_fp"),
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long,

    @ColumnInfo(name = "kind")
    val kind: String, // debit, credit, refund, reversal

    @ColumnInfo(name = "merchant")
    val merchant: String?,

    @ColumnInfo(name = "category")
    val category: String,

    @ColumnInfo(name = "occurred_at_ms")
    val occurredAtMs: Long,

    @ColumnInfo(name = "source_pkg")
    val sourcePkg: String,

    @ColumnInfo(name = "origin")
    val origin: String, // detected, manual, demo

    @ColumnInfo(name = "ref_hash")
    val refHash: String?,

    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = System.currentTimeMillis()
)

fun TransactionEntity.toDomain(): Txn {
    val amountInr = BigDecimal(amountPaise)
        .divide(BigDecimal(100), 2, RoundingMode.HALF_UP)

    val txnKind = when (kind.lowercase()) {
        "credit" -> TxnKind.CREDIT
        "refund" -> TxnKind.REFUND
        "reversal" -> TxnKind.REVERSAL
        else -> TxnKind.DEBIT
    }

    val txnOrigin = when (origin.lowercase()) {
        "detected" -> Origin.DETECTED
        "demo" -> Origin.DEMO
        else -> Origin.MANUAL
    }

    val localDateTime = LocalDateTime.ofInstant(
        Instant.ofEpochMilli(occurredAtMs),
        ZoneId.systemDefault()
    )

    return Txn(
        id = id,
        amount = amountInr,
        kind = txnKind,
        merchant = merchant,
        category = category,
        at = localDateTime,
        sourceApp = sourcePkg,
        origin = txnOrigin
    )
}

