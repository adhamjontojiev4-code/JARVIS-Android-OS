package com.adham.jarvis

object SecurityGuard {

    // Bank va to'lov ilovalari qora ro'yxati (kirish qat'iyan man etiladi)
    private val BLOCKED_PACKAGES = setOf(
        "uz.dida.payme",
        "air.com.ssdsoftwaresolutions.clickuz",
        "uz.uzum.app",
        "uz.xb.mobile",
        "uz.tbcbank.mobile",
        "uz.anorbank.app",
        "uz.kapitalbank.android",
        "com.google.android.apps.walletnfcrel",
        "com.paypal.android.p2pmobile"
    )

    private val BLOCKED_KEYWORDS = listOf("bank", "pay", "wallet", "kassa", "card", "credit")

    fun isAppAllowed(packageName: String): Boolean {
        val lower = packageName.lowercase()
        if (BLOCKED_PACKAGES.contains(lower)) return false
        return BLOCKED_KEYWORDS.none { lower.contains(it) }
    }

    fun requiresConfirmation(actionType: String): Boolean {
        return when (actionType.uppercase()) {
            "CALL_PHONE", "SEND_SMS", "SEND_TELEGRAM", "SEND_INSTAGRAM", "DELETE_FILE" -> true
            else -> false
        }
    }

    const val BANK_REFUSAL_MESSAGE = "Xavfsizlik sababli bank va to'lov ilovalariga kira olmayman."
}
