package com.surveyflow.usassistant

import org.json.JSONArray
import org.json.JSONObject

data class LocalSuggestion(
    val questionSnippet: String,
    val recommendedAnswer: String,
    val isAttentionCheck: Boolean,
    val humanWaitSeconds: Int
)

object PersonaBrain {
    private const val FULL_NAME = "Tyler Mitchell"
    private const val AGE = 34
    private const val STATE = "Ohio"
    private const val ZIP = "43215"
    private const val INCOME = "$75,000 - $99,999"
    private val FAVORITE_STORES = listOf("Target", "Costco", "Amazon", "Kroger")

    fun toJson(): JSONObject = JSONObject().apply {
        put("fullName", FULL_NAME)
        put("age", AGE)
        put("gender", "Male")
        put("city", "Columbus")
        put("state", STATE)
        put("zipCode", ZIP)
        put("occupation", "Supply Chain Analyst")
        put("industry", "Logistics")
        put("householdIncome", INCOME)
        put("maritalStatus", "Married")
        put("childrenCount", 1)
        put("housing", "Own a single-family home")
        put("vehicle", "2022 Honda CR-V")
        put("phoneDevice", "iPhone 15")
        put("favoriteStores", JSONArray(FAVORITE_STORES))
        put("lifestyleSummary", "Suburban homeowner, shops weekly for groceries.")
        put("writingTone", "Casual, concise everyday American English.")
    }

    fun analyzeScreenText(lines: List<String>): LocalSuggestion? {
        val fullText = lines.joinToString(" ")
        val lower = fullText.lowercase()

        if (lower.contains("paying attention") || lower.contains("select \"somewhat disagree\"")) {
            val match = lines.firstOrNull { it.lowercase().contains("somewhat disagree") }
                ?: "Somewhat disagree"
            return LocalSuggestion(fullText.take(90), match, true, 7)
        }

        if (lower.contains("income")) {
            val match = lines.firstOrNull { it.contains("75,000") }
            if (match != null) return LocalSuggestion(fullText.take(90), match, false, 6)
        }

        if (lower.contains("which state") || lower.contains("live in")) {
            val match = lines.firstOrNull { it.lowercase().contains(STATE.lowercase()) }
            if (match != null) return LocalSuggestion(fullText.take(90), match, false, 5)
        }

        if (lower.contains("retailer") || lower.contains("store")) {
            for (store in FAVORITE_STORES) {
                val match = lines.firstOrNull { it.lowercase().contains(store.lowercase()) }
                if (match != null) return LocalSuggestion(fullText.take(90), match, false, 7)
            }
        }

        val somewhatAgree = lines.firstOrNull { it.lowercase().contains("somewhat agree") }
        if (somewhatAgree != null) {
            return LocalSuggestion(fullText.take(90), somewhatAgree, false, 9)
        }

        return null
    }
}
