package my.hana.meena.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import my.hana.meena.MeenaHomeScreen
import my.hana.meena.R
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.preferences.SettingsRepository
import my.hana.meena.ui.settings.SettingsScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test

class HomeNavigationTest {
    @get:Rule val rule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "home-${UUID.randomUUID()}.preferences_pb")
    private val job = SupervisorJob()

    @After fun cleanUp() {
        runBlocking { job.cancelAndJoin() }
        file.delete()
    }

    private fun openHome(default: Int, enabled: Set<String> = MeenaUserSettings.ALL_HUBS.toSet()) {
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val repository = SettingsRepository(context, store)
        runBlocking {
            repository.saveSettings(MeenaUserSettings(
                hasCompletedFirstRunSetup = true, homePromptAnswered = true, isReducedMotion = true,
                defaultHubIndex = default, enabledHubs = enabled
            ))
        }
        rule.setMeenaContent {
            MeenaHomeScreen(repository, onLaunchApp = { error("unexpected launch") },
                onOpenDialer = {}, onOpenMessages = {}, onOpenEmail = {}, onOpenCamera = {}, onOpenCalculator = {},
                syncPinned = { _, _ -> })
        }
    }

    private fun hub(name: String) = rule.onNodeWithTag("home:$name").assertIsDisplayed()

    // Leave room for the edge shortcut to Apps and the alphabet rail.
    private fun previous(name: String) = hub(name).performTouchInput {
        swipeRight(startX = width * 0.2f, endX = width * 0.8f)
    }

    private fun next(name: String) = hub(name).performTouchInput {
        swipeLeft(startX = width * 0.8f, endX = width * 0.2f)
    }

    @Test fun savedStartPageSwipesThroughAllFiveHubsAndBackReturnsToToday() {
        openHome(default = 2)
        previous("news")
        previous("inbox")
        next("today")
        next("inbox")
        next("news")
        next("money")
        hub("apps")
        pressBack()
        hub("today")
    }

    @Test fun hiddenPagesDoNotShiftTheSavedStartPage() {
        openHome(default = 4, enabled = setOf("today", "apps"))
        previous("apps")
        hub("today")
    }

    @Test fun hiddenStartFallsBackToToday() {
        openHome(default = 2, enabled = setOf("today", "money", "apps"))
        next("today")
        hub("money")
    }

    @Test fun sectionPickerOpensSystemAndBackKeepsThatSection() {
        var closed = false
        rule.setMeenaContent {
            SettingsScreen(MeenaUserSettings(isReducedMotion = true),
                onSaveSettings = { error("navigation must not change settings") },
                onExportBackup = {}, onImportBackup = {}, onResetDefaults = {}, onClose = { closed = true })
        }
        rule.onNodeWithText(str(R.string.settings_sections)).performClick()
        rule.onNodeWithText(str(R.string.sections_system)).performClick()
        rule.onNodeWithText(str(R.string.home_app_title)).assertIsDisplayed()
        val backup = str(R.string.settings_backup_title)
        rule.onNode(hasScrollToIndexAction() and !hasAnyDescendant(hasScrollToIndexAction()))
            .performScrollToNode(hasText(backup))
        rule.onNodeWithText(backup).performClick()
        rule.onNodeWithText(str(R.string.backup_import)).assertIsDisplayed()
        pressBack()
        rule.runOnIdle { assertFalse(closed) }
        rule.onNodeWithText(str(R.string.settings_backup_status)).assertIsDisplayed()
        pressBack()
        rule.runOnIdle { assertTrue(closed) }
    }

    @Test fun settingsBackLeavesSubPageThenReturnsToTheOriginalHub() {
        openHome(default = 4)
        hub("apps")
        rule.onNodeWithText(str(R.string.settings_page_apps)).performTouchInput { longClick() }
        rule.onNodeWithText(str(R.string.settings_visible_pages_title)).assertIsDisplayed().performClick()
        rule.onNodeWithText(str(R.string.settings_visible_pages_intro)).assertIsDisplayed()
        pressBack()
        rule.onNodeWithText(str(R.string.settings_visible_pages_intro)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.settings_visible_pages_title)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.settings_back)).performClick()
        rule.onNodeWithText(str(R.string.settings_sections)).assertDoesNotExist()
        previous("apps")
        hub("money")
    }
}
