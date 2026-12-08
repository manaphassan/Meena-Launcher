package my.hana.meena.data.system

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
        /** All-day events that contain "birthday" — may include the coming days; only today's are told. */
        birthdayEvents: List<DeviceCalendarEvent> = emptyList(),
        is24Hour: Boolean = true,
        currencySymbol: String = "rm",
        /** Today's spending by category, or null when spending is off. */
        spendingByCategory: Map<String, Double>? = null
    ): Story? {
        val lines = mutableListOf<String>()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val isEvening = hour >= 18

        // Birthday line first — family comes before weather. Today's only, each one once
        // (holiday calendars often repeat the same event).
        val birthdayTitles = birthdayEvents
            .filter { it.isAllDay && it.title.contains("birthday", ignoreCase = true) && isAllDayToday(it.startTime, nowMillis) }
            .map { PlainText.stripEmoji(it.title).lowercase(Locale.UK).replace('\u2019', '\'').trim().trimEnd('.', '!') }
            .distinct()
        if (birthdayTitles.isNotEmpty()) {
            val owners = birthdayTitles.map { OWNER.matchEntire(it)?.groupValues?.get(1)?.trim() }
            lines += when {
                owners.any { it.isNullOrBlank() } -> naturalJoin(birthdayTitles) + " today."
                owners.size == 1 -> "it's ${owners.first()}'s birthday today."
                else -> "birthdays today: ${naturalJoin(owners.filterNotNull())}."
            }
        }

        // Time-aware greeting (from the clock, not fabricated)
        val greeting = when (hour) {
            in 5..11 -> "good morning"
            in 12..16 -> "good afternoon"
            in 17..23 -> "good evening"
            else -> null
        }

        // Line 1: greeting, meetings and weather (the most glanceable info)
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
            lines += prefix + line1Parts.joinToString(", ") + "."
        }
        if (rainExpected && hour in 5..18) {
            lines += "rain expected today. bring an umbrella."
        }

        // Line 2: next event, or step progress during the day (the evening line covers steps)
        if (nextEvent != null) {
            val minutesUntil = ((nextEvent.startTime - nowMillis) / 60_000L).toInt()
            val title = PlainText.stripEmoji(nextEvent.title).lowercase(Locale.UK)
            if (minutesUntil in 1..120) {
                val timeText = if (minutesUntil < 60) "${minutesUntil}m" else "${minutesUntil / 60}h ${minutesUntil % 60}m"
                lines += "$title in $timeText."
            } else if (minutesUntil > 120) {
                val fmt = SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.UK)
                lines += "next: $title at ${fmt.format(Date(nextEvent.startTime)).lowercase()}."
            }
        } else if (!isEvening && steps != null && steps > 0 && stepGoal > 0) {
            val pct = (steps * 100) / stepGoal
            lines += when {
                pct >= 100 -> "$steps steps. goal reached."
                pct >= 50 -> "$steps steps. ${100 - pct}% to go."
                else -> "$steps steps so far."
            }
        } else if (meetingCount == 0 && hour in 9..17) {
            // Focus time: no meetings running and nothing soon
            val nextTimed = events.filter { !it.isAllDay && it.startTime > nowMillis }.minByOrNull { it.startTime }
            if (nextTimed != null) {
                val minutesUntil = ((nextTimed.startTime - nowMillis) / 60_000L).toInt()
                if (minutesUntil > 60) {
                    val fmt = SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.UK)
                    lines += "clear until ${fmt.format(Date(nextTimed.startTime)).lowercase()}."
                }
            } else if (tempC != null) {
                lines += "no events today."
            }
        }

        val topCategory = spendingByCategory?.takeIf { it.size > 1 }?.maxByOrNull { it.value }?.key

        // Spending during the afternoon: today's total and where most of it went
        if (hour in 12..17 && spentToday != null && spentToday > 0 && lines.size < 3) {
            val spent = "$currencySymbol %.2f".format(spentToday)
            lines += if (topCategory != null) "$spent spent today, mostly on $topCategory." else "$spent spent today."
        }

        // Evening: one line that sums up the day
        if (isEvening) {
            val parts = mutableListOf<String>()
            if (steps != null && steps > 0) {
                parts += if (stepGoal > 0 && steps >= stepGoal) "$steps steps (goal reached)" else "$steps steps"
            }
            if (screenMinutes != null && screenMinutes > 0) {
                val h = screenMinutes / 60
                val m = screenMinutes % 60
                parts += when {
                    h > 0 && m > 0 -> "${h}h ${m}m screen time"
                    h > 0 -> "${h}h screen time"
                    else -> "${m}m screen time"
                }
            }
            if (spentToday != null && spentToday > 0) {
                val spent = "$currencySymbol %.2f spent".format(spentToday)
                parts += if (topCategory != null) "$spent mostly on $topCategory" else spent
            }
            if (unreadCount > 0) {
                parts += "$unreadCount unread"
            }
            if (parts.isNotEmpty()) {
                lines += "today: ${naturalJoin(parts)}."
            }
        } else if (unreadCount > 3 && lines.size < 2) {
            // Daytime: mention unread only if significant
            lines += "$unreadCount unread notifications."
        }

        val cleaned = lines.filter { it.isNotBlank() }
        return if (cleaned.isEmpty()) null else Story(cleaned)
    }

    /** "ali's birthday" -> "ali". Titles that don't follow the pattern are told as they are. */
    private val OWNER = Regex("""^(.+?)'s birthday$""")

    /** "a", "a and b", "a, b and c". */
    internal fun naturalJoin(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }

    /**
     * All-day events are stored at midnight UTC (CalendarContract); some sources use local
     * midnight instead. Either way, match them to today's local date — never the coming days.
     */
    internal fun isAllDayToday(startMillis: Long, nowMillis: Long): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        val utc = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        if (utc.format(Date(startMillis)) == today) return true
        val local = Calendar.getInstance().apply { timeInMillis = startMillis }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startMillis)) == today &&
            local.get(Calendar.HOUR_OF_DAY) == 0 && local.get(Calendar.MINUTE) == 0
    }
}
