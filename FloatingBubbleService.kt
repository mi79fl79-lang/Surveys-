package com.surveyflow.usassistant

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView

class FloatingBubbleService : Service() {

    companion object {
        const val ACTION_UPDATE_ANSWER = "ACTION_UPDATE_ANSWER"
        private const val CHANNEL_ID = "survey_bubble_channel"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: View
    private lateinit var params: WindowManager.LayoutParams

    private lateinit var tvStatus: TextView
    private lateinit var tvAlert: TextView
    private lateinit var tvAnswer: TextView
    private lateinit var tvExplanation: TextView
    private lateinit var tvTimer: TextView
    private lateinit var bodyContainer: LinearLayout
    private var isCollapsed = false

    private var countdownTimer: CountDownTimer? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        bubbleView = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)

        tvStatus = bubbleView.findViewById(R.id.tv_status)
        tvAlert = bubbleView.findViewById(R.id.tv_attention_alert)
        tvAnswer = bubbleView.findViewById(R.id.tv_suggested_answer)
        tvExplanation = bubbleView.findViewById(R.id.tv_explanation)
        tvTimer = bubbleView.findViewById(R.id.tv_human_timer)
        bodyContainer = bubbleView.findViewById(R.id.bubble_body)

        val btnToggle = bubbleView.findViewById<TextView>(R.id.btn_toggle_collapse)
        btnToggle.setOnClickListener {
            isCollapsed = !isCollapsed
            bodyContainer.visibility = if (isCollapsed) View.GONE else View.VISIBLE
            btnToggle.text = if (isCollapsed) "توسيع" else "تصغير"
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 220
        }

        setupDragGesture(bubbleView.findViewById(R.id.drag_handle))
        windowManager.addView(bubbleView, params)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UPDATE_ANSWER) {
            val status = intent.getStringExtra("status") ?: "جاهز"
            val answer = intent.getStringExtra("answer") ?: ""
            val explanation = intent.getStringExtra("explanation") ?: ""
            val isTrap = intent.getBooleanExtra("is_trap", false)
            val waitSec = intent.getIntExtra("wait_sec", 0)

            tvStatus.text = status
            tvAnswer.text = answer
            tvExplanation.text = explanation
            tvExplanation.visibility = if (explanation.isBlank()) View.GONE else View.VISIBLE

            if (isTrap) {
                tvAlert.visibility = View.VISIBLE
                tvAlert.text = "تنبيه فخ انتباه! اختر الإجابة المحددة حرفياً"
            } else {
                tvAlert.visibility = View.GONE
            }

            startHumanWaitCountdown(waitSec)
        }
        return START_STICKY
    }

    private fun startHumanWaitCountdown(seconds: Int) {
        countdownTimer?.cancel()
        if (seconds <= 0) {
            tvTimer.text = "جاهز للاختيار اليدوي"
            return
        }
        countdownTimer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secLeft = (millisUntilFinished / 1000L) + 1
                tvTimer.text = "إيقاع بشري: انتظر ${secLeft}ث قبل الضغط"
            }
            override fun onFinish() {
                tvTimer.text = "الوقت مثالي للنقر اليدوي الآن"
            }
        }.start()
    }

    private fun setupDragGesture(dragHandle: View) {
        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX - (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(bubbleView, params)
                    true
                }
                else -> false
            }
        }
    }

    private fun startAsForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "SurveyFlow Floating Assistant", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            val notification = Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("SurveyFlow US نشط")
                .setContentText("الفقاعة العائمة جاهزة فوق الاستبيان")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
            startForeground(101, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        countdownTimer?.cancel()
        if (::bubbleView.isInitialized) windowManager.removeView(bubbleView)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
