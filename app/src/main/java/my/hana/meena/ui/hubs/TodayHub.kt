package my.hana.meena.ui.hubs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import my.hana.meena.ui.components.MetroDottedProgress
import my.hana.meena.ui.components.MetroLineProgress
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.components.sensitive
import my.hana.meena.ui.components.metroFeatherIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import my.hana.meena.data.health.HealthRepository
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.system.CalendarState
import my.hana.meena.data.system.DeviceCalendarRepository
import my.hana.meena.data.system.DeviceTelemetryHelper
import my.hana.meena.data.system.JakimSchedule
import my.hana.meena.data.system.JakimSolatRepository
import my.hana.meena.data.system.NoteRules
import my.hana.meena.data.system.NotesRepository
import my.hana.meena.data.system.NotesTools
import my.hana.meena.ui.components.MetroMessage
import my.hana.meena.theme.MeenaBorder
import my.hana.meena.theme.MeenaProfitGreen
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextSecondary
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.CollapsibleWidget
import my.hana.meena.ui.components.DynamicSolatCelestialCard
import my.hana.meena.ui.components.ForecastTiles
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlin.math.roundToInt
import my.hana.meena.data.system.WeatherRepository
import my.hana.meena.ui.widgets.WidgetState
import my.hana.meena.data.system.InstalledAppsRepository
import my.hana.meena.data.system.InstalledGame
import my.hana.meena.data.system.DeviceAppInfo
import my.hana.meena.data.system.ClockInfo
import my.hana.meena.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import my.hana.meena.ui.components.OpenMapsRadarWidget
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.core.net.toUri
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import my.hana.meena.ui.components.LiveTileFlip
import my.hana.meena.data.system.LiveFace
import my.hana.meena.data.system.spendingTotal
import my.hana.meena.theme.MeenaAccentFill
import my.hana.meena.theme.MeenaOnAccent

@Composable
internal fun briefingSpendingVisible(settings: MeenaUserSettings, amountsVisible: Boolean): Boolean =
    "money" in settings.enabledHubs && settings.widgetConfigs["widget-spending-summary"]?.isEnabled == true &&
        moneyContentVisible(amountsVisible)

@Composable
fun TodayHub(
    settings: MeenaUserSettings,
    listState: LazyListState,
    showFinanceAmounts: Boolean = settings.showFinanceAmounts,
    focusToday: Boolean = false,
    pageVisible: Boolean = true,
    onLeaveFocus: () -> Unit = {},
    onUpdateSolatZone: (String) -> Unit = {},
    onOpenMoneyTile: (String) -> Unit = {},
    onLaunchPackage: (String) -> Unit = {},
    onOpenDialer: () -> Unit = {},
    onOpenMessages: () -> Unit = {},
    onOpenEmail: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenCalculator: () -> Unit = {},
    onOpenPhone: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onRequestCalendarPermission: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestBluetoothPermission: () -> Unit = {},
    onRequestContactsPermission: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenWeatherDetail: () -> Unit = {},
    onOpenHealthDetail: () -> Unit = {},
    onOpenNearbyMap: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onToggleFlashlight: () -> Unit = {},
    onOpenApps: () -> Unit = {},
    onTogglePin: (String) -> Unit = {},
    onReorderPin: (Int, Int) -> Unit = { _, _ -> },
    onSetPinned: (List<String>) -> Unit = {},
    onSetWide: (List<String>) -> Unit = {},
    onSetLarge: (List<String>) -> Unit = {},
    onAddAppWidget: (android.appwidget.AppWidgetProviderInfo) -> Unit = {},
    onRemoveAppWidget: (Int) -> Unit = {},
    onResizeAppWidget: (Int, Int) -> Unit = { _, _ -> },
    onToggleWidgetCollapse: (String, Boolean) -> Unit = { _, _ -> },
    onSwapWidgets: (String, String) -> Unit = { _, _ -> }
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var minute by remember { androidx.compose.runtime.mutableLongStateOf(ClockInfo.minuteKey(System.currentTimeMillis())) }


    val solatState by JakimSolatRepository.state.collectAsState()
    val jakimSchedule = (solatState as? my.hana.meena.ui.widgets.WidgetState.Ready)?.data ?:
                        (solatState as? my.hana.meena.ui.widgets.WidgetState.Stale)?.data ?:
                        JakimSchedule()

    val healthState by HealthRepository.state.collectAsState()
    val healthData = (healthState as? my.hana.meena.ui.widgets.WidgetState.Ready)?.data ?:
                     (healthState as? my.hana.meena.ui.widgets.WidgetState.Stale)?.data ?:
                     my.hana.meena.data.health.HealthData()
    val fitTelemetry = healthData.fitTelemetry
    val airIndex = healthData.airIndex

    val weatherState by WeatherRepository.state.collectAsState()
    val calendarState by DeviceCalendarRepository.state.collectAsState()
    val deviceLocation by my.hana.meena.data.system.DeviceLocationHelper.locationFlow.collectAsState()
    val launchVersion by my.hana.meena.data.system.AppLaunchStats.version.collectAsState()
    val bluetoothState by my.hana.meena.data.system.BluetoothDevicesRepository.state.collectAsState()
    val isBluetoothWidgetOn = settings.widgetConfigs["widget-bluetooth-devices"]?.isEnabled == true
    val entries by NotesRepository.entries.collectAsState()
    val quickNotes = remember(entries) { NotesTools.visible(entries) }
    val notesUnreadable by NotesRepository.unreadable.collectAsState()
    LaunchedEffect(Unit) { NotesRepository.load(context) }
    val scanHistory by my.hana.meena.data.system.ScannerRepository.scans.collectAsState()
    LaunchedEffect(Unit) { my.hana.meena.data.system.ScannerRepository.load(context) }
    var appsVersion by remember { mutableIntStateOf(0) }
    var isCalendarDetailOpen by remember { mutableStateOf(false) }
    var isBusinessCardOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        InstalledAppsRepository.loadInstalledApps(context)
        appsVersion++
    }

    // Load shortcut tiles, including ones another app just asked to pin.
    LaunchedEffect(settings.pinnedAppIds) {
        val missing = settings.pinnedAppIds
            .flatMap { my.hana.meena.data.system.FavouriteRules.members(it) }
            .filter {
                my.hana.meena.data.system.FavouriteRules.isShortcut(it) &&
                    my.hana.meena.data.system.ShortcutRepository.getCachedShortcut(it) == null
            }
        if (missing.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                missing.forEach { my.hana.meena.data.system.ShortcutRepository.loadPinnedShortcut(context, it) }
            }
        }
    }

    LaunchedEffect(settings.calendarDaysAhead, settings.calendarShowAllDay) {
        DeviceCalendarRepository.refresh(
            context = context,
            daysAhead = settings.calendarDaysAhead,
            showAllDay = settings.calendarShowAllDay
        )
    }

    val notifications by my.hana.meena.data.system.NotificationRepository.notificationsFlow.collectAsState(initial = emptyList())
    // Per-package counts for regular tiles; per-contact counts for shortcut tiles.
    // derivedStateOf avoids recomputing on unrelated state changes.
    val notificationCounts by remember {
        androidx.compose.runtime.derivedStateOf {
            val notifs = my.hana.meena.data.system.NotificationRepository.notificationsFlow.value
            val byPkg = notifs.groupingBy { it.packageName }.eachCount().toMutableMap()
            settings.pinnedAppIds.filter { my.hana.meena.data.system.FavouriteRules.isShortcut(it) }.forEach { slotId ->
                val parsed = my.hana.meena.data.system.FavouriteRules.parseShortcut(slotId)
                val info = my.hana.meena.data.system.ShortcutRepository.getCachedShortcut(slotId)
                if (parsed != null && info != null) {
                    val (pkg, _) = parsed
                    val label = info.label
                    byPkg[slotId] = notifs.count { n ->
                        n.packageName == pkg && n.title.equals(label, ignoreCase = true)
                    }
                }
            }
            byPkg
        }
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isOnScreen = pageVisible && !isCalendarDetailOpen && !isBusinessCardOpen &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val dateFormat = remember(settings.dateFormatPattern, isOnScreen) {
        SimpleDateFormat(settings.dateFormatPattern, Locale.getDefault())
    }
    val currentDate = remember(minute, dateFormat) {
        dateFormat.format(Date(minute * 60_000L)).lowercase()
    }
    // Both the clock and favourites can show the same alarm. Read it once on demand.
    val nextAlarm by remember(context, minute, isOnScreen) {
        lazy(LazyThreadSafetyMode.NONE) {
            if (!isOnScreen) null else context.getSystemService(android.app.AlarmManager::class.java)
                ?.nextAlarmClock?.let {
                    my.hana.meena.data.system.NextAlarm(it.triggerTime, it.showIntent?.creatorPackage)
                }
        }
    }

    val hijriDateStr = remember(currentDate, settings.showHijriDate, settings.hijriDayOffset) {
        if (settings.showHijriDate) {
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    val hijrahDate = java.time.chrono.HijrahDate.now().plus(settings.hijriDayOffset.toLong(), java.time.temporal.ChronoUnit.DAYS)
                    my.hana.meena.data.system.MalaysianEnglish.hijriDate(
                        hijrahDate.get(java.time.temporal.ChronoField.DAY_OF_MONTH),
                        hijrahDate.get(java.time.temporal.ChronoField.MONTH_OF_YEAR),
                        hijrahDate.get(java.time.temporal.ChronoField.YEAR)
                    )
                } else null
            } catch (_: Exception) {
                null
            }
        } else null
    }


    // Connection changes have no callback here, so poll gently while the widget is on screen.
    LaunchedEffect(isBluetoothWidgetOn, isOnScreen) {
        while (isBluetoothWidgetOn && isOnScreen) {
            my.hana.meena.data.system.BluetoothDevicesRepository.refresh(context)
            delay(30_000L)
        }
    }

    // Only the visible clock needs seconds. Other widgets consume the same minute boundary.
    LaunchedEffect(isOnScreen) {
        if (!isOnScreen) return@LaunchedEffect
        WeatherRepository.refresh(context)
        while (true) {
            val now = System.currentTimeMillis()
            minute = ClockInfo.minuteKey(now)
            delay(ClockInfo.nextTickDelay(now, seconds = false))
        }
    }

    val todayWidgets = remember(settings.widgetConfigs, focusToday) {
        settings.widgetConfigs.entries
            .filter {
                val isTodayHub = it.value.hubId == "today" || it.value.hubId == "start" || it.value.hubId == "agenda" || it.value.hubId == "health"
                val isNotInboxWidget = it.key != "widget-conversations" && it.key != "widget-notifications" && it.key != "widget-email"
                val isNotRemovedWidget = it.key != "widget-health-device"
                isTodayHub && isNotInboxWidget && isNotRemovedWidget && it.value.isEnabled &&
                    (!focusToday || it.key == "widget-clock-weather")
            }
            .sortedBy { it.value.position }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        item { Spacer(modifier = Modifier.height(8.dp)) }

        if (!focusToday && settings.moneyTiles.isNotEmpty() && "money" in settings.enabledHubs) {
            item(key = "today-money-tiles") {
                TodayMoneyTiles(settings, showFinanceAmounts, isOnScreen, onOpenMoneyTile)
            }
        }

        items(todayWidgets.size, key = { todayWidgets[it].key }) { index ->
            val widgetId = todayWidgets[index].key
            val canMoveUp = index > 0
            val canMoveDown = index < todayWidgets.size - 1
            val moveUp: (() -> Unit)? = if (canMoveUp) {{ onSwapWidgets(widgetId, todayWidgets[index - 1].key) }} else null
            val moveDown: (() -> Unit)? = if (canMoveDown) {{ onSwapWidgets(widgetId, todayWidgets[index + 1].key) }} else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .metroFeatherIn(index = index, reducedMotion = settings.reducedMotion)
            ) {
                when (widgetId) {
                "widget-clock-weather" -> {
                    // Clock and current weather row
                    val clockWeatherConfig = settings.widgetConfigs["widget-clock-weather"]
                    val tempUnit = clockWeatherConfig?.customSettings?.get("temp_unit") ?: "c"
                    val isFahrenheit = tempUnit.equals("f", ignoreCase = true)

                    val weatherData = (weatherState as? WidgetState.Ready)?.data ?:
                                      (weatherState as? WidgetState.Stale)?.data
                    val isWeatherStale = weatherState is WidgetState.Stale

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = my.hana.meena.theme.MeenaSpacing.s)
                            .metroClickable {
                                if (weatherState is WidgetState.NeedsSetup) {
                                    onRequestLocationPermission()
                                } else {
                                    WeatherRepository.refresh(context, force = true)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            TodayClock(
                                minute = minute,
                                active = isOnScreen,
                                is24Hour = settings.is24HourFormat,
                                seconds = settings.showClockSeconds,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier
                                    .padding(start = my.hana.meena.theme.MeenaSpacing.m)
                                    .widthIn(max = 128.dp)
                            ) {
                                val tempText = if (weatherData != null) {
                                    val tempVal = if (isFahrenheit) {
                                        (weatherData.current.temperature * 9f / 5f + 32f).roundToInt()
                                    } else {
                                        weatherData.current.temperature.roundToInt()
                                    }
                                    "$tempVal°"
                                } else {
                                    "--°"
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (weatherData != null) {
                                        my.hana.meena.ui.components.AnimatedWeatherIcon(
                                            code = weatherData.current.weatherCode,
                                            isDay = weatherData.current.isDay,
                                            color = MeenaTextWhite,
                                            size = 24.dp,
                                            animate = !settings.reducedMotion,
                                            loop = false,
                                            modifier = Modifier.padding(end = my.hana.meena.theme.MeenaSpacing.s)
                                        )
                                    }
                                    Text(
                                        text = tempText,
                                        color = MeenaTextWhite,
                                        style = MaterialTheme.typography.headlineLarge
                                    )
                                }
                                val conditionText = when (weatherState) {
                                    is WidgetState.NeedsSetup -> stringResource(R.string.state_allow_location)
                                    is WidgetState.Loading -> stringResource(R.string.state_checking)
                                    is WidgetState.Ready, is WidgetState.Stale -> {
                                        val cond = weatherData?.current?.condition.orEmpty()
                                        if (isWeatherStale) stringResource(R.string.weather_last_known, cond) else cond
                                    }
                                    is WidgetState.Error -> stringResource(R.string.state_offline)
                                    else -> stringResource(R.string.state_needs_setup)
                                }
                                Text(
                                    text = conditionText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        // Flows so the hijri date drops below the date when both don't fit (320dp, 130% text).
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = my.hana.meena.theme.MeenaSpacing.s),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = currentDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            if (hijriDateStr != null) {
                                Text(
                                    text = hijriDateStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted,
                                    maxLines = 1
                                )
                            }
                        }
                        // Info lines (content from AIO, D14): place, today's low and high, wind; next alarm.
                        val infoLine = run {
                            val parts = mutableListOf<String>()
                            ClockInfo.placeName(deviceLocation.locationName, deviceLocation.isGpsActive)?.let { parts += it }
                            val today = weatherData?.daily?.firstOrNull()
                            if (today != null) {
                                fun unit(c: Float) = if (isFahrenheit) (c * 9f / 5f + 32f).roundToInt() else c.roundToInt()
                                parts += stringResource(R.string.clock_low_high, unit(today.minTemp), unit(today.maxTemp))
                            }
                            if (weatherData != null) {
                                parts += stringResource(R.string.clock_wind, weatherData.current.windSpeed.roundToInt())
                            }
                            parts.joinToString("  ·  ")
                        }
                        if (infoLine.isNotBlank()) {
                            Text(
                                text = infoLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)
                            )
                        }
                        nextAlarm?.let { alarm ->
                            Text(
                                text = stringResource(
                                    R.string.clock_next_alarm,
                                    ClockInfo.formatAlarm(alarm.triggerMillis, System.currentTimeMillis(), settings.is24HourFormat)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                        // Next line: the sooner of the next event or prayer. Hidden when there is no data.
                        val nextUp = remember(minute, calendarState, jakimSchedule) {
                            val events = (calendarState as? my.hana.meena.data.system.CalendarState.Ready)?.events ?: emptyList()
                            my.hana.meena.data.system.NextUpCalculator.compute(System.currentTimeMillis(), events, jakimSchedule.slots)
                        }
                        if (nextUp != null) {
                            val nowMs = System.currentTimeMillis()
                            val nextText = if (nextUp.isPrayer) {
                                "${nextUp.title.lowercase()} ${my.hana.meena.data.system.NextUpCalculator.formatRemaining(nextUp.minutesUntil(nowMs))}"
                            } else {
                                val pattern = if (settings.is24HourFormat) "HH:mm" else "h:mm a"
                                "${nextUp.title.lowercase()} ${SimpleDateFormat(pattern, androidx.compose.ui.text.intl.Locale.current.platformLocale).format(Date(nextUp.startMillis)).lowercase()}"
                            }
                            Text(
                                text = nextText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MeenaTextWhite,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.sensitive().padding(top = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                    }
                }

                "widget-briefing" -> {
                    // Briefing: short natural-language story from real data
                    val weatherData = (weatherState as? WidgetState.Ready)?.data
                        ?: (weatherState as? WidgetState.Stale)?.data
                    val calEvents = (calendarState as? CalendarState.Ready)?.events ?: emptyList()
                    // Screen time (may not have access)
                    val briefScreenTime by androidx.compose.runtime.produceState<Long?>(null, isOnScreen) {
                        while (isOnScreen) {
                            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                val usage = my.hana.meena.data.system.ScreenTimeRepository
                                if (usage.hasAccess(context)) runCatching { usage.today(context)?.totalMinutes }.getOrNull() else null
                            }
                            delay(60_000L)
                        }
                    }
                    // Today's spending
                    val briefSpending by my.hana.meena.data.system.SpendingRepository.state.collectAsState()
                    val allowSpending = briefingSpendingVisible(settings, showFinanceAmounts)
                    val todayTxs = remember(briefSpending, currentDate, allowSpending, settings.currencyCode) {
                        if (!allowSpending) return@remember emptyList<my.hana.meena.data.system.SpendingTransaction>()
                        val txs = (briefSpending as? WidgetState.Ready)?.data ?: emptyList()
                        val todayStart = java.util.Calendar.getInstance().apply {
                            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                        }.timeInMillis
                        txs.filter { it.timestamp >= todayStart }.forCurrency(settings.currencyCode)
                    }
                    val spentToday = remember(todayTxs) {
                        todayTxs.spendingTotal().takeIf { it > 0 }
                    }
                    val spendingByCategory = remember(todayTxs) {
                        if (todayTxs.isEmpty()) null
                        else todayTxs.groupBy { it.category }.mapValues { it.value.spendingTotal() }
                    }
                    val briefing = remember(
                        minute, weatherData, calEvents, notifications, briefScreenTime, spentToday, spendingByCategory, fitTelemetry,
                        settings.stepGoal, settings.is24HourFormat, settings.currencySymbol
                    ) {
                        // Birthday events: all-day events in the next 7 days with "birthday" in title
                        val allEvents = (calendarState as? CalendarState.Ready)?.events ?: emptyList()
                        val birthdayEvents = allEvents.filter {
                            it.isAllDay && it.title.contains("birthday", ignoreCase = true)
                        }
                        // Rain detection: check if any forecast condition mentions rain/storm
                        val rainExpected = weatherData?.daily?.any { day ->
                            day.condition.contains("rain", ignoreCase = true) ||
                            day.condition.contains("storm", ignoreCase = true) ||
                            day.condition.contains("drizzle", ignoreCase = true) ||
                            day.condition.contains("shower", ignoreCase = true)
                        } == true
                        my.hana.meena.data.system.BriefingEngine.build(
                            nowMillis = System.currentTimeMillis(),
                            tempC = weatherData?.current?.temperature?.toDouble(),
                            weatherCondition = weatherData?.current?.condition,
                            rainExpected = rainExpected,
                            events = calEvents,
                            unreadCount = notifications.size,
                            steps = fitTelemetry.stepsToday.takeIf { it > 0 },
                            stepGoal = settings.stepGoal,
                            spentToday = spentToday,
                            spendingByCategory = spendingByCategory,
                            screenMinutes = briefScreenTime?.toInt(),
                            birthdayEvents = birthdayEvents,
                            is24Hour = settings.is24HourFormat,
                            currencySymbol = settings.currencySymbol
                        )
                    }
                    if (briefing != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                        ) {
                            briefing.lines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MeenaTextSecondary
                                )
                            }
                        }
                    }
                }

                "widget-weather-forecast" -> {
                    val tempUnit = settings.widgetConfigs["widget-clock-weather"]?.customSettings?.get("temp_unit") ?: "c"
                    val isFahrenheit = tempUnit.equals("f", ignoreCase = true)
                    val tomorrow = ((weatherState as? WidgetState.Ready)?.data ?: (weatherState as? WidgetState.Stale)?.data)
                        ?.daily?.getOrNull(1)

                    CollapsibleWidget(
                        title = stringResource(R.string.forecast_title),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            if (tomorrow != null) {
                                Text(
                                    text = stringResource(R.string.forecast_summary, tomorrow.dayLabel, tomorrow.condition),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                        }
                    ) {
                        if (weatherState is WidgetState.NeedsSetup) {
                            TodaySetupAction(stringResource(R.string.state_allow_location), onRequestLocationPermission)
                            return@CollapsibleWidget
                        }
                        ForecastTiles(
                            state = weatherState,
                            isFahrenheit = isFahrenheit,
                            onNavigateToDetail = onOpenWeatherDetail,
                            onRequestLocation = onRequestLocationPermission,
                            onRetry = { WeatherRepository.refresh(context, force = true) }
                        )
                        // Rain in the next few hours, from the forecast.
                        val rainData =
                            (weatherState as? WidgetState.Ready)?.data ?: (weatherState as? WidgetState.Stale)?.data
                        val rainOutlook = remember(rainData, minute) {
                            rainData?.let {
                                my.hana.meena.data.system.RainOutlookCalculator.compute(
                                    it.rainHours,
                                    System.currentTimeMillis()
                                )
                            }
                        }
                        if (rainOutlook != null) {
                            val hourFormat =
                                SimpleDateFormat(if (settings.is24HourFormat) "HH:mm" else "h a", Locale.UK)
                            val rainText = when (rainOutlook) {
                                is my.hana.meena.data.system.RainOutlook.Dry -> stringResource(
                                    R.string.rain_dry,
                                    my.hana.meena.data.system.RainOutlookCalculator.HOURS
                                )

                                is my.hana.meena.data.system.RainOutlook.AllWet -> stringResource(
                                    R.string.rain_all,
                                    my.hana.meena.data.system.RainOutlookCalculator.HOURS
                                )

                                is my.hana.meena.data.system.RainOutlook.WetUntil -> stringResource(
                                    R.string.rain_until,
                                    hourFormat.format(Date(rainOutlook.untilMillis)).lowercase(Locale.UK)
                                )

                                is my.hana.meena.data.system.RainOutlook.WetFrom -> stringResource(
                                    R.string.rain_from,
                                    hourFormat.format(Date(rainOutlook.fromMillis)).lowercase(Locale.UK)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.rain_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite,
                                    modifier = Modifier.width(124.dp)
                                )
                                Text(
                                    text = rainText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeenaTextMuted,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        // Air quality belongs with the weather (it used to repeat under health and on its own).
                        if (airIndex.aqiValue > 0) {
                            // Air quality colours are made for black; on white and e-ink the word next to it carries the level.
                            val aqiColor = if (my.hana.meena.theme.LocalMeenaPalette.current.isLight) MeenaTextWhite
                                else try { Color(airIndex.aqiColorHex.toColorInt()) } catch (_: Exception) { MeenaTextWhite }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { HealthRepository.openAirQualityDetails(context) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.forecast_air),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite,
                                    modifier = Modifier.width(124.dp)
                                )
                                Text(
                                    text = "${airIndex.aqiValue}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = aqiColor
                                )
                                Text(
                                    text = airIndex.aqiStatus.lowercase(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeenaTextMuted,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = my.hana.meena.theme.MeenaSpacing.m)
                                )
                            }
                        }
                    }
                }
                
                "widget-favourites" -> Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                    // Native business card: shows name + title, tap opens full card with QR
                    if (settings.showBusinessCard && settings.cardName.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroClickable { isBusinessCardOpen = true }
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                        ) {
                            Text(
                                text = settings.cardName.lowercase(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (settings.cardTitle.isNotBlank()) {
                                Text(
                                    text = settings.cardTitle.lowercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                        }
                    }
                    val liveOn = settings.liveTiles
                    val andMorePattern = stringResource(R.string.live_tile_and_more)
                    val alarmPattern = stringResource(R.string.live_tile_alarm)
                    val fromToPattern = stringResource(R.string.live_tile_from_to)
                    val inTimePattern = stringResource(R.string.live_tile_in_time)
                    val words = my.hana.meena.data.system.LiveTileWords(
                        new = stringResource(R.string.live_tile_new),
                        andMore = { name, more -> String.format(Locale.UK, andMorePattern, name, more) },
                        alarm = { day -> String.format(Locale.UK, alarmPattern, day) },
                        onNow = stringResource(R.string.live_tile_on_now),
                        fromTo = { from, to -> String.format(Locale.UK, fromToPattern, from, to) },
                        inTime = { hours, minutes -> String.format(Locale.UK, inTimePattern, hours, minutes) }
                    )
                    // The music app's tile shows what's playing; paused or stopped, it doesn't.
                    val playingTrack by my.hana.meena.data.system.MediaPlayerRepository.nowPlaying.collectAsState()
                    val playing = playingTrack?.takeIf { it.isPlaying }?.let {
                        my.hana.meena.data.system.PlayingNow(it.packageName, it.title, it.artist, it.art != null)
                    }
                    // Apps that open as the calendar; visible to Meena through its launcher query.
                    val calendarPackages = remember {
                        runCatching {
                            val selector = android.content.Intent.makeMainSelectorActivity(
                                android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_CALENDAR
                            )
                            context.packageManager.queryIntentActivities(selector, 0)
                                .map { it.activityInfo.packageName }.toSet()
                        }.getOrDefault(emptySet())
                    }
                    val tileAlarm = if (liveOn) nextAlarm else null
                    val calEvents = (calendarState as? CalendarState.Ready)?.events ?: emptyList()
                    // One set of faces for one-cell tiles and a fuller one for wide tiles.
                    val liveFacesBoth = remember(
                        liveOn,
                        settings.pinnedAppIds,
                        settings.wideFavouriteIds,
                        settings.largeFavouriteIds,
                        notifications,
                        calEvents,
                        tileAlarm,
                        minute,
                        settings.liveTileNames,
                        settings.is24HourFormat,
                        playing
                    ) {
                        val singles = settings.pinnedAppIds.filterNot { my.hana.meena.data.system.FavouriteRules.isGroup(it) }
                        // For shortcut tiles (e.g. a WhatsApp conversation), resolve the actual
                        // package name and contact label so live faces filter to that one person.
                        fun facesOf(slotId: String, wide: Boolean): List<my.hana.meena.data.system.LiveFace> {
                            val parsed = my.hana.meena.data.system.FavouriteRules.parseShortcut(slotId)
                            val pkg = parsed?.first ?: slotId
                            val contactLabel = if (parsed != null) {
                                my.hana.meena.data.system.ShortcutRepository.getCachedShortcut(slotId)?.label
                            } else null
                            return my.hana.meena.data.system.LiveTiles.facesFor(
                                packageName = pkg,
                                notifications = notifications,
                                calendarPackages = calendarPackages,
                                events = calEvents,
                                alarm = tileAlarm,
                                nowMillis = System.currentTimeMillis(),
                                showNames = settings.liveTileNames,
                                is24Hour = settings.is24HourFormat,
                                words = words,
                                wide = wide,
                                playing = playing,
                                contactLabel = contactLabel
                            )
                        }
                        if (!liveOn) emptyMap<String, List<my.hana.meena.data.system.LiveFace>>() to emptyMap()
                        else singles.associateWith { facesOf(it, wide = false) } to
                            singles.filter { it in settings.wideFavouriteIds || it in settings.largeFavouriteIds }.associateWith { facesOf(it, wide = true) }
                    }
                    val (liveFaces, liveFacesWide) = liveFacesBoth
                    my.hana.meena.ui.components.FavouriteTiles(
                        pinnedAppIds = settings.pinnedAppIds,
                        notificationCounts = notificationCounts,
                        isMonochrome = settings.isMonochromeFavourites,
                        colorful = settings.colorfulTiles,
                        isSmall = settings.smallFavouriteTiles,
                        onLaunchApp = onLaunchPackage,
                        onOpenApps = onOpenApps,
                        onTogglePin = onTogglePin,
                        onMoveApp = onReorderPin,
                        onSetPinned = onSetPinned,
                        wideIds = settings.wideFavouriteIds,
                        onSetWide = onSetWide,
                        largeIds = settings.largeFavouriteIds,
                        onSetLarge = onSetLarge,
                        liveFaces = liveFaces,
                        liveFacesWide = liveFacesWide,
                        animateLive = liveOn && !settings.reducedMotion,
                        transparentTiles = settings.transparentTiles
                    )
                }

                "widget-frequent-apps" -> {
                    val limit = settings.widgetConfigs[widgetId]?.maxLinesOrItems ?: 8
                    val frequentApps = remember(launchVersion, appsVersion, settings.pinnedAppIds, limit) {
                        val stats = my.hana.meena.data.system.AppLaunchStats.load(context)
                        val installed = stats.keys.filter { InstalledAppsRepository.getCachedApp(it) != null }.toSet()
                        my.hana.meena.data.system.AppLaunchStats.rank(stats, installed, my.hana.meena.data.system.FavouriteRules.allPackages(settings.pinnedAppIds).toSet(), limit)
                    }
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_frequent_apps_title),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        my.hana.meena.ui.components.FrequentAppTiles(
                            packageNames = frequentApps,
                            isMonochrome = settings.isMonochromeFavourites,
                            onLaunchApp = onLaunchPackage
                        )
                    }
                }

                "widget-bluetooth-devices" -> {
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_devices_title),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        when (val state = bluetoothState) {
                            is WidgetState.NeedsSetup -> Text(
                                text = stringResource(R.string.devices_needs_setup),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { onRequestBluetoothPermission() }
                            )
                            is WidgetState.Loading -> Text(
                                text = stringResource(R.string.devices_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                            is WidgetState.Empty -> Text(
                                text = stringResource(R.string.devices_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                            is WidgetState.Error -> Text(
                                text = "${state.message}. ${stringResource(R.string.tap_to_retry)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { my.hana.meena.data.system.BluetoothDevicesRepository.refresh(context) }
                            )
                            is WidgetState.Ready, is WidgetState.Stale -> {
                                val devices = (state as? WidgetState.Ready)?.data ?: (state as WidgetState.Stale).data
                                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                    devices.forEach { device ->
                                        // The app that has this band's battery: the one picked in health settings, else
                                        // the brand app if it's installed (Android itself doesn't get the battery).
                                        val brandApp = remember(device.name, appsVersion) {
                                            my.hana.meena.data.system.BluetoothDevicesRepository.companionFor(device.name) {
                                                InstalledAppsRepository.getCachedApp(it) != null
                                            }
                                        }
                                        val companion = if (device.battery != null) null else {
                                            settings.healthCompanionPackage.takeIf {
                                                device.kind == my.hana.meena.data.system.BluetoothDevicesRepository.KIND_WEARABLE && it.isNotBlank()
                                            } ?: brandApp
                                        }
                                        val companionName = when {
                                            companion == null -> ""
                                            companion == settings.healthCompanionPackage && settings.healthCompanionName.isNotBlank() -> settings.healthCompanionName
                                            else -> InstalledAppsRepository.getCachedApp(companion)?.label.orEmpty()
                                        }
                                        val kindText = when (device.kind) {
                                            my.hana.meena.data.system.BluetoothDevicesRepository.KIND_AUDIO -> stringResource(
                                                R.string.devices_kind_audio
                                            )

                                            my.hana.meena.data.system.BluetoothDevicesRepository.KIND_WEARABLE -> stringResource(
                                                R.string.devices_kind_wearable
                                            )

                                            else -> stringResource(R.string.devices_kind_other)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .then(if (companion != null) Modifier.metroClickable {
                                                    onLaunchPackage(
                                                        companion
                                                    )
                                                } else Modifier),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val signalLevel = device.signalDbm?.let { my.hana.meena.data.system.BluetoothSignal.level(it) }
                                            val signalText = when (signalLevel) {
                                                my.hana.meena.data.system.BluetoothSignal.STRONG -> stringResource(R.string.devices_signal_strong)
                                                my.hana.meena.data.system.BluetoothSignal.GOOD -> stringResource(R.string.devices_signal_good)
                                                my.hana.meena.data.system.BluetoothSignal.WEAK -> stringResource(R.string.devices_signal_weak)
                                                else -> null
                                            }
                                            val kindLine = if (signalText != null) stringResource(R.string.devices_kind_with_signal, kindText, signalText) else kindText
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = device.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MeenaTextWhite
                                                )
                                                Text(
                                                    text = if (companion != null) {
                                                        stringResource(
                                                            R.string.devices_battery_in_app,
                                                            kindLine,
                                                            companionName.ifBlank { stringResource(R.string.devices_its_app) }
                                                                .lowercase()
                                                        )
                                                    } else kindLine,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (companion != null) MaterialTheme.colorScheme.primary else MeenaTextMuted
                                                )
                                            }
                                            if (signalLevel != null) {
                                                my.hana.meena.ui.components.SignalBars(
                                                    level = signalLevel,
                                                    color = MeenaTextWhite,
                                                    modifier = Modifier.padding(end = my.hana.meena.theme.MeenaSpacing.m)
                                                )
                                            }
                                            device.battery?.let { level ->
                                                val batteryDescription = stringResource(
                                                    R.string.devices_battery_description,
                                                    device.name,
                                                    level
                                                )
                                                Text(
                                                    text = stringResource(R.string.devices_battery_percent, level),
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Light,
                                                    color = if (level <= 15) MaterialTheme.colorScheme.error else MeenaTextWhite,
                                                    modifier = Modifier.semantics {
                                                        contentDescription = batteryDescription
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "widget-scanner" -> {
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_scanner),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            Text(
                                text = if (scanHistory.isEmpty()) stringResource(R.string.scanner_empty_short) else pluralStringResource(R.plurals.scanner_count, scanHistory.size, scanHistory.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                    ) {
                        var scanToRemove by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
                        var showClearConfirm by remember { mutableStateOf(false) }

                        if (scanToRemove in scanHistory.indices) {
                            my.hana.meena.ui.components.MetroDialog(
                                title = stringResource(R.string.scanner_remove_title),
                                message = stringResource(R.string.scanner_remove_question),
                                confirmText = stringResource(R.string.action_yes),
                                dismissText = stringResource(R.string.action_no),
                                onConfirm = {
                                    my.hana.meena.data.system.ScannerRepository.remove(context, scanToRemove)
                                    scanToRemove = -1
                                },
                                onDismiss = { scanToRemove = -1 }
                            )
                        }
                        if (showClearConfirm) {
                            my.hana.meena.ui.components.MetroDialog(
                                title = stringResource(R.string.scanner_clear_title),
                                message = stringResource(R.string.scanner_clear_question),
                                confirmText = stringResource(R.string.action_yes),
                                dismissText = stringResource(R.string.action_no),
                                onConfirm = {
                                    my.hana.meena.data.system.ScannerRepository.clear(context)
                                    showClearConfirm = false
                                },
                                onDismiss = { showClearConfirm = false }
                            )
                        }

                        if (scanHistory.isEmpty()) {
                            Text(
                                text = stringResource(R.string.scanner_empty),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                        var showAllScans by remember { mutableStateOf(false) }
                        val visibleScans = if (showAllScans) scanHistory.size else settings.widgetLines
                        scanHistory.take(visibleScans).forEachIndexed { index, entry ->
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val copiedMsg = stringResource(R.string.scanner_copy)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable {
                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("scan", entry.content))
                                        my.hana.meena.ui.components.MetroMessage.show(copiedMsg)
                                    }
                                    .sensitive()
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MeenaTextWhite,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.format,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.action_remove),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted,
                                    modifier = Modifier
                                        .metroClickable { scanToRemove = index }
                                        .padding(start = my.hana.meena.theme.MeenaSpacing.m)
                                )
                            }
                        }
                        if (scanHistory.size > visibleScans) {
                            Text(
                                text = stringResource(R.string.scanner_show_more, scanHistory.size - visibleScans),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .metroClickable { showAllScans = true }
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
                        ) {
                            Text(
                                text = stringResource(R.string.scanner_open),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .metroClickable(onClick = onOpenScanner)
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                            )
                            if (scanHistory.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.scanner_clear),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .metroClickable { showClearConfirm = true }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                                )
                            }
                        }
                    }
                }

                "widget-solat" -> {
                    val solatConfig = settings.widgetConfigs[widgetId]
                    CollapsibleWidget(
                        title = stringResource(R.string.solat_title),
                        isCollapsed = solatConfig?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            val nextPrayer = remember(minute, jakimSchedule) {
                                my.hana.meena.data.system.NextUpCalculator.compute(System.currentTimeMillis(), emptyList(), jakimSchedule.slots)
                            }
                            Text(
                                text = nextPrayer?.let {
                                    "${it.title.lowercase()} ${my.hana.meena.data.system.NextUpCalculator.formatRemaining(it.minutesUntil(System.currentTimeMillis()))}"
                                } ?: stringResource(R.string.settings_needs_okay),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                    ) {
                        if (solatState is WidgetState.NeedsSetup && settings.solatZone.isBlank()) {
                            if (my.hana.meena.data.system.DeviceLocationHelper.hasLocationPermission(context)) {
                                TodaySetupAction(stringResource(R.string.quick_action_settings), onOpenSettings)
                            } else {
                                TodaySetupAction(stringResource(R.string.state_allow_location), onRequestLocationPermission)
                            }
                        } else if (jakimSchedule.slots.isEmpty()) {
                            Text(
                                text = when (solatState) {
                                    is my.hana.meena.ui.widgets.WidgetState.Loading -> stringResource(R.string.solat_loading)
                                    is my.hana.meena.ui.widgets.WidgetState.Error -> stringResource(R.string.solat_load_failed)
                                    else -> stringResource(R.string.solat_no_times)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeenaTextMuted
                            )
                        } else {
                            DynamicSolatCelestialCard(
                                schedule = jakimSchedule,
                                currentMinutesOfDay = remember(minute, isOnScreen) { ClockInfo.localMinuteOfDay(minute) },
                                onZoneChanged = onUpdateSolatZone,
                                showSunPath = solatConfig?.customSettings?.get("show_celestial_arc") == "true",
                                showSyuruk = solatConfig?.customSettings?.get("show_syuruk_imsak") != "false"
                            )
                        }
                    }
                }

                "widget-calendar" -> {
                    // Unified calendar: compact event list on today, tap for full sub-page
                    val isNeedsPermission = calendarState is CalendarState.NeedsPermission
                    val calEvents = (calendarState as? CalendarState.Ready)?.events ?: emptyList()
                    val agendaItems = calEvents.sortedBy { it.startTime }
                    val calConfig = settings.widgetConfigs[widgetId]
                    val maxItems = settings.widgetLines
                    val showStrip = calConfig?.customSettings?.get("show_week_strip") != "false"
                    val stripDays = remember(currentDate, calEvents, settings.calendarDaysAhead) {
                        my.hana.meena.data.system.WeekStripBuilder.build(
                            nowMillis = System.currentTimeMillis(),
                            events = calEvents.map { my.hana.meena.data.system.StripEvent(it.startTime, it.isAllDay) },
                            knownDays = settings.calendarDaysAhead
                        )
                    }

                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_calendar),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            Text(
                                text = when {
                                    isNeedsPermission -> stringResource(R.string.state_needs_setup)
                                    agendaItems.isEmpty() -> stringResource(R.string.state_all_quiet)
                                    else -> {
                                        val todayCount = agendaItems.count { it.formattedDate == "today" }
                                        if (todayCount > 0) pluralStringResource(R.plurals.events_today, todayCount, todayCount)
                                        else pluralStringResource(R.plurals.events_upcoming, agendaItems.size, agendaItems.size)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isNeedsPermission || agendaItems.isEmpty()) MeenaTextMuted else MaterialTheme.colorScheme.primary
                            )
                        }
                    ) {
                        if (showStrip && !isNeedsPermission) {
                            my.hana.meena.ui.components.WeekStrip(
                                days = stripDays,
                                showEvents = calendarState is CalendarState.Ready,
                                onDayClick = { DeviceCalendarRepository.openDay(context, it.startMillis) },
                                modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                        when {
                            isNeedsPermission -> TodaySetupAction(
                                stringResource(R.string.calendar_turn_on),
                                onRequestCalendarPermission
                            )
                            agendaItems.isEmpty() -> {
                                Text(
                                    text = stringResource(R.string.agenda_empty),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                            else -> {
                                // Compact event list (today page)
                                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                    agendaItems.take(maxItems).forEach { item ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .metroClickable { DeviceCalendarRepository.openEventDetail(context, item.id) }
                                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MeenaTextWhite
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(item.formattedDate)
                                                        append(" ")
                                                        append(item.formattedTime)
                                                        if (item.location.isNotBlank()) {
                                                            append(" ")
                                                            append(item.location)
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MeenaTextMuted
                                                )
                                            }
                                        }
                                    }
                                    // Tap to open full calendar sub-page
                                    if (agendaItems.size > maxItems || true) {
                                        Text(
                                            text = stringResource(R.string.calendar_see_all),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .metroClickable { isCalendarDetailOpen = true }
                                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                "widget-notes" -> {
                    // Quick notes
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_notes),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            Text(
                                text = if (quickNotes.isEmpty()) stringResource(R.string.notes_empty_short) else pluralStringResource(R.plurals.notes_count, quickNotes.size, quickNotes.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                    ) {
                        Text(stringResource(R.string.core_notes_open), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().metroClickable(onClick = onOpenNotes)
                                .heightIn(min = 48.dp).padding(vertical = my.hana.meena.theme.MeenaSpacing.m))
                        var openNote by remember { mutableStateOf<NotesTools.Note?>(null) }
                        var editNote by remember { mutableStateOf<NotesTools.Note?>(null) }
                        var noteToRemove by remember { mutableStateOf<NotesTools.Note?>(null) }
                        val actionFailed = stringResource(R.string.error_generic)
                        val lengthLimit = stringResource(R.string.notes_tools_length, NoteRules.MAX_LENGTH)
                        var draft by remember { mutableStateOf("") }
                        val noCalendarMsg = stringResource(R.string.notes_remind_failed)
                        openNote?.let { original ->
                            val note = original.text
                            my.hana.meena.ui.components.NoteActionsDialog(
                                note = note,
                                onEdit = {
                                    editNote = original
                                    openNote = null
                                },
                                onToggleList = {
                                    val changed = if (my.hana.meena.data.system.NoteRules.isList(note)) {
                                        my.hana.meena.data.system.NoteRules.toText(note)
                                    } else {
                                        my.hana.meena.data.system.NoteRules.toList(note)
                                    }
                                    if (NotesRepository.update(context, original, changed) == null) {
                                        MetroMessage.show(if (changed.length > NoteRules.MAX_LENGTH) lengthLimit else actionFailed)
                                    }
                                    openNote = null
                                },
                                onRemind = {
                                    // Next whole hour at least half an hour away; the calendar lets them change it.
                                    val begin = java.util.Calendar.getInstance().apply {
                                        add(java.util.Calendar.MINUTE, 30)
                                        if (get(java.util.Calendar.MINUTE) > 0 || get(java.util.Calendar.SECOND) > 0) add(java.util.Calendar.HOUR_OF_DAY, 1)
                                        set(java.util.Calendar.MINUTE, 0)
                                        set(java.util.Calendar.SECOND, 0)
                                        set(java.util.Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                    val opened = DeviceCalendarRepository.openNewReminder(
                                        context = context,
                                        title = my.hana.meena.data.system.NoteRules.title(note),
                                        description = my.hana.meena.data.system.NoteRules.toText(note),
                                        beginMillis = begin
                                    )
                                    if (!opened) my.hana.meena.ui.components.MetroMessage.show(noCalendarMsg)
                                    openNote = null
                                },
                                onRemove = {
                                    noteToRemove = original
                                    openNote = null
                                },
                                onDismiss = { openNote = null },
                                onToggleLine = { lineIndex ->
                                    val toggled = my.hana.meena.data.system.NoteRules.toggleLine(note, lineIndex)
                                    openNote = NotesRepository.update(context, original, toggled)
                                    if (openNote == null) MetroMessage.show(actionFailed)
                                }
                            )
                        }
                        editNote?.let { original ->
                            val conflict = entries.none { it === original }
                            my.hana.meena.ui.components.NoteEditDialog(
                                initial = original.text,
                                conflict = conflict,
                                onSave = { text ->
                                    if (conflict) {
                                        val copy = NotesTools.Draft(original, text).noteOrNull()
                                        copy != null && NotesRepository.insert(context, copy)
                                    } else NotesRepository.update(context, original, text) != null
                                },
                                onDismiss = { editNote = null }
                            )
                        }
                        noteToRemove?.let { original ->
                            my.hana.meena.ui.components.MetroDialog(
                                title = stringResource(R.string.notes_remove_title),
                                message = stringResource(R.string.notes_remove_question),
                                confirmText = stringResource(R.string.action_yes),
                                dismissText = stringResource(R.string.action_no),
                                onConfirm = {
                                    if (!NotesRepository.replace(context, original, original.copy(archived = true))) {
                                        MetroMessage.show(actionFailed)
                                    }
                                    noteToRemove = null
                                },
                                onDismiss = { noteToRemove = null }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                            when {
                                notesUnreadable -> Text(
                                    text = stringResource(R.string.notes_unreadable),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MeenaTextMuted
                                )
                                quickNotes.isEmpty() -> Text(
                                    text = stringResource(R.string.notes_empty),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                            // One line each, so a glance at the home screen doesn't show it all; tap for the rest.
                            var showAllNotes by remember { mutableStateOf(false) }
                            val visibleNotes = if (showAllNotes) quickNotes.size else settings.widgetLines
                            quickNotes.take(visibleNotes).forEach { note ->
                                my.hana.meena.ui.components.NoteText(
                                    note = note.text,
                                    color = MeenaTextWhite,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .metroClickable { openNote = note }
                                        .sensitive()
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                )
                            }
                            if (quickNotes.size > visibleNotes) {
                                Text(
                                    text = stringResource(R.string.notes_show_more, quickNotes.size - visibleNotes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .metroClickable { showAllNotes = true }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                                )
                            }
                            if (!notesUnreadable) {
                                val underline = MaterialTheme.colorScheme.primary
                                val inkColor = MeenaTextWhite
                                val hintColor = MeenaTextMuted
                                fun addDraft() {
                                    if (draft.isBlank()) return
                                    if (NotesRepository.add(context, draft)) draft = "" else MetroMessage.show(actionFailed)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = draft,
                                        onValueChange = {
                                            if (it.length <= NoteRules.MAX_LENGTH) draft = it else MetroMessage.show(lengthLimit)
                                        },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = inkColor),
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(underline),
                                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { addDraft() }),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .drawBehind {
                                                val y = size.height - 1.dp.toPx()
                                                drawLine(underline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                                            }
                                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
                                        decorationBox = { field ->
                                            if (draft.isEmpty()) {
                                                Text(stringResource(R.string.notes_write_hint), style = MaterialTheme.typography.bodyMedium, color = hintColor)
                                            }
                                            field()
                                        }
                                    )
                                    Text(
                                        text = stringResource(R.string.notes_add),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (draft.isBlank()) MeenaTextMuted else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .metroClickable { addDraft() }
                                            .padding(start = my.hana.meena.theme.MeenaSpacing.m, top = my.hana.meena.theme.MeenaSpacing.m, bottom = my.hana.meena.theme.MeenaSpacing.m)
                                    )
                                }
                            }
                        }
                    }
                }

                "widget-health-telemetry" -> {
                    // Merged health & activity widget
                    CollapsibleWidget(
                        title = stringResource(R.string.settings_health_title),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            Text(
                                text = when (healthState) {
                                    is WidgetState.NeedsSetup -> stringResource(R.string.health_connect_short)
                                    is WidgetState.Ready, is WidgetState.Stale -> pluralStringResource(R.plurals.health_steps_count, fitTelemetry.stepsToday, fitTelemetry.stepsToday)
                                    else -> stringResource(R.string.health_no_data)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (healthState is WidgetState.Ready) MeenaTextWhite else MeenaTextMuted
                            )
                        }
                    ) {
                        when (healthState) {
                            is WidgetState.NeedsSetup, is WidgetState.Empty -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .metroClickable {
                                            HealthRepository.openHealthConnectSettings(context)
                                        }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.health_connect_prompt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = stringResource(R.string.health_connect_action),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            is WidgetState.Ready, is WidgetState.Stale -> {
                                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(stringResource(R.string.health_steps_label), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                                        Text(
                                            text = "${fitTelemetry.stepsToday} / ${fitTelemetry.stepGoal}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextWhite
                                        )
                                    }
                                    MetroLineProgress(
                                        progress = if (fitTelemetry.stepGoal > 0) (fitTelemetry.stepsToday.toFloat() / fitTelemetry.stepGoal.toFloat()).coerceIn(0f, 1f) else 0f,
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MeenaProfitGreen,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        height = 3.dp
                                    )

                                    if (fitTelemetry.distanceKm > 0.0 || fitTelemetry.activeCaloriesKcal > 0) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (fitTelemetry.distanceKm > 0.0) {
                                                Text(
                                                    text = stringResource(R.string.health_distance_km, String.format(java.util.Locale.US, "%.1f", fitTelemetry.distanceKm)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MeenaTextMuted
                                                )
                                            }
                                            if (fitTelemetry.activeCaloriesKcal > 0) {
                                                Text(
                                                    text = pluralStringResource(R.plurals.health_calories_kcal, fitTelemetry.activeCaloriesKcal, fitTelemetry.activeCaloriesKcal),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MeenaTextMuted
                                                )
                                            }
                                        }
                                    }

                                    if (fitTelemetry.sleepHoursFormatted.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(stringResource(R.string.health_sleep_label), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                                            Text(
                                                text = fitTelemetry.sleepHoursFormatted,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MeenaTextWhite
                                            )
                                        }
                                    }
                                }
                                // "more" link to open health detail
                                Text(
                                    text = "more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .metroClickable { onOpenHealthDetail() }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                )
                            }
                            else -> {}
                        }
                    }
                }

                "widget-map-radar" -> {
                    // Map radar
                    OpenMapsRadarWidget(
                        ringsOn = settings.widgetConfigs[widgetId]?.customSettings?.get("rings") != "off",
                        active = isOnScreen,
                        is24Hour = settings.is24HourFormat,
                        onOpen = onOpenNearbyMap
                    )
                }

                "widget-screen-time" -> {
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_screen_time),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        val stContext = androidx.compose.ui.platform.LocalContext.current
                        // Checked again each time Meena comes back, e.g. from Android's usage access page.
                        var hasAccess by remember { mutableStateOf(my.hana.meena.data.system.ScreenTimeRepository.hasAccess(stContext)) }
                        var usage by remember { mutableStateOf<my.hana.meena.data.system.ScreenTimeToday?>(null) }
                        var usageFailed by remember { mutableStateOf(false) }
                        LaunchedEffect(isOnScreen) {
                            if (isOnScreen) hasAccess = my.hana.meena.data.system.ScreenTimeRepository.hasAccess(stContext)
                        }
                        LaunchedEffect(hasAccess, isOnScreen) {
                            while (hasAccess && isOnScreen) {
                                val read = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    my.hana.meena.data.system.ScreenTimeRepository.today(stContext)
                                }
                                usageFailed = read == null
                                if (read != null) usage = read
                                delay(60_000L)
                            }
                        }
                        val today = usage
                        if (!hasAccess) {
                            Text(
                                text = stringResource(R.string.screen_time_needs_access),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                            Text(
                                text = stringResource(R.string.screen_time_grant),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .metroClickable { my.hana.meena.data.system.ScreenTimeRepository.openAccessSettings(stContext) }
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        } else if (today == null) {
                            Text(
                                text = stringResource(if (usageFailed) R.string.screen_time_failed else R.string.screen_time_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                        } else if (today.totalMinutes == 0L) {
                            Text(
                                text = stringResource(R.string.screen_time_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                        } else {
                            val (totalMinutes, topApps) = today
                            val hours = totalMinutes / 60
                            val mins = totalMinutes % 60
                            Text(
                                text = if (hours > 0) stringResource(R.string.screen_time_total_hm, hours, mins)
                                       else stringResource(R.string.screen_time_total_m, mins),
                                style = MaterialTheme.typography.titleMedium,
                                color = MeenaTextWhite
                            )
                            val currentHour = remember(today) {
                                java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                            }
                            my.hana.meena.ui.components.ScreenTimeHourChart(
                                minutesByHour = today.minutesByHour,
                                currentHour = currentHour,
                                is24Hour = settings.is24HourFormat,
                                modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                            )
                            val mostMinutes = topApps.maxOfOrNull { it.minutes }?.coerceAtLeast(1L) ?: 1L
                            topApps.forEach { app ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .metroClickable { onLaunchPackage(app.packageName) }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                                ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = app.label.lowercase(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MeenaTextWhite,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val h = app.minutes / 60
                                    val m = app.minutes % 60
                                    Text(
                                        text = if (h > 0) stringResource(R.string.screen_time_app_hm, h, m)
                                               else stringResource(R.string.screen_time_app_m, m),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                                my.hana.meena.ui.components.ScreenTimeShareBar(
                                    fraction = app.minutes.toFloat() / mostMinutes
                                )
                                }
                            }
                        }
                    }
                }

                "widget-app-widgets" -> {
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_app_widgets),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        val awContext = androidx.compose.ui.platform.LocalContext.current
                        val density = androidx.compose.ui.platform.LocalDensity.current.density
                        val widgetRepo = my.hana.meena.data.system.AppWidgetRepository
                        var picking by remember { mutableStateOf(false) }
                        var toRemove by remember { mutableStateOf<Pair<Int, String>?>(null) }

                        if (settings.hostedWidgetIds.isEmpty()) {
                            Text(
                                text = stringResource(R.string.app_widgets_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted
                            )
                        }
                        settings.hostedWidgetIds.forEach { hostedId ->
                            androidx.compose.runtime.key(hostedId) {
                                val info = remember(hostedId, appsVersion) { widgetRepo.info(awContext, hostedId) }
                                val name = remember(info) {
                                    info?.loadLabel(awContext.packageManager)?.lowercase()
                                }
                                val savedHeight = settings.hostedWidgetHeights[hostedId.toString()]
                                var liveHeight by remember(hostedId, savedHeight, info) {
                                    androidx.compose.runtime.mutableIntStateOf(
                                        savedHeight ?: info?.let { widgetRepo.heightDp(it, density) } ?: widgetRepo.MIN_HEIGHT_DP
                                    )
                                }
                                if (info != null) {
                                    val reported = savedHeight ?: liveHeight
                                    androidx.compose.foundation.layout.BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(liveHeight.dp)
                                    ) {
                                        val widthDp = maxWidth.value.toInt()
                                        androidx.compose.ui.viewinterop.AndroidView(
                                            factory = { ctx ->
                                                widgetRepo.createView(ctx, hostedId, info).also {
                                                    widgetRepo.reportSize(it, widthDp, reported)
                                                }
                                            },
                                            // Tell the widget its new size once the drag ends, not on every frame.
                                            update = { widgetRepo.reportSize(it, widthDp, reported) },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                val accentLine = MaterialTheme.colorScheme.primary
                                val tallerLabel = stringResource(R.string.app_widgets_taller)
                                val shorterLabel = stringResource(R.string.app_widgets_shorter)
                                fun resizeTo(heightDp: Int) {
                                    val clamped = heightDp.coerceIn(widgetRepo.MIN_HEIGHT_DP, widgetRepo.RESIZE_MAX_DP)
                                    liveHeight = clamped
                                    onResizeAppWidget(hostedId, clamped)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (info == null) Modifier else Modifier
                                                .pointerInput(hostedId) {
                                                    detectVerticalDragGestures(
                                                        onDragEnd = { resizeTo(liveHeight) },
                                                        onDragCancel = { resizeTo(liveHeight) }
                                                    ) { change, dragAmount ->
                                                        change.consume()
                                                        liveHeight = (liveHeight + (dragAmount / density).toInt())
                                                            .coerceIn(widgetRepo.MIN_HEIGHT_DP, widgetRepo.RESIZE_MAX_DP)
                                                    }
                                                }
                                                .semantics {
                                                    customActions = listOf(
                                                        androidx.compose.ui.semantics.CustomAccessibilityAction(tallerLabel) { resizeTo(liveHeight + 48); true },
                                                        androidx.compose.ui.semantics.CustomAccessibilityAction(shorterLabel) { resizeTo(liveHeight - 48); true }
                                                    )
                                                }
                                        )
                                        .drawBehind {
                                            // Grip: a short accent line across the top of the row says "drag me".
                                            if (info != null) {
                                                val w = 32.dp.toPx()
                                                drawRect(accentLine, Offset((size.width - w) / 2f, 0f), androidx.compose.ui.geometry.Size(w, 2.dp.toPx()))
                                            }
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = name ?: stringResource(R.string.app_widgets_gone),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val fallbackName = stringResource(R.string.widget_name_app_widgets)
                                    Text(
                                        text = stringResource(R.string.action_remove),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .metroClickable { toRemove = hostedId to (name ?: fallbackName) }
                                            .padding(start = my.hana.meena.theme.MeenaSpacing.m, top = my.hana.meena.theme.MeenaSpacing.m, bottom = my.hana.meena.theme.MeenaSpacing.m)
                                    )
                                }
                            }
                        }
                        if (settings.hostedWidgetIds.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.app_widgets_resize_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_widgets_add),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .metroClickable { picking = true }
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                        )

                        if (picking) {
                            val providers = remember { widgetRepo.providers(awContext) }
                            if (providers.isEmpty()) {
                                picking = false
                                my.hana.meena.ui.components.MetroMessage.show(stringResource(R.string.app_widgets_none))
                            } else {
                                my.hana.meena.ui.components.MetroListPicker(
                                    title = stringResource(R.string.app_widgets_pick_title),
                                    items = providers.map {
                                        my.hana.meena.ui.components.MetroPickerItem(
                                            key = it.provider.flattenToString(),
                                            title = it.loadLabel(awContext.packageManager).lowercase(),
                                            subtitle = widgetRepo.appLabel(awContext, it).lowercase(),
                                            preview = { my.hana.meena.ui.components.AppWidgetPreview(it) }
                                        )
                                    },
                                    selectedKey = "",
                                    onSelect = { key ->
                                        picking = false
                                        providers.firstOrNull { it.provider.flattenToString() == key }?.let(onAddAppWidget)
                                    },
                                    onDismiss = { picking = false },
                                    enableSearch = true
                                )
                            }
                        }

                        val removing = toRemove
                        if (removing != null) {
                            my.hana.meena.ui.components.MetroDialog(
                                title = stringResource(R.string.app_widgets_remove_title),
                                message = stringResource(R.string.app_widgets_remove_question, removing.second),
                                confirmText = stringResource(R.string.action_yes),
                                dismissText = stringResource(R.string.action_no),
                                onConfirm = {
                                    onRemoveAppWidget(removing.first)
                                    toRemove = null
                                },
                                onDismiss = { toRemove = null }
                            )
                        }
                    }
                }

                "widget-device-telemetry" -> {
                    val readings by androidx.compose.runtime.produceState(
                        my.hana.meena.data.system.RealDeviceTelemetry(), isOnScreen
                    ) {
                        while (isOnScreen) {
                            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                DeviceTelemetryHelper.getTelemetry(context)
                            }
                            delay(30_000L)
                        }
                    }
                    val telemetry = readings
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_phone),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown,
                        collapsedSummary = {
                            val unknown = stringResource(R.string.phone_unknown)
                            val batteryPart = telemetry.batteryPercent?.let { stringResource(R.string.phone_summary_battery, it) }
                            val memoryPart = telemetry.freeMemoryGb?.let { stringResource(R.string.phone_free_gb, String.format(Locale.US, "%.1f", it)) }
                            Text(
                                text = when {
                                    batteryPart != null && memoryPart != null -> stringResource(R.string.settings_status_pair, batteryPart, memoryPart)
                                    else -> batteryPart ?: memoryPart ?: unknown
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                    ) {
                        val unknown = stringResource(R.string.phone_unknown)
                        Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                            // Battery: level and charging speed, time to full or empty, and when to plug in or out.
                            Column {
                                Text(stringResource(R.string.phone_battery_label), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                                val battery = telemetry.batteryPercent
                                Text(
                                    text = when {
                                        battery == null -> unknown
                                        telemetry.isFull -> stringResource(R.string.phone_battery_full, battery)
                                        telemetry.isCharging -> when (telemetry.chargeSpeed) {
                                            my.hana.meena.data.system.ChargeSpeed.FAST -> stringResource(R.string.phone_battery_fast, battery)
                                            my.hana.meena.data.system.ChargeSpeed.SLOW -> stringResource(R.string.phone_battery_slow, battery)
                                            my.hana.meena.data.system.ChargeSpeed.NORMAL -> stringResource(R.string.phone_battery_normal, battery)
                                            null -> stringResource(R.string.phone_battery_charging, battery)
                                        }
                                        else -> stringResource(R.string.phone_battery_unplugged, battery)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (battery != null && battery <= 20 && !telemetry.isCharging) MaterialTheme.colorScheme.error else MeenaTextWhite
                                )
                                if (battery != null && !telemetry.isFull) {
                                    @Composable
                                    fun duration(minutes: Int): String = if (minutes >= 60) {
                                        stringResource(R.string.phone_duration_hm, minutes / 60, minutes % 60)
                                    } else stringResource(R.string.phone_duration_m, minutes.coerceAtLeast(1))
                                    val timeText = when {
                                        telemetry.isCharging && telemetry.minutesToFull != null ->
                                            stringResource(R.string.phone_time_to_full, duration(telemetry.minutesToFull))
                                        !telemetry.isCharging && telemetry.minutesToEmpty != null ->
                                            stringResource(R.string.phone_time_to_empty, duration(telemetry.minutesToEmpty))
                                        else -> stringResource(R.string.phone_time_working_out)
                                    }
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                                if (battery != null) {
                                    val advice = my.hana.meena.data.system.BatteryRules.advice(battery, telemetry.isCharging, telemetry.isFull)
                                    val adviceText = when (advice) {
                                        my.hana.meena.data.system.ChargeAdvice.PLUG_IN_NOW -> stringResource(R.string.phone_advice_plug_now)
                                        my.hana.meena.data.system.ChargeAdvice.PLUG_IN_SOON -> stringResource(R.string.phone_advice_plug_soon)
                                        my.hana.meena.data.system.ChargeAdvice.UNPLUG_NOW -> stringResource(R.string.phone_advice_unplug)
                                        my.hana.meena.data.system.ChargeAdvice.FULL -> stringResource(R.string.phone_advice_full)
                                        my.hana.meena.data.system.ChargeAdvice.NOT_YET -> null
                                    }
                                    if (adviceText != null) {
                                        Text(
                                            text = adviceText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (advice == my.hana.meena.data.system.ChargeAdvice.PLUG_IN_NOW) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)
                                        )
                                    }
                                }
                            }

                            // Memory, then storage: free space, with a bar only when the phone reports it
                            listOf(
                                Triple(R.string.phone_memory_label, telemetry.freeMemoryGb, telemetry.memoryUsedPercent),
                                Triple(R.string.phone_storage_label, telemetry.freeStorageGb, telemetry.storageUsedPercent)
                            ).forEach { (label, freeGb, usedPercent) ->
                                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                                        Text(
                                            text = freeGb?.let { stringResource(R.string.phone_free_gb, String.format(Locale.US, "%.1f", it)) } ?: unknown,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextWhite
                                        )
                                    }
                                    if (usedPercent != null) {
                                        MetroLineProgress(
                                            progress = (usedPercent / 100f).coerceIn(0f, 1f),
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            height = 2.dp
                                        )
                                    }
                                }
                            }

                            // Screen
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.phone_screen_label), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                                Text(
                                    text = telemetry.screenBrightnessPercent?.let { stringResource(R.string.percent_value, it) } ?: unknown,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextWhite
                                )
                            }
                            Text(stringResource(R.string.core_phone_title), color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.fillMaxWidth().metroClickable(onClick = onOpenPhone)
                                    .heightIn(min = 48.dp).padding(vertical = my.hana.meena.theme.MeenaSpacing.m))
                        }
                    }
                }

                "widget-games" -> {
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_games),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        val gCtx = LocalContext.current
                        var gamesAccess by remember { mutableStateOf(my.hana.meena.data.system.ScreenTimeRepository.hasAccess(gCtx)) }
                        var games by remember { mutableStateOf<List<my.hana.meena.data.system.InstalledGame>>(emptyList()) }
                        var gamesLoading by remember { mutableStateOf(false) }
                        var network by remember { mutableStateOf<my.hana.meena.data.system.NetworkSnapshot?>(null) }
                        var pingMs by remember { mutableStateOf<Long?>(null) }
                        var pingLoading by remember { mutableStateOf(false) }
                        var pingTrigger by remember { mutableIntStateOf(0) }
                        var pingFailed by remember { mutableStateOf(false) }
                        val gamesMax = settings.widgetConfigs[widgetId]?.maxLinesOrItems ?: settings.widgetLines
                        val gamesCustom = settings.widgetConfigs[widgetId]?.customSettings
                        val sortBy = gamesCustom?.get("sort_by") ?: "recent"
                        val showNetwork = gamesCustom?.get("show_network") != "false"

                        LaunchedEffect(isOnScreen) {
                            if (isOnScreen) gamesAccess = my.hana.meena.data.system.ScreenTimeRepository.hasAccess(gCtx)
                        }
                        LaunchedEffect(gamesAccess, isOnScreen) {
                            if (!gamesAccess || !isOnScreen) return@LaunchedEffect
                            gamesLoading = true
                            games = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                my.hana.meena.data.system.GamesRepository.loadGames(gCtx)
                            }
                            gamesLoading = false
                        }
                        LaunchedEffect(isOnScreen) {
                            while (isOnScreen) {
                                network = my.hana.meena.data.system.GamesRepository.networkSnapshot(gCtx)
                                delay(30_000L)
                            }
                        }
                        LaunchedEffect(pingTrigger) {
                            if (pingTrigger == 0) return@LaunchedEffect
                            pingLoading = true
                            pingFailed = false
                            val result = my.hana.meena.data.system.GamesRepository.measurePing()
                            pingMs = result
                            pingFailed = result == null
                            pingLoading = false
                        }

                        when {
                            !gamesAccess -> Text(
                                text = stringResource(R.string.games_needs_access),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { my.hana.meena.data.system.ScreenTimeRepository.openAccessSettings(gCtx) }
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                            )
                            gamesLoading -> my.hana.meena.ui.components.MetroDottedProgress()
                            games.isEmpty() -> Text(
                                text = stringResource(R.string.games_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                            )
                            else -> {
                                val perRow = if (settings.smallFavouriteTiles) 4 else 3
                                val todayLabel = stringResource(R.string.settings_page_today)
                                val sortedGames = when (sortBy) {
                                    "size" -> games.sortedByDescending { it.sizeBytes }
                                    "name" -> games.sortedBy { it.label.lowercase() }
                                    else   -> games
                                }
                                val visibleGames = sortedGames.take(gamesMax)
                                // auto-size: 1 col for 1 game, 2 for 2, perRow for 3+
                                val effectiveCols = visibleGames.size.coerceIn(1, perRow)
                                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                    visibleGames.chunked(effectiveCols).forEachIndexed { rowIdx, rowGames ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                                        ) {
                                            rowGames.forEachIndexed { colIdx, game ->
                                                val appInfo = remember(game.packageName) { InstalledAppsRepository.getCachedApp(game.packageName) }
                                                val tileColor = if (settings.colorfulTiles && (appInfo?.dominantColor ?: 0) != 0)
                                                    androidx.compose.ui.graphics.Color(appInfo!!.dominantColor) else MeenaAccentFill
                                                val h = (game.minutesToday / 60).toInt(); val m = (game.minutesToday % 60).toInt()
                                                val timeStr = when {
                                                    game.minutesToday <= 0 -> ""
                                                    h > 0 -> stringResource(R.string.screen_time_app_hm, h, m)
                                                    else  -> stringResource(R.string.screen_time_app_m, m)
                                                }
                                                val sizeStr = if (game.sizeBytes > 0)
                                                    android.text.format.Formatter.formatShortFileSize(gCtx, game.sizeBytes) else ""
                                                val cacheStr = if (game.cacheBytes > 0)
                                                    stringResource(R.string.games_cache, android.text.format.Formatter.formatShortFileSize(gCtx, game.cacheBytes))
                                                else ""
                                                val faces = remember(timeStr, sizeStr, cacheStr) {
                                                    buildList {
                                                        if (timeStr.isNotEmpty()) add(LiveFace(timeStr, todayLabel))
                                                        if (sizeStr.isNotEmpty()) add(LiveFace(sizeStr, cacheStr))
                                                    }
                                                }
                                                val pressSource = remember { MutableInteractionSource() }
                                                Box(modifier = Modifier.weight(1f)) {
                                                    LiveTileFlip(
                                                        faces = faces,
                                                        animate = settings.liveTiles && !settings.reducedMotion,
                                                        index = rowIdx * effectiveCols + colIdx,
                                                        color = tileColor,
                                                        interactionSource = pressSource,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(1f)
                                                            .combinedClickable(
                                                                interactionSource = pressSource,
                                                                indication = null,
                                                                onClick = {
                                                                    val launchIntent = gCtx.packageManager
                                                                        .getLaunchIntentForPackage(game.packageName)
                                                                    if (launchIntent != null) {
                                                                        launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                        runCatching { gCtx.startActivity(launchIntent) }
                                                                    }
                                                                }
                                                            )
                                                    ) { GameTileFront(game, appInfo) }
                                                }
                                            }
                                            repeat(effectiveCols - rowGames.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                    if (games.size > gamesMax) {
                                        Text(
                                            text = stringResource(R.string.inbox_more, games.size - gamesMax),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextMuted,
                                            modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                        )
                                    }
                                }
                            }
                        }

                        if (showNetwork) {
                            network?.let { snap ->
                            Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = snap.typeName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (snap.estimatedDownKbps > 0) {
                                        Text(
                                            text = if (snap.estimatedDownKbps >= 1000)
                                                stringResource(R.string.games_network_mbps, snap.estimatedDownKbps / 1000)
                                            else stringResource(R.string.games_network_kbps, snap.estimatedDownKbps),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextMuted
                                        )
                                    }
                                }
                                when {
                                    pingLoading -> Text(
                                        text = stringResource(R.string.games_network_testing),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                    pingMs != null -> Text(
                                        text = stringResource(R.string.games_ping_result, pingMs!!),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                    pingFailed -> Text(
                                        text = stringResource(R.string.games_ping_failed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .metroClickable {
                                                pingFailed = false
                                                pingMs = null
                                                pingTrigger++
                                            }
                                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                    )
                                    else -> Text(
                                        text = stringResource(R.string.games_network_test),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .metroClickable { pingTrigger++ }
                                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                    )
                                }
                            }
                            }
                        } // end if (showNetwork)
                    } // end CollapsibleWidget content
                } // close games case

                "widget-people" -> {
                    val contactPhotos by my.hana.meena.data.system.ContactPhotosRepository.photos.collectAsState()
                    val hasContactPermission = my.hana.meena.data.system.ContactPhotosRepository.hasPermission(context)
                    LaunchedEffect(hasContactPermission) {
                        if (hasContactPermission) my.hana.meena.data.system.ContactPhotosRepository.load(context)
                    }
                    // Shuffle one photo every 5 seconds while on screen (WP People tile)
                    LaunchedEffect(isOnScreen, contactPhotos) {
                        if (isOnScreen && contactPhotos.size > 1) {
                            while (true) {
                                kotlinx.coroutines.delay(5_000L)
                                my.hana.meena.data.system.ContactPhotosRepository.shuffle()
                            }
                        }
                    }
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_people),
                        isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                        onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                        onMoveUp = moveUp,
                        onMoveDown = moveDown
                    ) {
                        if (!hasContactPermission) {
                            Text(
                                text = stringResource(R.string.people_allow_prompt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { onRequestContactsPermission() }
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                            )
                        } else if (contactPhotos.isEmpty()) {
                            Text(
                                text = stringResource(R.string.people_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeenaTextMuted,
                                modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                            )
                        } else {
                            // WP People tile mosaic: grid of contact photos
                            val cols = 3
                            val rows = contactPhotos.chunked(cols)
                            Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                                rows.take(3).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                                    ) {
                                        row.forEach { contact ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .metroClickable {
                                                        my.hana.meena.data.system.ContactPhotosRepository.openContact(context, contact)
                                                    }
                                            ) {
                                                Image(
                                                    bitmap = contact.photo,
                                                    contentDescription = contact.name.lowercase(),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Text(
                                                    text = contact.name.split(" ").first().lowercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = my.hana.meena.theme.MeenaOnAccent,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(my.hana.meena.theme.MeenaSpacing.s)
                                                )
                                            }
                                        }
                                        // Fill remaining cells if row is short
                                        repeat(cols - row.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

        // Quick Actions Row (phone, messages, email, camera, calc)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
                verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
            ) {
                Text(
                    text = stringResource(R.string.quick_actions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MeenaTextWhite
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    val allActions = mapOf(
                        "phone" to Triple(stringResource(R.string.quick_action_phone), my.hana.meena.ui.components.QuickActionKind.PHONE, onOpenDialer),
                        "messages" to Triple(stringResource(R.string.quick_action_messages), my.hana.meena.ui.components.QuickActionKind.MESSAGES, onOpenMessages),
                        "email" to Triple(stringResource(R.string.quick_action_email), my.hana.meena.ui.components.QuickActionKind.EMAIL, onOpenEmail),
                        "camera" to Triple(stringResource(R.string.quick_action_camera), my.hana.meena.ui.components.QuickActionKind.CAMERA, onOpenCamera),
                        "calculator" to Triple(stringResource(R.string.quick_action_calculator), my.hana.meena.ui.components.QuickActionKind.CALCULATOR, onOpenCalculator),
                        "scanner" to Triple(stringResource(R.string.quick_action_scanner), my.hana.meena.ui.components.QuickActionKind.SCANNER, onOpenScanner),
                        "flashlight" to Triple(stringResource(R.string.quick_action_flashlight), my.hana.meena.ui.components.QuickActionKind.FLASHLIGHT, onToggleFlashlight),
                        "settings" to Triple(stringResource(R.string.quick_action_settings), my.hana.meena.ui.components.QuickActionKind.SETTINGS, onOpenSettings)
                    )
                    val quickActions = settings.quickActionIds.take(5).mapNotNull { allActions[it] }
                    quickActions.forEachIndexed { qaIndex, (label, kind, action) ->
                        val qaSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .background(my.hana.meena.theme.MeenaAccentFill, RoundedCornerShape(0.dp))
                                .metroClickable(onClickLabel = label, interactionSource = qaSource, onClick = action)
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center
                        ) {
                            my.hana.meena.ui.components.QuickActionIcon(
                                kind = kind,
                                color = my.hana.meena.theme.MeenaOnAccent,
                                interactionSource = qaSource,
                                index = qaIndex,
                                reducedMotion = settings.reducedMotion
                            )
                        }
                    }
                }
            }
        }

        if (focusToday) {
            item(key = "leave-focus") {
                Text(
                    text = stringResource(R.string.focus_exit),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().metroClickable(onClick = onLeaveFocus)
                        .heightIn(min = 48.dp).padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
        }
        item { Spacer(modifier = Modifier.height(64.dp)) }
    }

    // Calendar detail sub-page overlay
    if (isCalendarDetailOpen) {
        val calEvents = (calendarState as? CalendarState.Ready)?.events ?: emptyList()
        CalendarDetailPage(
            events = calEvents.sortedBy { it.startTime },
            eventStartTimes = calEvents.map { it.startTime },
            nowMillis = System.currentTimeMillis(),
            onOpenEvent = { id -> DeviceCalendarRepository.openEventDetail(context, id) },
            onOpenDay = { millis -> DeviceCalendarRepository.openDay(context, millis) },
            onNewEvent = { DeviceCalendarRepository.openNewEvent(context) },
            onBack = { isCalendarDetailOpen = false }
        )
    }

    // Business card sub-page overlay
    if (isBusinessCardOpen) {
        my.hana.meena.ui.components.BusinessCardPage(
            name = settings.cardName,
            title = settings.cardTitle,
            company = settings.cardCompany,
            email = settings.cardEmail,
            phone = settings.cardPhone,
            website = settings.cardWebsite,
            customHtml = settings.cardHtml,
            onBack = { isBusinessCardOpen = false }
        )
    }
}

@Composable
private fun TodayClock(minute: Long, active: Boolean, is24Hour: Boolean, seconds: Boolean, modifier: Modifier) {
    val format = remember(is24Hour, seconds, active) {
        val pattern = when {
            is24Hour && seconds -> "HH:mm:ss"
            is24Hour -> "HH:mm"
            seconds -> "h:mm:ss a"
            else -> "h:mm a"
        }
        SimpleDateFormat(pattern, Locale.getDefault())
    }
    val time = if (seconds) {
        var tick by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(active) {
            while (active) {
                tick = System.currentTimeMillis()
                delay(ClockInfo.nextTickDelay(tick, seconds = true))
            }
        }
        tick
    } else minute * 60_000L
    val clockStyle = MaterialTheme.typography.displayMedium
    BasicText(
        text = format.format(Date(time)).lowercase(),
        style = clockStyle.copy(
            color = MeenaTextWhite,
            lineHeight = 1.08.em,
            letterSpacing = (-0.03).em
        ),
        autoSize = TextAutoSize.StepBased(
            minFontSize = 16.sp,
            maxFontSize = clockStyle.fontSize * 1.125f,
            stepSize = 1.sp
        ),
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
private fun TodaySetupAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Calendar detail sub-page: month grid on top, then all events grouped by day.
 * Opens as an overlay from the calendar widget's "see all" link.
 */
@Composable
private fun CalendarDetailPage(
    events: List<my.hana.meena.data.system.DeviceCalendarEvent>,
    eventStartTimes: List<Long>,
    nowMillis: Long,
    onOpenEvent: (Long) -> Unit,
    onOpenDay: (Long) -> Unit,
    onNewEvent: () -> Unit,
    onBack: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    // Group events by their display date
    val grouped = remember(events) {
        events.groupBy { it.formattedDate }.toList()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(my.hana.meena.theme.MeenaBlack)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            item {
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.l))
                Text(
                    text = stringResource(R.string.widget_name_calendar),
                    style = MaterialTheme.typography.displayLarge,
                    color = accent
                )
            }

            // Month grid
            item {
                my.hana.meena.ui.components.MonthCalendarGrid(
                    nowMillis = nowMillis,
                    eventStartTimes = eventStartTimes
                )
            }

            // Events grouped by day
            if (grouped.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.agenda_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeenaTextMuted,
                        modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
            } else {
                grouped.forEach { (day, dayEvents) ->
                    item {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.headlineSmall,
                            color = accent,
                            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                        )
                    }
                    dayEvents.forEach { event ->
                        item(key = event.id) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable { onOpenEvent(event.id) }
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title.lowercase(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MeenaTextWhite
                                    )
                                    Text(
                                        text = buildString {
                                            append(event.formattedTime)
                                            if (event.location.isNotBlank()) {
                                                append(" ")
                                                append(event.location.lowercase())
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MeenaTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
                ) {
                    Text(
                        text = stringResource(R.string.action_new_event),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onNewEvent)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.action_back),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onBack)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    androidx.activity.compose.BackHandler(onBack = onBack)
}

/** Front face shared by all game tiles: icon fills the tile, name at bottom-left (Windows Phone style). */
@Composable
private fun BoxScope.GameTileFront(game: InstalledGame, appInfo: DeviceAppInfo?) {
    if (appInfo?.iconBitmap != null) {
        Image(
            bitmap = appInfo.iconBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Text(
            text = game.label.firstOrNull()?.lowercase() ?: "#",
            style = MaterialTheme.typography.titleMedium,
            color = MeenaOnAccent,
            modifier = Modifier.align(Alignment.Center)
        )
    }
    Text(
        text = game.label.lowercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MeenaOnAccent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 6.dp, end = 6.dp, bottom = my.hana.meena.theme.MeenaSpacing.s)
    )
}

