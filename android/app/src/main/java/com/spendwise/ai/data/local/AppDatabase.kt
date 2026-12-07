package com.spendwise.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao

    companion object {
        const val DB_NAME = "spendwise_encrypted.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context, keyStoreManager: KeyStoreManager): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext, keyStoreManager).also {
                    INSTANCE = it
                }
            }
        }

        private fun buildDatabase(context: Context, keyStoreManager: KeyStoreManager): AppDatabase {
            // Load SQLCipher native binaries
            System.loadLibrary("sqlcipher")

            val passphrase = keyStoreManager.getOrCreatePassphrase()
            val factory = SupportOpenHelperFactory(passphrase)

            return Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                DB_NAME
            )
                .openHelperFactory(factory)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        // Ensure secure_delete is enabled so deleted records are overwritten with zeros
                        db.query("PRAGMA secure_delete = ON;").use { it.moveToFirst() }
                    }
                })
                .fallbackToDestructiveMigration()
                .build()
        }

        @Synchronized
        fun closeAndReset() {
            INSTANCE?.close()
            INSTANCE = null
        }
    }

    /**
     * Executes SQLite VACUUM to reclaim storage and physically erase deleted bytes from disk.
     */
    fun secureVacuum() {
        try {
            openHelper.writableDatabase.execSQL("VACUUM;")
        } catch (_: Exception) {}
    }
}

