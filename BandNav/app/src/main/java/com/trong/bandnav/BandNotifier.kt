package com.trong.bandnav

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/**
 * Quyết định KHI NÀO bắn thông báo (chống spam rung) và đăng thông báo ngắn gọn
 * để Honor Health chuyển sang band.
 */
class BandNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "band_nav"
        // Luân phiên 2 ID: Honor Health có thể coi "cập nhật cùng ID" là bản cũ và không chuyển sang band.
        private val NOTIF_IDS = intArrayOf(4201, 4202)

        // Các mốc khoảng cách (m). Bắn thông báo khi vượt qua một mốc mới.
        // 100 m và 30 m giúp báo kịp lúc khi đi bộ; nếu đi xe máy thấy muộn thì nâng lên (ví dụ 300, 150, 60).
        private val BUCKETS = intArrayOf(500, 200, 100, 30)

        // Khoảng cách tối thiểu giữa 2 lần rung, trừ khi đổi hướng rẽ.
        private const val MIN_INTERVAL_MS = 2500L
    }

    private val nm = context.getSystemService(NotificationManager::class.java)

    private var lastTurn: Turn? = null
    private var lastStreet: String? = null
    private var lastBucket: Int = Int.MAX_VALUE
    private var lastSentAt = 0L
    private var idIndex = 0

    init {
        val ch = NotificationChannel(CHANNEL_ID, "Chỉ đường trên band", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Thông báo rút gọn để chuyển sang vòng tay"
        nm.createNotificationChannel(ch)
    }

    /** Trả về chuỗi đã gửi, hoặc null nếu bỏ qua (không có gì mới). */
    fun onStep(step: NavStep, now: Long = System.currentTimeMillis()): String? {
        val bucket = bucketOf(step.distanceMeters)
        val newManeuver = step.turn != lastTurn || step.street != lastStreet
        val crossedBucket = bucket < lastBucket

        val shouldSend = when {
            newManeuver -> true
            crossedBucket && now - lastSentAt >= MIN_INTERVAL_MS -> true
            else -> false
        }
        if (!shouldSend) return null

        lastTurn = step.turn
        lastStreet = step.street
        lastBucket = bucket
        lastSentAt = now

        post(title(step), body(step))
        return format(step)
    }

    /** Dòng to: hướng + khoảng cách (luôn ngắn để không bị cắt). */
    fun title(step: NavStep): String = buildString {
        append(step.turn.arrow)
        if (step.turn.label.isNotEmpty()) append(' ').append(step.turn.label)
        step.distanceText?.let { append(' ').append(it.replace(" ", "")) } // "200 m" → "200m"
    }

    /** Dòng nhỏ: tên đường. */
    fun body(step: NavStep): String = step.street?.takeIf { it.isNotBlank() } ?: ""

    fun format(step: NavStep): String = title(step) + (body(step).takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")

    fun post(title: String, body: String = "") {
        val full = if (body.isEmpty()) title else "$title · $body"
        val newId = NOTIF_IDS[idIndex]
        val oldId = NOTIF_IDS[1 - idIndex]
        idIndex = 1 - idIndex

        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title)         // dòng to: "→ PHẢI 200m"
            .setContentText(body)           // dòng nhỏ: tên đường
            .setTicker(full)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOngoing(false)              // thông báo "ongoing" thường KHÔNG được chuyển sang band
            .build()
        nm.notify(newId, n)                 // đăng cái MỚI trước (ID khác) → Honor Health thấy là thông báo mới
        nm.cancel(oldId)                    // rồi mới xóa cái cũ, để danh sách không chồng dòng
    }

    fun clear() {
        NOTIF_IDS.forEach { nm.cancel(it) }
        lastTurn = null; lastStreet = null; lastBucket = Int.MAX_VALUE; lastSentAt = 0L
    }

    private fun bucketOf(m: Int?): Int {
        if (m == null) return Int.MAX_VALUE
        // Bucket = mốc nhỏ nhất mà khoảng cách đã xuống dưới. Ví dụ 180 m → 200.
        var b = Int.MAX_VALUE
        for (x in BUCKETS) if (m <= x) b = x
        return b
    }
}
