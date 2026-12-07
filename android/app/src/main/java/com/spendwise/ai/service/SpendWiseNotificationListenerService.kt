package com.spendwise.ai.service

import android.app.Notification
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spendwise.ai.SpendWiseApplication
import com.spendwise.ai.core.parser.NotificationPipeline
import com.spendwise.ai.core.parser.SupportedPackages
import com.spendwise.ai.data.RealAppContainer
import com.spendwise.ai.data.RealTransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
        serviceScope.cancel()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Connected to notification subsystem
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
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
                val linesText = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?.joinToString(" ")
                    ?.trim()

                // Prefer BigTextStyle expanded content when present so truncated summaries do not drop amounts/refs
                val text = listOfNotNull(bigText, shortText, linesText)
                    .firstOrNull { it.isNotEmpty() }

                val postTime = sbn.postTime

                // STEP 4: Process through secure pipeline (dedupes, sanitizes, categorizes)
                currentPipeline.processNotification(
                    monitoringEnabled = true,
                    consentGiven = true,
                    packageId = pkg,
                    title = title,
                    text = text,
                    postTimeMs = postTime,
                    nowMs = System.currentTimeMillis()
                )
            } catch (_: Exception) {
                // Never log notification content or crash listener coroutine on transient DB/constraint errors
            }
        }
    }
}

