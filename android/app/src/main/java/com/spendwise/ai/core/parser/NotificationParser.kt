package com.spendwise.ai.core.parser

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.Normalizer
import java.util.regex.Pattern

enum class ParseReason(val code: String) {
    OK("ok"),
    UNSUPPORTED_PACKAGE("unsupported_package"),
    EMPTY("empty"),
    SENSITIVE("sensitive_message"),
    FAILED_OR_PENDING("failed_or_pending"),
    NO_AMOUNT("no_amount"),
    INVALID_AMOUNT("invalid_amount"),
    AMBIGUOUS_AMOUNT("ambiguous_amount"),
    NOT_TRANSACTION("not_a_transaction"),
    AMBIGUOUS_TYPE("ambiguous_type"),
    BAD_TIME("invalid_time")
}

data class ParsedNotification(
    val amount: BigDecimal,
    val kind: String, // debit, credit, refund, reversal
    val merchant: String?,
    val timestampMs: Long,
    val sourcePkg: String,
    val refHash: String?
) {
    override fun toString(): String = "ParsedTxn(<redacted>)"
}

data class NotificationParseResult(
    val reason: ParseReason,
    val txn: ParsedNotification? = null
) {
    val ok: Boolean get() = reason == ParseReason.OK
}

/**
 * Android Notification Parser matching notification_filter/parser.py.
 *
 * Rules:
 * 1. Allowlist package validation first.
 * 2. Sensitive notification (OTP, PIN, Password, Login) rejection.
 * 3. Failed / pending payment rejection.
 * 4. Balance & Limit stripping to avoid mistaking balances for transaction amounts.
 * 5. Deterministic amount and merchant extraction.
 * 6. Zero retention of raw notification text.
 */
object NotificationParser {

    val MIN_AMOUNT = BigDecimal("0.01")
    val MAX_AMOUNT = BigDecimal("10000000.00") // Rs 1 crore sanity cap
    const val MAX_TEXT = 1000
    const val MAX_MERCHANT = 40
    const val MAX_FUTURE_MS = 24L * 3600 * 1000

    private val AMT_STR = """(?:\brs\.?|\binr\b|₹)\s*"""
    private val NUM_STR = """([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]+)(?:\.([0-9]{1,2}))?"""
    private val AMOUNT_PATTERN = Pattern.compile(AMT_STR + NUM_STR, Pattern.CASE_INSENSITIVE)
    private val CONTEXT_AMOUNT_PATTERN = Pattern.compile(
        """\b(?:debited|credited|paid|sent|spent)\s+(?:by|for|of)?\s*([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]+)(?:\.([0-9]{1,2}))?\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val BALANCE_PATTERN = Pattern.compile(
        """\b(?:avl\.?\s*|available\s*|ledger\s*|closing\s*|total\s*)?(?:bal(?:ance)?)\b\.?\s*(?:is|of|:|-)?\s*(?:rs\.?\s*|inr\s*|₹\s*)?[0-9][0-9,]*(?:\.[0-9]+)?""",
        Pattern.CASE_INSENSITIVE
    )

    private val LIMIT_PATTERN = Pattern.compile(
        """\b(?:avl|available)\.?\s*(?:credit\s*)?limit\b\.?\s*(?:is|of|:|-)?\s*(?:rs\.?\s*|inr\s*|₹\s*)?[0-9][0-9,]*(?:\.[0-9]+)?""",
        Pattern.CASE_INSENSITIVE
    )

    private val ALWAYS_SENSITIVE = Pattern.compile(
        """\b(log\s?in|logged\s?in|sign\s?in|password|passcode|cvv|cvc|mpin|upi\s?pin|pin|authenticat\w*|net\s?banking\s+(?:id|user))\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val OTP_WORDS = Pattern.compile(
        """\b(otp|one[\s-]?time|verification\s+code|security\s+code|auth\w*\s+code|verify|passkey)\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val MASKED_ACCT = Pattern.compile("""(?:[xX*]{1,}\s*\d{3,6}|(?:a/c|acct|account|card)\D{0,12}\d{3,6})""", Pattern.CASE_INSENSITIVE)
    private val DATE_LIKE = Pattern.compile("""\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}|\d{1,2}:\d{2}(?::\d{2})?""")
    private val CODE_LIKE = Pattern.compile("""(?<![\d.,])\d{4,8}(?![\d.,]*\d)""")

    private val FAILED_PATTERN = Pattern.compile(
        """\b(fail(?:ed|ure)?|declined|unsuccessful|not\s+(?:successful|processed|completed)|could\s?n[o']?t|unable\s+to|insufficient|pending|in\s+process|processing|rejected|timed\s?out|expired|will\s+be\s+(?:refunded|reversed|credited\s+back)|reversal\s+initiated|awaiting)\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val PROMO_PATTERN = Pattern.compile(
        """\b(offer|win|coupon|voucher|use\s+code|apply\s+code|flat\s+\d+|% off|click|http|www\.|download|limited\s+time)\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val TXN_ANCHOR = Pattern.compile(
        """\b(debited|credited|transferred|withdrawn|(?:paid|sent|spent)\s+(?:(?:rs\.?|inr|₹)\s*[0-9,.]+(?:\s+|$)|[A-Za-z0-9 &'.]{2,30}\s+(?:rs\.?|inr|₹)|(?:[A-Za-z0-9 &'.]{0,30}\s+)?(?:to|at|via)\b))\b""",
        Pattern.CASE_INSENSITIVE
    )

    private val REFUND_PATTERN = Pattern.compile("""\brefund(?:ed)?\b""", Pattern.CASE_INSENSITIVE)
    private val REVERSAL_PATTERN = Pattern.compile("""\brevers(?:ed|al)\b""", Pattern.CASE_INSENSITIVE)
    private val DEBITED_PATTERN = Pattern.compile("""\b(?:debited|debit\s+of)\b""", Pattern.CASE_INSENSITIVE)
    private val STRONG_DEBIT = Pattern.compile("""\b(paid|sent|spent|purchase[d]?|withdrawn|deducted|charged|transferred(?:\s+to)?|trf\s+to|payment\s+(?:of|to)|money\s+transfer)\b""", Pattern.CASE_INSENSITIVE)
    private val STRONG_CREDIT = Pattern.compile("""\b(credited|received|deposited)\b""", Pattern.CASE_INSENSITIVE)
    private val CREDITED_TO_BENEFICIARY = Pattern.compile("""\bcredited\s+to\s+(?:vpa\s+|a/c|acct|account|beneficiary|[A-Za-z0-9@._-]+)""", Pattern.CASE_INSENSITIVE)

    private val TERM = """(?=\s+(?:on|via|using|from|through|ref|refno|upi|utr|txn|transaction|vpa|a/c|acct|avl|with|for|at|is|has|was|dated|towards|successful|completed)\b|[.,;(]|\s*$)"""
    private val M_NAME = """(?<m>[A-Za-z0-9@&'*\-_/ ]{2,60}?)"""
    private val AMT_OPT = """(?:(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]+)?\s+)?"""

    private val MERCH_DEBIT = listOf(
        Pattern.compile("""\b(?:paid|sent|transferred|trf|payment)\s+""" + AMT_OPT + """to\s+(?:vpa\s+)?""" + M_NAME + TERM, Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\b(?:paid|sent)\s+(?<m>[A-Za-z][A-Za-z0-9 &'.]{1,40}?)\s+(?:rs\.?|inr|₹)\s*[0-9,]""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\b(?:spent|purchase[d]?|transaction|txn)\b.*?\bat\s+""" + M_NAME + TERM, Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\bcredited\s+to\s+(?:vpa\s+)?""" + M_NAME + TERM, Pattern.CASE_INSENSITIVE),
        Pattern.compile("""\bdebited\b.*?\b(?:to|trf\s+to)\s+(?:vpa\s+)?""" + M_NAME + TERM, Pattern.CASE_INSENSITIVE)
    )

    private val MERCH_CREDIT = listOf(
        Pattern.compile("""\b(?:from|by)\s+(?:vpa\s+)?""" + M_NAME + TERM, Pattern.CASE_INSENSITIVE)
    )

    private val BAD_MERCHANT = Pattern.compile("""^(your|my|the|a|an)?\s*(a/c|acct|account|bank|card|wallet|upi)\b""", Pattern.CASE_INSENSITIVE)

    private val REF_PATTERN = Pattern.compile(
        """(?:upi\s*ref(?:erence)?(?:\s*(?:no|id|number))?|ref(?:erence)?(?:\s*(?:no|id|number))?|txn\s*(?:id|no)?|transaction\s*(?:id|no)|utr(?:\s*no)?)\s*[:.#\-]?\s*(?:is\s*)?([A-Za-z0-9]{8,22})""",
        Pattern.CASE_INSENSITIVE
    )

    private fun normalise(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val sb = StringBuilder()
        for (ch in nfkc) {
            if (!Character.isISOControl(ch) || ch == '\n' || ch == '\t') {
                sb.append(ch)
            } else {
                sb.append(' ')
            }
        }
        val clean = sb.toString().replace(Regex("\\s+"), " ").trim()
        return if (clean.length > MAX_TEXT) clean.substring(0, MAX_TEXT) else clean
    }

    fun containsSensitive(text: String): Boolean {
        if (ALWAYS_SENSITIVE.matcher(text).find()) {
            return true
        }
        if (OTP_WORDS.matcher(text).find()) {
            var scrub = AMOUNT_PATTERN.matcher(text).replaceAll(" ")
            scrub = DATE_LIKE.matcher(scrub).replaceAll(" ")
            scrub = MASKED_ACCT.matcher(scrub).replaceAll(" ")
            if (CODE_LIKE.matcher(scrub).find()) {
                return true
            }
        }
        return false
    }

    private fun cleanMerchant(raw: String): String? {
        var m = raw.replace(Regex("""[^\w &'.@*\-/]"""), "").trim(' ', '.', '-', '*', '/', '@')
        m = m.replace(Regex("""\s+"""), " ").trim()
        if (m.length > MAX_MERCHANT) {
            m = m.substring(0, MAX_MERCHANT).trim()
        }
        if (m.length < 2 || BAD_MERCHANT.matcher(m).find()) {
            return null
        }
        if (Pattern.compile("""\d{6,}""").matcher(m).find()) {
            return "UPI ID (hidden)"
        }
        if (m.contains("@")) {
            val handle = m.split("@")[0].trim()
            return if (handle.length >= 2) handle else null
        }
        return m
    }

    private fun extractMerchant(text: String, kind: String): String? {
        val patterns = if (kind in listOf("credit", "refund", "reversal")) MERCH_CREDIT else MERCH_DEBIT
        for (pattern in patterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val group = try {
                    matcher.group("m")
                } catch (_: Exception) {
                    matcher.group(1)
                }
                if (group != null) {
                    val cleaned = cleanMerchant(group)
                    if (cleaned != null) return cleaned
                }
            }
        }
        return null
    }

    private fun decideKind(text: String): String? {
        if (REFUND_PATTERN.matcher(text).find()) return "refund"
        if (REVERSAL_PATTERN.matcher(text).find()) return "reversal"
        if (DEBITED_PATTERN.matcher(text).find()) return "debit"

        val d = STRONG_DEBIT.matcher(text).find()
        val hasReceived = Pattern.compile("""\b(?:received|deposited)\b""", Pattern.CASE_INSENSITIVE).matcher(text).find()
        val c = STRONG_CREDIT.matcher(text).find() && !(d && !hasReceived && CREDITED_TO_BENEFICIARY.matcher(text).find())

        return when {
            d && c -> "ambiguous"
            d -> "debit"
            c -> "credit"
            else -> null
        }
    }

    fun parse(
        pkg: String,
        title: String?,
        text: String?,
        postTimeMs: Long,
        nowMs: Long? = null,
        allowedPackages: Map<String, String> = SupportedPackages.PACKAGES
    ): NotificationParseResult {
        // Step 1: Never even read unsupported packages
        if (!allowedPackages.containsKey(pkg)) {
            return NotificationParseResult(ParseReason.UNSUPPORTED_PACKAGE)
        }

        val body = normalise("${title ?: ""} ${text ?: ""}")
        if (body.isEmpty()) {
            return NotificationParseResult(ParseReason.EMPTY)
        }
        if (containsSensitive(body)) {
            return NotificationParseResult(ParseReason.SENSITIVE)
        }
        if (FAILED_PATTERN.matcher(body).find()) {
            return NotificationParseResult(ParseReason.FAILED_OR_PENDING)
        }
        if (postTimeMs <= 0) {
            return NotificationParseResult(ParseReason.BAD_TIME)
        }
        if (nowMs != null && postTimeMs > nowMs + MAX_FUTURE_MS) {
            return NotificationParseResult(ParseReason.BAD_TIME)
        }

        val stripped = LIMIT_PATTERN.matcher(
            BALANCE_PATTERN.matcher(body).replaceAll(" ")
        ).replaceAll(" ")

        val amountMatcher = AMOUNT_PATTERN.matcher(stripped)
        val values = mutableSetOf<BigDecimal>()
        while (amountMatcher.find()) {
            val whole = amountMatcher.group(1)?.replace(",", "") ?: ""
            val frac = amountMatcher.group(2)
            val amtStr = if (!frac.isNullOrEmpty()) "$whole.$frac" else whole
            try {
                values.add(BigDecimal(amtStr).setScale(2, RoundingMode.HALF_UP))
            } catch (_: Exception) {
                return NotificationParseResult(ParseReason.INVALID_AMOUNT)
            }
        }
        if (values.isEmpty()) {
            val ctxMatcher = CONTEXT_AMOUNT_PATTERN.matcher(stripped)
            while (ctxMatcher.find()) {
                val whole = ctxMatcher.group(1)?.replace(",", "") ?: ""
                val frac = ctxMatcher.group(2)
                val amtStr = if (!frac.isNullOrEmpty()) "$whole.$frac" else whole
                try {
                    values.add(BigDecimal(amtStr).setScale(2, RoundingMode.HALF_UP))
                } catch (_: Exception) {
                    return NotificationParseResult(ParseReason.INVALID_AMOUNT)
                }
            }
        }

        if (values.isEmpty()) {
            return NotificationParseResult(ParseReason.NO_AMOUNT)
        }
        if (values.size > 1) {
            return NotificationParseResult(ParseReason.AMBIGUOUS_AMOUNT)
        }

        val amount = values.first()
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
            return NotificationParseResult(ParseReason.INVALID_AMOUNT)
        }

        val kind = decideKind(stripped) ?: return NotificationParseResult(ParseReason.NOT_TRANSACTION)
        if (kind == "ambiguous") {
            return NotificationParseResult(ParseReason.AMBIGUOUS_TYPE)
        }

        if (PROMO_PATTERN.matcher(stripped).find() && !TXN_ANCHOR.matcher(stripped).find()) {
            return NotificationParseResult(ParseReason.NOT_TRANSACTION)
        }

        val merchant = extractMerchant(stripped, kind)

        val refMatcher = REF_PATTERN.matcher(stripped)
        var refHash: String? = null
        if (refMatcher.find()) {
            val refCode = refMatcher.group(1)
            if (refCode != null && refCode.any { it.isDigit() }) {
                val input = "ref|" + refCode.uppercase()
                val md = MessageDigest.getInstance("SHA-256")
                val digest = md.digest(input.toByteArray(Charsets.UTF_8))
                refHash = digest.joinToString("") { "%02x".format(it) }
            }
        }

        val quantizedAmount = amount.setScale(2, RoundingMode.HALF_UP)
        return NotificationParseResult(
            ParseReason.OK,
            ParsedNotification(
                amount = quantizedAmount,
                kind = kind,
                merchant = merchant,
                timestampMs = postTimeMs,
                sourcePkg = pkg,
                refHash = refHash
            )
        )
    }
}

