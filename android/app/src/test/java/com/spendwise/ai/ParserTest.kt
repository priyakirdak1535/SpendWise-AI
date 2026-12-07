package com.spendwise.ai

import com.spendwise.ai.core.parser.NotificationParser
import com.spendwise.ai.core.parser.NotificationParseResult
import com.spendwise.ai.core.parser.ParseReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ParserTest {

    companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val NOW = 1_760_000_000_000L
        const val T = NOW - 60_000L

        fun p(
            text: String?,
            pkg: String = GPAY,
            title: String? = "",
            t: Long = T
        ): NotificationParseResult {
            return NotificationParser.parse(pkg, title, text, t, nowMs = NOW)
        }
    }

    // ---------------------------------------------------------- happy paths
    @Test
    fun test_upi_paid() {
        val r = p("Paid Rs.250.00 to Swiggy on 12 Mar. UPI Ref 412345678901. Avl Bal Rs 5,000")
        assertTrue(r.ok)
        val txn = r.txn!!
        assertEquals(BigDecimal("250.00"), txn.amount)
        assertEquals("debit", txn.kind)
        assertEquals("Swiggy", txn.merchant)
        assertNotNull(txn.refHash)
    }

    @Test
    fun test_bank_debit_credited_to_vpa() {
        val r = p("Rs 1,250.50 debited from A/c XX1234 on 12-03-25 and credited to VPA zomato@okaxis. UPI Ref No 998877665544")
        assertTrue(r.ok)
        val txn = r.txn!!
        assertEquals(BigDecimal("1250.50"), txn.amount)
        assertEquals("debit", txn.kind)
        assertEquals("zomato", txn.merchant)
    }

    @Test
    fun test_indian_number_format_and_rupee_symbol() {
        val r = p("₹1,25,000 paid to Landlord Sharma. Ref 123456789012", pkg = PHONEPE)
        assertTrue(r.ok)
        assertEquals(BigDecimal("125000.00"), r.txn!!.amount)
    }

    @Test
    fun test_credit_received() {
        val r = p("Received Rs 4,000 from Rahul Verma. UPI Ref 556677889900")
        assertTrue(r.ok)
        assertEquals("credit", r.txn!!.kind)
        assertEquals("Rahul Verma", r.txn!!.merchant)
    }

    @Test
    fun test_refund() {
        val r = p("Refund of Rs 499 from Myntra credited to your account. Ref 778899001122")
        assertTrue(r.ok)
        assertEquals("refund", r.txn!!.kind)
    }

    @Test
    fun test_reversal() {
        val r = p("Rs 300 reversed to your account for txn ref 112233445566")
        assertTrue(r.ok)
        assertEquals("reversal", r.txn!!.kind)
    }

    @Test
    fun test_merchant_optional() {
        val r = p("Rs 90 debited from your account. UPI Ref 100200300400")
        assertTrue(r.ok)
        assertNull(r.txn!!.merchant)
    }

    @Test
    fun test_balance_not_mistaken_for_amount() {
        val r = p("Rs 100 debited. Avl Bal: Rs 9,999.00")
        assertTrue(r.ok)
        assertEquals(BigDecimal("100.00"), r.txn!!.amount)
    }

    @Test
    fun test_phone_number_vpa_is_masked() {
        val r = p("Paid Rs 50 to 9876543210@ybl. UPI Ref 100200300400")
        assertTrue(r.ok)
        assertEquals("UPI ID (hidden)", r.txn!!.merchant)
    }

    @Test
    fun test_title_and_text_combined() {
        val r = p("to Chai Point on 3 Jan", title = "Payment successful: Paid Rs 60")
        assertTrue(r.ok)
        assertEquals("Chai Point", r.txn!!.merchant)
    }

    // ---------------------------------------------------- unsupported / sensitive
    @Test
    fun test_unsupported_package_rejected_without_parsing() {
        val r = p("Paid Rs 250 to Swiggy", pkg = "com.whatsapp")
        assertEquals(ParseReason.UNSUPPORTED_PACKAGE, r.reason)
        assertNull(r.txn)
    }

    @Test
    fun test_allowlist_is_enforced_even_for_lookalikes() {
        val r = p("Paid Rs 250 to Swiggy", pkg = "com.phonepe.app.fake")
        assertEquals(ParseReason.UNSUPPORTED_PACKAGE, r.reason)
    }

    @Test
    fun test_otp_rejected() {
        val msgs = listOf(
            "Your OTP for payment of Rs 500 to Amazon is 482913. Do not share.",
            "482913 is your one time password for txn of Rs 1,000",
            "Use verification code 7391 to approve Rs 250 payment",
            "OTP: 123456 valid for 10 mins. Rs 999 debit pending"
        )
        for (msg in msgs) {
            assertEquals(msg, ParseReason.SENSITIVE, p(msg).reason)
        }
    }

    @Test
    fun test_pin_password_login_cvv_rejected() {
        val msgs = listOf(
            "Your UPI PIN was changed. Rs 0 charged",
            "New login to your account detected. Paid Rs 10",
            "Your password is reset. Rs 100 debited",
            "CVV 123 used for Rs 500 payment",
            "Enter MPIN to authorise Rs 700 payment",
            "Authentication required for Rs 800 payment"
        )
        for (msg in msgs) {
            assertEquals(msg, ParseReason.SENSITIVE, p(msg).reason)
        }
    }

    @Test
    fun test_legit_alert_with_do_not_share_boilerplate_is_kept() {
        val r = p("Rs 450 debited from A/c XX4321 to Zomato. UPI Ref 998877665544. Never share OTP with anyone.")
        assertTrue(r.ok)
        assertEquals(BigDecimal("450.00"), r.txn!!.amount)
    }

    @Test
    fun test_masked_account_digits_not_mistaken_for_otp_code() {
        val r = p("OTP never shared. Rs 450 debited from A/c XX4321 to Zomato. Ref 998877665544")
        assertTrue(r.ok)
    }

    // ---------------------------------------------------- failed / ambiguous / invalid
    @Test
    fun test_failed_pending_declined_rejected() {
        val msgs = listOf(
            "Payment of Rs 300 failed. Amount will be refunded",
            "Your transaction of Rs 100 is pending",
            "Rs 700 payment declined by bank",
            "Transaction unsuccessful for Rs 90",
            "Insufficient balance for Rs 400 payment"
        )
        for (msg in msgs) {
            assertEquals(msg, ParseReason.FAILED_OR_PENDING, p(msg).reason)
        }
    }

    @Test
    fun test_zero_and_oversized_amounts_rejected() {
        assertEquals(ParseReason.INVALID_AMOUNT, p("Rs 0.00 debited to X").reason)
        assertEquals(ParseReason.INVALID_AMOUNT, p("Rs 99,99,99,99,999 debited to X").reason)
    }

    @Test
    fun test_negative_amount_not_parsed() {
        assertEquals(ParseReason.NO_AMOUNT, p("Rs -500 debited to X").reason)
    }

    @Test
    fun test_two_different_amounts_is_ambiguous() {
        assertEquals(ParseReason.AMBIGUOUS_AMOUNT, p("Paid Rs 100 to A and Rs 200 to B").reason)
    }

    @Test
    fun test_same_amount_repeated_is_fine() {
        assertTrue(p("Paid Rs 100 to Swiggy. Total Rs 100").ok)
    }

    @Test
    fun test_missing_amount() {
        assertEquals(ParseReason.NO_AMOUNT, p("You paid Swiggy on 12 Mar").reason)
    }

    @Test
    fun test_no_transaction_verb() {
        assertEquals(ParseReason.NOT_TRANSACTION, p("Your bill of Rs 500 is due on 5 June").reason)
    }

    @Test
    fun test_promotional_rejected() {
        val r1 = p("Get flat Rs 100 cashback offer. Click http://x.co to claim")
        assertTrue(r1.reason == ParseReason.NOT_TRANSACTION || r1.reason == ParseReason.NO_AMOUNT)
        assertEquals(ParseReason.NOT_TRANSACTION, p("Win Rs 5000 voucher! Limited time offer, you were paid before").reason)
    }

    @Test
    fun test_ambiguous_direction_rejected() {
        assertEquals(ParseReason.AMBIGUOUS_TYPE, p("Rs 500 paid by Amit, received by Raj").reason)
    }

    @Test
    fun test_empty_and_none_text() {
        assertEquals(ParseReason.EMPTY, NotificationParser.parse(GPAY, null, null, T, nowMs = NOW).reason)
        assertEquals(ParseReason.EMPTY, p("   ").reason)
    }

    @Test
    fun test_bad_timestamps() {
        assertEquals(ParseReason.BAD_TIME, p("Paid Rs 5 to X", t = 0).reason)
        assertEquals(ParseReason.BAD_TIME, p("Paid Rs 5 to X", t = NOW + 3 * 86_400_000L).reason)
    }

    @Test
    fun test_hostile_input_does_not_crash() {
        val hostile = listOf(
            "Rs " + "9".repeat(5000),
            "\u0000\u0001\u0002 Rs 5 paid",
            "₹".repeat(2000),
            "Rs 5 paid to " + "A".repeat(10000),
            "paid ".repeat(5000),
            "Rs 5,,,,,,5 paid"
        )
        for (s in hostile) {
            val r = p(s)
            assertTrue(r.reason in ParseReason.values())
        }
    }

    @Test
    fun test_raw_text_not_retained_in_result() {
        val r = p("Paid Rs 250 to Swiggy. UPI Ref 412345678901. secret-marker-xyz")
        assertTrue(r.ok)
        val blob = r.txn.toString()
        assertFalse(blob.contains("secret-marker-xyz"))
        assertFalse(blob.contains("412345678901")) // only ref_hash is retained
        assertEquals("ParsedTxn(<redacted>)", r.txn.toString())
    }

    @Test
    fun test_merchant_length_capped() {
        val r = p("Paid Rs 5 to " + "Abcdefgh ".repeat(30) + "on 1 Jan")
        if (r.ok && r.txn?.merchant != null) {
            assertTrue(r.txn!!.merchant!!.length <= 40)
        }
    }

    @Test
    fun test_sbi_sms_debited_by_without_rs_and_trf_to() {
        val sms = "Dear UPI user A/c X1234 debited by 100.0 on date 07Dec26 trf to RAHUL SHARMA Refno 634123456789"
        val r = p(sms, pkg = "com.google.android.apps.messaging", title = "AD-SBIBNK")
        assertTrue(r.ok)
        assertEquals(BigDecimal("100.00"), r.txn!!.amount)
        assertEquals("debit", r.txn!!.kind)
        assertEquals("RAHUL SHARMA", r.txn!!.merchant)
        assertNotNull(r.txn!!.refHash)
    }

    @Test
    fun test_gpay_friend_payment_without_to_before_name() {
        val r = p("Paid Rahul Verma ₹250.00", pkg = GPAY, title = "Google Pay")
        assertTrue(r.ok)
        assertEquals(BigDecimal("250.00"), r.txn!!.amount)
        assertEquals("debit", r.txn!!.kind)
        assertEquals("Rahul Verma", r.txn!!.merchant)
    }

    @Test
    fun test_paid_and_credited_to_vpa_is_debit() {
        val r = p("Paid Rs 300.00 and credited to VPA friend@okaxis. Ref 998877665544")
        assertTrue(r.ok)
        assertEquals("debit", r.txn!!.kind)
        assertEquals("friend", r.txn!!.merchant)
    }

    @Test
    fun test_personal_sms_in_messages_app_is_ignored() {
        val r = p("Hey bro I will reach in 10 mins", pkg = "com.google.android.apps.messaging", title = "Amit")
        assertFalse(r.ok)
    }

    @Test
    fun test_otp_sms_in_messages_app_is_rejected_as_sensitive() {
        val r = p("Your OTP for payment of Rs 500 is 482913", pkg = "com.google.android.apps.messaging", title = "VM-HDFCBK")
        assertEquals(ParseReason.SENSITIVE, r.reason)
    }
}

