package ma.berrou.tunnelbridge

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var addressText: TextView
    private lateinit var detailsText: TextView
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ProxyService.ACTION_STATUS) return
            val error = intent.getStringExtra(ProxyService.EXTRA_ERROR)
            if (error != null) {
                statusText.text = "تعذّر التشغيل: $error"
                addressText.text = ""
                detailsText.text = ""
                return
            }
            val running = intent.getBooleanExtra(ProxyService.EXTRA_RUNNING, false)
            statusText.text = if (running) "الخادم يعمل" else "الخادم متوقف"
            addressText.text = intent.getStringExtra(ProxyService.EXTRA_HOST)?.let { "العنوان: $it" } ?: ""
            detailsText.text = if (running) {
                "المنفذ: ${intent.getIntExtra(ProxyService.EXTRA_PORT, ProxyService.PORT)}\n" +
                    "اسم المستخدم: ${intent.getStringExtra(ProxyService.EXTRA_USER) ?: ""}\n" +
                    "كلمة المرور: ${intent.getStringExtra(ProxyService.EXTRA_PASSWORD) ?: ""}\n" +
                    "الاتصالات النشطة: ${intent.getIntExtra(ProxyService.EXTRA_CLIENTS, 0)}"
            } else ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Tunnel Bridge"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 32, 28, 24)
            setBackgroundColor(Color.rgb(247, 249, 252))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scroll.addView(content)

        content.addView(label("Tunnel Bridge", 28f, true))
        content.addView(label("مشاركة اتصال الهاتف مع الحاسوب عبر SOCKS5", 17f, false))
        statusText = label("الخادم متوقف", 20f, true)
        statusText.setPadding(0, 28, 0, 18)
        content.addView(statusText)
        addressText = label("فعّل نقطة اتصال الهاتف أولًا، ثم اضغط تشغيل.", 17f, false)
        content.addView(addressText)
        detailsText = label("", 17f, false)
        detailsText.setPadding(0, 8, 0, 20)
        content.addView(detailsText)

        val start = Button(this).apply {
            text = "تشغيل SOCKS5"
            setOnClickListener { sendServiceAction(ProxyService.ACTION_START) }
        }
        val stop = Button(this).apply {
            text = "إيقاف الخادم"
            setOnClickListener { sendServiceAction(ProxyService.ACTION_STOP) }
        }
        content.addView(start, matchWrap())
        content.addView(stop, matchWrap())

        content.addView(label(
            "طريقة الاستخدام:\n" +
                "1. شغّل نفق IzOne Max واتركه متصلًا.\n" +
                "2. شغّل نقطة اتصال الهاتف، ثم شغّل الخادم هنا.\n" +
                "3. وصّل الحاسوب بنقطة الاتصال.\n" +
                "4. أدخل العنوان والمنفذ في إعداد SOCKS5 داخل Firefox، ثم أدخل بيانات الدخول عند الطلب.\n\n" +
                "هذا نموذج أولي. يجب أن يسمح تطبيق VPN بمرور اتصالات Tunnel Bridge عبر النفق. لا يغيّر نوع باقة الإنترنت.",
            15f, false
        ).apply { setPadding(0, 24, 0, 0) })

        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(ProxyService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, filter)
        sendServiceAction(ProxyService.ACTION_STATUS_REQUEST)
    }

    override fun onStop() {
        unregisterReceiver(receiver)
        super.onStop()
    }

    private fun sendServiceAction(action: String) {
        val intent = Intent(this, ProxyService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && action == ProxyService.ACTION_START) startForegroundService(intent)
        else startService(intent)
    }

    private fun label(text: String, size: Float, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(Color.rgb(29, 43, 62))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.CENTER
    }

    private fun matchWrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = 8
    }
}
