package my.hana.meena.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.R
import my.hana.meena.ui.components.MetroToggleRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MetroToggleTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tappingTheRowFlipsItAndTheLabelFollows() {
        val changes = mutableListOf<Boolean>()
        rule.setMeenaContent {
            var on by remember { mutableStateOf(false) }
            MetroToggleRow(
                title = "Hide Pictures",
                checked = on,
                onCheckedChange = { on = it; changes += it }
            )
        }
        rule.onNodeWithText(str(R.string.settings_widget_off)).assertIsDisplayed()

        rule.onNodeWithText("hide pictures").performClick()
        rule.onNodeWithText(str(R.string.settings_widget_on)).assertIsDisplayed()

        rule.onNodeWithText("hide pictures").performClick()
        rule.onNodeWithText(str(R.string.settings_widget_off)).assertIsDisplayed()

        rule.runOnIdle { assertEquals(listOf(true, false), changes) }
    }

    @Test
    fun rowIsASwitchAndEasyToHit() {
        rule.setMeenaContent {
            MetroToggleRow(title = "vibrate", checked = true, onCheckedChange = {})
        }
        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch) and hasText("vibrate")
        ).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun disabledRowIgnoresTaps() {
        var changed = false
        rule.setMeenaContent {
            MetroToggleRow(title = "vibrate", checked = false, enabled = false, onCheckedChange = { changed = true })
        }
        rule.onNodeWithText("vibrate").assertIsNotEnabled().performClick()
        rule.runOnIdle { assertEquals(false, changed) }
    }
}
