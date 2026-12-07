package com.spendwise.ai

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spendwise.ai.core.parser.NotificationPipeline
import com.spendwise.ai.core.parser.ParsedTxn
import com.spendwise.ai.domain.TxnKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests monitoring gating logic:
 * - Pipeline drops notifications if monitoring switch is off.
 * - Pipeline drops notifications if consent is not acknowledged.
 * - Pipeline drops notifications from non-allowlisted apps before reading extras.
 */
@RunWith(AndroidJUnit4::class)
class MonitoringDisableInstrumentedTest {

    @Test
    fun monitoringGate_dropsWhenDisabled() {
        val pipeline = NotificationPipeline()
        val text = "Paid Rs 500 to Swiggy on 12-Nov-2024 Ref 123456789012"
        val gpayPkg = "com.google.android.apps.nbu.paisa.user"

        // 1. Monitoring disabled -> pipeline must drop
        val resDisabled = pipeline.process(
            sourcePkg = gpayPkg,
            text = text,
            title = "Google Pay",
            notificationTimeMs = System.currentTimeMillis(),
            monitoringEnabled = false,
            consentAcknowledged = true
        )
        assertNull("Pipeline must return null when monitoring is disabled", resDisabled)

        // 2. Consent not acknowledged -> pipeline must drop
        val resNoConsent = pipeline.process(
            sourcePkg = gpayPkg,
            text = text,
            title = "Google Pay",
            notificationTimeMs = System.currentTimeMillis(),
            monitoringEnabled = true,
            consentAcknowledged = false
        )
        assertNull("Pipeline must return null when consent is not acknowledged", resNoConsent)

        // 3. Both granted -> pipeline processes
        val resEnabled = pipeline.process(
            sourcePkg = gpayPkg,
            text = text,
            title = "Google Pay",
            notificationTimeMs = System.currentTimeMillis(),
            monitoringEnabled = true,
            consentAcknowledged = true
        )
        assertTrue("Pipeline must process when both are enabled", resEnabled is NotificationPipeline.Result.Accepted)
    }

    @Test
    fun unsupportedApp_rejectedWithoutReadingContent() {
        val pipeline = NotificationPipeline()
        val res = pipeline.process(
            sourcePkg = "com.whatsapp",
            text = "Paid Rs 500 to Swiggy",
            title = "WhatsApp",
            notificationTimeMs = System.currentTimeMillis(),
            monitoringEnabled = true,
            consentAcknowledged = true
        )
        assertNull("Non-allowlisted app must be rejected immediately", res)
    }
}

