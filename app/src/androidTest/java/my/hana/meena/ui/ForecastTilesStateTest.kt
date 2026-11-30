package my.hana.meena.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.R
import my.hana.meena.data.system.CurrentWeather
import my.hana.meena.data.system.DailyForecast
import my.hana.meena.data.system.WeatherData
import my.hana.meena.ui.components.ForecastTiles
import my.hana.meena.ui.widgets.WidgetState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The forecast block in each widget state: never a sample, always a way forward. */
@RunWith(AndroidJUnit4::class)
class ForecastTilesStateTest {

    @get:Rule
    val rule = createComposeRule()

    private var opened = 0
    private var askedLocation = 0
    private var retried = 0

    // Test input only: built here so each state can be checked on its own.
    private fun weather(days: Int) = WeatherData(
        current = CurrentWeather(
            temperature = 30f, apparentTemperature = 33f, humidity = 70, weatherCode = 3,
            condition = "cloudy", windSpeed = 5f, isDay = true, locationName = "test town"
        ),
        daily = (0 until days).map { i ->
            DailyForecast(
                date = "day-$i", dayLabel = "day $i", weatherCode = 3,
                condition = "cloudy", maxTemp = 30f + i, minTemp = 20f, precipitationProbability = 10
            )
        },
        latitude = 0.0, longitude = 0.0, locationName = "test town", fetchedAt = 0L
    )

    private fun show(state: WidgetState<WeatherData>, fahrenheit: Boolean = false) = rule.setMeenaContent {
        Box(Modifier.testTag("host")) {
            ForecastTiles(
                state = state,
                isFahrenheit = fahrenheit,
                onNavigateToDetail = { opened++ },
                onRequestLocation = { askedLocation++ },
                onRetry = { retried++ }
            )
        }
    }

    @Test
    fun needsSetupAsksForLocation() {
        show(WidgetState.NeedsSetup)
        rule.onNodeWithText(str(R.string.state_allow_location)).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, askedLocation) }
    }

    @Test
    fun errorSaysWhatHappenedAndRetriesOnTap() {
        show(WidgetState.Error("timeout"))
        rule.onNodeWithText(str(R.string.weather_load_failed)).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, retried) }
        // The raw error never reaches the screen.
        rule.onNodeWithText("timeout").assertDoesNotExist()
    }

    @Test
    fun emptyShowsNothing() {
        show(WidgetState.Empty)
        rule.onNodeWithText(str(R.string.state_allow_location)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.weather_load_failed)).assertDoesNotExist()
        rule.onAllNodesWithText("day", substring = true).assertCountEquals(0)
    }

    @Test
    fun loadingShowsNoNumbers() {
        show(WidgetState.Loading)
        rule.onAllNodesWithText("°", substring = true).assertCountEquals(0)
        rule.onNodeWithTag("host").assertExists()
    }

    @Test
    fun readyShowsAtMostFiveDaysAndOpensTheDetail() {
        show(WidgetState.Ready(weather(days = 7), updatedAt = 0L))
        rule.onAllNodesWithText("day ", substring = true, useUnmergedTree = true).assertCountEquals(5)
        rule.onNodeWithText("day 5", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("day 0, cloudy, 30 to 20 degrees").performClick()
        rule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun staleStillShowsTheLastForecast() {
        show(WidgetState.Stale(weather(days = 2), updatedAt = 0L))
        rule.onNodeWithContentDescription("day 1, cloudy, 31 to 20 degrees").assertIsDisplayed()
    }

    @Test
    fun fahrenheitConvertsHighAndLow() {
        show(WidgetState.Ready(weather(days = 1), updatedAt = 0L), fahrenheit = true)
        // 30 C is 86 F, 20 C is 68 F.
        rule.onNodeWithContentDescription("day 0, cloudy, 86 to 68 degrees").assertIsDisplayed()
    }
}
