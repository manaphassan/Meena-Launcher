package my.hana.meena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.hana.meena.R
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.theme.Meena10AccentSwatches
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaOnAccent
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite

/**
 * First-run onboarding wizard. Three steps:
 * 1. Welcome + pick theme
 * 2. Pick accent colour
 * 3. Done — start using meena
 *
 * Full-screen overlay, Metro style: large light titles, no cards, no borders.
 */
@Composable
fun OnboardingWizard(
    currentSettings: MeenaUserSettings,
    onComplete: (theme: String, accent: String) -> Unit,
    onSkip: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var selectedTheme by remember { mutableStateOf(currentSettings.baseTheme) }
    var selectedAccent by remember { mutableStateOf(currentSettings.accentHex) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MeenaBlack)
            .padding(MeenaSpacing.l)
    ) {
        when (step) {
            0 -> WelcomeStep(
                selectedTheme = selectedTheme,
                onSelectTheme = { selectedTheme = it },
                onNext = { step = 1 },
                onSkip = onSkip
            )
            1 -> AccentStep(
                selectedAccent = selectedAccent,
                onSelectAccent = { selectedAccent = it },
                onNext = { step = 2 },
                onBack = { step = 0 }
            )
            2 -> DoneStep(
                onStart = { onComplete(selectedTheme, selectedAccent) }
            )
        }
    }
}

@Composable
private fun WelcomeStep(
    selectedTheme: String,
    onSelectTheme: (String) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.onboarding_welcome),
            style = MaterialTheme.typography.displayLarge,
            color = MeenaTextWhite
        )
        Spacer(modifier = Modifier.height(MeenaSpacing.s))
        Text(
            text = stringResource(R.string.onboarding_welcome_sub),
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextMuted
        )

        Spacer(modifier = Modifier.height(48.dp))

        Text(
            text = stringResource(R.string.onboarding_pick_theme),
            style = MaterialTheme.typography.headlineSmall,
            color = MeenaTextWhite
        )
        Spacer(modifier = Modifier.height(MeenaSpacing.m))

        val themes = listOf(
            "dark" to stringResource(R.string.theme_dark),
            "charcoal" to stringResource(R.string.theme_charcoal),
            "midnight" to stringResource(R.string.theme_midnight),
            "light" to stringResource(R.string.theme_light),
            "paper" to stringResource(R.string.theme_paper)
        )
        Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
            themes.forEach { (id, label) ->
                val isSelected = id == selectedTheme
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MeenaTextWhite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onSelectTheme(id) }
                        .padding(vertical = MeenaSpacing.m)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.onboarding_skip),
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextMuted,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .metroClickable(onClick = onSkip)
                    .padding(vertical = MeenaSpacing.m)
            )
            Text(
                text = stringResource(R.string.onboarding_next),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .metroClickable(onClick = onNext)
                    .padding(vertical = MeenaSpacing.m)
            )
        }
    }
}

@Composable
private fun AccentStep(
    selectedAccent: String,
    onSelectAccent: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.onboarding_pick_colour),
            style = MaterialTheme.typography.displayLarge,
            color = MeenaTextWhite
        )
        Spacer(modifier = Modifier.height(MeenaSpacing.s))
        Text(
            text = stringResource(R.string.onboarding_colour_sub),
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextMuted
        )

        Spacer(modifier = Modifier.height(48.dp))

        Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
            Meena10AccentSwatches.chunked(5).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.s)
                ) {
                    row.forEach { swatch ->
                        val isSelected = selectedAccent.equals(swatch.hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .background(swatch.color)
                                .graphicsLayer {
                                    scaleX = if (isSelected) 1f else 0.75f
                                    scaleY = if (isSelected) 1f else 0.75f
                                }
                                .metroClickable { onSelectAccent(swatch.hex) },
                            contentAlignment = Alignment.BottomStart
                        ) {
                            if (isSelected) {
                                Text(
                                    text = swatch.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaOnAccent,
                                    modifier = Modifier.padding(MeenaSpacing.s)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.onboarding_back),
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextMuted,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .metroClickable(onClick = onBack)
                    .padding(vertical = MeenaSpacing.m)
            )
            Text(
                text = stringResource(R.string.onboarding_next),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .metroClickable(onClick = onNext)
                    .padding(vertical = MeenaSpacing.m)
            )
        }
    }
}

@Composable
private fun DoneStep(onStart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.onboarding_ready),
            style = MaterialTheme.typography.displayLarge,
            color = MeenaTextWhite
        )
        Spacer(modifier = Modifier.height(MeenaSpacing.s))
        Text(
            text = stringResource(R.string.onboarding_ready_sub),
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextMuted
        )

        Spacer(modifier = Modifier.height(48.dp))

        Text(
            text = stringResource(R.string.onboarding_start),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .metroClickable(onClick = onStart)
                .padding(vertical = MeenaSpacing.m)
        )
    }
}
