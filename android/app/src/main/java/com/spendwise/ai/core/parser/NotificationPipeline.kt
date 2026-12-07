package com.spendwise.ai.core.parser

import com.spendwise.ai.data.RealTransactionRepository
import java.math.BigDecimal

enum class PipelineStatus {
    SAVED,
    IGNORED,
    DUPLICATE,
    MONITORING_DISABLED
}

data class PipelineResult(
    val status: PipelineStatus,
    val reason: ParseReason = ParseReason.OK
)

/**
 * End-to-end notification processing pipeline:
 * Consent Check -> Package Check -> Parse & Filter -> Dedupe -> Categorize -> Secure Storage.
 */
class NotificationPipeline(
    private val repository: RealTransactionRepository,
    private val categorizer: (String?) -> String = { RuleCategorizer.categorize(it) }
) {

    suspend fun processNotification(
        monitoringEnabled: Boolean,
        consentGiven: Boolean,
        packageId: String,
        title: String?,
        text: String?,
        postTimeMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): PipelineResult {
        // Step 1: Monitoring switch & explicit consent gate (raw text never read if disabled)
        if (!monitoringEnabled || !consentGiven) {
            return PipelineResult(PipelineStatus.MONITORING_DISABLED)
        }

        // Step 2: Allowlist & parse filter
        val result = NotificationParser.parse(
            pkg = packageId,
            title = title,
            text = text,
            postTimeMs = postTimeMs,
            nowMs = nowMs
        )

        if (!result.ok || result.txn == null) {
            return PipelineResult(PipelineStatus.IGNORED, result.reason)
        }

        val txn = result.txn
        val amountPaise = txn.amount.multiply(BigDecimal(100)).longValueExact()

        // Step 3: Deduplication (Ref hash first across apps; then fingerprint window)
        if (txn.refHash != null) {
            if (repository.isDuplicateRef(txn.refHash)) {
                return PipelineResult(PipelineStatus.DUPLICATE)
            }
        } else {
            if (repository.isDuplicateWithinWindow(
                    sourcePkg = txn.sourcePkg,
                    amountPaise = amountPaise,
                    kind = txn.kind,
                    timeMs = txn.timestampMs
                )
            ) {
                return PipelineResult(PipelineStatus.DUPLICATE)
            }
        }

        // Step 4: Categorisation (Non-spend for credits; keyword rules for debits)
        val category = if (txn.kind.equals("credit", ignoreCase = true)) {
            "Non-spend"
        } else {
            categorizer(txn.merchant)
        }

        // Step 5: Store minimal fields (Never stores raw text)
        repository.insertDetected(
            amountPaise = amountPaise,
            kind = txn.kind,
            merchant = txn.merchant,
            category = category,
            occurredAtMs = txn.timestampMs,
            sourcePkg = txn.sourcePkg,
            refHash = txn.refHash
        )

        return PipelineResult(PipelineStatus.SAVED)
    }
}

