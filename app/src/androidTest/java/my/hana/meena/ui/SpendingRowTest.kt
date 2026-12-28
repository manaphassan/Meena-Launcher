package my.hana.meena.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import my.hana.meena.theme.MeenaLauncherTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import my.hana.meena.R
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.SpendingPoint
import my.hana.meena.data.system.DuplicateDecision
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.DuplicateReview
import my.hana.meena.ui.hubs.SpendingRow
import my.hana.meena.ui.hubs.SpendingGlance
import my.hana.meena.ui.hubs.spendingSeries

import my.hana.meena.data.system.PrivacyVeil
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpendingRowTest {
    @get:Rule val rule = createComposeRule()
    private val row = SpendingTransaction("test", "Test Bank", "t", "Market", "inferred card", 6000.0, 1L, "02:30 PM")

    @Test fun tapShowsSavedBankAndActionsWithoutClaimingAnInferredCard() {
        var deleted: String? = null
        rule.setMeenaContent { SpendingRow(row, "rm", onDelete = { deleted = it.id }, onCategory = {}) }
        rule.onNodeWithText("rm 6,000.00").assertIsDisplayed()
        rule.onNodeWithText("test bank", substring = true).assertIsDisplayed()
        rule.onNodeWithText("market").performClick()
        rule.onNodeWithText(str(R.string.spending_record_hint)).assertIsDisplayed()
        rule.onNodeWithText("inferred card", substring = true).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.spending_delete_title)).performClick()
        rule.runOnIdle { assertEquals(row.id, deleted) }
    }

    @Test fun narrowRowKeepsTheAmountAndRevealsTheFullMerchant() {
        val name = "long merchant name for a narrow screen"
        rule.setContent {
            MeenaLauncherTheme(fontScalePercent = 130) {
                Box(Modifier.width(272.dp)) {
                    SpendingRow(row.copy(merchant = name, bank = ""), "rm")
                }
            }
        }
        rule.onNodeWithText("rm 6,000.00").assertIsDisplayed().performClick()
        rule.onNodeWithText(name).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.spending_source_missing)).assertIsDisplayed()
    }

    @Test fun possibleDuplicateShowsBothSourcesAndTargetsOnlyTheTappedRecord() {
        val payment = row.copy(merchant = "your payment method", bank = "wallet", formattedTime = "10:27 AM")
        val card = row.copy(id = "card", merchant = "card transaction", formattedTime = "10:56 AM")
        var selected: String? = null
        rule.setMeenaContent {
            SpendingRow(card, "rm", onDelete = { selected = it.id }, onCategory = {}, duplicate = payment)
        }
        rule.onNodeWithText(str(R.string.spending_possible_duplicate)).assertIsDisplayed().performClick()
        rule.onNodeWithText("wallet", substring = true).assertIsDisplayed()
        rule.onNodeWithText("10:27 am", substring = true).assertIsDisplayed()
        rule.onNodeWithText("10:56 am", substring = true).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.spending_delete_title)).performClick()
        rule.runOnIdle { assertEquals("card", selected) }
    }

    @Test fun reviewActionsTargetThisEntryAndUndoFromItsPartner() {
        val other = row.copy(id = "other", bank = "wallet")
        val decisions = mutableListOf<DuplicateDecision>()
        rule.setMeenaContent {
            SpendingRow(row, "rm", duplicate = other, onReview = { decisions.add(it) })
        }
        rule.onNodeWithText("market").performClick()
        rule.onNodeWithText(str(R.string.spending_confirm_duplicate)).performClick()
        rule.onNodeWithText(str(R.string.spending_keep_both)).performClick()
        rule.runOnIdle { assertEquals(listOf(DuplicateDecision.EXCLUDE, DuplicateDecision.KEEP_BOTH), decisions) }
    }

    @Test fun countedPartnerOffersUndoInsteadOfAnotherWarning() {
        var decision: DuplicateDecision? = null
        rule.setMeenaContent {
            SpendingRow(row.copy(review = DuplicateReview("other", excluded = false, keepBoth = false)), "rm",
                onReview = { decision = it })
        }
        rule.onNodeWithText(str(R.string.spending_counted_once)).performClick()
        rule.onNodeWithText(str(R.string.spending_possible_duplicate)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.spending_undo_review)).performClick()
        rule.runOnIdle { assertEquals(DuplicateDecision.UNDO, decision) }
    }

    @Test fun suspiciousLabelCanBeKeptOrExcludedWithoutDeletion() {
        val decisions = mutableListOf<EntryDecision?>()
        rule.setMeenaContent { SpendingRow(row.copy(merchant = "kepada ganjaran"), "rm", onEntry = { decisions.add(it) }) }
        rule.onNodeWithText(str(R.string.spending_check_entry)).performClick()
        rule.onNodeWithText(str(R.string.spending_keep_entry)).performClick()
        rule.onNodeWithText(str(R.string.spending_exclude_entry)).performClick()
        rule.runOnIdle { assertEquals(listOf(EntryDecision.KEEP, EntryDecision.EXCLUDE), decisions) }
    }

    @Test fun excludedEntryCanBeRestored() {
        var restored = false
        rule.setMeenaContent {
            SpendingRow(row.copy(entryDecision = EntryDecision.EXCLUDE), "rm", onEntry = { restored = it == null })
        }
        rule.onNodeWithText("market").performClick()
        rule.onNodeWithText(str(R.string.spending_restore_entry)).performClick()
        rule.runOnIdle { assertTrue(restored) }
    }

    @Test fun spendingGlanceTracksCurrencyChangesWithoutCombiningPayments() {
        val now = Calendar.getInstance()
        val local = row.copy(timestamp = now.timeInMillis, amount = 100.0,
            monthKey = my.hana.meena.data.system.SpendingRepository.thisMonthKey(),
            movement = my.hana.meena.data.system.Movement("MYR"))
        val foreign = local.copy(id = "foreign", amount = 20.0, movement = my.hana.meena.data.system.Movement("USD"))
        val currency = androidx.compose.runtime.mutableStateOf("MYR")
        val rows = listOf(local, foreign)
        rule.setMeenaContent {
            my.hana.meena.ui.hubs.LiveSpendingGlance(rows, currency.value, currency.value.lowercase(),
                emptyMap(), animate = false, covered = false) { _, _, _ -> }
        }
        fun checkTotals() {
            val tile = my.hana.meena.ui.hubs.moneyTileSnapshot(emptyList(), rows, emptyList(), null, currency.value, now)
            val amount = my.hana.meena.ui.hubs.spendingValue(tile.series.days.last().total)
            val label = "${currency.value.lowercase()} $amount"
            assertTrue(rule.onAllNodesWithText(label).fetchSemanticsNodes().size >= 2)
            rule.onNodeWithText("120.00", substring = true).assertDoesNotExist()
        }
        checkTotals()
        rule.runOnIdle { currency.value = "USD" }
        checkTotals()
    }

    @Test fun foreignReviewEntryUsesRecordedCurrency() {
        val usd = row.copy(movement = my.hana.meena.data.system.Movement("USD"))
        rule.setMeenaContent { SpendingRow(usd, "rm") }
        rule.onNodeWithText("usd", substring = true).assertIsDisplayed()
        rule.onNodeWithText("rm 6,000", substring = true).assertDoesNotExist()
    }

    @Test fun narrowTimelineKeepsEveryDayAndMonthTappableInChartOrder() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.JANUARY, 2, 12, 0) }
        val series = spendingSeries(listOf(row.copy(timestamp = now.timeInMillis, monthKey = "2026-01")), now)
        val routes = mutableListOf<Triple<SpendingPeriod, String, String?>>()
        rule.setContent {
            MeenaLauncherTheme(fontScalePercent = 130) {
                Box(Modifier.width(272.dp)) {
                    SpendingGlance(series, "rm", emptyMap(), animate = false) { period, key, category ->
                        routes.add(Triple(period, key, category))
                    }
                }
            }
        }
        fun checkTargets(points: List<SpendingPoint>, period: SpendingPeriod) {
            val bounds = points.map { point ->
                val target = rule.onNodeWithText(point.label).assertIsDisplayed()
                    .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                val rect = target.getBoundsInRoot()
                target.performClick()
                rule.runOnIdle {
                    assertEquals(Triple(period, point.key, null), routes.single())
                    routes.clear()
                }
                rect
            }
            bounds.forEachIndexed { index, rect ->
                val center = (rect.left + rect.right) / 2 - bounds.first().left
                assertEquals(24f + 224f * index / points.lastIndex, center.value, 1f)
                bounds.take(index).forEach { previous ->
                    assertTrue(previous.right <= rect.left || previous.bottom <= rect.top || rect.bottom <= previous.top)
                }
            }
        }
        checkTargets(series.days, SpendingPeriod.DAY)
        rule.onNodeWithText(str(R.string.spending_next_chart)).performClick()
        checkTargets(series.months, SpendingPeriod.MONTH)
    }

    @Test fun staticGlanceNavigatesByDayMonthAndCategoryAndHonoursPrivacy() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.JANUARY, 2, 12, 0) }
        val series = spendingSeries(listOf(row.copy(timestamp = now.timeInMillis, monthKey = "2026-01", category = "food")), now)
        val targets = mutableListOf<String>()
        rule.setContent {
            MeenaLauncherTheme(fontScalePercent = 130) {
                Box(Modifier.width(272.dp)) {
                    SpendingGlance(series, "rm", mapOf("food" to 7000.0), animate = false) { period, key, category ->
                        targets.add(category ?: key)
                    }
                }
            }
        }
        val next = str(R.string.spending_next_chart)
        rule.onNodeWithText(str(R.string.spending_glance_today)).performClick()
        rule.onNodeWithText(str(R.string.spending_glance_month)).performClick()
        rule.onNodeWithText("thu").performClick()
        rule.onNodeWithText(next).performClick()
        rule.onNodeWithText("dec").performClick()
        rule.onNodeWithText(next).performClick()
        rule.onNodeWithText("food").performClick()
        rule.onNodeWithText(next).performClick()
        rule.onNodeWithText(str(R.string.spending_budget)).assertIsDisplayed()
        rule.runOnIdle { assertEquals(listOf("2026-01-02", "2026-01", "2026-01-01", "2025-12", "food"), targets) }
        try {
            rule.runOnIdle { PrivacyVeil.toggle() }
            rule.onNodeWithText("food").assertDoesNotExist()
            rule.onNodeWithText("6,000", substring = true).assertDoesNotExist()
        } finally {
            rule.runOnIdle { PrivacyVeil.show() }
        }
    }

    @Test fun noBudgetOrCategoryFaceWhenNeitherIsConfigured() {
        val series = spendingSeries(emptyList(), Calendar.getInstance())
        rule.setMeenaContent { SpendingGlance(series, "rm", emptyMap(), animate = false) { _, _, _ -> } }
        val next = str(R.string.spending_next_chart)
        rule.onNodeWithText(next).performClick()
        rule.onNodeWithText(str(R.string.spending_month_glance)).assertIsDisplayed()
        rule.onNodeWithText(next).performClick()
        rule.onNodeWithText(str(R.string.spending_week_glance)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.spending_budget)).assertDoesNotExist()
    }

    @Test fun fallbackBankIsNotPresentedAsAMerchant() {
        rule.setMeenaContent { SpendingRow(row.copy(merchant = row.bank), "rm") }
        rule.onNodeWithText("test bank").performClick()
        rule.onNodeWithText(str(R.string.spending_unknown_merchant)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.spending_delete_title)).assertDoesNotExist()
    }
}
