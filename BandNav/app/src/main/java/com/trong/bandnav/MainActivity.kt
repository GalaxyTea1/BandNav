package com.trong.bandnav

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Màn hình điều khiển: cấp quyền, bật/tắt, giả lập, xem log. Dựng layout bằng code cho gọn. */
class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var log: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var simRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        status = TextView(this).apply { textSize = 15f }
        root.addView(status)

        root.addView(button("1. Cấp quyền đọc thông báo") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(button("2. Cho phép app đăng thông báo") { requestPostPermission() })
        root.addView(button("3. Chẩn đoán: bấm rồi KHÓA MÀN HÌNH ngay (gửi 3 kiểu)") { diagnose() })
        root.addView(button("4. Giả lập một chuyến đi (không cần Google Maps)") { simulate() })

        root.addView(button("5. Sao chép toàn bộ log (để dán gửi Claude)") { copyLog() })

        root.addView(Switch(this).apply {
            text = "Bật chuyển chỉ đường sang band"
            isChecked = AppLog.enabled
            setOnCheckedChangeListener { _, on -> AppLog.enabled = on }
        })

        log = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setTextIsSelectable(true)
        }
        root.addView(log)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        AppLog.listener = { render() }
        render()
    }

    override fun onPause() {
        super.onPause()
        AppLog.listener = null
    }

    private fun render() {
        val listenerOk = isListenerEnabled()
        val postOk = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        status.text = buildString {
            appendLine("Đọc thông báo: ${if (listenerOk) "✅" else "❌ chưa cấp"}")
            appendLine("Đăng thông báo: ${if (postOk) "✅" else "❌ chưa cấp"}")
            appendLine()
            appendLine("Sau đó mở Honor Health → Thiết bị → Thông báo → bật cho \"BandNav\".")
            append("Nên TẮT thông báo Google Maps trong Honor Health để không bị trùng.")
        }
        log.text = buildString {
            appendLine("\n— Sự kiện —")
            AppLog.events().forEach { appendLine(it) }
            appendLine("\n— Thông báo gốc từ Google Maps (để chỉnh NavParser) —")
            AppLog.raws().forEach { appendLine(it) }
        }
    }

    private fun isListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, NavListenerService::class.java).flattenToString()
        return flat.split(":").any { it == me }
    }

    private fun requestPostPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } else {
            AppLog.add("Android < 13: không cần cấp quyền này")
        }
    }

    /** Chạy qua parser + notifier giống hệt luồng thật, mỗi bước cách nhau 3 giây. */
    private fun simulate() {
        if (simRunning) return
        simRunning = true
        val notifier = BandNotifier(this)
        val fake = listOf(
            "650 m" to "Rẽ phải vào Trần Duy Hưng",
            "480 m" to "Rẽ phải vào Trần Duy Hưng",   // vượt mốc 500 → gửi
            "300 m" to "Rẽ phải vào Trần Duy Hưng",   // cùng mốc → bỏ qua
            "180 m" to "Rẽ phải vào Trần Duy Hưng",   // vượt mốc 200 → gửi
            "40 m" to "Rẽ phải vào Trần Duy Hưng",    // vượt mốc 50 → gửi
            "1,2 km" to "Rẽ trái vào Láng Hạ",         // đổi hướng → gửi
            "150 m" to "Chếch phải vào Huỳnh Thúc Kháng",
            "30 m" to "Bạn đã đến nơi"
        )
        AppLog.add("▶ Bắt đầu giả lập")
        fake.forEachIndexed { i, (title, text) ->
            handler.postDelayed({
                val step = NavParser.parse(title, text, null)
                val sent = step?.let { notifier.onStep(it) }
                AppLog.add(if (sent != null) "→ band: $sent" else "  (bỏ qua: $title)")
                if (i == fake.lastIndex) simRunning = false
            }, i * 5000L)  // > MIN_INTERVAL_MS để thấy rõ việc lọc theo mốc
        }
    }

    /**
     * Gửi 3 kiểu thông báo khác nhau, cách nhau 8 giây, để xem Honor Health chuyển kiểu nào sang band.
     * Kiểu A = giống app đang dùng. B = thông báo "thường" nhất. C = kiểu tin nhắn có ticker.
     */
    private fun diagnose() {
        BandNotifier(this) // đảm bảo kênh thông báo đã được tạo
        val nm = getSystemService(android.app.NotificationManager::class.java)
        AppLog.add("⏳ Khóa màn hình ngay! 8 giây nữa bắt đầu gửi A, B, C")

        val variants = listOf<Pair<String, () -> Unit>>(
            "A (category navigation)" to {
                BandNotifier(this).post("→ PHẢI 200m", "Trần Duy Hưng")
            },
            "B (thường, id mới, không cancel)" to {
                nm.notify(5002, android.app.Notification.Builder(this, BandNotifier.CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_map)
                    .setContentTitle("B → Rẽ phải 200m")
                    .setContentText("Trần Duy Hưng")
                    .setAutoCancel(true)
                    .build())
            },
            "C (kiểu tin nhắn + ticker)" to {
                nm.notify(5003, android.app.Notification.Builder(this, BandNotifier.CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle("C BandNav")
                    .setContentText("Rẽ phải 200m vào Trần Duy Hưng")
                    .setTicker("Rẽ phải 200m vào Trần Duy Hưng")
                    .setCategory(android.app.Notification.CATEGORY_MESSAGE)
                    .setStyle(android.app.Notification.BigTextStyle().bigText("Rẽ phải 200m vào Trần Duy Hưng"))
                    .setAutoCancel(true)
                    .build())
            }
        )
        variants.forEachIndexed { i, (name, send) ->
            handler.postDelayed({
                send()
                AppLog.add("→ đã gửi kiểu $name")
            }, 8000L + i * 8000L)
        }
    }

    private fun copyLog() {
        val text = buildString {
            appendLine("=== SỰ KIỆN ===")
            AppLog.events().asReversed().forEach { appendLine(it) }
            appendLine("=== THÔNG BÁO GỐC ===")
            AppLog.raws().asReversed().forEach { appendLine(it) }
        }
        val cb = getSystemService(android.content.ClipboardManager::class.java)
        cb.setPrimaryClip(android.content.ClipData.newPlainText("BandNav log", text))
        android.widget.Toast.makeText(this, "Đã sao chép log", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener(View.OnClickListener { onClick() })
    }
}
