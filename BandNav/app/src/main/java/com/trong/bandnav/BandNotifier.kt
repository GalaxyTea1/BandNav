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
        private const val NOTIF_ID = 4201

        // Các mốc khoảng cách (m). Bắn thông báo khi vượt qua một mốc mới.
        private val BUCKETS = intArrayOf(1000, 500, 200, 50)

        // Khoảng cách tối thiểu giữa 2 lần rung, trừ khi đổi hướng rẽ.
        private const val MIN_INTERVAL_MS = 4000L
    }

    private val nm = context.getSystemService(NotificationManager::class.java)

    private var lastTurn: Turn? = null
    private var lastStreet: String? = null
    private var lastBucket: Int = Int.MAX_VALUE
    private var lastSentAt = 0L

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

        val line = format(step)
        post(line)
        return line
    }

    fun format(step: NavStep): String = buildString {
        append(step.turn.arrow)
        step.distanceText?.let { append(' ').append(it) }
        step.street?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
    }

    fun post(line: String) {
        // Xóa thông báo cũ để danh sách trên band không bị chồng nhiều dòng.
        nm.cancel(NOTIF_ID)
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(line)          // band thường hiện title to nhất → để luôn cả chỉ dẫn ở đây
            .setContentText("BandNav")
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setOngoing(false)              // thông báo "ongoing" thường KHÔNG được chuyển sang band
            .build()
        nm.notify(NOTIF_ID, n)
    }

    fun clear() {
        nm.cancel(NOTIF_ID)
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
