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
    private lateinit var sendButton: Button
    private var selectedImage: Bitmap? = null
    private val history = JSONArray()
    private val executor = Executors.newSingleThreadExecutor()
    private val pickImageCode = 2026
    private val prefs by lazy { getSharedPreferences("crashai_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.rgb(12, 17, 30))
        }

        val heading = TextView(this).apply {
            text = "CrashAI | محادثة الذكاء الاصطناعي"
            textSize = 21f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 12)
        }
        keyInput = EditText(this).apply {
            hint = "مفتاح Gemini API"
            setSingleLine(true)
            inputType = 0x00000081
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setText(prefs.getString("gemini_api_key", "") ?: "")
        }
        keyInput.addTextChangedListener(SimpleTextWatcher {
            prefs.edit().putString("gemini_api_key", it).apply()
        })

        status = TextView(this).apply {
            text = "أدخل مفتاح Gemini مرة واحدة. يمكنك اختيار صورة المرحلة ثم الضغط على إرسال."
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
            hint = "اكتب: حل هذه المرحلة..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        val pickButton = Button(this).apply {
            text = "اختيار صورة المرحلة"
            setOnClickListener { pickImage() }
        }
        sendButton = Button(this).apply {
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
        addBubble("أهلاً! اختر صورة مرحلة كلمات كراش، ثم اكتب (حل هذه المرحلة) واضغط إرسال. سأحاول قراءة الصورة واقتراح الكلمات.", false)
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
                    val bytes = stream?.readBytes() ?: throw Exception("الصورة فارغة")
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    selectedImage = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        ?: throw Exception("صيغة الصورة غير مدعومة")
                }
                status.text = "تم اختيار الصورة. اكتب طلبك واضغط إرسال."
            } catch (e: Exception) {
                status.text = "تعذر فتح الصورة: ${e.localizedMessage ?: "خطأ"}"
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
            status.text = "اكتب سؤالاً أو اختر صورة المرحلة."
            return
        }

        val actualText = if (userText.isEmpty() && image != null)
            "حل هذه المرحلة من لعبة كلمات كراش. اقرأ الصورة وحدد الكلمات التي يمكن تكوينها من الحروف الظاهرة. اذكر الكلمات بوضوح، ولا تخمّن إذا لم تكن متأكداً."
        else userText

        addBubble(actualText + if (image != null) " [صورة مرفقة]" else "", true)
        messageInput.setText("")
        status.text = "جاري إرسال الطلب وتحليل الصورة..."
        sendButton.isEnabled = false

        executor.execute {
            try {
                val parts = JSONArray().put(JSONObject().put("text", actualText))
                if (image != null) {
                    val inline = JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(bitmapBytes(image), Base64.NO_WRAP))
                    parts.put(JSONObject().put("inline_data", inline))
                }
                val requestContents = JSONArray()
                for (i in 0 until history.length()) requestContents.put(history.getJSONObject(i))
                requestContents.put(JSONObject().put("role", "user").put("parts", parts))
                val body = JSONObject().put("contents", requestContents)
                val connection = (URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
                ).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", apiKey)
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader()?.use { it.readText() } ?: ""
                connection.disconnect()
                if (code !in 200..299) {
                    val detail = try {
                        JSONObject(responseText).optJSONObject("error")?.optString("message")
                    } catch (_: Exception) { null }
                    throw Exception("HTTP $code: ${detail ?: responseText.take(300)}")
                }
                val json = JSONObject(responseText)
                val candidates = json.optJSONArray("candidates")
                    ?: throw Exception("لم يرجع Gemini إجابة. تحقق من المفتاح أو حدود الاستخدام.")
                if (candidates.length() == 0) throw Exception("لم يرجع Gemini أي إجابة.")
                val responseParts = candidates.getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val answer = buildString {
                    for (i in 0 until responseParts.length()) {
                        val piece = responseParts.getJSONObject(i).optString("text")
                        if (piece.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(piece)
                        }
                    }
                }.ifBlank { "وصل رد من Gemini لكنه لا يحتوي على نص." }

                history.put(JSONObject().put("role", "user").put("parts", parts))
                history.put(JSONObject().put("role", "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", answer))))
                runOnUiThread {
                    addBubble(answer, false)
                    status.text = "تم الرد من Gemini."
                    selectedImage = null
                    sendButton.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "تعذر إكمال الطلب: ${e.localizedMessage ?: "خطأ اتصال"}"
                    addBubble("لم ينجح الطلب. راجع رسالة الخطأ بالأعلى وتأكد من الإنترنت ومفتاح Gemini.", false)
                    sendButton.isEnabled = true
                }
            }
        }
    }

    private fun bitmapBytes(source: Bitmap): ByteArray {
        val scale = minOf(1f, 1200f / maxOf(source.width, source.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(
            source, (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1), true
        ) else source
        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 82, output)
        if (resized !== source) resized.recycle()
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

private class SimpleTextWatcher(val changed: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
        changed(s?.toString() ?: "")
    }
    override fun afterTextChanged(s: android.text.Editable?) {}
}