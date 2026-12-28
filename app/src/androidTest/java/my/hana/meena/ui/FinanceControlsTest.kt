package my.hana.meena.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.R
import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.ui.components.sensitive
import my.hana.meena.ui.hubs.HoldingRow
import my.hana.meena.ui.hubs.PortfolioActions
import my.hana.meena.ui.hubs.PortfolioDialogs
import my.hana.meena.ui.hubs.SpendingPeriodControls
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceControlsTest {
    @get:Rule val rule = createComposeRule()
    private val holding = FinanceHolding(symbol = "TEST", name = "test", shares = 1.0, averageCost = 0.0, currentPrice = 0.0)
    private val actions = PortfolioActions()
    private var opens = 0
    private var deletes = 0
    private var resets = 0

    @Before fun startVisible() = PrivacyVeil.show()
    @After fun restoreVisibility() = PrivacyVeil.show()

    private fun portfolio() = rule.setMeenaContent {
        Box(Modifier.testTag("holding")) {
            Box(Modifier.sensitive()) {
                HoldingRow(holding, true, "rm", onClick = { opens++ }, onLongClick = { actions.delete(holding) })
            }
        }
        PortfolioDialogs(actions, onDelete = { deletes++ }, onReset = { resets++ })
    }

    @Test fun veiledHoldingIgnoresPhysicalTapAndLongPress() {
        portfolio()
        val row = rule.onNodeWithTag("holding")
        row.performTouchInput { click() }
        rule.runOnIdle { assertEquals(1, opens); PrivacyVeil.toggle() }
        rule.onNodeWithText("test").assertDoesNotExist()
        row.performTouchInput { click() }
        row.performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(1, opens); PrivacyVeil.show() }
        rule.onNodeWithText(str(R.string.finance_delete_title)).assertDoesNotExist()
        row.performTouchInput { longClick() }
        rule.onNodeWithText(str(R.string.action_yes)).performClick()
        rule.runOnIdle { assertEquals(1, deletes) }
    }

    @Test fun veilCancelsPendingDeletionAndResetAndBlocksSameFrameConfirmation() {
        portfolio()
        for (reset in listOf(false, true)) {
            val title = str(if (reset) R.string.dialog_reset_portfolio_title else R.string.finance_delete_title)
            fun request() = rule.runOnIdle { if (reset) actions.reset() else actions.delete(holding) }
            request()
            rule.onNodeWithText(title).assertIsDisplayed()
            rule.runOnIdle { PrivacyVeil.toggle() }
            rule.onNodeWithText(title).assertDoesNotExist()
            rule.onNodeWithText(str(R.string.action_yes)).assertDoesNotExist()
            rule.runOnIdle { PrivacyVeil.show() }
            rule.onNodeWithText(title).assertDoesNotExist()

            request()
            val confirm = requireNotNull(rule.onNodeWithText(str(R.string.action_yes))
                .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            rule.runOnIdle {
                PrivacyVeil.toggle()
                confirm()
                assertEquals(0, deletes)
                assertEquals(0, resets)
            }
            rule.onNodeWithText(title).assertDoesNotExist()
            rule.runOnIdle { PrivacyVeil.show() }
            rule.waitForIdle()
        }
    }

    @Test fun currentPeriodHasASeparateHeadingAndOneSelectedAction() {
        val current = mutableStateOf(SpendingPeriod.DAY)
        rule.setMeenaContent { SpendingPeriodControls(current.value) { current.value = it } }
        val labels = listOf(R.string.spending_period_day, R.string.spending_period_week,
            R.string.spending_period_month, R.string.spending_period_year).map { str(it) }
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        for (label in labels) {
            rule.onNode(hasText(label) and hasClickAction()).performClick()
            rule.onNode(heading).assertTextEquals(label).assertIsDisplayed().assertHasNoClickAction()
            rule.onAllNodes(isSelected()).assertCountEquals(1)
            for (choice in labels) {
                val button = rule.onNode(hasText(choice) and hasClickAction())
                if (choice == label) button.assertIsSelected() else button.assertIsNotSelected()
            }
        }
    }
}
