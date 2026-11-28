package com.surveyflow.usassistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AnalysisOutcome(
    val recommendedAnswer: String,
    val explanationAr: String,
    val isAttentionCheck: Boolean,
    val humanWaitSeconds: Int,
    val fromLocalEngine: Boolean
)

object SurveyAnalyzerPipeline {

    // رابط الخادم الذي يستدعي Gemini بأمان من جهة الخادم
    private const val BACKEND_ENDPOINT =
        "https://ais-pre-xq5n344maq5cx6j4i2p7vf-454563779965.us-east1.run.app/api/analyze-survey"

    private var lastAiRequestTimeMs = 0L
    private const val MIN_AI_COOLDOWN_MS = 4000L

    suspend fun processScreenLines(lines: List<String>, useAiFallback: Boolean = true): AnalysisOutcome {
        val questionText = lines.firstOrNull { it.length > 18 } ?: lines.joinToString(" ")
        val candidateOptions = lines.filter { it != questionText && it.length in 2..90 }

        val localHit = PersonaBrain.analyzeScreenText(lines)
        if (localHit != null) {
            return AnalysisOutcome(
                recommendedAnswer = localHit.recommendedAnswer,
                explanationAr = "تطابق محلي مجاني بدون استهلاك رصيد.",
                isAttentionCheck = localHit.isAttentionCheck,
                humanWaitSeconds = localHit.humanWaitSeconds,
                fromLocalEngine = true
            )
        }

        if (!useAiFallback) {
            return AnalysisOutcome(
                recommendedAnswer = candidateOptions.firstOrNull() ?: "",
                explanationAr = "الوضع المحلي فقط (صفر رصيد).",
                isAttentionCheck = false,
                humanWaitSeconds = 7,
                fromLocalEngine = true
            )
        }

        val now = System.currentTimeMillis()
        if (now - lastAiRequestTimeMs < MIN_AI_COOLDOWN_MS) {
            return AnalysisOutcome(
                recommendedAnswer = candidateOptions.firstOrNull() ?: "انتظر ثوانٍ قبل الطلب التالي",
                explanationAr = "حماية تلقائية لمنع التعليق واستهلاك الرصيد.",
                isAttentionCheck = false,
                humanWaitSeconds = 5,
                fromLocalEngine = true
            )
        }
        lastAiRequestTimeMs = now

        return try {
            callBackendAi(questionText, candidateOptions)
        } catch (e: Exception) {
            AnalysisOutcome(
                recommendedAnswer = candidateOptions.firstOrNull() ?: "تعذر الاتصال بالخادم",
                explanationAr = "تحقق من الإنترنت أو استخدم الإجابة المحلية.",
                isAttentionCheck = false,
                humanWaitSeconds = 6,
                fromLocalEngine = true
            )
        }
    }

    private suspend fun callBackendAi(
        questionText: String,
        options: List<String>
    ): AnalysisOutcome = withContext(Dispatchers.IO) {
        val conn = (URL(BACKEND_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 8000
            readTimeout = 12000
            doOutput = true
        }

        val payload = JSONObject().apply {
            put("questionText", questionText)
            put("options", JSONArray(options))
            put("questionType", if (options.isEmpty()) "open" else "single")
            put("persona", PersonaBrain.toJson())
            put("sessionMemory", JSONArray())
        }

        conn.outputStream.use { it.write(payload.toString().toByteArray()) }

        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        val resultObj = JSONObject(responseText).getJSONObject("result")

        val choice = resultObj.optString("recommendedChoice", "")
        val openDraft = resultObj.optString("openEndedDraft", "")
        val finalAnswer = choice.ifBlank { openDraft }

        AnalysisOutcome(
            recommendedAnswer = finalAnswer.ifBlank { "لم يتم رصد سؤال واضح على الشاشة" },
            explanationAr = resultObj.optString("explanationAr", ""),
            isAttentionCheck = resultObj.optBoolean("isAttentionCheck", false),
            humanWaitSeconds = resultObj.optInt("suggestedWaitSeconds", 8),
            fromLocalEngine = false
        )
    }
}
