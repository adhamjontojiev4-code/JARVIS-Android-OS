package com.adham.jarvis

import android.content.Context

class JarvisMemory(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_memory", Context.MODE_PRIVATE)

    fun saveFact(key: String, value: String) {
        val current = getAllFacts().toMutableMap()
        current[key.trim()] = value.trim()
        val serialized = current.entries.joinToString("\n") { "${it.key}::${it.value}" }
        prefs.edit().putString("facts", serialized).apply()
    }

    fun getAllFacts(): Map<String, String> {
        val raw = prefs.getString("facts", "") ?: ""
        if (raw.isBlank()) return emptyMap()
        return raw.lines()
            .mapNotNull { line ->
                val parts = line.split("::", limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else null
            }
            .toMap()
    }

    fun getMemoryPrompt(): String {
        val facts = getAllFacts()
        if (facts.isEmpty()) return ""
        return "Foydalanuvchi haqida eslab qolingan ma'lumotlar:\n" +
            facts.entries.joinToString("\n") { "- ${it.key}: ${it.value}" }
    }

    fun clearAll() {
        prefs.edit().remove("facts").apply()
    }
}
