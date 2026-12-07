package com.spendwise.ai.data

import android.content.Context
import com.spendwise.ai.data.local.AppDatabase
import com.spendwise.ai.data.local.DatabaseSecurityVerifier
import com.spendwise.ai.data.local.KeyStoreManager
import com.spendwise.ai.domain.SecurityStatus
import com.spendwise.ai.network.BackendApiClient

/**
 * Real production dependency container backing the application.
 * Replaces DemoContainer with hardware-backed Keystore, SQLCipher encrypted Room database,
 * and encrypted preferences.
 */
class RealAppContainer(context: Context) : AppContainer {

    private val appContext = context.applicationContext

    val keyStoreManager: KeyStoreManager = KeyStoreManager(appContext)

    val database: AppDatabase = AppDatabase.getInstance(appContext, keyStoreManager)

    private val verifier: DatabaseSecurityVerifier = DatabaseSecurityVerifier(
        context = appContext,
        dbName = AppDatabase.DB_NAME,
        keyStoreManager = keyStoreManager
    )

    override val notificationAccess: NotificationAccess = AndroidNotificationAccess(appContext)

    override val settings: SettingsRepository = RealSettingsRepository(
        context = appContext,
        keyStoreManager = keyStoreManager,
        onClearTransactions = {
            transactions.clearAll()
        }
    )

    override val transactions: TransactionRepository = RealTransactionRepository(
        database = database,
        includeSampleFlow = settings.includeSampleData
    )

    override val isDemo: Boolean = false

    override val apiClient: BackendApiClient = BackendApiClient(appContext, keyStoreManager)

    override val security: SecurityStatus
        get() = verifier.computeStatus(
            backendConfigured = true,
            signedIn = apiClient.isSignedIn()
        )
}
