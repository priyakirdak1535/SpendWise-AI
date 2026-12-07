import unittest
from decimal import Decimal as Dm

from notification_filter.parser import Reason, SUPPORTED_PACKAGES, parse_notification

GPAY = "com.google.android.apps.nbu.paisa.user"
PHONEPE = "com.phonepe.app"
NOW = 1_760_000_000_000
T = NOW - 60_000


def P(text, pkg=GPAY, title="", t=T):
    return parse_notification(pkg, title, text, t, now_ms=NOW)


class ParserTests(unittest.TestCase):
    # ---------------------------------------------------------- happy paths
    def test_upi_paid(self):
        r = P("Paid Rs.250.00 to Swiggy on 12 Mar. UPI Ref 412345678901. Avl Bal Rs 5,000")
        self.assertTrue(r.ok)
        self.assertEqual((r.txn.amount, r.txn.kind, r.txn.merchant), (Dm("250.00"), "debit", "Swiggy"))
        self.assertIsNotNone(r.txn.ref_hash)

    def test_bank_debit_credited_to_vpa(self):
        r = P("Rs 1,250.50 debited from A/c XX1234 on 12-03-25 and credited to VPA zomato@okaxis. UPI Ref No 998877665544")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("1250.50"))
        self.assertEqual(r.txn.kind, "debit")
        self.assertEqual(r.txn.merchant, "zomato")

    def test_indian_number_format_and_rupee_symbol(self):
        r = P("₹1,25,000 paid to Landlord Sharma. Ref 123456789012", pkg=PHONEPE)
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("125000.00"))

    def test_credit_received(self):
        r = P("Received Rs 4,000 from Rahul Verma. UPI Ref 556677889900")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.kind, "credit")
        self.assertEqual(r.txn.merchant, "Rahul Verma")

    def test_refund(self):
        r = P("Refund of Rs 499 from Myntra credited to your account. Ref 778899001122")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.kind, "refund")

    def test_reversal(self):
        r = P("Rs 300 reversed to your account for txn ref 112233445566")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.kind, "reversal")

    def test_merchant_optional(self):
        r = P("Rs 90 debited from your account. UPI Ref 100200300400")
        self.assertTrue(r.ok)
        self.assertIsNone(r.txn.merchant)

    def test_balance_not_mistaken_for_amount(self):
        r = P("Rs 100 debited. Avl Bal: Rs 9,999.00")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("100.00"))

    def test_phone_number_vpa_is_masked(self):
        r = P("Paid Rs 50 to 9876543210@ybl. UPI Ref 100200300400")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.merchant, "UPI ID (hidden)")

    def test_title_and_text_combined(self):
        r = P("to Chai Point on 3 Jan", title="Payment successful: Paid Rs 60")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.merchant, "Chai Point")

    # ---------------------------------------------------- unsupported / sensitive
    def test_unsupported_package_rejected_without_parsing(self):
        r = P("Paid Rs 250 to Swiggy", pkg="com.whatsapp")
        self.assertEqual(r.reason, Reason.UNSUPPORTED_PACKAGE)
        self.assertIsNone(r.txn)

    def test_allowlist_is_enforced_even_for_lookalikes(self):
        r = P("Paid Rs 250 to Swiggy", pkg="com.phonepe.app.fake")
        self.assertEqual(r.reason, Reason.UNSUPPORTED_PACKAGE)

    def test_otp_rejected(self):
        for msg in ["Your OTP for payment of Rs 500 to Amazon is 482913. Do not share.",
                    "482913 is your one time password for txn of Rs 1,000",
                    "Use verification code 7391 to approve Rs 250 payment",
                    "OTP: 123456 valid for 10 mins. Rs 999 debit pending"]:
            self.assertEqual(P(msg).reason, Reason.SENSITIVE, msg)

    def test_pin_password_login_cvv_rejected(self):
        for msg in ["Your UPI PIN was changed. Rs 0 charged",
                    "New login to your account detected. Paid Rs 10",
                    "Your password is reset. Rs 100 debited",
                    "CVV 123 used for Rs 500 payment",
                    "Enter MPIN to authorise Rs 700 payment",
                    "Authentication required for Rs 800 payment"]:
            self.assertEqual(P(msg).reason, Reason.SENSITIVE, msg)

    def test_legit_alert_with_do_not_share_boilerplate_is_kept(self):
        r = P("Rs 450 debited from A/c XX4321 to Zomato. UPI Ref 998877665544. Never share OTP with anyone.")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("450.00"))

    def test_masked_account_digits_not_mistaken_for_otp_code(self):
        r = P("OTP never shared. Rs 450 debited from A/c XX4321 to Zomato. Ref 998877665544")
        self.assertTrue(r.ok)

    # ---------------------------------------------------- failed / ambiguous / invalid
    def test_failed_pending_declined_rejected(self):
        for msg in ["Payment of Rs 300 failed. Amount will be refunded",
                    "Your transaction of Rs 100 is pending",
                    "Rs 700 payment declined by bank",
                    "Transaction unsuccessful for Rs 90",
                    "Insufficient balance for Rs 400 payment"]:
            self.assertEqual(P(msg).reason, Reason.FAILED_OR_PENDING, msg)

    def test_zero_and_oversized_amounts_rejected(self):
        self.assertEqual(P("Rs 0.00 debited to X").reason, Reason.INVALID_AMOUNT)
        self.assertEqual(P("Rs 99,99,99,99,999 debited to X").reason, Reason.INVALID_AMOUNT)

    def test_negative_amount_not_parsed(self):
        self.assertEqual(P("Rs -500 debited to X").reason, Reason.NO_AMOUNT)

    def test_two_different_amounts_is_ambiguous(self):
        self.assertEqual(P("Paid Rs 100 to A and Rs 200 to B").reason, Reason.AMBIGUOUS_AMOUNT)

    def test_same_amount_repeated_is_fine(self):
        self.assertTrue(P("Paid Rs 100 to Swiggy. Total Rs 100").ok)

    def test_missing_amount(self):
        self.assertEqual(P("You paid Swiggy on 12 Mar").reason, Reason.NO_AMOUNT)

    def test_no_transaction_verb(self):
        self.assertEqual(P("Your bill of Rs 500 is due on 5 June").reason, Reason.NOT_TRANSACTION)

    def test_promotional_rejected(self):
        self.assertIn(P("Get flat Rs 100 cashback offer. Click http://x.co to claim").reason,
                      (Reason.NOT_TRANSACTION, Reason.NO_AMOUNT))
        self.assertEqual(P("Win Rs 5000 voucher! Limited time offer, you were paid before").reason,
                         Reason.NOT_TRANSACTION)

    def test_ambiguous_direction_rejected(self):
        self.assertEqual(P("Rs 500 paid by Amit, received by Raj").reason, Reason.AMBIGUOUS_TYPE)

    def test_empty_and_none_text(self):
        self.assertEqual(parse_notification(GPAY, None, None, T, now_ms=NOW).reason, Reason.EMPTY)
        self.assertEqual(P("   ").reason, Reason.EMPTY)

    def test_bad_timestamps(self):
        self.assertEqual(P("Paid Rs 5 to X", t=0).reason, Reason.BAD_TIME)
        self.assertEqual(P("Paid Rs 5 to X", t=NOW + 3 * 86_400_000).reason, Reason.BAD_TIME)

    def test_hostile_input_does_not_crash(self):
        for s in ["Rs " + "9" * 5000, "\x00\x01\x02 Rs 5 paid", "₹" * 2000, "Rs 5 paid to " + "A" * 10000,
                  "paid " * 5000, "Rs 5,,,,,,5 paid"]:
            r = P(s)
            self.assertIn(r.reason, list(Reason))

    def test_raw_text_not_retained_in_result(self):
        r = P("Paid Rs 250 to Swiggy. UPI Ref 412345678901. secret-marker-xyz")
        self.assertTrue(r.ok)
        blob = repr(r.txn) + str(vars(r.txn))
        self.assertNotIn("secret-marker-xyz", blob)
        self.assertNotIn("412345678901", blob)      # only the hash of the reference is kept
        self.assertEqual(repr(r.txn), "ParsedTxn(<redacted>)")

    def test_merchant_length_capped(self):
        r = P("Paid Rs 5 to " + "Abcdefgh " * 30 + "on 1 Jan")
        if r.ok and r.txn.merchant:
            self.assertLessEqual(len(r.txn.merchant), 40)

    def test_sbi_sms_debited_by_without_rs_and_trf_to(self):
        sms = "Dear UPI user A/c X1234 debited by 100.0 on date 07Dec26 trf to RAHUL SHARMA Refno 634123456789"
        r = P(sms, pkg="com.google.android.apps.messaging", title="AD-SBIBNK")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("100.00"))
        self.assertEqual(r.txn.kind, "debit")
        self.assertEqual(r.txn.merchant, "RAHUL SHARMA")
        self.assertIsNotNone(r.txn.ref_hash)

    def test_gpay_friend_payment_without_to_before_name(self):
        r = P("Paid Rahul Verma ₹250.00", pkg=GPAY, title="Google Pay")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.amount, Dm("250.00"))
        self.assertEqual(r.txn.kind, "debit")
        self.assertEqual(r.txn.merchant, "Rahul Verma")

    def test_paid_and_credited_to_vpa_is_debit(self):
        r = P("Paid Rs 300.00 and credited to VPA friend@okaxis. Ref 998877665544")
        self.assertTrue(r.ok)
        self.assertEqual(r.txn.kind, "debit")
        self.assertEqual(r.txn.merchant, "friend")

    def test_personal_sms_in_messages_app_ignored(self):
        r = P("Hey bro I will reach in 10 mins", pkg="com.google.android.apps.messaging", title="Amit")
        self.assertFalse(r.ok)

    def test_otp_sms_in_messages_app_rejected_sensitive(self):
        r = P("Your OTP for payment of Rs 500 is 482913", pkg="com.google.android.apps.messaging", title="VM-HDFCBK")
        self.assertEqual(r.reason, Reason.SENSITIVE)


if __name__ == "__main__":
    unittest.main()
