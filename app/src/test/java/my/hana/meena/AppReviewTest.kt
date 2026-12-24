package my.hana.meena

import my.hana.meena.data.system.AppLaunchStats.Entry
import my.hana.meena.ui.hubs.AppReview
import my.hana.meena.ui.hubs.ReviewFilter
import org.junit.Assert.*
import org.junit.Test

class AppReviewTest {
    private val now = 1_800_000_000_000L
    private val cutoff = now - 30L * 86_400_000

    private fun review(entry: Entry? = null, android: Long? = null, installed: Long = 1L) =
        AppReview("Calendar", "org.agenda", installed, entry, android, now)

    @Test fun missingHistoryIsNotAnOldLaunch() {
        val app = review()
        assertTrue(app.noMeenaLaunch)
        assertNull(app.lastUsed)
        assertFalse(app.inactive)
    }

    @Test fun thirtyFullDaysIsInclusive() {
        assertTrue(review(Entry(1, cutoff)).inactive)
        assertFalse(review(Entry(1, cutoff + 1)).inactive)
    }

    @Test fun newestEvidenceWinsWithoutInventingAMeenaLaunch() {
        assertTrue(review(android = cutoff).noMeenaLaunch)
        assertTrue(review(android = cutoff).inactive)
        assertFalse(review(Entry(1, cutoff), now).inactive)
        assertEquals(now, review(Entry(1, now), cutoff).lastUsed)
    }

    @Test fun ignoreInvalidDatesAndPreviousInstalls() {
        assertNull(review(Entry(1, 0), now + 1).lastUsed)
        assertFalse(review(Entry(1, 0)).noMeenaLaunch)
        assertNull(review(Entry(0, cutoff), -1).lastUsed)
        assertNull(review(Entry(1, cutoff), cutoff, installed = cutoff + 1).lastUsed)
        assertEquals(cutoff, review(Entry(1, cutoff), now + 1).lastUsed)
    }

    @Test fun missingRequiresNoValidRecordFromEitherSource() {
        val missing = review(Entry(0, cutoff), now + 1)
        assertTrue(missing.matches("", ReviewFilter.MISSING))
        assertFalse(missing.matches("", ReviewFilter.DAYS_30))
        assertFalse(missing.matches("", ReviewFilter.DAYS_90))
        assertFalse(review(android = cutoff).matches("", ReviewFilter.MISSING))
        assertFalse(review(Entry(1, now)).matches("", ReviewFilter.MISSING))
    }

    @Test fun ageFiltersUseNewestRecordAndKeepBothSources() {
        val ninety = now - 90L * 86_400_000
        val app = review(Entry(1, ninety), ninety + 1)
        assertEquals(ninety, app.meenaLaunch)
        assertEquals(ninety + 1, app.androidUsage)
        assertFalse(app.matches("", ReviewFilter.DAYS_90))
        assertTrue(app.matches("agenda", ReviewFilter.DAYS_30))
        assertFalse(app.matches("music", ReviewFilter.DAYS_30))
        assertTrue(review(Entry(1, ninety)).matches("", ReviewFilter.DAYS_90))
        assertFalse(review(Entry(1, now), ninety).matches("", ReviewFilter.DAYS_30))
    }

    @Test fun systemAppsAreVisibleButNeverSuggested() {
        val app = AppReview("Clock", "org.clock", 1L, null, 1L, now, systemApp = true)
        assertFalse(app.inactive)
        assertFalse(app.matches("", ReviewFilter.DAYS_30))
        assertFalse(app.matches("", ReviewFilter.DAYS_90))
        assertTrue(app.matches("clock", ReviewFilter.ALL))
        assertTrue(review().matches("", ReviewFilter.ALL))
        assertTrue(review(android = now).matches("", ReviewFilter.ALL))
    }

    @Test fun searchMatchesLabelOrIdIgnoringCaseAndOuterSpaces() {
        assertTrue(review().matches(" CAL "))
        assertTrue(review().matches("AGENDA"))
        assertTrue(review().matches(" "))
        assertFalse(review().matches("music"))
    }
}
