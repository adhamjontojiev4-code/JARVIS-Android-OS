package com.adham.jarvis

import android.content.Context
import android.content.Intent

object JarvisSecurity {

    private val blockedKeywords = listOf(
        "bank", "payme", "click", "uzum", "xazna", "apelsin",
        "oson", "paynet", "humo", "uzcard", "kapital", "hamkor",
        "ipak", "infin", "anor", "aloqa", "tenge", "agro", "sqb",
        "wallet", "crypto", "binance", "bybit"
    )

    fun isBankApp(packageName: String, appLabel: String = ""): Boolean {
        val pkg = packageName.lowercase()
        val lbl = appLabel.lowercase()
        return blockedKeywords.any { pkg.contains(it) || lbl.contains(it) }
    }

    fun launchAppFast(context: Context, query: String): String {
        val target = query.lowercase().trim()
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(0)

        for (app in installed) {
            val label = pm.getApplicationLabel(app).toString()
            val pkg = app.packageName

            if (label.lowercase().contains(target) || pkg.lowercase().contains(target)) {
                if (isBankApp(pkg, label)) {
                    return "Xavfsizlik qoidasiga ko'ra bank ilovalariga ($label) kirish taqiqlangan, Adhamjon."
                }
                val launchIntent: Intent? = pm.getLaunchIntentForPackage(pkg)
                return if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    "$label ochilmoqda!"
                } else {
                    "$label ilovasini ochib bo'lmadi."
                }
            }
        }
        return "\"$query\" nomli ilova telefoningizda topilmadi."
    }
}
