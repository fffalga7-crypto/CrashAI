package com.crashai.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            setBackgroundColor(Color.rgb(12, 17, 30))
        }
        val title = TextView(this).apply {
            text = "CrashAI"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val status = TextView(this).apply {
            text = "نسخة تجريبية أولية\nسيتم إضافة قراءة اللغز العربي وحله تلقائياً على مراحل."
            textSize = 17f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        val button = Button(this).apply {
            text = "فحص حالة التطبيق"
            setOnClickListener { status.text = "CrashAI يعمل. ميزات قراءة الشاشة والتحكم لم تُفعّل بعد." }
        }
        root.addView(title)
        root.addView(status)
        root.addView(button)
        setContentView(root)
    }
}
