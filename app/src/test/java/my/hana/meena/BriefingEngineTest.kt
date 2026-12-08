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
        assertTrue(evening.contains("3h screen time"))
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
    fun duplicateBirthdaysAreToldOnceAndReadNaturally() {
        val now = at("2026-12-08 22:30")
        fun bday(id: Long, title: String) = DeviceCalendarEvent(
            id, title, at("2026-12-08 00:00"), at("2026-12-09 00:00"), isAllDay = true
        )
        val story = BriefingEngine.build(
            nowMillis = now,
            birthdayEvents = listOf(
                bday(1, "Siti Hajar's birthday"),
                bday(2, "Sultan of Selangor\u2019s birthday"),
                bday(3, "Sultan of Selangor\u2019s birthday"),
                bday(4, "Sultan of Selangor's birthday")
            )
        )
        assertEquals("birthdays today: siti hajar and sultan of selangor.", story!!.lines[0])
    }

    @Test
    fun birthdaysOnComingDaysAreNotToldToday() {
        val now = at("2026-12-08 09:00")
        val later = DeviceCalendarEvent(
            7, "Ali's birthday", at("2026-12-11 00:00"), at("2026-12-12 00:00"), isAllDay = true
        )
        val story = BriefingEngine.build(nowMillis = now, tempC = 28.0, birthdayEvents = listOf(later))
        assertTrue(story!!.lines.none { it.contains("birthday") })
    }

    @Test
    fun eveningFoldsTheDayIntoOneLine() {
        val now = at("2026-12-08 22:30")
        val story = BriefingEngine.build(
            nowMillis = now,
            tempC = 26.0,
            weatherCondition = "overcast",
            steps = 3589,
            screenMinutes = 356,
            unreadCount = 1
        )
        assertEquals(
            listOf(
                "good evening. 26 degrees, overcast.",
                "today: 3589 steps, 5h 56m screen time and 1 unread."
            ),
            story!!.lines
        )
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
