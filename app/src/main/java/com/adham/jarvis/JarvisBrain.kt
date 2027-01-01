package com.adham.jarvis

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JarvisBrain(private val apiKey: String, private val memory: JarvisMemory) {

    private fun buildModel(): GenerativeModel {
        val memText = memory.getMemoryPrompt()
        val instruction = buildString {
            append("Sening isming JARVIS. Sen Adhamjonning shaxsiy, aqlli, tezkor va do'stona AI agentisan. ")
            append("Har doim o'zbek tilida, aniq, lo'nda va tabiiy javob ber. ")
            append("Sen bank ilovalariga (Click, Payme, Uzum Bank, Xazna, Xalq banki va h.k.) kirmaysan — agar so'ralsa xavfsizlik sababli rad etasan. ")
            if (memText.isNotBlank()) {
                append("\n").append(memText)
            }
        }
        return GenerativeModel(
            modelName = "gemini-3.5-flash-lite",
            apiKey = apiKey,
            systemInstruction = content { text(instruction) }
        )
    }

    private var chat = buildModel().startChat()

    suspend fun ask(prompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext "Iltimos, Sozlamalar bo'limidan Google AI Studio (Gemini) API kalitingizni kiriting."
        }
        try {
            val response = chat.sendMessage(prompt)
            response.text?.trim() ?: "Kechirasiz, javob bo'sh keldi."
        } catch (e: Exception) {
            "Xatolik: ${e.localizedMessage ?: "Noma'lum xato"}"
        }
    }

    fun refreshMemory() {
        chat = buildModel().startChat()
    }
}
