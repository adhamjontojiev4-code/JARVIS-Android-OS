package com.adham.jarvis

import android.content.Context
import android.content.Intent
import com.google.ai.client.generativeai.GenerativeModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JarvisBrain(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)

    fun getApiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

    fun saveApiKey(key: String) {
        prefs.edit().putString("gemini_api_key", key.trim()).apply()
    }

    // Tezkor mahalliy marshrutizator (Fast Path — 0.1 soniyada bajarish)
    fun tryFastCommand(text: String): String? {
        val lower = text.lowercase()

        // Bank ilovalarini qat'iy bloklash
        val bankWords = listOf("payme", "click", "uzum", "xalq bank", "tbc", "kapital", "anorbank", "bank")
        if (bankWords.any { lower.contains(it) }) {
            return SecurityGuard.BANK_REFUSAL_MESSAGE
        }

        // Ilovalarni ruxsatsiz tez ochish
        val appMap = mapOf(
            "youtube" to "com.google.android.youtube",
            "telegram" to "org.telegram.messenger",
            "instagram" to "com.instagram.android",
            "chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "xarita" to "com.google.android.apps.maps"
        )

        if (lower.contains("och")) {
            for ((name, pkg) in appMap) {
                if (lower.contains(name)) {
                    return if (SecurityGuard.isAppAllowed(pkg)) {
                        launchApp(pkg, name)
                    } else {
                        SecurityGuard.BANK_REFUSAL_MESSAGE
                    }
                }
            }
        }

        // Qo'ng'iroq buyrug'i -> tasdiqlash kartasini chaqiradi
        if (lower.contains("telefon qil") || lower.contains("qo'ng'iroq qil")) {
            return "CONFIRM_CALL:$text"
        }

        return null
    }

    private fun launchApp(packageName: String, appName: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "${appName.replaceFirstChar { it.uppercase() }} ochildi."
        } else {
            "$appName telefonda topilmadi."
        }
    }

    // Murakkab savollar va tahlil uchun Gemini API
    suspend fun askGemini(prompt: String): String = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext "Iltimos, Sozlamalar bo'limidan Google AI Studio (Gemini) API kalitingizni kiriting."
        }

        try {
            val model = GenerativeModel(
                modelName = "gemini-2.5-flash",
                apiKey = apiKey
            )
            val response = model.generateContent(
                "Sen JARVIS — Adhamjonning shaxsiy, tezkor, aqlli va samimiy o'zbek tilidagi AI yordamchisisan. " +
                "Bank ilovalariga hech qachon kirmaysan. Qisqa va aniq javob ber.\nFoydalanuvchi: $prompt"
            )
            response.text ?: "Javob olib bo'lmadi."
        } catch (e: Exception) {
            "Xatolik yuz berdi: ${e.localizedMessage}"
        }
    }
}
