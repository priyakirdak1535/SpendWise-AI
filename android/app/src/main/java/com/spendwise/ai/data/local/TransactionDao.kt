package com.spendwise.ai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE (:includeSample = 1 OR origin != 'demo') ORDER BY occurred_at_ms DESC")
    fun getAllTransactions(includeSample: Boolean): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurred_at_ms DESC")
    fun getAll(): Flow<List<TransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Query("SELECT * FROM transactions WHERE ref_hash = :refHash LIMIT 1")
    suspend fun findByRefHash(refHash: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM transactions 
        WHERE source_pkg = :sourcePkg 
          AND amount_paise = :amountPaise 
          AND kind = :kind 
          AND occurred_at_ms >= :windowStartMs 
          AND occurred_at_ms <= :windowEndMs 
        LIMIT 1
        """
    )
    suspend fun findDuplicate(
        sourcePkg: String,
        amountPaise: Long,
        kind: String,
        windowStartMs: Long,
        windowEndMs: Long
    ): TransactionEntity?

    @Query("DELETE FROM transactions")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM transactions WHERE origin = 'demo'")
    suspend fun deleteSampleData(): Int

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getCount(): Int

    @RawQuery
    suspend fun checkpointAndVacuum(query: SupportSQLiteQuery): Int
}

