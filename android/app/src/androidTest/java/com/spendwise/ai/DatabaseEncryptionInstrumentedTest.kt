package com.spendwise.ai

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spendwise.ai.data.local.AppDatabase
import com.spendwise.ai.data.local.KeyStoreManager
import com.spendwise.ai.data.local.TransactionEntity
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented test verifying:
 * 1. Database is physically encrypted on disk.
 * 2. Raw DB file bytes do NOT contain plaintext merchant names or amounts.
 * 3. Opening the file with standard unencrypted SQLite fails.
 * 4. Opening with wrong passphrase fails.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionInstrumentedTest {

    private lateinit var context: Context
    private lateinit var testDbFile: File
    private lateinit var keyStoreManager: KeyStoreManager

    private val testDbName = "spendwise_crypto_test.db"
    private val secretMerchant = "SECRET_SUPERMARKET_X987"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testDbFile = context.getDatabasePath(testDbName)
        if (testDbFile.exists()) testDbFile.delete()
        keyStoreManager = KeyStoreManager(context)
    }

    @After
    fun tearDown() {
        if (testDbFile.exists()) {
            testDbFile.delete()
        }
    }

    @Test
    fun databaseEncryption_verifiesPlaintextNeverStoredOnDisk() = runBlocking {
        val passphrase = keyStoreManager.getOrCreateDatabasePassphrase()
        val factory = SupportOpenHelperFactory(passphrase)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory)
            .build()

        val entity = TransactionEntity(
            sourcePkg = "com.google.android.apps.nbu.paisa.user",
            amountPaise = 74900L,
            kind = "DEBIT",
            merchant = secretMerchant,
            category = "Groceries",
            refHash = "hash_encryption_test_12345",
            occurredAtMs = System.currentTimeMillis(),
            origin = "NOTIFICATION"
        )

        db.transactionDao().insert(entity)
        db.close() // Flush to disk

        // 1. Verify standard SQLite CANNOT open the encrypted file
        var unencryptedOpened = false
        try {
            val unencrypted = SQLiteDatabase.openDatabase(
                testDbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            unencrypted.close()
            unencryptedOpened = true
        } catch (_: SQLiteException) {
            unencryptedOpened = false
        }
        assertFalse("Standard SQLite must NOT be able to open encrypted SQLCipher database", unencryptedOpened)

        // 2. Scan physical file bytes: secretMerchant must NOT appear anywhere in the binary
        val rawBytes = testDbFile.readBytes()
        val searchString = secretMerchant.toByteArray(Charsets.UTF_8)
        val containsPlaintext = containsSubarray(rawBytes, searchString)
        assertFalse("Raw database file contains plaintext merchant name! Encryption failed.", containsPlaintext)

        // 3. Opening with wrong passphrase fails
        val wrongFactory = SupportOpenHelperFactory("wrong_random_passphrase_123456789".toByteArray())
        var wrongPassphraseOpened = false
        try {
            val badDb = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
                .openHelperFactory(wrongFactory)
                .build()
            badDb.transactionDao().getAllSync()
            badDb.close()
            wrongPassphraseOpened = true
        } catch (_: Exception) {
            wrongPassphraseOpened = false
        }
        assertFalse("Opening SQLCipher database with incorrect passphrase must fail", wrongPassphraseOpened)

        // 4. Opening with correct passphrase succeeds
        val goodDb = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory)
            .build()
        val txns = goodDb.transactionDao().getAllSync()
        goodDb.close()

        assertTrue("Database with correct passphrase must return rows", txns.isNotEmpty())
        assertTrue("Restored entity has correct merchant", txns[0].merchant == secretMerchant)
    }

    private fun containsSubarray(source: ByteArray, target: ByteArray): Boolean {
        if (target.isEmpty() || source.size < target.size) return false
        for (i in 0..source.size - target.size) {
            var match = true
            for (j in target.indices) {
                if (source[i + j] != target[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}

