// src/main/kotlin/men/seeks/rps/util/TimeUtil.kt
package men.seeks.rps.util

// Regex to capture the number and the time unit (h, m, s)
private val DURATION_PATTERN = Regex("(\\d+)([hms])")

/**
 * Parses a duration string (e.g., "1h", "30m", "5s") into milliseconds.
 * Returns 0L if parsing fails.
 */
fun parseDurationStringToMillis(duration: String): Long {
    val matchResult = DURATION_PATTERN.find(duration.trim().lowercase()) ?: return 0L

    val (valueStr, unit) = matchResult.destructured
    val value = valueStr.toLongOrNull() ?: return 0L

    return when (unit) {
        "h" -> value * 60 * 60 * 1000L // Hours to Milliseconds
        "m" -> value * 60 * 1000L      // Minutes to Milliseconds
        "s" -> value * 1000L           // Seconds to Milliseconds
        else -> 0L
    }
}