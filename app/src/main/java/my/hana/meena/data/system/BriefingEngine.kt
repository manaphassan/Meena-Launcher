package my.hana.meena.data.system

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Builds short natural-language story lines from real data on the phone.
 * Every word comes from an actual reading — never a sample or placeholder.
 * Called from the today page; the caller passes in the latest state from
 * each repository so the engine has no dependencies of its own.
 */
object BriefingEngine {

    data class Story(val lines: List<String>)

    /**
     * A one-to-three-line briefing for the current moment, built from whatever
     * data is available right now. Returns null when there is nothing useful to say.
     */
    fun build(
        nowMillis: Long,
        /** Current temperature in Celsius, or null when weather hasn't loaded. */
        tempC: Double? = null,
        weatherCondition: String? = null,
        /** True when rain or thunderstorm is in today's forecast. */
        rainExpected: Boolean = false,
        /** Today's calendar events, sorted by start time. */
        events: List<DeviceCalendarEvent> = emptyList(),
        /** Unread notification count across all apps. */
        unreadCount: Int = 0,
        /** Steps today from Health Connect, or null. */
        steps: Int? = null,
        stepGoal: Int = 10_000,
        /** Today's spending total, or null when spending is off. */
        spentToday: Double? = null,
        /** Screen time today in minutes, or null. */
        screenMinutes: Int? = null,
        /** All-day events that contain "birthday" — detected from the calendar. */
        birthdayEvents: List<DeviceCalendarEvent> = emptyList(),
        is24Hour: Boolean = true,
        currencySymbol: String = "rm",
        /** Today's spending by category, or null when spending is off. */
        spendingByCategory: Map<String, Double>? = null
    ): Story? {
        val lines = mutableListOf<String>()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)

        // Birthday line first — family comes before weather
        val birthdays = birthdayEvents.filter {
            it.isAllDay && it.title.contains("birthday", ignoreCase = true)
        }
        if (birthdays.isNotEmpty()) {
            val names = birthdays.map { PlainText.stripEmoji(it.title).lowercase(Locale.UK) }
            lines += names.joinToString(". ") + "."
        }

        // Time-aware greeting (from the clock, not fabricated)
        val greeting = when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..20 -> "evening"
            else -> null
        }

        // Line 1: meetings + weather (the most glanceable info)
        val todayEvents = events.filter { !it.isAllDay && it.endTime > nowMillis }
        val meetingCount = todayEvents.size
        val nextEvent = todayEvents.minByOrNull { it.startTime }

        val line1Parts = mutableListOf<String>()
        if (meetingCount > 0) {
            line1Parts += if (meetingCount == 1) "1 event today" else "$meetingCount events today"
        }
        if (tempC != null) {
            val temp = "%.0f".format(tempC)
            val condition = weatherCondition?.lowercase()?.takeIf { it.isNotBlank() }
            line1Parts += if (condition != null) "$temp degrees, $condition" else "$temp degrees"
        }
        if (line1Parts.isNotEmpty()) {
            val prefix = if (greeting != null) "$greeting. " else ""
            lines += prefix + line1Parts.joinToString(". ") + "."
        }
        if (rainExpected && hour in 5..18) {
            lines += "rain expected today. bring an umbrella."
        }

        // Line 2: next event or health progress
        if (nextEvent != null) {
            val minutesUntil = ((nextEvent.startTime - nowMillis) / 60_000L).toInt()
            val title = PlainText.stripEmoji(nextEvent.title).lowercase(Locale.UK)
            if (minutesUntil in 1..120) {
                val timeText = if (minutesUntil < 60) "${minutesUntil}m" else "${minutesUntil / 60}h ${minutesUntil % 60}m"
                lines += "$title in $timeText."
            } else if (minutesUntil > 120) {
                val fmt = SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.UK)
                lines += "next: $title at ${fmt.format(java.util.Date(nextEvent.startTime)).lowercase()}."
            }
        } else if (steps != null && stepGoal > 0) {
            val pct = (steps * 100) / stepGoal
            lines += when {
                pct >= 100 -> "$steps steps. goal reached."
                pct >= 50 -> "$steps steps. ${100 - pct}% to go."
                steps > 0 -> "$steps steps so far."
                else -> null
            } ?: ""
        } else if (meetingCount == 0 && hour in 9..17) {
            // Focus time: no meetings running and nothing soon
            val nextTimed = events.filter { !it.isAllDay && it.startTime > nowMillis }.minByOrNull { it.startTime }
            if (nextTimed != null) {
                val minutesUntil = ((nextTimed.startTime - nowMillis) / 60_000L).toInt()
                if (minutesUntil > 60) {
                    val fmt = SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.UK)
                    lines += "clear until ${fmt.format(java.util.Date(nextTimed.startTime)).lowercase()}."
                }
            } else if (tempC != null) {
                // No events at all today
                lines += "no events today."
            }
        }

        // Spending insight during the day: show today's total + top category when significant
        if (hour in 12..17 && spentToday != null && spentToday > 0 && lines.size < 3) {
            val topCat = spendingByCategory?.entries?.maxByOrNull { it.value }
            if (topCat != null) {
                lines += "$currencySymbol %.2f spent today, mostly ${topCat.key}.".format(spentToday)
            } else {
                lines += "$currencySymbol %.2f spent today.".format(spentToday)
            }
        }

        // Line 3: evening summary (after 6pm)
        if (hour >= 18) {
            val parts = mutableListOf<String>()
            if (screenMinutes != null && screenMinutes > 0) {
                val h = screenMinutes / 60
                val m = screenMinutes % 60
                parts += if (h > 0) "${h}h ${m}m screen time" else "${m}m screen time"
            }
            if (spentToday != null && spentToday > 0) {
                val topCat = spendingByCategory?.entries?.maxByOrNull { it.value }
                if (topCat != null && spendingByCategory.size > 1) {
                    parts += "$currencySymbol %.2f spent, mostly ${topCat.key}".format(spentToday)
                } else {
                    parts += "$currencySymbol %.2f spent".format(spentToday)
                }
            }
            if (unreadCount > 0) {
                parts += "$unreadCount unread"
            }
            if (parts.isNotEmpty()) {
                lines += parts.joinToString(". ") + "."
            }
        } else if (unreadCount > 3 && lines.size < 2) {
            // Daytime: mention unread only if significant
            lines += "$unreadCount unread notifications."
        }

        // Remove empty lines
        val cleaned = lines.filter { it.isNotBlank() }
        return if (cleaned.isEmpty()) null else Story(cleaned)
    }
}
