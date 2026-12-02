package my.hana.meena

import my.hana.meena.data.system.BriefingEngine
import my.hana.meena.data.system.DeviceCalendarEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class BriefingEngineTest {

    private val tz = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    private fun at(text: String): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.parse(text)!!.time

    @Test
    fun morningWithMeetingsAndWeather() {
        val now = at("2026-12-02 08:30")
        val events = listOf(
            DeviceCalendarEvent(1, "Standup", at("2026-12-02 09:00"), at("2026-12-02 09:30"), false),
            DeviceCalendarEvent(2, "Lunch", at("2026-12-02 12:00"), at("2026-12-02 13:00"), false)
        )
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 28.0,
            weatherCondition = "partly cloudy",
            events = events,
            is24Hour = true
        )
        assertNotNull(story)
        assertTrue(story!!.lines[0].contains("morning"))
        assertTrue(story.lines[0].contains("2 events"))
        assertTrue(story.lines[0].contains("28"))
        assertTrue(story.lines[1].contains("standup"))
    }

    @Test
    fun eveningSummary() {
        val now = at("2026-12-02 20:00")
        val story = BriefingEngine.build(
            nowMillis = now,
            screenMinutes = 180,
            spentToday = 45.50,
            unreadCount = 5,
            is24Hour = true
        )
        assertNotNull(story)
        val evening = story!!.lines.joinToString(" ")
        assertTrue(evening.contains("3h 0m screen time"))
        assertTrue(evening.contains("45.50 spent"))
        assertTrue(evening.contains("5 unread"))
    }

    @Test
    fun noDataReturnsNull() {
        val now = at("2026-12-02 14:00")
        val story = BriefingEngine.build(nowMillis = now)
        assertNull(story)
    }

    @Test
    fun stepsProgress() {
        val now = at("2026-12-02 15:00")
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 30.0,
            steps = 6000,
            stepGoal = 10000,
            is24Hour = true
        )
        assertNotNull(story)
        val text = story!!.lines.joinToString(" ")
        assertTrue(text.contains("6000 steps"))
        assertTrue(text.contains("40% to go"))
    }

    @Test
    fun birthdayShowsFirst() {
        val now = at("2026-12-02 09:00")
        val birthday = DeviceCalendarEvent(
            5, "Isa's Birthday", at("2026-12-02 00:00"),
            at("2026-12-03 00:00"), isAllDay = true
        )
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 28.0,
            birthdayEvents = listOf(birthday),
            is24Hour = true
        )
        assertNotNull(story)
        // Birthday should be the FIRST line
        assertTrue(story!!.lines[0].contains("birthday"))
    }

    @Test
    fun focusTimeWhenClear() {
        val now = at("2026-12-02 10:00")
        val laterEvent = DeviceCalendarEvent(
            6, "Review", at("2026-12-02 14:00"),
            at("2026-12-02 15:00"), isAllDay = false
        )
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 29.0,
            events = listOf(laterEvent),
            is24Hour = true
        )
        assertNotNull(story)
        val text = story!!.lines.joinToString(" ")
        assertTrue("should mention the event or clear time", text.contains("review") || text.contains("clear"))
    }

    @Test
    fun rainWarning() {
        val now = at("2026-12-02 08:00")
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 28.0,
            weatherCondition = "partly cloudy",
            rainExpected = true,
            is24Hour = true
        )
        assertNotNull(story)
        val text = story!!.lines.joinToString(" ")
        assertTrue(text.contains("umbrella"))
    }
}
