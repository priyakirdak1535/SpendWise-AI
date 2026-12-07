package com.spendwise.ai.data

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Consents
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.SecurityStatus
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Random
import kotlin.math.exp
import kotlin.math.ln

/**
 * DEMO IMPLEMENTATIONS - in memory, NOT persisted, NOT encrypted. Every row they create is tagged Origin.DEMO
 * (sample) or Origin.MANUAL and shown with a badge. They exist so the UI can be run and reviewed before the
 * encrypted data layer is built. They are never presented to the user as real storage.
 */
class DemoTransactionRepository(today: LocalDate = LocalDate.now()) : TransactionRepository {
    private val state = MutableStateFlow(seed(today))
    override val transactions = state.asStateFlow()
    private var nextId = 10_000L

    override suspend fun addManual(t: NewManualTxn) {
        val txn = Txn(nextId++, t.amount, TxnKind.DEBIT, t.merchant?.takeIf { it.isNotBlank() }, t.category, t.at, null, Origin.MANUAL)
        state.value = (state.value + txn).sortedByDescending { it.at }
    }

    override suspend fun clearAll() {
        state.value = emptyList()
    }

    private companion object {
        // category -> merchants, median amount, spread. Brand names are labels only; amounts/dates are random.
        val spec = listOf(
            Triple("Food & Dining", listOf("Swiggy", "Zomato", "Chai Point", "Domino's Pizza"), 320.0 to 0.5),
            Triple("Groceries", listOf("BigBasket", "Blinkit", "DMart"), 650.0 to 0.5),
            Triple("Transport", listOf("Uber", "Rapido", "Pune Metro"), 140.0 to 0.5),
            Triple("Fuel", listOf("HP Petrol Pump", "Indian Oil"), 1200.0 to 0.3),
            Triple("Shopping", listOf("Amazon", "Flipkart", "Myntra"), 1100.0 to 0.6),
            Triple("Entertainment", listOf("Netflix", "BookMyShow", "Spotify"), 350.0 to 0.5),
            Triple("Health", listOf("Apollo Pharmacy", "1mg"), 450.0 to 0.5),
        )

        fun seed(today: LocalDate): List<Txn> {
            val rnd = Random(42)
            val out = mutableListOf<Txn>()
            var id = 1L
            val start = today.minusDays(40)
            var d = start
            while (!d.isAfter(today)) {
                val n = 1 + rnd.nextInt(4)
                repeat(n) {
                    val (cat, merchants, dist) = spec[rnd.nextInt(spec.size)]
                    val amt = exp(ln(dist.first) + dist.second * rnd.nextGaussian())
                    val hour = 8 + rnd.nextInt(14)
                    val t = LocalDateTime.of(d, LocalTime.of(hour, rnd.nextInt(60)))
                    if (!t.isAfter(LocalDateTime.now())) {
                        out += Txn(id++, BigDecimal(amt).setScale(2, RoundingMode.HALF_UP).max(BigDecimal("10.00")),
                            TxnKind.DEBIT, merchants[rnd.nextInt(merchants.size)], cat, t, "Sample", Origin.DEMO)
                    }
                }
                d = d.plusDays(1)
            }
            // one deliberate outlier so the "unusual spending" card can be reviewed
            val y = today.minusDays(1)
            out += Txn(id, BigDecimal("14999.00"), TxnKind.DEBIT, "Croma", "Shopping", LocalDateTime.of(y, LocalTime.of(3, 12)), "Sample", Origin.DEMO)
            return out.sortedByDescending { it.at }
        }
    }
}

class DemoSettingsRepository : SettingsRepository {
    private val _profile = MutableStateFlow(BudgetProfile(BigDecimal("60000.00"), BigDecimal("25000.00"), BigDecimal("10000.00"), BudgetMethod.FIXED))
    private val _consents = MutableStateFlow(Consents())
    private val _enabled = MutableStateFlow(false)
    private val _ack = MutableStateFlow(false)
    private val _sample = MutableStateFlow(true)

    override val profile = _profile.asStateFlow()
    override val consents = _consents.asStateFlow()
    override val monitoringEnabled = _enabled.asStateFlow()
    override val monitoringConsentAcknowledged = _ack.asStateFlow()
    override val includeSampleData = _sample.asStateFlow()

    override suspend fun saveProfile(p: BudgetProfile) { _profile.value = p }
    override suspend fun saveConsents(c: Consents) { _consents.value = if (c.aiBackend) c else c.copy(aiExternal = false) }
    override suspend fun setMonitoringEnabled(enabled: Boolean) { _enabled.value = enabled }
    override suspend fun acknowledgeMonitoringConsent() { _ack.value = true }
    override suspend fun setIncludeSampleData(include: Boolean) { _sample.value = include }

    override suspend fun deleteEverything() {
        _profile.value = BudgetProfile(BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), BudgetMethod.FIXED)
        _consents.value = Consents()
        _enabled.value = false
        _ack.value = false
        _sample.value = false
    }
}

class AndroidNotificationAccess(private val context: Context) : NotificationAccess {
    override fun isGranted(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    override fun settingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

class DemoContainer(context: Context) : AppContainer {
    override val transactions: TransactionRepository = DemoTransactionRepository()
    override val settings: SettingsRepository = DemoSettingsRepository()
    override val notificationAccess: NotificationAccess = AndroidNotificationAccess(context.applicationContext)
    override val isDemo = true
    override val security = SecurityStatus(
        databaseEncrypted = false,          // true only once the SQLCipher data layer exists AND is verified on a device
        keyInKeystore = false,
        networkPermissionPresent = false,   // manifest has no INTERNET permission in this build
        backendConfigured = false,
        signedIn = false,
        buildDescription = "UI preview build: sample data held in memory only. Not persisted, not encrypted, cannot read notifications or use the network.",
    )
}
