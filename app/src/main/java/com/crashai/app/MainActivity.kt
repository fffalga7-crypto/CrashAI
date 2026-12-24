package com.crashai.app

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val captureRequestCode = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 28)
            setBackgroundColor(Color.rgb(12, 17, 30))
        }
        val title = TextView(this).apply {
            text = "CrashAI"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 8)
        }
        val subtitle = TextView(this).apply {
            text = "مساعدك لتحليل مراحل كلمات كراش"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 22)
        }
        status = TextView(this).apply {
            text = "اختر صورة المرحلة من المحادثة لبدء التحليل."
            textSize = 15f
            setTextColor(Color.rgb(190, 205, 225))
            gravity = Gravity.CENTER
            setPadding(12, 14, 12, 18)
        }

        val chatButton = Button(this).apply {
            text = "افتح محادثة الذكاء الاصطناعي"
            textSize = 16f
            minHeight = 58
            setOnClickListener {
                try {
                    startActivity(Intent(this@MainActivity, ChatActivity::class.java))
                } catch (e: Exception) {
                    status.text = "تعذر فتح المحادثة: ${e.localizedMessage ?: "خطأ غير معروف"}"
                }
            }
        }
        val startButton = Button(this).apply {
            text = "مشاركة الشاشة (تجريبي)"
            setOnClickListener { requestScreenCapture() }
        }
        val stopButton = Button(this).apply {
            text = "إيقاف مشاركة الشاشة"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScreenCaptureService::class.java))
                status.text = "تم إيقاف مشاركة الشاشة."
            }
        }
        val note = TextView(this).apply {
            text = "ملاحظة: تحليل الصور يتم من داخل المحادثة. مشاركة الشاشة تجريبية ولا تستخرج الكلمات تلقائياً بعد."
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(8, 18, 8, 8)
        }

        page.addView(title)
        page.addView(subtitle)
        page.addView(status)
        page.addView(chatButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        page.addView(startButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        page.addView(stopButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        page.addView(note)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
            setBackgroundColor(Color.rgb(12, 17, 30))
        }
        setContentView(scroll)
    }

    private fun requestScreenCapture() {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), captureRequestCode)
        } catch (e: Exception) {
            status.text = "تعذر طلب مشاركة الشاشة: ${e.localizedMessage ?: "خطأ"}"
        }
    }

    @Deprecated("Deprecated by Android; retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != captureRequestCode) return
        if (resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                status.text = "مشاركة الشاشة بدأت. هذه الميزة تجريبية حالياً."
            } catch (e: Exception) {
                status.text = "تعذر بدء المشاركة: ${e.localizedMessage ?: "خطأ"}"
            }
        } else {
            status.text = "لم يتم منح إذن مشاركة الشاشة."
        }
    }
}