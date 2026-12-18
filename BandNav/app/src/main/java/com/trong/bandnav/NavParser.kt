package com.trong.bandnav

import java.text.Normalizer

/** Một bước chỉ đường đã rút gọn, đủ để hiện trên band. */
data class NavStep(
    val turn: Turn,
    val distanceMeters: Int?,   // null nếu không đọc được khoảng cách
    val distanceText: String?,  // giữ nguyên chữ gốc, ví dụ "200 m", "1,2 km"
    val street: String?
)

// Chỉ dùng mũi tên trong khối U+2190–2199 (← ↑ → ↓ ↖ ↗ ↘ ↙): font của Honor Band 9 có sẵn khối này.
// Các mũi tên như ↰ ↱ ⤺ ⟳ không hiển thị được trên band nên thay bằng ký tự ASCII.
enum class Turn(val arrow: String, val label: String) {
    STRAIGHT("↑", "THẲNG"),
    SLIGHT_LEFT("↖", "CHẾCH TRÁI"),
    SLIGHT_RIGHT("↗", "CHẾCH PHẢI"),
    LEFT("←", "TRÁI"),
    RIGHT("→", "PHẢI"),
    SHARP_LEFT("↙", "GẮT TRÁI"),
    SHARP_RIGHT("↘", "GẮT PHẢI"),
    UTURN("↓", "QUAY ĐẦU"),
    ROUNDABOUT("O", "VÒNG XUYẾN"),
    ARRIVE("*", "ĐẾN NƠI"),
    UNKNOWN("-", "")
}

/**
 * Đọc chữ trong thông báo Google Maps và đoán hướng rẽ.
 *
 * Lưu ý: bản thử nghiệm phân loại theo CHỮ (tiếng Việt + tiếng Anh), không theo icon mũi tên.
 * Định dạng thông báo của Google Maps có thể khác theo phiên bản/ngôn ngữ, nên hãy xem
 * mục "Thông báo gốc" trong app để chỉnh lại các từ khóa bên dưới nếu cần.
 */
object NavParser {

    private val distanceRegex =
        Regex("""(\d+(?:[.,]\d+)?)\s?(km|m|mi|ft)\b""", RegexOption.IGNORE_CASE)

    // Cụm cụ thể ("chếch phải", "rẽ ngoặt phải") phải đứng TRƯỚC cụm chung trong cùng một vị trí.
    private val rules: List<Pair<Turn, List<String>>> = listOf(
        Turn.ARRIVE to listOf("da den", "diem den", "ban da den", "arrive", "destination", "you have arrived"),
        Turn.UTURN to listOf("quay dau", "quay lai", "u-turn", "make a u", "uturn"),
        Turn.SHARP_LEFT to listOf("re ngoat trai", "re gat trai", "re ngoat sang trai", "sharp left"),
        Turn.SHARP_RIGHT to listOf("re ngoat phai", "re gat phai", "re ngoat sang phai", "sharp right"),
        Turn.SLIGHT_LEFT to listOf("cheo trai", "chech trai", "cheo sang trai", "chech sang trai", "hoi re trai", "slight left", "keep left", "di ben trai", "giu ben trai", "di ve ben trai"),
        Turn.SLIGHT_RIGHT to listOf("cheo phai", "chech phai", "cheo sang phai", "chech sang phai", "hoi re phai", "slight right", "keep right", "di ben phai", "giu ben phai", "di ve ben phai"),
        Turn.LEFT to listOf("re trai", "re sang trai", "queo trai", "turn left", "left onto", "left on"),
        Turn.RIGHT to listOf("re phai", "re sang phai", "queo phai", "turn right", "right onto", "right on"),
        Turn.ROUNDABOUT to listOf("vong xuyen", "bung binh", "vong xoay", "roundabout", "traffic circle"),
        Turn.STRAIGHT to listOf("di thang", "tiep tuc", "continue", "head ", "straight")
    )

    fun parse(title: String?, text: String?, bigText: String?): NavStep? {
        // Ưu tiên title + text (chỉ dẫn HIỆN TẠI). bigText đôi khi có thêm bước sau ("Sau đó…")
        // → chỉ dùng bigText khi title + text không có hướng nào.
        val main = listOfNotNull(title, text).joinToString("  ").trim()
        val all = listOfNotNull(title, text, bigText).joinToString("  ").trim()
        if (all.isEmpty()) return null

        val turn = detectTurn(main) ?: detectTurn(cutAtThen(bigText ?: "")) ?: Turn.UNKNOWN

        val match = distanceRegex.find(main) ?: distanceRegex.find(all)
        val distanceText = match?.value?.trim()
        val distanceMeters = match?.let { toMeters(it.groupValues[1], it.groupValues[2]) }

        val street = extractStreet(listOfNotNull(text, title))

        // Không có hướng lẫn khoảng cách → có thể không phải thông báo dẫn đường (ví dụ "Đang tìm GPS").
        if (turn == Turn.UNKNOWN && distanceMeters == null) return null
        return NavStep(turn, distanceMeters, distanceText, street)
    }

    /**
     * Chọn hướng có từ khóa xuất hiện SỚM NHẤT trong câu.
     * Ví dụ "Rẽ trái rồi đi vào vòng xuyến" → TRÁI (trước đây bị nhận nhầm thành vòng xuyến).
     */
    private fun detectTurn(raw: String): Turn? {
        if (raw.isBlank()) return null
        val key = normalize(raw)
        var best: Turn? = null
        var bestPos = Int.MAX_VALUE
        var bestLen = 0
        for ((turn, words) in rules) for (w in words) {
            val pos = key.indexOf(w)
            if (pos < 0) continue
            // Cùng vị trí thì lấy cụm dài hơn (cụ thể hơn): "re ngoat trai" thắng "re trai".
            if (pos < bestPos || (pos == bestPos && w.length > bestLen)) {
                best = turn; bestPos = pos; bestLen = w.length
            }
        }
        return best
    }

    /** Bỏ phần "sau đó / rồi / then …" (bước kế tiếp) để không lẫn với bước hiện tại. */
    private fun cutAtThen(s: String): String {
        val key = normalize(s)
        val i = listOf(" sau do", " roi ", " then ").map { key.indexOf(it) }.filter { it >= 0 }.minOrNull()
        return if (i != null) s.substring(0, i) else s
    }

    /** Bỏ dấu tiếng Việt + chữ thường để so khớp từ khóa dễ hơn. */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('đ', 'd').replace('Đ', 'D')
            .lowercase()

    private fun toMeters(num: String, unit: String): Int? {
        val v = num.replace(',', '.').toDoubleOrNull() ?: return null
        return when (unit.lowercase()) {
            "km" -> (v * 1000).toInt()
            "m" -> v.toInt()
            "mi" -> (v * 1609.34).toInt()
            "ft" -> (v * 0.3048).toInt()
            else -> null
        }
    }

    /** Lấy tên đường sau "vào"/"onto"/"toward"; nếu không có thì lấy dòng không chứa khoảng cách. */
    private fun extractStreet(lines: List<String>): String? {
        val markers = listOf(" vào ", " sang ", " theo ", " về phía ", " onto ", " on ", " toward ", " towards ")
        for (line in lines) {
            for (m in markers) {
                val i = line.indexOf(m, ignoreCase = true)
                if (i >= 0) return clean(line.substring(i + m.length))
            }
        }
        return lines.firstOrNull { distanceRegex.find(it) == null && it.isNotBlank() }?.let { clean(it) }
    }

    private fun clean(s: String) = s.trim().trimEnd('.', ',').take(40)
}
