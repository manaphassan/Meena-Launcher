package my.hana.meena.ui.hubs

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.hana.meena.R
import my.hana.meena.data.health.HealthRepository
import my.hana.meena.theme.MeenaProfitGreen
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroLineProgress
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.widgets.WidgetState

/**
 * Health detail sub-page — Metro UI style.
 * Shows all available health data: steps with goal progress, distance, calories,
 * heart rate, sleep, and a link to manage Health Connect.
 */
@Composable
fun HealthDetailSubPage(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val healthState by HealthRepository.state.collectAsState()
    val data = (healthState as? WidgetState.Ready)?.data
        ?: (healthState as? WidgetState.Stale)?.data
    val fit = data?.fitTelemetry
    val aqi = data?.airIndex
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MeenaSurface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // App bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.health_detail_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = accent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.action_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable(onClick = onNavigateBack)
                        .padding(my.hana.meena.theme.MeenaSpacing.s)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(my.hana.meena.theme.MeenaSpacing.l),
                verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
            ) {
                if (fit == null || !data.hasPermissions) {
                    Text(
                        text = stringResource(R.string.health_detail_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeenaTextMuted
                    )
                    Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                    Text(
                        text = stringResource(R.string.health_detail_manage),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable { HealthRepository.openHealthConnectSettings(context) }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                    return@Column
                }

                // --- Activity section ---
                Text(
                    text = stringResource(R.string.health_detail_activity),
                    style = MaterialTheme.typography.headlineMedium,
                    color = accent
                )

                // Steps with big number and progress bar
                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.health_detail_steps_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                            Text(
                                text = "%,d".format(fit.stepsToday),
                                style = MaterialTheme.typography.displaySmall,
                                color = MeenaTextWhite
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (fit.stepsToday >= fit.stepGoal) {
                                Text(
                                    text = stringResource(R.string.health_detail_goal_reached),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MeenaProfitGreen
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.health_detail_to_go, "%,d".format(fit.stepGoal - fit.stepsToday)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MeenaTextMuted
                                )
                            }
                            Text(
                                text = "/ %,d".format(fit.stepGoal),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                    }
                    MetroLineProgress(
                        progress = if (fit.stepGoal > 0) (fit.stepsToday.toFloat() / fit.stepGoal).coerceIn(0f, 1f) else 0f,
                        modifier = Modifier.fillMaxWidth(),
                        color = MeenaProfitGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        height = 6.dp
                    )
                }

                // Distance
                if (fit.distanceKm > 0.0) {
                    HealthMetricRow(
                        label = stringResource(R.string.health_detail_distance_title),
                        value = "%.1f km".format(fit.distanceKm)
                    )
                }

                // Calories
                if (fit.activeCaloriesKcal > 0) {
                    HealthMetricRow(
                        label = stringResource(R.string.health_detail_calories_title),
                        value = "%,d kcal".format(fit.activeCaloriesKcal)
                    )
                }

                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))

                // --- Body section ---
                if (fit.heartRateBpm > 0) {
                    Text(
                        text = stringResource(R.string.health_detail_body),
                        style = MaterialTheme.typography.headlineMedium,
                        color = accent
                    )

                    // Heart rate — big number
                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                        Text(
                            text = stringResource(R.string.health_detail_heart_rate_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextMuted
                        )
                        Text(
                            text = stringResource(R.string.health_detail_bpm, fit.heartRateBpm),
                            style = MaterialTheme.typography.displaySmall,
                            color = MeenaTextWhite
                        )
                        if (fit.restingHeartRateBpm > 0) {
                            Text(
                                text = "resting ${fit.restingHeartRateBpm} bpm",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                }

                // --- Sleep section ---
                if (fit.sleepHoursFormatted.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.health_detail_sleep),
                        style = MaterialTheme.typography.headlineMedium,
                        color = accent
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                        Text(
                            text = stringResource(R.string.health_detail_sleep_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextMuted
                        )
                        Text(
                            text = fit.sleepHoursFormatted,
                            style = MaterialTheme.typography.displaySmall,
                            color = MeenaTextWhite
                        )
                        if (fit.deepSleepFormatted.isNotBlank()) {
                            Text(
                                text = "deep sleep ${fit.deepSleepFormatted}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                }

                // --- Air quality ---
                if (aqi != null && aqi.aqiValue > 0) {
                    Text(
                        text = "air quality",
                        style = MaterialTheme.typography.headlineMedium,
                        color = accent
                    )
                    HealthMetricRow(label = "aqi", value = "${aqi.aqiValue} · ${aqi.aqiStatus}")
                    if (aqi.pm25 > 0) {
                        HealthMetricRow(label = "pm 2.5", value = "%.1f".format(aqi.pm25))
                    }
                    if (aqi.pm10 > 0) {
                        HealthMetricRow(label = "pm 10", value = "%.1f".format(aqi.pm10))
                    }
                    if (aqi.uvIndex > 0) {
                        HealthMetricRow(label = "uv index", value = "${aqi.uvIndex} · ${aqi.uvCategory}")
                    }
                    if (aqi.advisory.isNotBlank()) {
                        Text(
                            text = aqi.advisory,
                            style = MaterialTheme.typography.bodySmall,
                            color = MeenaTextMuted,
                            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)
                        )
                    }

                    Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                }

                // Manage health access link
                Text(
                    text = stringResource(R.string.health_detail_manage),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable { HealthRepository.openHealthConnectSettings(context) }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                )

                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}

@Composable
private fun HealthMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextWhite
        )
    }
}

