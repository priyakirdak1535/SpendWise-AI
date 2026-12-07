package com.spendwise.ai.service

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spendwise.ai.SpendWiseApplication
import com.spendwise.ai.core.parser.NotificationPipeline
import com.spendwise.ai.core.parser.PipelineStatus
import com.spendwise.ai.core.parser.SupportedPackages
import com.spendwise.ai.data.RealAppContainer
import com.spendwise.ai.data.RealTransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * In-memory, zero-retention listener diagnostics: stores ONLY listener binding state,
 * package display label, PipelineStatus/ParseReason code, and time. Never holds raw text,
 * merchant names, or amounts, and is never persisted to disk.
 */
data class ListenerDiagSnapshot(
    val bound: Boolean = false,
    val lastEventSummary: String = "No payment notification received in this session yet"
)

object ListenerDiagnostics {
    private val _state = MutableStateFlow(ListenerDiagSnapshot())
    val state: StateFlow<ListenerDiagSnapshot> = _state.asStateFlow()
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun setBound(bound: Boolean) {
        _state.value = _state.value.copy(bound = bound)
    }

    fun record(appLabel: String, status: PipelineStatus, reasonCode: String) {
        val ts = LocalTime.now().format(fmt)
        val detail = if (status == PipelineStatus.SAVED) "Recorded ($ts)" else "${status.name} [$reasonCode] ($ts)"
        _state.value = _state.value.copy(lastEventSummary = "$appLabel: $detail")
    }

    fun clear() {
        _state.value = _state.value.copy(lastEventSummary = "Cleared")
    }
}

/**
 * Android NotificationListenerService for local expense detection.
 *
 * PRIVACY & SECURITY ENFORCEMENT:
 * 1. Checks package against SupportedPackages ALLOWLIST before inspecting notification extras.
 * 2. Absolutely NO-OP until user explicitly acknowledged consent AND monitoring toggle is ON.
 * 3. Never logs notification text, merchant names, or financial amounts.
 * 4. Never stores raw notification bodies.
 * 5. Handles listener disconnect and rebind gracefully.
 */
class SpendWiseNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var pipeline: NotificationPipeline? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as? SpendWiseApplication
        val container = app?.container as? RealAppContainer
        if (container != null) {
            val realRepo = container.transactions as? RealTransactionRepository
            if (realRepo != null) {
                pipeline = NotificationPipeline(realRepo)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ListenerDiagnostics.setBound(false)
        serviceScope.cancel()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ListenerDiagnostics.setBound(true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerDiagnostics.setBound(false)
        // Try to request rebind on Android 7.0+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, SpendWiseNotificationListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val pkg = sbn.packageName ?: return

        // STEP 1: Strict package allowlist check BEFORE touching any extras
        if (!SupportedPackages.isSupported(pkg)) {
            return
        }

        val app = application as? SpendWiseApplication ?: return
        val currentPipeline = pipeline ?: run {
            val realRepo = (app.container as? RealAppContainer)?.transactions as? RealTransactionRepository
            realRepo?.let { NotificationPipeline(it).also { p -> pipeline = p } }
        } ?: return

        serviceScope.launch {
            try {
                // STEP 2: Strict consent and monitoring switch checks
                val settings = app.container.settings
                val isEnabled = settings.monitoringEnabled.first()
                val isConsentAck = settings.monitoringConsentAcknowledged.first()

                if (!isEnabled || !isConsentAck) {
                    return@launch
                }

                // STEP 3: Read extras only after package is allowed and consent confirmed
                val notification = sbn.notification ?: return@launch
                if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                    return@launch
                }
                val extras = notification.extras ?: return@launch

                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
                val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
                val linesText = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?.joinToString(" ")
                    ?.trim()

                // Combine unique non-empty parts so BigText never masks shortText or subText
                val parts = mutableListOf<String>()
                for (candidate in listOfNotNull(bigText, shortText, linesText, subText)) {
                    if (candidate.isNotEmpty() && parts.none { it.contains(candidate, ignoreCase = true) }) {
                        parts.add(candidate)
                    }
                }
                val text = parts.joinToString(" ").ifEmpty { null }

                val postTime = sbn.postTime

                // STEP 4: Process through secure pipeline (dedupes, sanitizes, categorizes)
                val result = currentPipeline.processNotification(
                    monitoringEnabled = true,
                    consentGiven = true,
                    packageId = pkg,
                    title = title,
                    text = text,
                    postTimeMs = postTime,
                    nowMs = System.currentTimeMillis()
                )
                ListenerDiagnostics.record(
                    appLabel = SupportedPackages.getAppName(pkg) ?: pkg,
                    status = result.status,
                    reasonCode = result.reason.code
                )
            } catch (_: Exception) {
                // Never log notification content or crash listener coroutine on transient DB/constraint errors
            }
        }
    }
}

