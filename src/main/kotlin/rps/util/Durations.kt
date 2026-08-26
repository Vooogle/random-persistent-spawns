package rps.util

/**
 * Reads and prints the short duration strings used in the config, like 60s, 4h or
 * 30d. Values add up, so 1h30m works too.
 */
object Durations {

    private val UNITS = linkedMapOf(
        "ms" to 1L,
        "s" to 1_000L,
        "m" to 60_000L,
        "h" to 3_600_000L,
        "d" to 86_400_000L,
        "w" to 604_800_000L,
    )

    private val TOKEN = Regex("(\\d+)\\s*(ms|[smhdw])", RegexOption.IGNORE_CASE)

    /** Parses a duration into millis, falling back to the default when it cannot. */
    fun millis(raw: String?, default: Long = 0L): Long {
        if (raw.isNullOrBlank()) return default
        val matches = TOKEN.findAll(raw.lowercase()).toList()
        if (matches.isEmpty()) return raw.trim().toLongOrNull()?.let { it * 1000L } ?: default
        var total = 0L
        for (m in matches) {
            val amount = m.groupValues[1].toLongOrNull() ?: continue
            val unit = UNITS[m.groupValues[2]] ?: continue
            total += amount * unit
        }
        return total
    }

    /** Converts a duration into ticks, rounded down. */
    fun ticks(raw: String?, default: Long = 0L): Long = millis(raw, default) / 50L

    /** Remaining time in a readable form, like 3d 4h or 12m 5s. */
    fun format(remainingMillis: Long): String {
        if (remainingMillis <= 0) return "0s"
        var ms = remainingMillis
        val parts = mutableListOf<String>()
        for ((suffix, unitMs) in listOf("d" to 86_400_000L, "h" to 3_600_000L, "m" to 60_000L, "s" to 1_000L)) {
            val value = ms / unitMs
            if (value > 0) {
                parts += "$value$suffix"
                ms -= value * unitMs
            }
            if (parts.size == 2) break
        }
        return if (parts.isEmpty()) "0s" else parts.joinToString(" ")
    }
}
