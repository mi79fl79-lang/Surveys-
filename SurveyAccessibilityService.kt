package com.surveyflow.usassistant

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class SurveyAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var debounceJob: Job? = null
    private var lastScreenHash: Int = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val rootNode = rootInActiveWindow ?: return

        if (rootNode.packageName?.toString() == packageName) return

        val extractedLines = mutableListOf<String>()
        collectVisibleText(rootNode, extractedLines)

        val cleanedLines = extractedLines
            .map { it.trim() }
            .filter { it.length > 1 }
            .distinct()

        if (cleanedLines.isEmpty()) return

        val screenHash = cleanedLines.joinToString("\n").hashCode()
        if (screenHash == lastScreenHash) return

        debounceJob?.cancel()
        debounceJob = serviceScope.launch {
            delay(550)
            lastScreenHash = screenHash
            analyzeAndBroadcast(cleanedLines)
        }
    }

    private suspend fun analyzeAndBroadcast(lines: List<String>) {
        sendBubbleUpdate(
            status = "جاري تحليل السؤال...",
            answer = "يقرأ الخيارات الظاهرة الآن",
            explanation = "",
            isTrap = false,
            waitSec = 0
        )

        val result = SurveyAnalyzerPipeline.processScreenLines(lines)
        sendBubbleUpdate(
            status = if (result.fromLocalEngine) "محرك محلي مجاني" else "تحليل ذكي",
            answer = result.recommendedAnswer,
            explanation = result.explanationAr,
            isTrap = result.isAttentionCheck,
            waitSec = result.humanWaitSeconds
        )
    }

    private fun sendBubbleUpdate(
        status: String,
        answer: String,
        explanation: String,
        isTrap: Boolean,
        waitSec: Int
    ) {
        if (!Settings.canDrawOverlays(this)) return
        val intent = Intent(this, FloatingBubbleService::class.java).apply {
            action = FloatingBubbleService.ACTION_UPDATE_ANSWER
            putExtra("status", status)
            putExtra("answer", answer)
            putExtra("explanation", explanation)
            putExtra("is_trap", isTrap)
            putExtra("wait_sec", waitSec)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        if (node.isVisibleToUser) {
            node.text?.toString()?.let { if (it.isNotBlank()) out.add(it) }
            node.contentDescription?.toString()?.let { if (it.isNotBlank()) out.add(it) }
        }
        for (i in 0 until node.childCount) {
            collectVisibleText(node.getChild(i), out)
        }
    }

    override fun onInterrupt() {
        debounceJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
