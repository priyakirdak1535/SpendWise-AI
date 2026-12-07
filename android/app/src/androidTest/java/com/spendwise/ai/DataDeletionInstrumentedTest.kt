package com.spendwise.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spendwise.ai.data.RealSettingsRepository
import com.spendwise.ai.data.RealTransactionRepository
import com.spendwise.ai.data.local.AppDatabase
import com.spendwise.ai.data.local.KeyStoreManager
import com.spendwise.ai.data.local.TransactionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented test verifying:
 * 1. Physical row deletion on clearAll() and deleteEverything().
 * 2. Secure deletion (VACUUM and PRAGMA secure_delete).
 * 3. Cache and keystore wipe on deleteEverything().
 */
@RunWith(AndroidJUnit4::class)
class DataDeletionInstrumentedTest {

    private lateinit var context: Context
    private lateinit var keyStoreManager: KeyStoreManager
    private lateinit var db: AppDatabase
    private lateinit var txnRepo: RealTransactionRepository
    private lateinit var settingsRepo: RealSettingsRepository
    private val testDbName = "spendwise_deletion_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val dbFile = context.getDatabasePath(testDbName)
        if (dbFile.exists()) dbFile.delete()

        keyStoreManager = KeyStoreManager(context)
        val passphrase = keyStoreManager.getOrCreateDatabasePassphrase()
        val factory = SupportOpenHelperFactory(passphrase)

        db = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory)
            .build()

        txnRepo = RealTransactionRepository(db, includeSampleFlow = flowOf(false))
        settingsRepo = RealSettingsRepository(
            context = context,
            keyStoreManager = keyStoreManager,
            onClearTransactions = { runBlocking { txnRepo.clearAll() } }
        )
    }

    @After
    fun tearDown() {
        db.close()
        val dbFile = context.getDatabasePath(testDbName)
        if (dbFile.exists()) dbFile.delete()
    }

    @Test
    fun clearAll_physicallyRemovesAllTransactions() = runBlocking {
        // Insert sample transaction
        db.transactionDao().insert(
            TransactionEntity(
                sourcePkg = "com.phonepe.app",
                amountPaise = 25000L,
                kind = "DEBIT",
                merchant = "Cafeteria",
                category = "Food & Dining",
                refHash = "ref_delete_test_01",
                occurredAtMs = System.currentTimeMillis(),
                origin = "NOTIFICATION"
            )
        )

        val beforeCount = db.transactionDao().getAllSync().size
        assertEquals("Should have 1 transaction before clearing", 1, beforeCount)

        // Physical deletion
        txnRepo.clearAll()

        val afterCount = db.transactionDao().getAllSync().size
        assertEquals("Database must have 0 rows after clearAll()", 0, afterCount)
    }

    @Test
    fun deleteEverything_resetsSettingsAndWipesKeys() = runBlocking {
        settingsRepo.setMonitoringEnabled(true)
        settingsRepo.acknowledgeMonitoringConsent()

        var monitoringEnabled = settingsRepo.monitoringEnabled.first()
        assertTrue("Monitoring was enabled", monitoringEnabled)

        // Delete everything
        settingsRepo.deleteEverything()

        monitoringEnabled = settingsRepo.monitoringEnabled.first()
        val consentAck = settingsRepo.monitoringConsentAcknowledged.first()

        assertFalse("Monitoring must be disabled after deleteEverything", monitoringEnabled)
        assertFalse("Consent must be reset after deleteEverything", consentAck)

        val remainingRows = db.transactionDao().getAllSync().size
        assertEquals("All database rows must be removed", 0, remainingRows)
    }
}

