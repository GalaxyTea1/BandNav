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

    // Thứ tự quan trọng: cụm cụ thể ("chếch phải", "rẽ ngoặt phải") phải đứng trước cụm chung ("phải").
    private val rules: List<Pair<Turn, List<String>>> = listOf(
        Turn.ARRIVE to listOf("da den", "diem den", "ban da den", "arrive", "destination", "you have arrived"),
        Turn.UTURN to listOf("quay dau", "quay lai", "u-turn", "make a u", "uturn"),
        Turn.ROUNDABOUT to listOf("vong xuyen", "bung binh", "roundabout", "traffic circle"),
        Turn.SHARP_LEFT to listOf("re ngoat trai", "re gat trai", "sharp left"),
        Turn.SHARP_RIGHT to listOf("re ngoat phai", "re gat phai", "sharp right"),
        Turn.SLIGHT_LEFT to listOf("cheo trai", "chech trai", "hoi re trai", "slight left", "keep left", "di ben trai", "giu ben trai"),
        Turn.SLIGHT_RIGHT to listOf("cheo phai", "chech phai", "hoi re phai", "slight right", "keep right", "di ben phai", "giu ben phai"),
        Turn.LEFT to listOf("re trai", "turn left", "left onto", "left on"),
        Turn.RIGHT to listOf("re phai", "turn right", "right onto", "right on"),
        Turn.STRAIGHT to listOf("di thang", "tiep tuc", "continue", "head ", "straight")
    )

    fun parse(title: String?, text: String?, bigText: String?): NavStep? {
        val all = listOfNotNull(title, text, bigText).joinToString("  ").trim()
        if (all.isEmpty()) return null

        val key = normalize(all)
        val turn = rules.firstOrNull { (_, words) -> words.any { key.contains(it) } }?.first
            ?: Turn.UNKNOWN

        val match = distanceRegex.find(all)
        val distanceText = match?.value?.trim()
        val distanceMeters = match?.let { toMeters(it.groupValues[1], it.groupValues[2]) }

        val street = extractStreet(listOfNotNull(text, title, bigText))

        // Không có hướng lẫn khoảng cách → có thể không phải thông báo dẫn đường (ví dụ "Đang tìm GPS").
        if (turn == Turn.UNKNOWN && distanceMeters == null) return null
        return NavStep(turn, distanceMeters, distanceText, street)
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
