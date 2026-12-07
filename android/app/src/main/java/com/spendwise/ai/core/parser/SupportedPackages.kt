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
        // UPI & Payment Apps
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "com.dreamplug.androidapp" to "CRED",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "money.super.payments" to "super.money",
        "com.naviapp" to "Navi",
        "com.fampay.in" to "FamPay",
        // Major Indian Bank Apps
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.sbi.lotusintouch" to "SBI YONO",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak Bank",
        "com.bankofbaroda.mconnect" to "Bank of Baroda",
        "com.idfcfirstbank.optimus" to "IDFC First Bank",
        "com.canarabank.mobility" to "Canara ai1",
        "com.Version1" to "PNB One",
        // System SMS / Messages Apps (receive bank debit SMS alerts; personal chats/OTPs rejected by parser)
        "com.google.android.apps.messaging" to "Messages (Google)",
        "com.samsung.android.messaging" to "Messages (Samsung)",
        "com.android.mms" to "Messages",
        "com.android.messaging" to "Messaging",
        "com.oneplus.mms" to "Messages (OnePlus)",
        "com.oplus.mms" to "Messages (ColorOS)"
    )

    fun isSupported(pkg: String): Boolean = PACKAGES.containsKey(pkg)
    fun getAppName(pkg: String): String? = PACKAGES[pkg]
}

