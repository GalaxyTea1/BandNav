package com.trong.bandnav

import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log nhỏ trong bộ nhớ để hiện lên màn hình app (dễ debug khi đang thử). */
object AppLog {
    @Volatile var enabled = true

    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val lines = ArrayDeque<String>()
    private val rawLines = ArrayDeque<String>()
    private val main = Handler(Looper.getMainLooper())
    var listener: (() -> Unit)? = null

    @Synchronized fun add(s: String) { push(lines, s, 150) }
    @Synchronized fun raw(s: String) {
        if (rawLines.lastOrNull()?.endsWith(s) == true) return // bỏ bản trùng liên tiếp
        push(rawLines, s, 80)
    }

    @Synchronized fun events(): List<String> = lines.toList().asReversed()
    @Synchronized fun raws(): List<String> = rawLines.toList().asReversed()

    private fun push(q: ArrayDeque<String>, s: String, max: Int) {
        q.addLast("${fmt.format(Date())}  $s")
        while (q.size > max) q.removeFirst()
        main.post { listener?.invoke() }
    }
}
