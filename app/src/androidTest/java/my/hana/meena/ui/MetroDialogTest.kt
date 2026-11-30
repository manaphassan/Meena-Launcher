package my.hana.meena.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.R
import my.hana.meena.ui.components.MetroDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MetroDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private var confirmed = 0
    private var dismissed = 0

    private fun show() = rule.setMeenaContent {
        MetroDialog(
            title = "Remove Tile",
            message = "Take It Off The Home Page?",
            confirmText = str(R.string.action_yes),
            dismissText = str(R.string.action_no),
            onConfirm = { confirmed++ },
            onDismiss = { dismissed++ }
        )
    }

    @Test
    fun titleAndQuestionAreLowercase() {
        show()
        rule.onNodeWithText("remove tile").assertIsDisplayed()
        rule.onNodeWithText("take it off the home page?").assertIsDisplayed()
    }

    @Test
    fun yesConfirmsOnce() {
        show()
        rule.onNodeWithText(str(R.string.action_yes)).performClick()
        rule.runOnIdle {
            assertEquals(1, confirmed)
            assertEquals(0, dismissed)
        }
    }

    @Test
    fun noDismissesOnce() {
        show()
        rule.onNodeWithText(str(R.string.action_no)).performClick()
        rule.runOnIdle {
            assertEquals(0, confirmed)
            assertEquals(1, dismissed)
        }
    }

    @Test
    fun yesAndNoSitSideBySideAndAreEasyToHit() {
        show()
        val yes = rule.onNodeWithText(str(R.string.action_yes)).assertHeightIsAtLeast(48.dp)
        val no = rule.onNodeWithText(str(R.string.action_no)).assertHeightIsAtLeast(48.dp)
        val yesBounds = yes.getBoundsInRoot()
        val noBounds = no.getBoundsInRoot()
        assertEquals("same row", yesBounds.top, noBounds.top)
        assertTrue("yes is left of no", yesBounds.right <= noBounds.left)
    }
}
