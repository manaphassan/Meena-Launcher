package my.hana.meena.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import my.hana.meena.R
import my.hana.meena.ui.hubs.AppsHub
import my.hana.meena.ui.hubs.CalculatorPage
import my.hana.meena.ui.hubs.CoreTool
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CoreToolsUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun searchOpensTheMatchingToolAndPassesExpressionsWithoutLaunchingApps() {
        var opened: Pair<CoreTool, String>? = null
        rule.setMeenaContent {
            AppsHub(rememberLazyListState(), rateCodes = emptyList(), currencyCode = "MYR",
                onOpenTool = { tool, query -> opened = tool to query },
                onLaunchApp = { error("unexpected app launch") })
        }
        rule.onNode(hasSetTextAction()).performTextReplacement("battery")
        rule.onNodeWithText(str(R.string.core_phone_title)).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(CoreTool.PHONE to "", opened) }
        rule.onNode(hasSetTextAction()).performTextReplacement("125 + 48")
        rule.onNodeWithText("173").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(CoreTool.CALCULATOR to "125 + 48", opened) }
    }

    @Test fun unitPickerConvertsAndSwapsWithoutTypingUnits() {
        rule.setMeenaContent { CalculatorPage("10", null, null, {}, {}) }
        rule.onNodeWithText(str(R.string.math_choose)).performClick()
        rule.onNodeWithText("km").performClick()
        rule.onNodeWithText("mi").performClick()
        rule.onNodeWithText("6.2137 mi").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.math_swap)).performScrollTo().performClick()
        rule.onNodeWithText("16.0934 km").assertIsDisplayed()
    }

    @Test fun taxShortcutWaitsForTheRate() {
        rule.setMeenaContent { CalculatorPage("100", null, null, {}, {}) }
        rule.onNodeWithText(str(R.string.math_tax)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.math_percent_hint)).assertIsDisplayed()
        rule.onNodeWithText("6").performScrollTo().performClick()
        rule.onNodeWithText("106").assertIsDisplayed()
    }

    @Test fun splitUsesTheSubmittedConversion() {
        rule.setMeenaContent { CalculatorPage("100 myr to sen", null, null, {}, {}) }
        rule.onNodeWithText("=").performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.math_split)).performScrollTo().performClick()
        rule.onNodeWithText("2").performScrollTo().performClick()
        rule.onNodeWithText("5000").performScrollTo().assertIsDisplayed()
    }

    @Test fun privacyVeilHidesCalculationAndInput() {
        val veil = my.hana.meena.data.system.PrivacyVeil
        rule.setMeenaContent { CalculatorPage("100 myr to sen", null, null, {}, {}) }
        rule.onNodeWithText("10000 sen").assertIsDisplayed()
        try {
            rule.runOnIdle { veil.toggle() }
            rule.onNodeWithText("10000 sen").assertDoesNotExist()
            rule.onNode(hasSetTextAction()).assertDoesNotExist()
        } finally {
            rule.runOnIdle { veil.show() }
        }
    }

    @Test fun calculatorAcceptsSearchAndUnitInput() {
        rule.setMeenaContent { CalculatorPage("15% of 200", null, null, {}, {}) }
        rule.onNodeWithText("30").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.math_input)).performTextReplacement("2 kg to g")
        rule.onNodeWithText("2000 g").assertIsDisplayed()
    }
}
