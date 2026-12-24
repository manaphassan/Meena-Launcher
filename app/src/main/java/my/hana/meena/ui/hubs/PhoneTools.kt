package my.hana.meena.ui.hubs

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import my.hana.meena.ui.components.MetroMessage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.system.BatteryHistory
import my.hana.meena.data.system.BatteryTrend
import my.hana.meena.data.system.DeviceTelemetryHelper
import my.hana.meena.data.system.PhoneStorage
import my.hana.meena.data.system.RealDeviceTelemetry
import my.hana.meena.data.system.ScreenTimeRepository
import my.hana.meena.data.system.ScreenTimeToday
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroLineProgress
import my.hana.meena.ui.components.metroClickable
import java.util.Date

private data class PhoneSnapshot(
    val device: RealDeviceTelemetry,
    val usageAccess: Boolean?,
    val usage: ScreenTimeToday?,
    val updatedAt: Date,
    val trend: BatteryTrend?
)

@Composable
internal fun PhoneTools(storageFirst: Boolean, onBack: () -> Unit, onReviewApps: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var refresh by remember { mutableIntStateOf(0) }
    val snapshot by produceState<PhoneSnapshot?>(null, owner, context, refresh) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Keep the file picker and its selection composed while refreshing on return.
            value = withContext(Dispatchers.IO) {
                val device = runCatching { DeviceTelemetryHelper.getTelemetry(context) }
                    .getOrElse { RealDeviceTelemetry() }
                val updatedAt = Date()
                val trend = runCatching { BatteryHistory.trend(context, device, updatedAt.time) }.getOrNull()
                val access = runCatching { ScreenTimeRepository.hasAccess(context) }.getOrNull()
                val usage = if (access == true) {
                    runCatching { ScreenTimeRepository.today(context, maxApps = 3) }.getOrNull()
                } else null
                PhoneSnapshot(device, access, usage, updatedAt, trend)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MeenaSurface).safeDrawingPadding().padding(horizontal = MeenaSpacing.l)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PhoneLink(R.string.action_back, onBack)
            val current = snapshot
            if (current != null) {
                val time = DateFormat.getTimeFormat(context).format(current.updatedAt).lowercase()
                Text(stringResource(R.string.core_phone_updated, time), Modifier.weight(1f).padding(horizontal = MeenaSpacing.m),
                    color = MeenaTextMuted, style = MaterialTheme.typography.bodySmall)
                PhoneLink(R.string.core_phone_refresh) { refresh++ }
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.l)
        ) {
            val current = snapshot
            if (current == null) {
                PhoneCaption(stringResource(R.string.core_phone_loading))
            } else {
                if (storageFirst) StorageTools(current.device.storage, onReviewApps)
                PhoneReadings(current)
                if (!storageFirst) StorageTools(current.device.storage, onReviewApps)
                PhoneScreenTime(current)
            }
        }
    }
}

@Composable
private fun StorageTools(storage: PhoneStorage?, onReviewApps: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        PhoneHeading(R.string.phone_storage_label)
        if (storage == null) {
            PhoneCaption(stringResource(R.string.core_phone_storage_missing))
        } else {
            fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes).lowercase()
            Text(stringResource(R.string.core_phone_available, size(storage.availableBytes)),
                color = MeenaTextWhite, style = MaterialTheme.typography.headlineMedium)
            MetroLineProgress(storage.usedPercent / 100f, Modifier.padding(vertical = MeenaSpacing.m))
            PhoneCaption(stringResource(R.string.core_phone_used, size(storage.usedBytes), size(storage.totalBytes), storage.usedPercent))
        }
        PhoneLink(R.string.core_phone_storage_open) { context.openPhonePage(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
        PhoneLink(R.string.core_phone_downloads) { context.openPhonePage(DownloadManager.ACTION_VIEW_DOWNLOADS) }
        PhoneLink(R.string.core_phone_apps, onReviewApps)
        LargeFileReview()
    }
}

private fun Context.openPhonePage(action: String) {
    runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        val message = if (action == DownloadManager.ACTION_VIEW_DOWNLOADS) R.string.core_phone_downloads_failed
            else R.string.core_phone_settings_failed
        MetroMessage.show(getString(message))
    }
}

@Composable
private fun PhoneReadings(snapshot: PhoneSnapshot) {
    val device = snapshot.device
    val status = when (device.batteryStatus) {
        BatteryManager.BATTERY_STATUS_FULL -> R.string.core_phone_full
        BatteryManager.BATTERY_STATUS_CHARGING -> R.string.core_phone_charging
        BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.core_phone_discharging
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.core_phone_not_charging
        else -> null
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        PhoneHeading(R.string.core_phone_title)
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            PhoneCaption(stringResource(R.string.phone_battery_label))
            val level = device.batteryPercent
            if (level == null) {
                PhoneCaption(stringResource(R.string.core_phone_missing))
            } else {
                Text(stringResource(R.string.devices_battery_percent, level), color = MeenaTextWhite,
                    style = MaterialTheme.typography.displayLarge)
            }
            status?.let { Text(stringResource(it), color = MeenaTextWhite, style = MaterialTheme.typography.titleLarge) }
            snapshot.trend?.chargeStart?.let { start ->
                PhoneCaption(stringResource(R.string.core_phone_previous_charge, start.level,
                    phoneDuration((snapshot.updatedAt.time - start.atMillis) / 60_000L)))
            }
        }
        Column {
            PhoneReading(R.string.core_phone_temperature, device.batteryTemperatureC?.let { stringResource(R.string.core_phone_celsius, it) })
            if (device.batteryTemperatureC != null) {
                val start = snapshot.trend?.temperatureStart
                if (start?.temperatureTenths != null) {
                    PhoneCaption(stringResource(R.string.core_phone_previous_temperature, start.temperatureTenths / 10.0,
                        phoneDuration((snapshot.updatedAt.time - start.atMillis) / 60_000L)))
                } else {
                    PhoneCaption(stringResource(R.string.core_phone_temperature_wait))
                }
            }
        }
        PhoneReading(R.string.core_phone_heat, stringResource(heatLabel(device.thermalStatus)))
        PhoneReading(R.string.phone_memory_label, if (device.freeMemoryGb != null && device.memoryUsedPercent != null) {
            stringResource(R.string.core_phone_memory, device.freeMemoryGb, device.memoryUsedPercent)
        } else null)
        PhoneReading(R.string.phone_screen_label, device.screenBrightnessPercent?.let { stringResource(R.string.devices_battery_percent, it) })
    }
}

private fun heatLabel(status: Int?): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return R.string.core_phone_heat_unsupported
    return when (status) {
        PowerManager.THERMAL_STATUS_NONE -> R.string.core_phone_heat_none
        PowerManager.THERMAL_STATUS_LIGHT -> R.string.core_phone_heat_light
        PowerManager.THERMAL_STATUS_MODERATE -> R.string.core_phone_heat_moderate
        PowerManager.THERMAL_STATUS_SEVERE -> R.string.core_phone_heat_severe
        PowerManager.THERMAL_STATUS_CRITICAL, PowerManager.THERMAL_STATUS_EMERGENCY -> R.string.core_phone_heat_critical
        PowerManager.THERMAL_STATUS_SHUTDOWN -> R.string.core_phone_heat_shutdown
        else -> R.string.core_phone_missing
    }
}

@Composable
private fun PhoneScreenTime(snapshot: PhoneSnapshot) {
    val context = LocalContext.current
    val usage = snapshot.usage
    Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        PhoneHeading(R.string.widget_name_screen_time)
        when {
            snapshot.usageAccess == false -> {
                PhoneCaption(stringResource(R.string.screen_time_needs_access))
                PhoneLink(R.string.screen_time_grant) { context.openPhonePage(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
            }
            usage == null -> PhoneCaption(stringResource(R.string.screen_time_failed))
            usage.totalMinutes == 0L -> PhoneCaption(stringResource(R.string.screen_time_empty))
            else -> {
                Text(phoneDuration(usage.totalMinutes, today = true), color = MeenaTextWhite, style = MaterialTheme.typography.headlineMedium)
                usage.topApps.forEach { app ->
                    PhoneCaption(stringResource(R.string.core_phone_app_time, app.label.lowercase(), phoneDuration(app.minutes)))
                }
            }
        }
    }
}

@Composable
private fun phoneDuration(minutes: Long, today: Boolean = false): String = if (minutes >= 60) {
    stringResource(if (today) R.string.screen_time_total_hm else R.string.screen_time_app_hm, minutes / 60, minutes % 60)
} else {
    stringResource(if (today) R.string.screen_time_total_m else R.string.screen_time_app_m, minutes)
}

@Composable
private fun PhoneHeading(label: Int) {
    Text(stringResource(label), Modifier.semantics { heading() }, color = MeenaTextWhite, style = MaterialTheme.typography.displaySmall)
}

@Composable
private fun PhoneReading(label: Int, reading: String?) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        PhoneCaption(stringResource(label))
        Text(reading ?: stringResource(R.string.core_phone_missing), color = MeenaTextWhite, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun PhoneCaption(text: String) {
    Text(text, color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun PhoneLink(label: Int, onClick: () -> Unit) {
    Row(Modifier.metroClickable(onClick = onClick).sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
    }
}
