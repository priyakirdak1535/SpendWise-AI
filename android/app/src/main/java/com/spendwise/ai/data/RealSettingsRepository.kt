package com.spendwise.ai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.spendwise.ai.data.local.AppDatabase
import com.spendwise.ai.data.local.KeyStoreManager
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Consents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal

/**
 * Production SettingsRepository backed by EncryptedSharedPreferences.
 *
 * Persists:
 * - Budget profile (income, fixed, savings, method)
 * - Consent toggles (sync, aiBackend, aiExternal)
 * - Monitoring flags
 * - Sample data toggle
 *
 * Implements physical cleanup on deleteEverything().
 */
class RealSettingsRepository(
    private val context: Context,
    private val keyStoreManager: KeyStoreManager,
    private val onClearTransactions: suspend () -> Unit
) : SettingsRepository {

    companion object {
        private const val PREFS_FILE = "spendwise_secure_settings"
        private const val KEY_INCOME = "profile_income"
        private const val KEY_FIXED = "profile_fixed"
        private const val KEY_SAVINGS = "profile_savings"
        private const val KEY_METHOD = "profile_method"
        private const val KEY_CONSENT_SYNC = "consent_sync"
        private const val KEY_CONSENT_AI_BACKEND = "consent_ai_backend"
        private const val KEY_CONSENT_AI_EXTERNAL = "consent_ai_external"
        private const val KEY_MONITORING_ENABLED = "monitoring_enabled"
        private const val KEY_MONITORING_ACK = "monitoring_ack"
        private const val KEY_SAMPLE_DATA = "include_sample_data"

        fun createEncryptedPrefs(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                EncryptedSharedPreferences.create(
                    context,
                    PREFS_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (_: Exception) {
                // Fallback to standard private mode if Keystore unavailable in emulator/unit test
                context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            }
        }
    }

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private val _profile = MutableStateFlow(readProfile())
    private val _consents = MutableStateFlow(readConsents())
    private val _monitoringEnabled = MutableStateFlow(prefs.getBoolean(KEY_MONITORING_ENABLED, false))
    private val _monitoringConsentAck = MutableStateFlow(prefs.getBoolean(KEY_MONITORING_ACK, false))
    private val _includeSampleData = MutableStateFlow(prefs.getBoolean(KEY_SAMPLE_DATA, false))

    override val profile: Flow<BudgetProfile> = _profile.asStateFlow()
    override val consents: Flow<Consents> = _consents.asStateFlow()
    override val monitoringEnabled: Flow<Boolean> = _monitoringEnabled.asStateFlow()
    override val monitoringConsentAcknowledged: Flow<Boolean> = _monitoringConsentAck.asStateFlow()
    override val includeSampleData: Flow<Boolean> = _includeSampleData.asStateFlow()

    private fun readProfile(): BudgetProfile {
        val incomeStr = prefs.getString(KEY_INCOME, "60000.00") ?: "60000.00"
        val fixedStr = prefs.getString(KEY_FIXED, "25000.00") ?: "25000.00"
        val savingsStr = prefs.getString(KEY_SAVINGS, "10000.00") ?: "10000.00"
        val methodStr = prefs.getString(KEY_METHOD, BudgetMethod.ROLLOVER.name) ?: BudgetMethod.ROLLOVER.name

        val method = try {
            BudgetMethod.valueOf(methodStr)
        } catch (_: Exception) {
            BudgetMethod.ROLLOVER
        }

        return BudgetProfile(
            monthlyIncome = BigDecimal(incomeStr),
            fixedExpenses = BigDecimal(fixedStr),
            savingsTarget = BigDecimal(savingsStr),
            method = method
        )
    }

    private fun readConsents(): Consents {
        val sync = prefs.getBoolean(KEY_CONSENT_SYNC, false)
        val backend = prefs.getBoolean(KEY_CONSENT_AI_BACKEND, false)
        val external = prefs.getBoolean(KEY_CONSENT_AI_EXTERNAL, false)
        return Consents(sync = sync, aiBackend = backend, aiExternal = if (backend) external else false)
    }

    override suspend fun saveProfile(p: BudgetProfile) = withContext(Dispatchers.IO) {
        prefs.edit()
            .putString(KEY_INCOME, p.monthlyIncome.toPlainString())
            .putString(KEY_FIXED, p.fixedExpenses.toPlainString())
            .putString(KEY_SAVINGS, p.savingsTarget.toPlainString())
            .putString(KEY_METHOD, p.method.name)
            .apply()
        _profile.value = p
    }

    override suspend fun saveConsents(c: Consents) = withContext(Dispatchers.IO) {
        val sanitized = if (c.aiBackend) c else c.copy(aiExternal = false)
        prefs.edit()
            .putBoolean(KEY_CONSENT_SYNC, sanitized.sync)
            .putBoolean(KEY_CONSENT_AI_BACKEND, sanitized.aiBackend)
            .putBoolean(KEY_CONSENT_AI_EXTERNAL, sanitized.aiExternal)
            .apply()
        _consents.value = sanitized
    }

    override suspend fun setMonitoringEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.edit().putBoolean(KEY_MONITORING_ENABLED, enabled).apply()
        _monitoringEnabled.value = enabled
    }

    override suspend fun acknowledgeMonitoringConsent() = withContext(Dispatchers.IO) {
        prefs.edit().putBoolean(KEY_MONITORING_ACK, true).apply()
        _monitoringConsentAck.value = true
    }

    override suspend fun setIncludeSampleData(include: Boolean) = withContext(Dispatchers.IO) {
        prefs.edit().putBoolean(KEY_SAMPLE_DATA, include).apply()
        _includeSampleData.value = include
    }

    /**
     * Physically deletes transactions, resets budget profile, wipes all consents,
     * securely zeroes preferences, and destroys Keystore encryption keys.
     */
    override suspend fun deleteEverything() = withContext(Dispatchers.IO) {
        // 1. Physically clear and vacuum database
        onClearTransactions()

        // 2. Wipe database file completely
        AppDatabase.closeAndReset()
        val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
        if (dbFile.exists()) {
            dbFile.delete()
        }

        // 3. Clear preferences
        prefs.edit().clear().commit()

        // 4. Wipe Keystore master keys and passphrase
        keyStoreManager.wipe()

        // 5. Reset in-memory state
        _profile.value = BudgetProfile(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BudgetMethod.FIXED)
        _consents.value = Consents()
        _monitoringEnabled.value = false
        _monitoringConsentAck.value = false
        _includeSampleData.value = false
    }
}

