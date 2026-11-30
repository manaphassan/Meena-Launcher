package my.hana.meena.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.R
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroPickerItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MetroListPickerTest {

    @get:Rule
    val rule = createComposeRule()

    private val zones = listOf(
        "sgr01" to "Gombak",
        "sgr02" to "Kuala Selangor",
        "wly01" to "Kuala Lumpur",
        "jhr02" to "Johor Bahru",
        "png01" to "Penang",
        "kdh01" to "Kota Setar",
        "sbh07" to "Kota Kinabalu"
    ).map { (key, title) -> MetroPickerItem(key = key, title = title) }

    private val picked = mutableListOf<String>()
    private var dismissed = 0

    private fun show(items: List<MetroPickerItem> = zones) = rule.setMeenaContent {
        MetroListPicker(
            title = "Prayer Zone",
            items = items,
            selectedKey = "sgr01",
            onSelect = { picked += it },
            onDismiss = { dismissed++ }
        )
    }

    @Test
    fun pickingARowSelectsItAndCloses() {
        show()
        rule.onNodeWithText("prayer zone").assertIsDisplayed()
        rule.onNodeWithText("kuala lumpur").performClick()
        rule.runOnIdle {
            assertEquals(listOf("wly01"), picked)
            assertEquals(1, dismissed)
        }
    }

    @Test
    fun searchShowsOnlyMatchingRows() {
        show()
        rule.onNode(hasSetTextAction()).performTextInput("kota")
        rule.onNodeWithText("kota setar").assertIsDisplayed()
        rule.onNodeWithText("kota kinabalu").assertIsDisplayed()
        rule.onNodeWithText("gombak").assertDoesNotExist()
        rule.onNodeWithText("penang").assertDoesNotExist()
    }

    @Test
    fun shortListsHaveNoSearch() {
        show(zones.take(3))
        rule.onNodeWithText(str(R.string.picker_search_hint)).assertDoesNotExist()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun backClosesWithoutPicking() {
        show()
        rule.onNodeWithText(str(R.string.settings_back)).performClick()
        rule.runOnIdle {
            assertEquals(emptyList<String>(), picked)
            assertEquals(1, dismissed)
        }
    }
}
