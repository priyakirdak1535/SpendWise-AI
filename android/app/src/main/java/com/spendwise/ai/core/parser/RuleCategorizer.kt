package com.spendwise.ai.core.parser

import java.util.regex.Pattern

/**
 * High-precision keyword rules for expense categorisation.
 * Port of ml/rules.py.
 */
object RuleCategorizer {

    val RULES = mapOf(
        "Food & Dining" to listOf(
            "swiggy", "zomato", "domino", "pizza", "mcdonald", "kfc", "burger", "cafe",
            "chai", "restaurant", "biryani", "starbucks", "bakery", "dhaba", "eatfit"
        ),
        "Groceries" to listOf(
            "bigbasket", "blinkit", "zepto", "dmart", "d mart", "reliance smart", "more retail",
            "grocer", "kirana", "instamart", "supermarket", "vegetable", "milk"
        ),
        "Transport" to listOf(
            "uber", "ola", "rapido", "metro", "pmpml", "auto", "cab", "taxi", "bus pass", "fastag"
        ),
        "Fuel" to listOf(
            "petrol", "diesel", "fuel", "hpcl", "bpcl", "indian oil", "iocl", "shell"
        ),
        "Shopping" to listOf(
            "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "decathlon", "lifestyle",
            "croma", "reliance digital"
        ),
        "Bills & Utilities" to listOf(
            "jio", "airtel", "vodafone", "vi prepaid", "bsnl", "electricity", "msedcl",
            "tata power", "gas", "water bill", "broadband", "act fibernet", "recharge", "dth"
        ),
        "Entertainment" to listOf(
            "netflix", "spotify", "hotstar", "bookmyshow", "prime video", "sonyliv", "pvr",
            "inox", "gaana", "youtube"
        ),
        "Health" to listOf(
            "pharmacy", "apollo", "1mg", "pharmeasy", "medplus", "clinic", "hospital", "diagnostic",
            "lab", "dental"
        ),
        "Education" to listOf(
            "udemy", "coursera", "unacademy", "byju", "school", "college", "tuition", "exam fee",
            "books"
        ),
        "Travel" to listOf(
            "makemytrip", "irctc", "redbus", "goibibo", "cleartrip", "indigo", "air india", "hotel",
            "oyo", "airbnb"
        ),
        "Rent & EMI" to listOf(
            "rent", "emi", "loan", "landlord", "housing society", "maintenance"
        )
    )

    private val COMPILED: Map<String, Pattern> = RULES.mapValues { (_, kws) ->
        val joined = kws.joinToString("|") { Pattern.quote(it) }
        Pattern.compile("(?<![a-z0-9])(?:$joined)(?![a-z0-9])", Pattern.CASE_INSENSITIVE)
    }

    fun ruleCategory(merchant: String?): String? {
        if (merchant.isNullOrBlank()) return null
        for ((cat, pattern) in COMPILED) {
            if (pattern.matcher(merchant).find()) {
                return cat
            }
        }
        return null
    }

    fun categorize(merchant: String?): String {
        return ruleCategory(merchant) ?: "Others"
    }
}

