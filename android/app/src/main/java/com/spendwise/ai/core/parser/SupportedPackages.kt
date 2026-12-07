package com.spendwise.ai.core.parser

/**
 * Supported payment and banking application packages.
 *
 * NOTE: Package IDs below are best-known public IDs in the Indian market.
 * Per specification, these are treated as UNVERIFIED on hardware and flagged
 * for physical device checking.
 */
object SupportedPackages {
    val PACKAGES: Map<String, String> = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "com.dreamplug.androidapp" to "CRED",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.sbi.lotusintouch" to "SBI YONO",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.axis.mobile" to "Axis Mobile"
    )

    fun isSupported(pkg: String): Boolean = PACKAGES.containsKey(pkg)
    fun getAppName(pkg: String): String? = PACKAGES[pkg]
}

