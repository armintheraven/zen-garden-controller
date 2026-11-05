package com.arminraven.zengarden

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private var socket: WebSocket? = null
    @Volatile private var verified = false
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var steps: EditText
    private lateinit var speed: EditText
    private lateinit var acceleration: EditText
    private lateinit var connectButton: Button
    private lateinit var runButton: Button
    private lateinit var stopButton: Button
    private lateinit var endpoint: EditText
    private var direction = "left"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(24))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.rgb(245, 243, 235))
        }
        scroll.addView(content)
        setContentView(scroll)

        content.addView(TextView(this).apply {
            text = "باغ ذن"
            textSize = 29f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(39, 73, 54))
            setPadding(0, dp(8), 0, dp(4))
        }, matchWrap())
        content.addView(label("کنترل و تست موتور استپر · ESP32 + A4988"))
        status = label("● دستگاه متصل نیست").apply {
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(160, 65, 55))
            setPadding(dp(10), dp(14), dp(10), dp(14))
            setBackgroundColor(Color.WHITE)
        }
        content.addView(status, matchWrap())
        content.addView(sectionTitle("اتصال به کنترل‌گر"))
        content.addView(label("گوشی را به Wi-Fi برد وصل کن: ZenGarden-ESP32"))
        endpoint = EditText(this).apply {
            setText("ws://192.168.4.1:80/ws")
            textSize = 14f
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.CENTER
            maxLines = 1
            setHorizontallyScrolling(true)
        }
        content.addView(endpoint, matchWrap())
        connectButton = button("اتصال به ESP32")
        connectButton.setOnClickListener { connect(endpoint.text.toString().trim()) }
        content.addView(connectButton, matchWrap())

        content.addView(sectionTitle("پارامترهای حرکت"))
        steps = numericField("تعداد استپ", "100")
        speed = numericField("سرعت (استپ بر ثانیه)", "100")
        acceleration = numericField("شتاب (استپ بر مجذور ثانیه)", "100")

        content.addView(label("جهت حرکت"))
        val directionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val left = button("← چپ")
        val right = button("راست →")
        fun refreshDirection() {
            left.alpha = if (direction == "left") 1f else .55f
            right.alpha = if (direction == "right") 1f else .55f
        }
        left.setOnClickListener { direction = "left"; refreshDirection() }
        right.setOnClickListener { direction = "right"; refreshDirection() }
        directionRow.addView(left, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(6) })
        directionRow.addView(right, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(6) })
        refreshDirection()
        content.addView(directionRow, matchWrap())

        runButton = button("▶ اجرای حرکت").apply {
            isEnabled = false
            setOnClickListener { sendMotion() }
        }
        content.addView(runButton, matchWrap())
        stopButton = button("■ توقف حرکت").apply {
            isEnabled = false
            setBackgroundColor(Color.rgb(165, 58, 49))
            setOnClickListener {
                if (verified) socket?.send(JSONObject().put("type", "motion.stop").toString())
            }
        }
        content.addView(stopButton, matchWrap())
        content.addView(label("محدوده‌ها: استپ ۱ تا ۲۰۰۰۰ · سرعت ۱ تا ۱۲۰۰ · شتاب ۱ تا ۵۰۰۰\nابتدا با ۱۰۰ استپ و بدون بار مکانیکی آزمایش کن. توقف شبکه‌ای جای قطع‌کن اضطراری فیزیکی را نمی‌گیرد."))
    }

    private fun connect(url: String) {
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
            setUi(false, "آدرس WebSocket معتبر نیست")
            return
        }
        socket?.close(1000, "Reconnect")
        verified = false
        setUi(false, "در حال اتصال…")
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                runOnUiThread { status.text = "شبکه وصل شد؛ منتظر معرفی دستگاه…" }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val msg = JSONObject(text)
                    when (msg.optString("type")) {
                        "hello", "device_status" -> {
                            if (msg.optString("device") == "zen-garden" || msg.optInt("protocolVersion") == 1) {
                                verified = true
                                runOnUiThread { setUi(true, "● ESP32 متصل و پروتکل تأیید شد") }
                            }
                        }
                        "motion.accepted" -> runOnUiThread { status.text = "فرمان حرکت پذیرفته شد" }
                        "motion.done" -> runOnUiThread { status.text = "حرکت به پایان رسید" }
                        "motion.stopping" -> runOnUiThread { status.text = "فرمان توقف دریافت شد" }
                        "error" -> runOnUiThread { status.text = "خطا: " + msg.optString("message") }
                    }
                } catch (_: Exception) { }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                verified = false
                runOnUiThread { setUi(false, "اتصال ناموفق: ${t.message ?: "خطای شبکه"}") }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                verified = false
                runOnUiThread { setUi(false, "ارتباط قطع شد") }
            }
        })
    }

    private fun sendMotion() {
        val s = steps.text.toString().toIntOrNull()
        val v = speed.text.toString().toIntOrNull()
        val a = acceleration.text.toString().toIntOrNull()
        if (s == null || s !in 1..20000 || v == null || v !in 1..1200 || a == null || a !in 1..5000) {
            Toast.makeText(this, "مقادیر خارج از محدوده هستند", Toast.LENGTH_LONG).show()
            return
        }
        val payload = JSONObject()
            .put("type", "motion.test")
            .put("motor", "A")
            .put("steps", s)
            .put("speed", v)
            .put("acceleration", a)
            .put("direction", direction)
            .put("requestId", "test-${System.currentTimeMillis()}")
        socket?.send(payload.toString())
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(steps.windowToken, 0)
    }

    private fun setUi(connected: Boolean, message: String) {
        verified = connected
        status.text = message
        status.setTextColor(if (connected) Color.rgb(43, 115, 75) else Color.rgb(160, 65, 55))
        connectButton.isEnabled = !connected
        runButton.isEnabled = connected
        stopButton.isEnabled = connected
    }

    private fun numericField(caption: String, value: String): EditText {
        content.addView(label(caption))
        val field = EditText(this).apply {
            setText(value)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            textSize = 18f
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        content.addView(field, matchWrap())
        return field
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(Color.rgb(65, 73, 64))
        setPadding(0, dp(13), 0, dp(6))
    }
    private fun sectionTitle(text: String) = TextView(this).apply {
        this.text = text
        textSize = 19f
        setTextColor(Color.rgb(39, 73, 54))
        setPadding(0, dp(23), 0, dp(4))
    }
    private fun button(text: String) = Button(this).apply {
        this.text = text
        textSize = 14f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(45, 91, 69))
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        socket?.close(1000, "App closed")
        client.dispatcher.executorService.shutdown()
        super.onDestroy()
    }
}
