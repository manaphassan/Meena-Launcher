package my.hana.meena.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.platform.app.InstrumentationRegistry
import my.hana.meena.theme.MeenaLauncherTheme

/** Puts [content] in the dark Meena theme, as the home screen shows it. */
fun ComposeContentTestRule.setMeenaContent(content: @Composable () -> Unit) {
    setContent { MeenaLauncherTheme { content() } }
}

/** A string from the app's resources, so tests follow copy changes in `strings.xml`. */
fun str(@StringRes id: Int): String =
    InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
