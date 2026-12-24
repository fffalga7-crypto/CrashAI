package com.crashai.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class ChatActivity : Activity() {
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var keyInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var status: TextView
    private var selectedImage: Bitmap? = null
    private val history = JSONArray()
    private val executor = Executors.newSingleThreadExecutor()
    private val pickImageCode = 2026

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
            setBackgroundColor(Color.rgb(12, 17, 30))
        }

        val heading = TextView(this).apply {
            text = "CrashAI • محادثة الذكاء الاصطناعي"
            textSize = 21f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 12)
        }
        keyInput = EditText(this).apply {
            hint = "ضع مفتاح Gemini API هنا"
            setSingleLine(true)
            inputType = 0x00000081
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        status = TextView(this).apply {
            text = "أرسل سؤالاً أو اختر صورة مرحلة لتحليلها. تحتاج مفتاح Gemini API."
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(4, 4, 4, 8)
        }
        scroll = ScrollView(this)
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 8, 4, 8)
        }
        scroll.addView(messages)
        messageInput = EditText(this).apply {
            hint = "اكتب سؤالك..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        val pickButton = Button(this).apply {
            text = "اختيار صورة المرحلة"
            setOnClickListener { pickImage() }
        }
        val sendButton = Button(this).apply {
            text = "إرسال إلى Gemini"
            setOnClickListener { sendMessage() }
        }

        root.addView(heading)
        root.addView(keyInput)
        root.addView(status)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(messageInput)
        root.addView(pickButton)
        root.addView(sendButton)
        setContentView(root)
        addBubble("أهلاً! أرسل صورة مرحلة كلمات كراش وسأحاول استخراج الكلمات والحروف ثم أعرض الحل.", false)
    }

    private fun pickImage() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        startActivityForResult(Intent.createChooser(intent, "اختر صورة المرحلة"), pickImageCode)
    }

    @Deprecated("Deprecated")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickImageCode && resultCode == RESULT_OK) {
            try {
                val uri: Uri = data?.data ?: return
                contentResolver.openInputStream(uri).use { stream ->
                    selectedImage = BitmapFactory.decodeStream(stream)
                }
                status.text = "تم اختيار صورة المرحلة. اكتب (حل هذه المرحلة) ثم أرسل."
            } catch (e: Exception) {
                status.text = "تعذر فتح الصورة: ${e.message}"
            }
        }
    }

    private fun sendMessage() {
        val apiKey = keyInput.text.toString().trim()
        val userText = messageInput.text.toString().trim()
        val image = selectedImage
        if (apiKey.isEmpty()) {
            status.text = "أدخل مفتاح Gemini API أولاً."
            return
        }
        if (userText.isEmpty() && image == null) {
            status.text = "اكتب سؤالاً أو اختر صورة."
            return
        }

        val actualText = if (userText.isEmpty() && image != null)
            "حل هذه المرحلة من لعبة كلمات كراش. اقرأ الصورة وحدد جميع الكلمات الصحيحة، واشرح الحروف التي استخدمتها."
        else userText

        addBubble(actualText + if (image != null) " 📷" else "", true)
        messageInput.setText("")
        status.text = "جاري التحليل..."
        val parts = JSONArray().put(JSONObject().put("text", actualText))
        if (image != null) {
            val bytes = bitmapBytes(image)
            val inline = JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
            parts.put(JSONObject().put("inline_data", inline))
            selectedImage = null
        }
        history.put(JSONObject().put("role", "user").put("parts", parts))

        executor.execute {
            try {
                val body = JSONObject().put("contents", history)
                val connection = (URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey
                ).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream.bufferedReader().use { it.readText() }
                connection.disconnect()
                if (code !in 200..299) throw Exception("HTTP $code: $responseText")
                val json = JSONObject(responseText)
                val answer = json.getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content")
                    .getJSONArray("parts").getJSONObject(0).getString("text")
                history.put(JSONObject().put("role", "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", answer))))
                runOnUiThread {
                    addBubble(answer, false)
                    status.text = "تم الرد من Gemini."
                }
            } catch (e: Exception) {
                if (history.length() > 0) history.remove(history.length() - 1)
                runOnUiThread {
                    status.text = "تعذر الاتصال: ${e.message}"
                    addBubble("لم أستطع إكمال الطلب. تحقق من الإنترنت ومفتاح API ثم حاول مجدداً.", false)
                }
            }
        }
    }

    private fun bitmapBytes(source: Bitmap): ByteArray {
        val scale = minOf(1f, 1200f / maxOf(source.width, source.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(
            source, (source.width * scale).toInt(), (source.height * scale).toInt(), true
        ) else source
        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 82, output)
        return output.toByteArray()
    }

    private fun addBubble(text: String, fromUser: Boolean) {
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(14, 12, 14, 12)
            setBackgroundColor(if (fromUser) Color.rgb(35, 83, 130) else Color.rgb(35, 43, 58))
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 6, 0, 6) }
        messages.addView(bubble, params)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}