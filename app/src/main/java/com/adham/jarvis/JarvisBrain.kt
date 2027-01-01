package com.adham.jarvis

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JarvisBrain(private val apiKey: String) {

    private val model = GenerativeModel(
        modelName = "gemini-3.5-flash-lite",
        apiKey = apiKey,
        systemInstruction = content {
            text(
                "Sening isming JARVIS. Sen Adhamjonning shaxsiy, aqlli, do'stona va tezkor AI yordamchisisan. " +
                "Har doim o'zbek tilida, lo'nda, aniq va hurmat bilan javob ber. " +
                "Agar foydalanuvchi biror ilovani ochishni yoki telefonni boshqarishni so'rasa, " +
                "qisqa va ishonch bilan tasdiqla (masalan: 'YouTube ochilmoqda, Adhamjon')."
            )
        }
    )

    private val chat = model.startChat()

    suspend fun ask(prompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext "Iltimos, tepa o'ng tarafdagi Sozlamalar (shesternya) belgisidan Gemini API kalitingizni kiriting."
        }
        try {
            val response = chat.sendMessage(prompt)
            response.text?.trim() ?: "Kechirasiz, javob bo'sh keldi."
        } catch (e: Exception) {
            "Xatolik yuz berdi: ${e.localizedMessage ?: "Noma'lum xato"}"
        }
    }
}
