package com.trong.bandnav

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Nghe thông báo của Google Maps, rút gọn rồi chuyển cho BandNotifier. */
class NavListenerService : NotificationListenerService() {

    companion object {
        val MAPS_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.google.android.apps.mapslite"
        )
    }

    private lateinit var notifier: BandNotifier

    override fun onCreate() {
        super.onCreate()
        notifier = BandNotifier(this)
    }

    override fun onListenerConnected() {
        AppLog.add("✅ Đã kết nối dịch vụ đọc thông báo")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in MAPS_PACKAGES) return
        if (!AppLog.enabled) return

        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        // Ghi lại bản gốc để bạn xem Google Maps thực sự gửi gì → chỉnh từ khóa trong NavParser.
        AppLog.raw("title=$title | text=$text | big=$big | sub=$sub")

        val step = NavParser.parse(title, text, big) ?: return
        val sent = notifier.onStep(step)
        if (sent != null) AppLog.add("→ band: $sent")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName in MAPS_PACKAGES) {
            notifier.clear()
            AppLog.add("⏹ Google Maps kết thúc dẫn đường")
        }
    }
}
