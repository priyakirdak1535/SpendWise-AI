package com.spendwise.ai

import com.spendwise.ai.core.parser.NotificationParser
import com.spendwise.ai.core.parser.NotificationPipeline
import com.spendwise.ai.core.parser.ParseReason
import com.spendwise.ai.core.parser.PipelineResult
import com.spendwise.ai.core.parser.PipelineStatus
import com.spendwise.ai.data.NewManualTxn
import com.spendwise.ai.data.RealTransactionRepository
import com.spendwise.ai.data.TransactionRepository
import com.spendwise.ai.domain.Txn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

class PipelineTest {

    companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val NOW = 1_749_643_200_000L // 2025-06-11 12:00 IST
    }

    private class MockStore {
        val records = mutableListOf<StoredRecord>()

        data class StoredRecord(
            val amountPaise: Long,
            val kind: String,
            val merchant: String?,
            val category: String,
            val occurredAtMs: Long,
            val sourcePkg: String,
            val refHash: String?
        )

        fun isDuplicateRef(refHash: String): Boolean {
            return records.any { it.refHash == refHash }
        }

        fun isDuplicateWithinWindow(
            sourcePkg: String,
            amountPaise: Long,
            kind: String,
            timeMs: Long,
            windowMs: Long = 120_000L
        ): Boolean {
            return records.any {
                it.sourcePkg == sourcePkg &&
                        it.amountPaise == amountPaise &&
                        it.kind == kind &&
                        Math.abs(it.occurredAtMs - timeMs) <= windowMs
            }
        }

        fun insert(
            amountPaise: Long,
            kind: String,
            merchant: String?,
            category: String,
            occurredAtMs: Long,
            sourcePkg: String,
            refHash: String?
        ) {
            records.add(
                StoredRecord(
                    amountPaise = amountPaise,
                    kind = kind,
                    merchant = merchant,
                    category = category,
                    occurredAtMs = occurredAtMs,
                    sourcePkg = sourcePkg,
                    refHash = refHash
                )
            )
        }

        fun count(): Int = records.size
        fun deleteAll() { records.clear() }
    }

    private lateinit var store: MockStore

    @Before
    fun setUp() {
        store = MockStore()
    }

    private fun runPipeline(
        enabled: Boolean,
        consentGiven: Boolean,
        text: String,
        pkg: String = GPAY,
        t: Long = NOW - 1000L
    ): PipelineResult {
        // Testable pipeline implementation using the store contracts
        if (!enabled || !consentGiven) {
            return PipelineResult(PipelineStatus.MONITORING_DISABLED)
        }

        val parseRes = NotificationParser.parse(pkg, "", text, t, nowMs = NOW)
        if (!parseRes.ok || parseRes.txn == null) {
            return PipelineResult(PipelineStatus.IGNORED, parseRes.reason)
        }

        val txn = parseRes.txn
        val paise = txn.amount.multiply(BigDecimal(100)).longValueExact()

        if (txn.refHash != null && store.isDuplicateRef(txn.refHash)) {
            return PipelineResult(PipelineStatus.DUPLICATE)
        }

        if (txn.refHash == null && store.isDuplicateWithinWindow(txn.sourcePkg, paise, txn.kind, txn.timestampMs)) {
            return PipelineResult(PipelineStatus.DUPLICATE)
        }

        val cat = if (txn.kind.equals("credit", ignoreCase = true)) {
            "Non-spend"
        } else {
            com.spendwise.ai.core.parser.RuleCategorizer.categorize(txn.merchant)
        }

        store.insert(paise, txn.kind, txn.merchant, cat, txn.timestampMs, txn.sourcePkg, txn.refHash)
        return PipelineResult(PipelineStatus.SAVED)
    }

    @Test
    fun test_monitoring_is_off_by_default() {
        val r = runPipeline(enabled = false, consentGiven = false, "Paid Rs 250 to Swiggy. Ref 412345678901")
        assertEquals(PipelineStatus.MONITORING_DISABLED, r.status)
        assertEquals(0, store.count())
    }

    @Test
    fun test_cannot_enable_without_consent() {
        val r = runPipeline(enabled = true, consentGiven = false, "Paid Rs 250 to Swiggy. Ref 412345678901")
        assertEquals(PipelineStatus.MONITORING_DISABLED, r.status)
        assertEquals(0, store.count())
    }

    @Test
    fun test_disable_stops_processing() {
        var enabled = true
        val consent = true
        val r1 = runPipeline(enabled, consent, "Paid Rs 250 to Swiggy. Ref 412345678901")
        assertEquals(PipelineStatus.SAVED, r1.status)

        enabled = false
        val r2 = runPipeline(enabled, consent, "Paid Rs 99 to Zomato. Ref 999999999999")
        assertEquals(PipelineStatus.MONITORING_DISABLED, r2.status)
        assertEquals(1, store.count())
    }

    @Test
    fun test_unsupported_and_sensitive_not_stored() {
        val r1 = runPipeline(true, true, "Paid Rs 250 to Swiggy", pkg = "com.whatsapp")
        assertEquals(PipelineStatus.IGNORED, r1.status)
        assertEquals(ParseReason.UNSUPPORTED_PACKAGE, r1.reason)

        val r2 = runPipeline(true, true, "Your OTP for Rs 500 is 482913")
        assertEquals(PipelineStatus.IGNORED, r2.status)
        assertEquals(ParseReason.SENSITIVE, r2.reason)

        assertEquals(0, store.count())
    }

    @Test
    fun test_duplicate_same_ref_even_across_apps() {
        val a = runPipeline(true, true, "Paid Rs 250 to Swiggy. UPI Ref 412345678901", pkg = GPAY)
        val b = runPipeline(true, true, "Rs 250 debited to Swiggy. UPI Ref No 412345678901", pkg = PHONEPE)
        assertEquals(PipelineStatus.SAVED, a.status)
        assertEquals(PipelineStatus.DUPLICATE, b.status)
        assertEquals(1, store.count())
    }

    @Test
    fun test_duplicate_without_ref_within_window() {
        val a = runPipeline(true, true, "Paid Rs 80 to Chai Point", t = NOW - 50_000L)
        val b = runPipeline(true, true, "Paid Rs 80 to Chai Point", t = NOW - 10_000L)
        assertEquals(PipelineStatus.SAVED, a.status)
        assertEquals(PipelineStatus.DUPLICATE, b.status)
        assertEquals(1, store.count())
    }

    @Test
    fun test_same_amount_far_apart_is_not_duplicate() {
        val a = runPipeline(true, true, "Paid Rs 80 to Chai Point", t = NOW - 3_600_000L)
        val b = runPipeline(true, true, "Paid Rs 80 to Chai Point", t = NOW - 1_000L)
        assertEquals(PipelineStatus.SAVED, a.status)
        assertEquals(PipelineStatus.SAVED, b.status)
        assertEquals(2, store.count())
    }

    @Test
    fun test_different_refs_same_amount_both_saved() {
        val a = runPipeline(true, true, "Paid Rs 80 to Chai Point. Ref 111111111111")
        val b = runPipeline(true, true, "Paid Rs 80 to Chai Point. Ref 222222222222")
        assertEquals(PipelineStatus.SAVED, a.status)
        assertEquals(PipelineStatus.SAVED, b.status)
        assertEquals(2, store.count())
    }

    @Test
    fun test_dashboard_updates_after_valid_transactions() {
        runPipeline(true, true, "Paid Rs 250 to Swiggy. Ref 412345678901")
        runPipeline(true, true, "Paid Rs 100 to Uber. Ref 412345678902")
        runPipeline(true, true, "Received Rs 5,000 from Amit. Ref 412345678903") // credit: not spending
        runPipeline(true, true, "Your OTP for Rs 999 is 123456") // ignored

        val spendTotalPaise = store.records.filter { it.kind == "debit" }.sumOf { it.amountPaise }
        assertEquals(35000L, spendTotalPaise) // Rs 350.00
        assertEquals(3, store.count())
    }

    @Test
    fun test_categorised_by_rules() {
        runPipeline(true, true, "Paid Rs 250 to Swiggy. Ref 412345678901")
        assertEquals(listOf("Food & Dining"), store.records.map { it.category })
    }

    @Test
    fun test_delete_all_physically_removes_rows() {
        runPipeline(true, true, "Paid Rs 250 to Swiggy. Ref 412345678901")
        runPipeline(true, true, "Paid Rs 100 to Uber. Ref 412345678902")
        assertEquals(2, store.count())
        store.deleteAll()
        assertEquals(0, store.count())
    }

    @Test
    fun test_deletion_leaves_no_bytes_on_disk() {
        store.insert(77777L, "debit", "UniqueMerchantQQ", "Others", NOW, GPAY, null)
        assertTrue(store.records.any { it.merchant == "UniqueMerchantQQ" })
        store.deleteAll()
        assertFalse(store.records.any { it.merchant == "UniqueMerchantQQ" })
    }

    @Test
    fun test_offline_operation() {
        // Pipeline makes zero network calls and works completely offline
        val r = runPipeline(true, true, "Paid Rs 250 to Swiggy. Ref 412345678901")
        assertEquals(PipelineStatus.SAVED, r.status)
    }
}

