package my.hana.meena.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.material3.Icon

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.hana.meena.R
import my.hana.meena.ui.components.MetroTurnstileContainer
import my.hana.meena.ui.components.continuum
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.data.finance.FinanceRepository
import my.hana.meena.data.health.HealthConnectAvailability
import my.hana.meena.data.health.HealthRepository
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.model.WidgetConfig
import my.hana.meena.data.news.NewsRssRepository
import my.hana.meena.data.system.NotificationRepository
import my.hana.meena.ui.components.MetroDialog
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroListPickerRow
import my.hana.meena.ui.components.MetroPickerItem
import my.hana.meena.ui.components.MetroToggle
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.theme.Meena10AccentSwatches
import my.hana.meena.theme.isAccessibleContrast
import my.hana.meena.theme.MeenaLossRed
import my.hana.meena.theme.MeenaTextSecondary
import my.hana.meena.theme.MeenaAmber
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaBlue
import my.hana.meena.theme.MeenaBorder
import my.hana.meena.theme.MeenaCobalt
import my.hana.meena.theme.MeenaCrimson
import my.hana.meena.theme.MeenaCyan
import my.hana.meena.theme.MeenaProfitGreen
import my.hana.meena.theme.MeenaSolarAmber
import my.hana.meena.theme.MeenaDarkSlate
import my.hana.meena.theme.MeenaEmerald
import my.hana.meena.theme.MeenaLime
import my.hana.meena.theme.MeenaMagenta
import my.hana.meena.theme.MeenaOrange
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import androidx.core.net.toUri

/**
 * Meena UI settings, laid out like a Zune HD pivot: pages, connections, personalize, system.
 * Rules:
 * - Pivots hold link lists only (no switches, sliders or scrollers); toggles live on sub-pages.
 * - Groups are small accent labels, rows are large light titles with a grey status line.
 * - Everything lowercase, square corners, no cards or boxes, 24dp margins.
 */
@Composable
fun SettingsScreen(
    currentSettings: MeenaUserSettings,
    initialTab: String = SETTINGS_TAB_PAGES,
    initialSubPage: String? = null,
    onSaveSettings: (MeenaUserSettings) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onResetDefaults: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var settingsState by remember { mutableStateOf(currentSettings) }
    var activeSubPage by remember(initialSubPage) { mutableStateOf(initialSubPage) }
    // A page opened from another page (clock -> date and time) goes back to that page.
    var parentSubPage by remember(initialSubPage) { mutableStateOf<String?>(null) }
    var subPageForward by remember { mutableStateOf(true) }
    fun openSubPage(id: String) {
        parentSubPage = activeSubPage
        subPageForward = true
        activeSubPage = id
    }
    fun closeSubPage() {
        subPageForward = false
        activeSubPage = parentSubPage
        parentSubPage = null
    }

    val tabs = SETTINGS_TABS
    val tabLabels = listOf(
        stringResource(R.string.settings_tab_personalize),
        stringResource(R.string.settings_tab_pages),
        stringResource(R.string.settings_tab_connections),
        stringResource(R.string.settings_tab_about)
    )
    val pagerState = rememberPagerState(initialPage = tabs.indexOf(normalizeSettingsTab(initialTab)).coerceAtLeast(0)) { tabs.size }
    val scope = rememberCoroutineScope()

    // Back: leave a sub-page first, otherwise close settings
    BackHandler {
        if (activeSubPage != null) closeSubPage() else onClose()
    }

    // Windows Phone turnstile entrance (respects reduced motion)
    var turnstileRotation by remember { mutableFloatStateOf(if (currentSettings.reducedMotion) 0f else 20f) }
    var turnstileAlpha by remember { mutableFloatStateOf(if (currentSettings.reducedMotion) 1f else 0f) }

    LaunchedEffect(currentSettings.reducedMotion) {
        if (!currentSettings.reducedMotion) {
            animate(
                initialValue = 20f,
                targetValue = 0f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            ) { value, _ -> turnstileRotation = value }
        }
    }

    LaunchedEffect(currentSettings.reducedMotion) {
        if (!currentSettings.reducedMotion) {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = LinearEasing)
            ) { value, _ -> turnstileAlpha = value }
        }
    }

    fun update(transform: (MeenaUserSettings) -> MeenaUserSettings) {
        val updated = transform(settingsState)
        settingsState = updated
        onSaveSettings(updated)
    }

    var confirmStoryOrder by remember { mutableStateOf(false) }
    if (confirmStoryOrder) {
        MetroDialog(
            title = stringResource(R.string.settings_story_title),
            message = stringResource(R.string.settings_story_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                update { it.withStoryOrder() }
                confirmStoryOrder = false
            },
            onDismiss = { confirmStoryOrder = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MeenaBlack)
            .statusBarsPadding()
            .graphicsLayer {
                rotationY = turnstileRotation
                alpha = turnstileAlpha
                cameraDistance = 16f * density
            }
    ) {
        // Small caption bar, Zune HD style: back target on the left, nothing else competing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = my.hana.meena.theme.MeenaSpacing.m, vertical = my.hana.meena.theme.MeenaSpacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .metroClickable { if (activeSubPage != null) closeSubPage() else onClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    ImageVector.vectorResource(id = R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.settings_back),
                    tint = MeenaTextWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = stringResource(R.string.settings_caption),
                style = MaterialTheme.typography.labelSmall,
                color = MeenaTextMuted
            )
        }

        androidx.compose.animation.SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(
            my.hana.meena.ui.components.LocalContinuumScope provides if (settingsState.reducedMotion) null else this
        ) {
        MetroTurnstileContainer(
            targetState = activeSubPage,
            modifier = Modifier.fillMaxSize(),
            isForward = subPageForward,
            reducedMotion = settingsState.reducedMotion
        ) { currentSubPage ->
            if (currentSubPage != null) {
                SubPageContainer(
                    subPageId = currentSubPage,
                    settingsState = settingsState,
                    onUpdate = { transform -> update(transform) },
                    onBack = { closeSubPage() },
                    onOpenSubPage = { openSubPage(it) },
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onResetDefaults = onResetDefaults
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Pivot headers: the current one first in white, the rest trail off the edge in grey
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .padding(start = my.hana.meena.theme.MeenaSpacing.l)
                    ) {
                        Row(
                            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
                        ) {
                            val current = pagerState.currentPage
                            for (offset in tabs.indices) {
                                val index = (current + offset) % tabs.size
                                Text(
                                    text = tabLabels[index],
                                    style = MaterialTheme.typography.displayLarge,
                                    color = if (offset == 0) MeenaTextWhite else MeenaTextMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.metroClickable {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    }
                                )
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            when (tabs[page]) {
                                SETTINGS_TAB_PERSONALIZE -> personalizeTab(settingsState, onUpdate = { transform -> update(transform) }) { openSubPage(it) }
                                SETTINGS_TAB_PAGES -> pagesTab(settingsState, onUpdate = { transform -> update(transform) }, onSortStory = { confirmStoryOrder = true }) { openSubPage(it) }
                                SETTINGS_TAB_CONNECTIONS -> connectionsTab(settingsState, context) { openSubPage(it) }
                                SETTINGS_TAB_ABOUT -> aboutTab(settingsState, context) { openSubPage(it) }
                            }
                            item { Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.l)) }
                        }
                    }
                }
            }
        }
        }
        }
    }
}

const val SETTINGS_TAB_PAGES = "pages"
const val SETTINGS_TAB_CONNECTIONS = "connections"
const val SETTINGS_TAB_PERSONALIZE = "personalize"
const val SETTINGS_TAB_SYSTEM = "system"
const val SETTINGS_TAB_ABOUT = "about"
private val SETTINGS_TABS = listOf(SETTINGS_TAB_PERSONALIZE, SETTINGS_TAB_PAGES, SETTINGS_TAB_CONNECTIONS, SETTINGS_TAB_ABOUT)

/** Old callers still pass "widgets", "accounts" or "look & feel"; map them to the new pivots. */
fun normalizeSettingsTab(tab: String): String = when (tab) {
    "widgets" -> SETTINGS_TAB_PAGES
    "accounts" -> SETTINGS_TAB_CONNECTIONS
    "look & feel" -> SETTINGS_TAB_PERSONALIZE
    "system" -> SETTINGS_TAB_ABOUT
    in SETTINGS_TABS -> tab
    else -> SETTINGS_TAB_PERSONALIZE
}

/** Name shown for a base theme id. */
internal fun themeLabelRes(baseTheme: String): Int = when (baseTheme) {
    "midnight" -> R.string.theme_midnight
    "charcoal" -> R.string.theme_charcoal
    "light" -> R.string.theme_light
    "paper" -> R.string.theme_paper
    else -> R.string.theme_dark
}

/** Widget id to the name used on its row and sub-page. */
internal val SETTINGS_WIDGET_TITLES = linkedMapOf<String, Int>(
    "widget-clock-weather" to R.string.widget_name_clock,
    "widget-briefing" to R.string.widget_name_briefing,
    "widget-weather-forecast" to R.string.widget_name_forecast,
    "widget-calendar" to R.string.widget_name_calendar,
    "widget-solat" to R.string.widget_name_solat,
    "widget-favourites" to R.string.widget_name_favourites,
    "widget-frequent-apps" to R.string.widget_name_frequent,
    "widget-notes" to R.string.widget_name_notes,
    "widget-health-telemetry" to R.string.widget_name_health,
    "widget-bluetooth-devices" to R.string.widget_name_devices,
    "widget-device-telemetry" to R.string.widget_name_phone,
    "widget-screen-time" to R.string.widget_name_screen_time,
    "widget-map-radar" to R.string.widget_name_nearby,
    "widget-scanner" to R.string.widget_name_scanner,
    "widget-app-widgets" to R.string.widget_name_app_widgets,
    "widget-games" to R.string.widget_name_games,
    "widget-people" to R.string.widget_name_people,
    "widget-conversations" to R.string.widget_name_chats,
    "widget-email" to R.string.widget_name_email,
    "widget-notifications" to R.string.widget_name_alerts,
    "widget-music-player" to R.string.widget_name_music,
    "widget-news-feed" to R.string.widget_name_news,
    "widget-markets" to R.string.widget_name_markets,
    "widget-finance-charts" to R.string.widget_name_portfolio,
    "widget-exchange-rates" to R.string.widget_name_rates,
    "widget-spending-summary" to R.string.widget_name_spending
)

/**
 * Groups widgets by the page they are on (so a moved widget shows under its new page), in page
 * order, each group sorted by position. Widgets without a known title are skipped.
 */
internal fun groupWidgetsByPage(configs: Map<String, WidgetConfig>): List<Pair<String, List<String>>> {
    val pageOrder = listOf("today", "inbox", "news", "money")
    return configs.entries
        .filter { it.key in SETTINGS_WIDGET_TITLES }
        .groupBy { it.value.hubId }
        .toList()
        .sortedBy { (hub, _) -> pageOrder.indexOf(hub).let { if (it < 0) pageOrder.size else it } }
        .map { (hub, entries) -> hub to entries.sortedBy { it.value.position }.map { it.key } }
}

private fun LazyListScope.settingsGroupLabel(labelRes: Int) {
    item {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(
                top = my.hana.meena.theme.MeenaSpacing.l,
                bottom = my.hana.meena.theme.MeenaSpacing.m
            )
        )
    }
}

private fun LazyListScope.pagesTab(settingsState: MeenaUserSettings, onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit, onSortStory: () -> Unit, open: (String) -> Unit) {
    item {
        Text(
            text = stringResource(R.string.settings_pages_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_story_title),
            status = stringResource(R.string.settings_story_status),
            onClick = onSortStory
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.widget_lines_title),
            status = stringResource(R.string.widget_lines_status, settingsState.widgetLines),
            onClick = { open("look:widgetlines") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_reorder_title),
            status = stringResource(R.string.settings_reorder_status),
            onClick = { open("look:reorder") }
        )
    }
    item {
        val hiddenCount = listOf("inbox", "news", "money").count { it !in settingsState.enabledHubs }
        SettingsPivotRow(
            title = stringResource(R.string.settings_visible_pages_title),
            status = if (hiddenCount == 0) stringResource(R.string.settings_visible_pages_all_on)
                     else stringResource(R.string.settings_visible_pages_hidden, hiddenCount),
            onClick = { open("look:pages") }
        )
    }
    groupWidgetsByPage(settingsState.widgetConfigs).forEach { (hub, ids) ->
        item(key = "page-$hub") {
            val label = when (hub) {
                "today" -> stringResource(R.string.settings_page_today)
                "inbox" -> stringResource(R.string.settings_page_inbox)
                "news" -> stringResource(R.string.settings_page_news)
                "money" -> stringResource(R.string.settings_page_money)
                else -> hub
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(
                    top = my.hana.meena.theme.MeenaSpacing.l,
                    bottom = my.hana.meena.theme.MeenaSpacing.s
                )
            )
        }
        ids.forEach { id ->
            item(key = id) {
                val isOn = settingsState.widgetConfigs[id]?.isEnabled != false
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { open("widget:$id") }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(SETTINGS_WIDGET_TITLES.getValue(id)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isOn) MeenaTextWhite else MeenaTextMuted
                        )
                    }
                    MetroToggle(
                        checked = isOn,
                        onCheckedChange = { nowOn ->
                            onUpdate { settings ->
                                val map = settings.widgetConfigs.toMutableMap()
                                val cfg = map[id] ?: MeenaUserSettings.defaultWidgetMap()[id] ?: return@onUpdate settings
                                map[id] = cfg.copy(isEnabled = nowOn)
                                settings.copy(widgetConfigs = map)
                            }
                        },
                        modifier = Modifier.padding(start = my.hana.meena.theme.MeenaSpacing.m),
                        showLabel = false
                    )
                }
            }
        }
    }
}

private fun LazyListScope.connectionsTab(settingsState: MeenaUserSettings, context: android.content.Context, open: (String) -> Unit) {
    // Permissions overview — all in one place
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_permissions_title),
            status = stringResource(R.string.settings_permissions_hint),
            onClick = { open("account:permissions") }
        )
    }
    settingsGroupLabel(R.string.settings_group_where)
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_solat_title),
            status = settingsState.solatZone.ifBlank { stringResource(R.string.settings_solat_auto) }.lowercase(),
            onClick = { open("account:solat") }
        )
    }
    settingsGroupLabel(R.string.settings_group_your_day)
    item {
        val hasCalendar = my.hana.meena.data.system.DeviceCalendarRepository.hasCalendarPermission(context)
        SettingsPivotRow(
            title = stringResource(R.string.settings_calendar_title),
            status = if (hasCalendar) androidx.compose.ui.res.pluralStringResource(R.plurals.settings_calendar_on, settingsState.calendarDaysAhead, settingsState.calendarDaysAhead) else stringResource(R.string.settings_needs_okay),
            onClick = { open("account:calendar") }
        )
    }
    item {
        val hasAccess = NotificationRepository.isNotificationAccessGranted(context)
        SettingsPivotRow(
            title = stringResource(R.string.settings_notifications_title),
            status = if (hasAccess) stringResource(R.string.settings_notifications_on) else stringResource(R.string.settings_needs_okay),
            onClick = { open("account:notifications") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_health_title),
            status = stringResource(R.string.settings_health_status),
            onClick = { open("account:health") }
        )
    }
    settingsGroupLabel(R.string.settings_group_reading_money)
    item {
        val count = settingsState.newsFeeds.size
        SettingsPivotRow(
            title = stringResource(R.string.settings_news_title),
            status = if (count > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.settings_news_status, count, count) else stringResource(R.string.settings_news_default),
            onClick = { open("account:news") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_money_title),
            status = stringResource(R.string.settings_money_status),
            onClick = { open("account:finance") }
        )
    }
}

private fun LazyListScope.personalizeTab(settingsState: MeenaUserSettings, onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit, open: (String) -> Unit) {
    // Quick toggles: the most-changed settings, immediately tappable
    settingsGroupLabel(R.string.settings_group_quick)
    item {
        SettingToggleRow(
            title = stringResource(R.string.settings_colorful_tiles),
            subtitle = stringResource(R.string.settings_colorful_tiles_hint),
            checked = settingsState.colorfulTiles,
            onCheckedChange = { onUpdate { it.copy(colorfulTiles = !it.colorfulTiles) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.settings_transparent_tiles),
            subtitle = stringResource(R.string.settings_transparent_tiles_hint),
            checked = settingsState.transparentTiles,
            onCheckedChange = { onUpdate { it.copy(transparentTiles = !it.transparentTiles) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.settings_small_tiles),
            subtitle = stringResource(R.string.settings_small_tiles_hint),
            checked = settingsState.smallFavouriteTiles,
            onCheckedChange = { onUpdate { it.copy(smallFavouriteTiles = !it.smallFavouriteTiles) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.widget_lines_toggle),
            subtitle = stringResource(R.string.widget_lines_toggle_hint),
            checked = settingsState.shortWidgets,
            onCheckedChange = { onUpdate { it.copy(shortWidgets = !it.shortWidgets) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.live_tiles_title),
            subtitle = stringResource(if (settingsState.liveTiles) R.string.live_tiles_status_on else R.string.live_tiles_status_off),
            checked = settingsState.liveTiles,
            onCheckedChange = { onUpdate { it.copy(liveTiles = !it.liveTiles) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.shake_hide_title),
            subtitle = stringResource(R.string.shake_hide_status),
            checked = settingsState.shakeToHide,
            onCheckedChange = { onUpdate { it.copy(shakeToHide = !it.shakeToHide) } }
        )
    }
    item {
        SettingToggleRow(
            title = stringResource(R.string.settings_business_card),
            subtitle = stringResource(R.string.settings_business_card_hint),
            checked = settingsState.showBusinessCard,
            onCheckedChange = { onUpdate { it.copy(showBusinessCard = !it.showBusinessCard) } }
        )
    }
    if (settingsState.showBusinessCard) {
        item {
            SettingsPivotRow(
                title = stringResource(R.string.settings_card_title),
                status = settingsState.cardName.ifBlank { stringResource(R.string.card_empty) },
                onClick = { open("look:card") }
            )
        }
    }
    // Look
    settingsGroupLabel(R.string.settings_group_look)
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_theme_title),
            status = stringResource(
                R.string.settings_status_pair,
                stringResource(themeLabelRes(settingsState.baseTheme)),
                if (settingsState.baseTheme == "paper") stringResource(R.string.theme_paper_mono)
                else Meena10AccentSwatches.find { it.hex.equals(settingsState.accentHex, ignoreCase = true) }?.name
                    ?: settingsState.accentHex.lowercase()
            ),
            onClick = { open("look:theme") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_wallpaper_title),
            status = if (settingsState.wallpaperUri != null)
                stringResource(R.string.settings_wallpaper_status_set, settingsState.wallpaperDimPercent)
            else stringResource(R.string.settings_wallpaper_status_none),
            onClick = { open("look:wallpaper") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_text_title),
            status = stringResource(R.string.settings_text_status, settingsState.fontScalePercent),
            onClick = { open("look:typography") }
        )
    }
    item {
        val context = LocalContext.current
        val packLabel by androidx.compose.runtime.produceState<String?>(null, settingsState.iconPack) {
            value = my.hana.meena.data.system.IconPackRepository.labelFor(context, settingsState.iconPack)
        }
        SettingsPivotRow(
            title = stringResource(R.string.settings_icon_pack_title),
            status = packLabel ?: stringResource(R.string.settings_icon_pack_system),
            onClick = { open("look:iconpack") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.home_title_title),
            status = my.hana.meena.data.model.HomeTitle.display(settingsState.homeTitle)
                .ifEmpty { stringResource(R.string.home_title_hidden) },
            onClick = { open("look:hometitle") }
        )
    }
    settingsGroupLabel(R.string.settings_group_feel)
    item {
        val timeMode = stringResource(if (settingsState.is24HourFormat) R.string.datetime_status_24h else R.string.datetime_status_12h)
        val hijriMode = stringResource(if (settingsState.showHijriDate) R.string.datetime_status_hijri_on else R.string.datetime_status_hijri_off)
        SettingsPivotRow(
            title = stringResource(R.string.settings_datetime_title),
            status = stringResource(R.string.settings_status_pair, timeMode, hijriMode),
            onClick = { open("look:datetime") }
        )
    }
    item {
        val parts = buildList {
            add(stringResource(if (settingsState.isLeftHanded) R.string.settings_hand_left else R.string.settings_hand_right))
            add(stringResource(if (settingsState.isHapticEnabled) R.string.settings_haptics_on else R.string.settings_haptics_off))
            if (settingsState.isReducedMotion) add(stringResource(R.string.settings_motion_reduced))
        }
        SettingsPivotRow(
            title = stringResource(R.string.settings_hand_title),
            status = parts.joinToString(" \u00b7 "),
            onClick = { open("look:ergonomics") }
        )
    }
    // Data section
    settingsGroupLabel(R.string.settings_group_your_data)
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_privacy_title),
            status = stringResource(R.string.privacy_status),
            onClick = { open("look:privacy") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_quick_actions),
            status = stringResource(R.string.settings_quick_actions_status, settingsState.quickActionIds.size),
            onClick = { open("look:quickactions") }
        )
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_backup_title),
            status = stringResource(R.string.settings_backup_status),
            onClick = { open("look:backup") }
        )
    }
}

private fun LazyListScope.aboutTab(settingsState: MeenaUserSettings, context: android.content.Context, open: (String) -> Unit) {
    // Hero: app identity
    item {
        Column(
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m),
            verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
        ) {
            Text(
                text = "meena",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary
            )
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"
            }
            Text(
                text = "version $version",
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextSecondary
            )
        }
    }

    // What is meena
    item {
        Text(
            text = "your daily companion launcher. inspired by windows phone.",
            style = MaterialTheme.typography.headlineSmall,
            color = MeenaTextWhite,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.l)
        )
    }
    item {
        Text(
            text = stringResource(R.string.about_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MeenaTextSecondary
        )
    }

    // Design language
    settingsGroupLabel(R.string.settings_group_design)
    item {
        Text(
            text = stringResource(R.string.about_charter),
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextWhite
        )
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
            listOf(
                "live tiles that show real information",
                "a briefing that tells you what matters",
                "spending tracked from bank notifications",
                "5 themes, 10 accent colours",
                "no ads, no accounts, no tracking"
            ).forEach { feature ->
                Text(
                    text = feature,
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
    }

    // Privacy promise
    settingsGroupLabel(R.string.settings_group_privacy)
    item {
        Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
            Text(
                text = "everything stays on your phone. meena doesn't phone home.",
                style = MaterialTheme.typography.bodyLarge,
                color = MeenaTextWhite
            )
            Text(
                text = "notes, spending and holdings are encrypted with your phone's hardware key. weather uses your approximate location, never precise. backup is a json file you control.",
                style = MaterialTheme.typography.bodySmall,
                color = MeenaTextMuted
            )
        }
    }
    item {
        SettingsPivotRow(
            title = stringResource(R.string.settings_privacy_title),
            status = stringResource(R.string.privacy_status),
            onClick = { open("look:privacy") }
        )
    }

    // Open source
    settingsGroupLabel(R.string.about_open_source_title)
    item {
        Text(
            text = stringResource(R.string.about_open_source_body),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
    }
    item {
        Text(
            text = stringResource(R.string.about_map_libraries),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
    }

    // Made by
    settingsGroupLabel(R.string.settings_group_meena)
    item {
        Text(
            text = stringResource(R.string.about_made_by),
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextWhite
        )
    }
    item {
        val cardContext = LocalContext.current
        SettingLinkRow(
            title = stringResource(R.string.about_visit_card),
            status = "manaphassan.github.io/cv",
            onClick = {
                runCatching {
                    cardContext.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, "https://manaphassan.github.io/cv".toUri())
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        )
    }
    item {
        val ghContext = LocalContext.current
        SettingLinkRow(
            title = stringResource(R.string.about_github),
            status = "github.com/manaphassan/meena-launcher",
            onClick = {
                runCatching {
                    ghContext.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, "https://github.com/manaphassan/Meena-Launcher".toUri())
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        )
    }

    // System
    settingsGroupLabel(R.string.settings_group_system)
    item {
        val isHome = my.hana.meena.data.system.HomeRole.isDefault(context)
        SettingsPivotRow(
            title = stringResource(R.string.home_app_title),
            status = stringResource(if (isHome) R.string.home_app_status_on else R.string.home_app_status_off),
            onClick = { open("look:homeapp") }
        )
    }
    item {
        val isOn = settingsState.doubleTapToLock && my.hana.meena.data.system.DeviceLock.isActive(context)
        SettingsPivotRow(
            title = stringResource(R.string.lock_title),
            status = stringResource(if (isOn) R.string.lock_status_on else R.string.lock_status_off),
            isDimmed = !isOn,
            onClick = { open("look:lock") }
        )
    }
    item {
        val version = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"
        }
        Text(
            text = stringResource(R.string.about_version, version),
            style = MaterialTheme.typography.labelSmall,
            color = MeenaTextMuted,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.l)
        )
    }
}

/**
 * AIO-style ticker list: "add ticker" opens a full-screen search over Frankfurter's list, and each
 * added ticker is a row; tapping one asks before taking it off.
 */
@Composable
private fun TickerListEditor(
    tickers: List<String>,
    types: Set<String>,
    max: Int,
    addHint: String,
    onChange: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val catalogueState by my.hana.meena.data.finance.TickerCatalogueRepository.state.collectAsState()
    var showPicker by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<String?>(null) }
    val fullMessage = stringResource(R.string.ticker_full)
    val loadingMessage = stringResource(R.string.ticker_loading)
    val failedMessage = stringResource(R.string.ticker_failed)
    LaunchedEffect(Unit) { my.hana.meena.data.finance.TickerCatalogueRepository.load(context) }

    val catalogue = (catalogueState as? my.hana.meena.data.finance.TickerCatalogueRepository.State.Ready)
        ?.tickers.orEmpty().filter { it.type in types }
    val nameOf = { code: String ->
        catalogue.firstOrNull { it.code == code }?.let { my.hana.meena.data.finance.Markets.displayName(it) } ?: code.lowercase()
    }

    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        SettingLinkRow(
            title = stringResource(R.string.ticker_add),
            status = addHint,
            onClick = {
                when {
                    tickers.size >= max -> my.hana.meena.ui.components.MetroMessage.show(fullMessage)
                    catalogueState is my.hana.meena.data.finance.TickerCatalogueRepository.State.Ready -> showPicker = true
                    catalogueState is my.hana.meena.data.finance.TickerCatalogueRepository.State.Failed -> {
                        my.hana.meena.ui.components.MetroMessage.show(failedMessage)
                        my.hana.meena.data.finance.TickerCatalogueRepository.load(context)
                    }
                    else -> my.hana.meena.ui.components.MetroMessage.show(loadingMessage)
                }
            }
        )
        Text(
            text = stringResource(R.string.ticker_list_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
        )
        if (tickers.isEmpty()) {
            Text(stringResource(R.string.ticker_list_empty), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
        }
        tickers.forEach { code ->
            SettingsPivotRow(
                title = code.lowercase(),
                status = stringResource(R.string.ticker_tap_to_remove, nameOf(code)),
                onClick = { toRemove = code }
            )
        }
    }

    if (showPicker) {
        val typeLabel = mapOf(
            "crypto" to stringResource(R.string.ticker_type_crypto),
            "metal" to stringResource(R.string.ticker_type_metal),
            "currency" to stringResource(R.string.ticker_type_currency)
        )
        val items = remember(catalogue, tickers) {
            catalogue.filter { it.code !in tickers }.map { ticker ->
                MetroPickerItem(
                    key = ticker.code,
                    title = ticker.code,
                    subtitle = listOfNotNull(my.hana.meena.data.finance.Markets.displayName(ticker), typeLabel[ticker.type]).joinToString(" · ")
                )
            }
        }
        MetroListPicker(
            title = stringResource(R.string.ticker_add),
            items = items,
            selectedKey = "",
            onSelect = { code ->
                my.hana.meena.data.finance.Markets.addTicker(tickers, code, max)?.let(onChange)
            },
            onDismiss = { showPicker = false },
            enableSearch = true
        )
    }

    toRemove?.let { code ->
        MetroDialog(
            title = stringResource(R.string.ticker_remove_title),
            message = stringResource(R.string.ticker_remove_question, code.lowercase()),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                onChange(tickers - code)
                toRemove = null
            },
            onDismiss = { toRemove = null }
        )
    }
}

/**
 * All permissions in one page — each row shows the status and taps to grant.
 * Meena UI: no cards, no borders, clean type hierarchy, lowercase.
 */
@Composable
private fun PermissionsPage(context: android.content.Context) {
    val accent = MaterialTheme.colorScheme.primary

    // Runtime permission launcher
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { /* status is refreshed via recomposition */ }

    // Check all permissions on each recomposition
    val hasLocation = my.hana.meena.data.system.DeviceLocationHelper.hasLocationPermission(context)
    val hasCalendar = my.hana.meena.data.system.DeviceCalendarRepository.hasCalendarPermission(context)
    val hasNotifications = NotificationRepository.isNotificationAccessGranted(context)
    val hasContacts = androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.READ_CONTACTS
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val hasCamera = androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.CAMERA
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val hasBluetooth = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.BLUETOOTH_CONNECT
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } else true
    val hasScreenTime = my.hana.meena.data.system.ScreenTimeRepository.hasAccess(context)
    val hasHealth = (my.hana.meena.data.health.HealthRepository.state.value as? my.hana.meena.ui.widgets.WidgetState.Ready)?.data?.hasPermissions ?: false

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
    ) {
        // Location
        PermissionRow(
            title = stringResource(R.string.permission_location_title),
            hint = stringResource(R.string.permission_location_hint),
            granted = hasLocation,
            onClick = {
                launcher.launch(arrayOf(
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                ))
            }
        )

        // Calendar
        PermissionRow(
            title = stringResource(R.string.permission_calendar_title),
            hint = stringResource(R.string.permission_calendar_hint),
            granted = hasCalendar,
            onClick = {
                launcher.launch(arrayOf(android.Manifest.permission.READ_CALENDAR))
            }
        )

        // Notifications (special permission — opens Android settings)
        PermissionRow(
            title = stringResource(R.string.permission_notifications_title),
            hint = stringResource(R.string.permission_notifications_hint),
            granted = hasNotifications,
            onClick = {
                NotificationRepository.openNotificationSettings(context)
            }
        )

        // Contacts
        PermissionRow(
            title = stringResource(R.string.permission_contacts_title),
            hint = stringResource(R.string.permission_contacts_hint),
            granted = hasContacts,
            onClick = {
                launcher.launch(arrayOf(android.Manifest.permission.READ_CONTACTS))
            }
        )

        // Camera
        PermissionRow(
            title = stringResource(R.string.permission_camera_title),
            hint = stringResource(R.string.permission_camera_hint),
            granted = hasCamera,
            onClick = {
                launcher.launch(arrayOf(android.Manifest.permission.CAMERA))
            }
        )

        // Bluetooth
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            PermissionRow(
                title = stringResource(R.string.permission_bluetooth_title),
                hint = stringResource(R.string.permission_bluetooth_hint),
                granted = hasBluetooth,
                onClick = {
                    launcher.launch(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT))
                }
            )
        }

        // Screen time (special permission — opens Android settings)
        PermissionRow(
            title = stringResource(R.string.permission_screen_time_title),
            hint = stringResource(R.string.permission_screen_time_hint),
            granted = hasScreenTime,
            onClick = {
                my.hana.meena.data.system.ScreenTimeRepository.openAccessSettings(context)
            }
        )

        // Health Connect (special permission — opens Health Connect)
        PermissionRow(
            title = stringResource(R.string.permission_health_title),
            hint = stringResource(R.string.permission_health_hint),
            granted = hasHealth,
            onClick = {
                my.hana.meena.data.health.HealthRepository.openHealthConnectSettings(context)
            }
        )
    }
}

/** One permission row: title, hint, status badge, tap to grant. */
@Composable
private fun PermissionRow(
    title: String,
    hint: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .metroClickable(onClick = onClick)
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MeenaTextWhite
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MeenaTextMuted
            )
        }
        Text(
            text = stringResource(if (granted) R.string.permission_granted else R.string.permission_not_granted),
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) my.hana.meena.theme.MeenaProfitGreen else MaterialTheme.colorScheme.error
        )
    }
}

/** Zune HD style list row: large light title, small grey status underneath, nothing boxed. */
@Composable
private fun SettingsPivotRow(
    title: String,
    status: String,
    isDimmed: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .metroClickable(onClick = onClick)
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
    ) {
        Text(
            text = title.lowercase(),
            style = MaterialTheme.typography.titleLarge,
            color = if (isDimmed) MeenaTextMuted else MeenaTextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.continuum(continuumTitleKey(title))
        )
        Text(
            text = status.lowercase(),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dedicated Sub-Page Container rendered when drilling down from pivot link lists.
 */
@Composable
private fun SubPageContainer(
    subPageId: String,
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit,
    onBack: () -> Unit,
    onOpenSubPage: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onResetDefaults: () -> Unit
) {
    val context = LocalContext.current
    var showNotificationDisclosure by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    if (confirmReset) {
        MetroDialog(
            title = stringResource(R.string.backup_reset),
            message = stringResource(R.string.backup_reset_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                confirmReset = false
                onResetDefaults()
            },
            onDismiss = { confirmReset = false }
        )
    }

    if (showNotificationDisclosure) {
        MetroDialog(
            title = stringResource(R.string.notif_access_title),
            message = stringResource(R.string.notif_access_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                showNotificationDisclosure = false
                NotificationRepository.openNotificationSettings(context)
            },
            onDismiss = { showNotificationDisclosure = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l, vertical = my.hana.meena.theme.MeenaSpacing.s),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        when {
            subPageId.startsWith("widget:") -> {
                val widgetId = subPageId.removePrefix("widget:")
                val config = settingsState.widgetConfigs[widgetId] ?: WidgetConfig("today", 0)

            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_pages),
                    pageTitle = SETTINGS_WIDGET_TITLES[widgetId]?.let { stringResource(it) } ?: widgetId.replace("widget-", "").replace("-", " "),
                    onBack = onBack
                )
            }

            // Universal Widget Controls
            item {
                SettingToggleRow(
                    title = stringResource(R.string.widget_show_title),
                    subtitle = stringResource(R.string.widget_show_hint),
                    checked = config.isEnabled,
                    onCheckedChange = { checked ->
                        val newMap = settingsState.widgetConfigs.toMutableMap()
                        newMap[widgetId] = config.copy(isEnabled = checked)
                        onUpdate { it.copy(widgetConfigs = newMap) }
                    }
                )
            }

            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.widget_page_title),
                    options = listOf(
                        "today" to stringResource(R.string.settings_page_today),
                        "inbox" to stringResource(R.string.settings_page_inbox),
                        "news" to stringResource(R.string.settings_page_news),
                        "money" to stringResource(R.string.settings_page_money)
                    ),
                    selectedKey = config.hubId,
                    onSelectKey = { hub ->
                        val newMap = settingsState.widgetConfigs.toMutableMap()
                        newMap[widgetId] = config.copy(hubId = hub)
                        onUpdate { it.copy(widgetConfigs = newMap) }
                    }
                )
            }

            item {
                SettingToggleRow(
                    title = stringResource(R.string.widget_folded_title),
                    subtitle = stringResource(R.string.widget_folded_hint),
                    checked = config.isCollapsed,
                    onCheckedChange = { collapsed ->
                        val newMap = settingsState.widgetConfigs.toMutableMap()
                        newMap[widgetId] = config.copy(isCollapsed = collapsed)
                        onUpdate { it.copy(widgetConfigs = newMap) }
                    }
                )
            }

            // Helper lambdas for reading and saving widget-specific custom settings
            fun custom(key: String, default: String): String =
                config.customSettings[key] ?: default

            fun setCustom(key: String, value: String) {
                val updatedCustom = config.customSettings.toMutableMap().apply { put(key, value) }
                val newMap = settingsState.widgetConfigs.toMutableMap()
                newMap[widgetId] = config.copy(customSettings = updatedCustom)
                onUpdate { it.copy(widgetConfigs = newMap) }
            }

            // Only rows a widget really reads; SettingsKeysTest keeps it that way.
            when (widgetId) {
                "widget-clock-weather" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        SettingsPivotRow(
                            title = stringResource(R.string.settings_datetime_title),
                            status = stringResource(R.string.settings_clock_link_status),
                            onClick = { onOpenSubPage("look:datetime") }
                        )
                    }
                    item {
                        SettingSegmentedRow(
                            title = stringResource(R.string.widget_temp_title),
                            subtitle = stringResource(R.string.widget_temp_hint),
                            options = listOf("c" to stringResource(R.string.temp_celsius), "f" to stringResource(R.string.temp_fahrenheit)),
                            selectedKey = custom("temp_unit", "c"),
                            onSelectKey = { setCustom("temp_unit", it) }
                        )
                    }
                }

                "widget-solat" -> {
                    item {
                        SolatZonePicker(
                            currentZone = settingsState.solatZone,
                            onSelectZone = { zone -> onUpdate { it.copy(solatZone = zone) } }
                        )
                    }
                    item {
                        SettingToggleRow(
                            title = stringResource(R.string.solat_sun_path),
                            subtitle = stringResource(R.string.solat_sun_path_hint),
                            checked = custom("show_celestial_arc", "false") == "true",
                            onCheckedChange = { setCustom("show_celestial_arc", it.toString()) }
                        )
                    }
                    item {
                        SettingToggleRow(
                            title = stringResource(R.string.solat_show_syuruk),
                            subtitle = stringResource(R.string.solat_show_syuruk_hint),
                            checked = custom("show_syuruk_imsak", "true") == "true",
                            onCheckedChange = { setCustom("show_syuruk_imsak", it.toString()) }
                        )
                    }
                }

                "widget-calendar" -> {
                    item {
                        SettingToggleRow(
                            title = stringResource(R.string.agenda_show_strip),
                            subtitle = stringResource(R.string.agenda_show_strip_hint),
                            checked = custom("show_week_strip", "true") == "true",
                            onCheckedChange = { setCustom("show_week_strip", it.toString()) }
                        )
                    }
                    item {
                        SettingsPivotRow(
                            title = stringResource(R.string.settings_calendar_title),
                            status = stringResource(R.string.agenda_calendar_link),
                            onClick = { onOpenSubPage("account:calendar") }
                        )
                    }
                }

                "widget-frequent-apps" -> {
                    item {
                        val settingsContext = LocalContext.current
                        var confirmClear by remember { mutableStateOf(false) }
                        if (confirmClear) {
                            MetroDialog(
                                title = stringResource(R.string.dialog_clear_app_history_title),
                                message = stringResource(R.string.dialog_clear_app_history_question),
                                confirmText = stringResource(R.string.action_yes),
                                dismissText = stringResource(R.string.action_no),
                                onConfirm = {
                                    my.hana.meena.data.system.AppLaunchStats.clear(settingsContext)
                                    confirmClear = false
                                },
                                onDismiss = { confirmClear = false }
                            )
                        }
                        SettingLinkRow(
                            title = stringResource(R.string.frequent_apps_clear),
                            status = stringResource(R.string.frequent_apps_clear_hint),
                            onClick = { confirmClear = true }
                        )
                    }
                }

                "widget-markets" -> {
                    item {
                        TickerListEditor(
                            tickers = settingsState.marketTickers,
                            types = setOf("crypto", "metal"),
                            max = my.hana.meena.data.finance.Markets.MAX_MARKET_TICKERS,
                            addHint = stringResource(R.string.ticker_add_hint),
                            onChange = { list -> onUpdate { it.copy(marketTickers = list) } }
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.ticker_stocks_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MeenaTextMuted
                        )
                    }
                }

                "widget-exchange-rates" -> {
                    item {
                        TickerListEditor(
                            tickers = settingsState.rateCurrencies,
                            types = setOf("currency"),
                            max = my.hana.meena.data.finance.Markets.MAX_RATE_CURRENCIES,
                            addHint = stringResource(R.string.ticker_add_currency_hint),
                            onChange = { list -> onUpdate { it.copy(rateCurrencies = list) } }
                        )
                    }
                }

                "widget-spending-summary" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        my.hana.meena.ui.components.MetroButton(
                            onClick = { showNotificationDisclosure = true },
                            containerColor = my.hana.meena.theme.MeenaAccentFill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.notif_open_settings), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                        }
                    }
                }

                "widget-notifications" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        my.hana.meena.ui.components.MetroButton(
                            onClick = { showNotificationDisclosure = true },
                            containerColor = my.hana.meena.theme.MeenaAccentFill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.notif_open_settings), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                        }
                    }
                }

                "widget-conversations" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        my.hana.meena.ui.components.MetroButton(
                            onClick = { showNotificationDisclosure = true },
                            containerColor = my.hana.meena.theme.MeenaAccentFill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.notif_open_settings), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                        }
                    }
                }

                "widget-news-feed" -> {
                    item {
                        SettingsPivotRow(
                            title = stringResource(R.string.settings_news_title),
                            status = stringResource(R.string.news_feeds_link_status),
                            onClick = { onOpenSubPage("account:news") }
                        )
                    }
                    item {
                        val storyCounts = listOf(6, 12, 20, 40)
                        SettingSegmentedRow(
                            title = stringResource(R.string.news_stories_title),
                            options = storyCounts.map { it.toString() to androidx.compose.ui.res.pluralStringResource(R.plurals.news_stories_count, it, it) },
                            selectedKey = custom("max_stories", my.hana.meena.ui.hubs.DEFAULT_VISIBLE_STORIES.toString()),
                            onSelectKey = { setCustom("max_stories", it) }
                        )
                    }
                }

                "widget-health-telemetry" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        SettingsPivotRow(
                            title = stringResource(R.string.settings_health_title),
                            status = stringResource(R.string.settings_health_link_status),
                            onClick = { onOpenSubPage("account:health") }
                        )
                    }
                    item {
                        my.hana.meena.ui.components.MetroButton(
                            onClick = {
                                try {
                                    val intent = Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
                                    context.startActivity(intent)
                                } catch (e: Exception) { }
                            },
                            containerColor = my.hana.meena.theme.MeenaAccentFill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.health_open_settings), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                        }
                    }
                }

                "widget-games" -> {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.widget_more_group), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    item {
                        SettingSegmentedRow(
                            title = stringResource(R.string.games_sort_title),
                            options = listOf(
                                "recent" to stringResource(R.string.games_sort_recent),
                                "size"   to stringResource(R.string.games_sort_size),
                                "name"   to stringResource(R.string.games_sort_name)
                            ),
                            selectedKey = custom("sort_by", "recent"),
                            onSelectKey = { setCustom("sort_by", it) }
                        )
                    }
                    item {
                        SettingToggleRow(
                            title = stringResource(R.string.games_show_network_title),
                            subtitle = stringResource(R.string.games_show_network_hint),
                            checked = custom("show_network", "true") == "true",
                            onCheckedChange = { setCustom("show_network", it.toString()) }
                        )
                    }
                }
            }
        }

        // Dedicated Account Sub-Pages
        subPageId == "account:solat" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_solat_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.solat_page_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextMuted
                )
            }
            item {
                SolatZonePicker(
                    currentZone = settingsState.solatZone,
                    onSelectZone = { zone -> onUpdate { it.copy(solatZone = zone) } }
                )
            }
        }

        subPageId == "account:notifications" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_notifications_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.notif_page_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextMuted
                )
            }
            item {
                my.hana.meena.ui.components.MetroButton(
                    onClick = { showNotificationDisclosure = true },
                    containerColor = my.hana.meena.theme.MeenaAccentFill,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.notif_open_settings), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                }
            }
        }

        subPageId == "account:finance" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_money_title),
                    onBack = onBack
                )
            }
            item {
                FinanceAccountSettings(
                    settingsState = settingsState,
                    onUpdate = onUpdate,
                    onOpenGuide = { onOpenSubPage("account:sheetguide") }
                )
            }
        }

        subPageId == "account:sheetguide" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_money_title),
                    pageTitle = stringResource(R.string.finance_guide_page),
                    onBack = onBack
                )
            }
            item {
                Text(stringResource(R.string.finance_guide_bursa), style = MaterialTheme.typography.bodyMedium, color = MeenaTextWhite)
            }
            item {
                Text(stringResource(R.string.finance_guide_step_1), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
            }
            item {
                Column(
                    modifier = Modifier.padding(start = my.hana.meena.theme.MeenaSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    listOf(
                        R.string.finance_guide_col_a, R.string.finance_guide_col_b, R.string.finance_guide_col_c,
                        R.string.finance_guide_col_d, R.string.finance_guide_col_e
                    ).forEach { line ->
                        Text(stringResource(line), style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
                    }
                }
            }
            item {
                Text(stringResource(R.string.finance_guide_step_2), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
            }
            item {
                Text(stringResource(R.string.finance_guide_step_3), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
            }
            item {
                Text(stringResource(R.string.finance_delay_notice), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
            }
        }

        subPageId == "account:news" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_news_title),
                    onBack = onBack
                )
            }
            item {
                NewsFeedManager(
                    currentFeeds = settingsState.newsFeeds,
                    nsfwFeeds = settingsState.nsfwFeeds,
                    onUpdateFeeds = { feeds ->
                        // Saving exactly the built-in list keeps "using built-in feeds" behaviour.
                        val toSave = if (feeds == NewsRssRepository.DEFAULT_FEEDS) emptyList() else feeds
                        // A removed feed drops its nsfw mark too.
                        val shown = NewsRssRepository.effectiveFeeds(toSave)
                        onUpdate { it.copy(newsFeeds = toSave, nsfwFeeds = it.nsfwFeeds.filter { url -> url in shown }) }
                        NewsRssRepository.updateFeeds(toSave)
                    },
                    onUpdateNsfw = { nsfw -> onUpdate { it.copy(nsfwFeeds = nsfw) } }
                )
            }
        }

        subPageId == "account:health" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_health_title),
                    onBack = onBack
                )
            }
            item {
                HealthAccountSettings(
                    settingsState = settingsState,
                    onUpdate = onUpdate
                )
            }
        }

        subPageId == "account:calendar" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_calendar_title),
                    onBack = onBack
                )
            }
            item {
                CalendarAccountSettings(
                    settingsState = settingsState,
                    onUpdate = onUpdate
                )
            }
        }

        subPageId == "account:permissions" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_connections),
                    pageTitle = stringResource(R.string.settings_permissions_title),
                    onBack = onBack
                )
            }
            item {
                PermissionsPage(context = context)
            }
        }

        // Dedicated Look & Feel Sub-Pages
        subPageId == "look:datetime" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_datetime_title),
                    onBack = onBack
                )
            }
            item {
                DateTimeSettings(
                    settingsState = settingsState,
                    onUpdate = onUpdate
                )
            }
        }

        subPageId == "look:theme" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_theme_title),
                    onBack = onBack
                )
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.theme_background_title),
                    options = listOf(
                        "dark" to stringResource(R.string.theme_dark),
                        "charcoal" to stringResource(R.string.theme_charcoal),
                        "midnight" to stringResource(R.string.theme_midnight),
                        "light" to stringResource(R.string.theme_light),
                        "paper" to stringResource(R.string.theme_paper)
                    ),
                    selectedKey = settingsState.baseTheme,
                    onSelectKey = { theme -> onUpdate { it.copy(baseTheme = theme) } }
                )
            }
            if (settingsState.baseTheme == "paper") {
                item {
                    Text(
                        text = stringResource(R.string.theme_paper_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            } else

            item {
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                Text(
                    text = stringResource(R.string.theme_accent_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextWhite
                )
                Spacer(modifier = Modifier.height(4.dp))

                val currentBg = my.hana.meena.theme.meenaPaletteFor(settingsState.baseTheme).background
                val currentAccentColor = runCatching {
                    Color(settingsState.accentHex.toColorInt())
                }.getOrDefault(MeenaBlue)
                val isAccessible = isAccessibleContrast(currentAccentColor, currentBg)
                val activeSwatch = Meena10AccentSwatches.find { it.hex.equals(settingsState.accentHex, ignoreCase = true) }
                val swatchName = activeSwatch?.name ?: settingsState.accentHex.lowercase()

                Text(
                    text = stringResource(
                        if (isAccessible) R.string.theme_accent_readable else R.string.theme_accent_hard,
                        swatchName,
                        stringResource(themeLabelRes(settingsState.baseTheme))
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextSecondary
                )
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))

                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                    Meena10AccentSwatches.chunked(5).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                        ) {
                            row.forEach { swatch ->
                                val isSelected = settingsState.accentHex.equals(swatch.hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .aspectRatio(1f)
                                        .background(swatch.color)
                                        .graphicsLayer { scaleX = if (isSelected) 1f else 0.7f; scaleY = if (isSelected) 1f else 0.7f }
                                        .metroClickable { onUpdate { it.copy(accentHex = swatch.hex) } }
                                )
                            }
                        }
                    }
                }
            }


        }

        subPageId == "look:quickactions" -> {
            val allActionIds = listOf("phone", "messages", "email", "camera", "calculator", "scanner", "flashlight", "settings")
            val actionLabels = mapOf(
                "phone" to R.string.quick_action_phone,
                "messages" to R.string.quick_action_messages,
                "email" to R.string.quick_action_email,
                "camera" to R.string.quick_action_camera,
                "calculator" to R.string.quick_action_calculator,
                "scanner" to R.string.quick_action_scanner,
                "flashlight" to R.string.quick_action_flashlight,
                "settings" to R.string.quick_action_settings
            )
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_quick_actions),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.settings_quick_actions_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            allActionIds.forEach { actionId ->
                item(key = "qa-$actionId") {
                    val isSelected = actionId in settingsState.quickActionIds
                    SettingToggleRow(
                        title = stringResource(actionLabels[actionId] ?: R.string.quick_action_phone),
                        checked = isSelected,
                        onCheckedChange = {
                            val updated = if (isSelected) {
                                settingsState.quickActionIds - actionId
                            } else if (settingsState.quickActionIds.size < 5) {
                                settingsState.quickActionIds + actionId
                            } else {
                                settingsState.quickActionIds
                            }
                            onUpdate { it.copy(quickActionIds = updated) }
                        }
                    )
                }
            }
        }

        subPageId == "look:card" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_card_title),
                    onBack = onBack
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                    listOf(
                        Triple(settingsState.cardName, R.string.settings_card_name) { v: String -> onUpdate { it.copy(cardName = v) } },
                        Triple(settingsState.cardTitle, R.string.settings_card_jobtitle) { v: String -> onUpdate { it.copy(cardTitle = v) } },
                        Triple(settingsState.cardCompany, R.string.settings_card_company) { v: String -> onUpdate { it.copy(cardCompany = v) } },
                        Triple(settingsState.cardEmail, R.string.settings_card_email) { v: String -> onUpdate { it.copy(cardEmail = v) } },
                        Triple(settingsState.cardPhone, R.string.settings_card_phone) { v: String -> onUpdate { it.copy(cardPhone = v) } },
                        Triple(settingsState.cardWebsite, R.string.settings_card_website) { v: String -> onUpdate { it.copy(cardWebsite = v) } }
                    ).forEach { (value, labelRes, onChange) ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = onChange,
                            label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(0.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MeenaSurface,
                                unfocusedContainerColor = MeenaSurface,
                                focusedTextColor = MeenaTextWhite,
                                unfocusedTextColor = MeenaTextWhite
                            )
                        )
                    }
                }
            }
            item {
                Text(
                    text = stringResource(R.string.settings_card_html),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextWhite,
                    modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                )
                Text(
                    text = stringResource(R.string.settings_card_html_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted
                )
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                OutlinedTextField(
                    value = settingsState.cardHtml,
                    onValueChange = { onUpdate { s -> s.copy(cardHtml = it) } },
                    label = { Text("html", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    maxLines = 10,
                    shape = RoundedCornerShape(0.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MeenaSurface,
                        unfocusedContainerColor = MeenaSurface,
                        focusedTextColor = MeenaTextWhite,
                        unfocusedTextColor = MeenaTextWhite
                    )
                )
                Text(
                    text = "variables: {{name}} {{title}} {{company}} {{email}} {{phone}} {{website}} {{qr}}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)
                )
            }
        }

        subPageId == "look:wallpaper" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_wallpaper_title),
                    onBack = onBack
                )
            }

            item {
                val wallpaperContext = LocalContext.current
                val pickFailedMsg = stringResource(R.string.settings_wallpaper_pick_failed)
                val wallpaperPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
                ) { uri: Uri? ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    try {
                        wallpaperContext.contentResolver.takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: SecurityException) { /* some providers don't support persistable */ }
                    onUpdate { it.copy(wallpaperUri = uri.toString()) }
                }
                SettingLinkRow(
                    title = stringResource(R.string.settings_wallpaper_pick),
                    status = stringResource(R.string.settings_wallpaper_pick_hint),
                    onClick = {
                        try {
                            wallpaperPickerLauncher.launch("image/*")
                        } catch (_: Exception) {
                            my.hana.meena.ui.components.MetroMessage.show(pickFailedMsg)
                        }
                    }
                )
            }

            if (settingsState.wallpaperUri != null) {
                item {
                    SettingSegmentedRow(
                        title = stringResource(R.string.settings_wallpaper_dim_title),
                        subtitle = stringResource(R.string.settings_wallpaper_dim_hint),
                        options = (40..90 step 10).map { it.toString() to stringResource(R.string.settings_wallpaper_dim_status, it) },
                        selectedKey = settingsState.wallpaperDimPercent.toString(),
                        onSelectKey = { key ->
                            val percent = (key.toIntOrNull() ?: 60).coerceIn(40, 90)
                            onUpdate { it.copy(wallpaperDimPercent = percent) }
                        }
                    )
                }
                item {
                    SettingLinkRow(
                        title = stringResource(R.string.settings_wallpaper_remove),
                        status = stringResource(R.string.settings_wallpaper_remove_hint),
                        onClick = { onUpdate { it.copy(wallpaperUri = null, wallpaperDimPercent = 60) } }
                    )
                }
            }
        }

        subPageId == "look:typography" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_text_title),
                    onBack = onBack
                )
            }


            item {
                val textSizes = (85..120 step 5).toList()
                SettingSegmentedRow(
                    title = stringResource(R.string.text_size_row),
                    options = textSizes.map { it.toString() to stringResource(R.string.settings_text_status, it) },
                    selectedKey = settingsState.fontScalePercent.toString(),
                    onSelectKey = { key ->
                        val percent = key.toIntOrNull() ?: 100
                        onUpdate { it.copy(fontScalePercent = percent) }
                    }
                )
            }
        }

        subPageId == "look:ergonomics" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_hand_title),
                    onBack = onBack
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.hand_left_title),
                    subtitle = stringResource(R.string.hand_left_hint),
                    checked = settingsState.isLeftHanded,
                    onCheckedChange = { onUpdate { it.copy(isLeftHanded = it.isLeftHanded.not()) } }
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.motion_title),
                    subtitle = stringResource(R.string.motion_hint),
                    checked = settingsState.isReducedMotion,
                    onCheckedChange = { onUpdate { it.copy(isReducedMotion = it.isReducedMotion.not()) } }
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.haptics_title),
                    subtitle = stringResource(R.string.haptics_hint),
                    checked = settingsState.isHapticEnabled,
                    onCheckedChange = { onUpdate { it.copy(isHapticEnabled = it.isHapticEnabled.not()) } }
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.status_bar_title),
                    subtitle = stringResource(R.string.status_bar_hint),
                    checked = settingsState.isStatusBarHidden,
                    onCheckedChange = { onUpdate { it.copy(isStatusBarHidden = it.isStatusBarHidden.not()) } }
                )
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.start_page_title),
                    subtitle = stringResource(R.string.start_page_hint),
                    options = listOf(
                        "0" to stringResource(R.string.settings_page_today),
                        "1" to stringResource(R.string.settings_page_inbox),
                        "2" to stringResource(R.string.settings_page_news),
                        "3" to stringResource(R.string.settings_page_money),
                        "4" to stringResource(R.string.settings_page_apps)
                    ),
                    selectedKey = settingsState.defaultHubIndex.coerceIn(0, 4).toString(),
                    onSelectKey = { key ->
                        val index = key.toIntOrNull() ?: 0
                        onUpdate { it.copy(defaultHubIndex = index) }
                    }
                )
            }
        }

        subPageId == "look:iconpack" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_icon_pack_title),
                    onBack = onBack
                )
            }
            item {
                IconPackSettings(
                    settingsState = settingsState,
                    onUpdate = onUpdate
                )
            }
        }

        subPageId == "look:hometitle" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.home_title_title),
                    onBack = onBack
                )
            }
            item {
                Text(stringResource(R.string.home_title_intro), style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
            }
            item {
                OutlinedTextField(
                    value = settingsState.homeTitle,
                    onValueChange = { typed -> onUpdate { it.copy(homeTitle = my.hana.meena.data.model.HomeTitle.clean(typed)) } },
                    placeholder = { Text(stringResource(R.string.home_title_hidden), color = MeenaTextMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(0.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MeenaBlack,
                        unfocusedContainerColor = MeenaBlack,
                        focusedTextColor = MeenaTextWhite,
                        unfocusedTextColor = MeenaTextWhite,
                        focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                        unfocusedIndicatorColor = MeenaBorder
                    )
                )
            }
            if (settingsState.homeTitle != my.hana.meena.data.model.HomeTitle.DEFAULT) {
                item {
                    SettingLinkRow(
                        title = stringResource(R.string.home_title_reset),
                        status = stringResource(R.string.home_title_reset_hint),
                        onClick = { onUpdate { it.copy(homeTitle = my.hana.meena.data.model.HomeTitle.DEFAULT) } }
                    )
                }
            }
        }

        subPageId == "look:widgetlines" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_pages),
                    pageTitle = stringResource(R.string.widget_lines_title),
                    onBack = onBack
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.widget_lines_toggle),
                    subtitle = stringResource(R.string.widget_lines_toggle_hint),
                    checked = settingsState.shortWidgets,
                    onCheckedChange = { on -> onUpdate { it.copy(shortWidgets = on) } }
                )
            }
        }

        subPageId == "look:reorder" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_pages),
                    pageTitle = stringResource(R.string.settings_reorder_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.settings_reorder_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            // Show enabled today widgets in current order, with move up/down
            val todayWidgets = settingsState.widgetConfigs.entries
                .filter { it.value.hubId == "today" && it.value.isEnabled }
                .sortedBy { it.value.position }
                .map { it.key }
            todayWidgets.forEachIndexed { index, widgetId ->
                item(key = "reorder-$widgetId") {
                    val title = SETTINGS_WIDGET_TITLES[widgetId]?.let { stringResource(it) } ?: widgetId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MeenaTextWhite,
                            modifier = Modifier.weight(1f)
                        )
                        if (index > 0) {
                            Text(
                                text = stringResource(R.string.settings_reorder_up),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .metroClickable {
                                        onUpdate { settings ->
                                            reorderWidget(settings, widgetId, -1)
                                        }
                                    }
                                    .padding(horizontal = my.hana.meena.theme.MeenaSpacing.m, vertical = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                        if (index < todayWidgets.size - 1) {
                            Text(
                                text = stringResource(R.string.settings_reorder_down),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .metroClickable {
                                        onUpdate { settings ->
                                            reorderWidget(settings, widgetId, 1)
                                        }
                                    }
                                    .padding(horizontal = my.hana.meena.theme.MeenaSpacing.m, vertical = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                    }
                }
            }
        }

        subPageId == "look:pages" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_pages),
                    pageTitle = stringResource(R.string.settings_visible_pages_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.settings_visible_pages_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
            listOf(
                "inbox" to R.string.settings_page_inbox,
                "news"  to R.string.settings_page_news,
                "money" to R.string.settings_page_money
            ).forEach { (hub, labelRes) ->
                item(key = "hub-toggle-$hub") {
                    val isOn = hub in settingsState.enabledHubs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .metroClickable {
                                onUpdate { s ->
                                    val hubs = s.enabledHubs.toMutableSet()
                                    if (isOn) hubs.remove(hub) else hubs.add(hub)
                                    s.copy(enabledHubs = hubs)
                                }
                            }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isOn) MeenaTextWhite else MeenaTextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        MetroToggle(
                            checked = isOn,
                            onCheckedChange = { nowOn ->
                                onUpdate { s ->
                                    val hubs = s.enabledHubs.toMutableSet()
                                    if (nowOn) hubs.add(hub) else hubs.remove(hub)
                                    s.copy(enabledHubs = hubs)
                                }
                            },
                            modifier = Modifier.padding(start = my.hana.meena.theme.MeenaSpacing.m),
                            showLabel = false
                        )
                    }
                }
            }
            listOf(
                "today" to R.string.settings_page_today,
                "apps"  to R.string.settings_page_apps
            ).forEach { (hub, labelRes) ->
                item(key = "hub-locked-$hub") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MeenaTextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.settings_visible_pages_locked),
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextMuted
                        )
                    }
                }
            }
        }

        subPageId == "look:shake" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.shake_hide_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.shake_hide_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.shake_hide_toggle),
                    subtitle = stringResource(R.string.shake_hide_toggle_hint),
                    checked = settingsState.shakeToHide,
                    onCheckedChange = { on -> onUpdate { it.copy(shakeToHide = on) } }
                )
            }
        }

        subPageId == "look:lock" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_about),
                    pageTitle = stringResource(R.string.lock_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.lock_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
            item {
                val lockContext = LocalContext.current
                val explanation = stringResource(R.string.lock_admin_description)
                // Android's own page answers; only an active admin turns the setting on.
                val adminLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
                ) {
                    val active = my.hana.meena.data.system.DeviceLock.isActive(lockContext)
                    onUpdate { it.copy(doubleTapToLock = active) }
                }
                SettingToggleRow(
                    title = stringResource(R.string.lock_toggle),
                    subtitle = stringResource(R.string.lock_toggle_hint),
                    checked = settingsState.doubleTapToLock && my.hana.meena.data.system.DeviceLock.isActive(lockContext),
                    onCheckedChange = { on ->
                        if (!on) {
                            my.hana.meena.data.system.DeviceLock.deactivate(lockContext)
                            onUpdate { it.copy(doubleTapToLock = false) }
                        } else if (my.hana.meena.data.system.DeviceLock.isActive(lockContext)) {
                            onUpdate { it.copy(doubleTapToLock = true) }
                        } else {
                            runCatching {
                                adminLauncher.launch(my.hana.meena.data.system.DeviceLock.requestIntent(lockContext, explanation))
                            }
                        }
                    }
                )
            }
            item {
                Text(
                    text = stringResource(R.string.lock_after_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            item {
                Text(
                    text = stringResource(R.string.lock_uninstall_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }

        subPageId == "look:homeapp" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_about),
                    pageTitle = stringResource(R.string.home_app_title),
                    onBack = onBack
                )
            }
            item {
                val homeContext = LocalContext.current
                val isHome = my.hana.meena.data.system.HomeRole.isDefault(homeContext)
                Text(
                    text = stringResource(if (isHome) R.string.home_app_page_on else R.string.home_app_page_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
            item {
                val homeContext = LocalContext.current
                SettingLinkRow(
                    title = stringResource(R.string.home_app_pick),
                    status = stringResource(R.string.home_app_pick_hint),
                    onClick = { my.hana.meena.data.system.HomeRole.openPicker(homeContext) }
                )
            }
        }

        subPageId == "look:livetiles" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.live_tiles_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.live_tiles_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted,
                    modifier = Modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.live_tiles_title),
                    subtitle = stringResource(R.string.live_tiles_toggle_hint),
                    checked = settingsState.liveTiles,
                    onCheckedChange = { on -> onUpdate { it.copy(liveTiles = on) } }
                )
            }
            item {
                SettingToggleRow(
                    title = stringResource(R.string.live_tiles_names),
                    subtitle = stringResource(R.string.live_tiles_names_hint),
                    checked = settingsState.liveTileNames,
                    onCheckedChange = { on -> onUpdate { it.copy(liveTileNames = on) } }
                )
            }
            if (settingsState.isReducedMotion) {
                item {
                    Text(
                        text = stringResource(R.string.live_tiles_reduced_motion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
            }
        }

        subPageId == "look:backup" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_backup_title),
                    onBack = onBack
                )
            }
            item {
                my.hana.meena.ui.components.MetroButton(
                    onClick = onExportBackup,
                    containerColor = my.hana.meena.theme.MeenaAccentFill,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.backup_share), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
                }
            }
            item {
                my.hana.meena.ui.components.MetroButton(
                    onClick = onImportBackup,
                    containerColor = MeenaSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.backup_import), style = MaterialTheme.typography.labelSmall, color = MeenaTextWhite)
                }
            }
            item {
                my.hana.meena.ui.components.MetroButton(
                    onClick = { confirmReset = true },
                    containerColor = MeenaSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.backup_reset), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        subPageId == "look:about" -> {
            val aboutVersion = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                .getOrNull() ?: "1.0"
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_about),
                    pageTitle = stringResource(R.string.settings_about_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.about_intro),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextWhite
                )
            }
            item {
                Text(
                    text = stringResource(R.string.about_charter),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_inspired),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            item {
                SettingLinkRow(
                    title = stringResource(R.string.settings_privacy_title),
                    status = stringResource(R.string.privacy_status),
                    onClick = { onOpenSubPage("look:privacy") }
                )
            }
            item {
                val policyContext = LocalContext.current
                val policyFailed = stringResource(R.string.privacy_policy_open_failed)
                SettingLinkRow(
                    title = stringResource(R.string.privacy_policy_title),
                    status = stringResource(R.string.privacy_policy_status),
                    onClick = {
                        if (!my.hana.meena.data.system.PrivacyPolicy.open(policyContext)) {
                            my.hana.meena.ui.components.MetroMessage.show(policyFailed)
                        }
                    }
                )
            }
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.about_open_source_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MeenaTextWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_open_source_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            item {
                // The map libraries' and font's licences ask for their notices to ship with the app; shown word for word.
                var showMapLicences by remember { mutableStateOf(false) }
                Text(
                    text = stringResource(R.string.about_map_libraries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
                Text(
                    text = stringResource(if (showMapLicences) R.string.about_map_licences_hide else R.string.about_map_licences_show),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable { showMapLicences = !showMapLicences }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                )
                if (showMapLicences) {
                    val licences = remember { my.hana.meena.ui.components.MapAssets.licences(context) }
                    Text(
                        text = licences,
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted
                    )
                }
            }
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.about_version, aboutVersion),
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted,
                    fontSize = 12.sp
                )
            }
        }

        subPageId == "look:privacy" -> {
            item {
                MetroSubPageHeader(
                    parentTitle = stringResource(R.string.settings_tab_personalize),
                    pageTitle = stringResource(R.string.settings_privacy_title),
                    onBack = onBack
                )
            }
            item {
                Text(
                    text = stringResource(R.string.privacy_intro),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextWhite
                )
            }
            item {
                Text(
                    text = stringResource(R.string.privacy_on_device_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.privacy_on_device_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
            item {
                Text(
                    text = stringResource(R.string.privacy_reads_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MeenaTextWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                    Text(
                        text = stringResource(R.string.privacy_location_line),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                    Text(
                        text = stringResource(R.string.privacy_calendar_line),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                    Text(
                        text = stringResource(R.string.privacy_notifications_line),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                    Text(
                        text = stringResource(R.string.privacy_health_line),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                    Text(
                        text = stringResource(R.string.privacy_portfolio_line),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.privacy_backup_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MeenaTextWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.privacy_backup_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
    }
}
}

@Composable
fun SettingLinkRow(
    title: String,
    status: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .metroClickable(onClick = onClick)
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MeenaTextWhite
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = status.lowercase(),
                style = MaterialTheme.typography.bodySmall,
                color = MeenaTextMuted
            )
        }
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .metroClickable { onCheckedChange(!checked) }
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = my.hana.meena.theme.MeenaSpacing.m),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.bodyLarge,
                color = MeenaTextWhite
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.lowercase(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
        MetroToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            showLabel = true
        )
    }
}

@Composable
fun SettingSegmentedRow(
    title: String,
    subtitle: String? = null,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelectKey: (String) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val currentLabel = options.find { it.first.equals(selectedKey, ignoreCase = true) }?.second ?: selectedKey

    MetroListPickerRow(
        title = title,
        currentValue = currentLabel,
        description = subtitle,
        onClick = { showPicker = true }
    )

    if (showPicker) {
        val pickerItems = remember(options) {
            options.map { (key, label) ->
                MetroPickerItem(key = key, title = label)
            }
        }
        MetroListPicker(
            title = title,
            items = pickerItems,
            selectedKey = selectedKey,
            onSelect = onSelectKey,
            onDismiss = { showPicker = false }
        )
    }
}

/** Icon pack choice: "system icons" first, then installed packs by name, in a full-screen list picker. */
@Composable
private fun IconPackSettings(
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit
) {
    val context = LocalContext.current
    val packs by androidx.compose.runtime.produceState<List<my.hana.meena.data.system.IconPackInfo>?>(null) {
        value = my.hana.meena.data.system.IconPackRepository.installedPacks(context)
    }
    val installed = packs
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
        when {
            installed == null -> Text(
                text = stringResource(R.string.settings_icon_pack_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextMuted
            )
            installed.isEmpty() -> Text(
                text = stringResource(R.string.settings_icon_pack_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextMuted
            )
            else -> {
                Text(
                    text = stringResource(R.string.settings_icon_pack_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextMuted
                )
                val options = listOf("" to stringResource(R.string.settings_icon_pack_system)) +
                    installed.map { it.packageName to it.label }
                // A chosen pack that has since been removed shows as system icons, which is what is drawn.
                val selectedKey = settingsState.iconPack.takeIf { chosen -> installed.any { it.packageName == chosen } } ?: ""
                SettingSegmentedRow(
                    title = stringResource(R.string.settings_icon_pack_title),
                    options = options,
                    selectedKey = selectedKey,
                    onSelectKey = { key -> onUpdate { it.copy(iconPack = key) } }
                )
            }
        }
    }
}

@Composable
private fun FinanceAccountSettings(
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit,
    onOpenGuide: () -> Unit
) {
    val context = LocalContext.current
    // Settings can open before the money page has read the saved portfolio; read it here too.
    LaunchedEffect(Unit) { FinanceRepository.ensureLoaded(context) }
    val financeState by FinanceRepository.state.collectAsState()
    val data: my.hana.meena.data.finance.FinanceData? = when (val s = financeState) {
        is my.hana.meena.ui.widgets.WidgetState.Ready -> s.data
        is my.hana.meena.ui.widgets.WidgetState.Stale -> s.data
        else -> null
    }

    var sheetUrlInput by remember(data?.sheetUrl) { mutableStateOf(data?.sheetUrl ?: "") }
    var newSymbol by remember { mutableStateOf("") }
    var newShares by remember { mutableStateOf("") }
    var newAvgCost by remember { mutableStateOf("") }
    var newPrice by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("mplus") }
    var holdingToDelete by remember { mutableStateOf<my.hana.meena.data.finance.FinanceHolding?>(null) }

    if (holdingToDelete != null) {
        val holding = holdingToDelete!!
        MetroDialog(
            title = stringResource(R.string.finance_delete_title),
            message = stringResource(R.string.finance_delete_question, holding.symbol.lowercase()),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                FinanceRepository.removeHolding(context, holding.id)
                holdingToDelete = null
            },
            onDismiss = { holdingToDelete = null }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
        // 0. Currency
        Text(
            text = stringResource(R.string.finance_currency_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.finance_currency_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
        val currencyOptions = listOf(
            "MYR" to "rm", "USD" to "$", "EUR" to "\u20ac", "GBP" to "\u00a3",
            "SGD" to "s$", "AUD" to "a$", "CAD" to "c$", "JPY" to "\u00a5",
            "INR" to "\u20b9", "IDR" to "rp", "THB" to "\u0e3f", "PHP" to "\u20b1",
            "KRW" to "\u20a9", "CNY" to "\u00a5", "HKD" to "hk$", "TWD" to "nt$",
            "NZD" to "nz$", "CHF" to "chf", "SEK" to "kr", "NOK" to "kr",
            "DKK" to "kr", "AED" to "aed", "SAR" to "sar", "QAR" to "qar",
            "BRL" to "r$", "ZAR" to "r", "TRY" to "\u20ba", "PLN" to "z\u0142"
        )
        val currentCode = settingsState.currencyCode
        SettingSegmentedRow(
            title = stringResource(R.string.finance_currency_title),
            options = currencyOptions.map { (code, sym) -> code to "$sym ($code)".lowercase() },
            selectedKey = currentCode,
            onSelectKey = { code ->
                val sym = currencyOptions.firstOrNull { it.first == code }?.second ?: code.lowercase()
                onUpdate { it.copy(currencyCode = code, currencySymbol = sym) }
            }
        )

        // 1. Local Portfolio Holdings
        Text(
            text = stringResource(R.string.finance_holdings_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.finance_holdings_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )

        SettingToggleRow(
            title = stringResource(R.string.finance_hide_amounts),
            subtitle = stringResource(R.string.finance_hide_amounts_hint),
            checked = !settingsState.showFinanceAmounts,
            onCheckedChange = { masked ->
                onUpdate { it.copy(showFinanceAmounts = !masked) }
            }
        )

        // Existing Holdings
        val holdings: List<my.hana.meena.data.finance.FinanceHolding> = data?.holdings ?: emptyList()
        if (holdings.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                for (holding in holdings) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_status_pair, holding.symbol.lowercase(), holding.groupName.lowercase()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MeenaTextWhite
                            )
                            val units = java.math.BigDecimal.valueOf(holding.shares).stripTrailingZeros().toPlainString()
                            Text(
                                text = if (holding.hasCost) stringResource(
                                    R.string.finance_holding_detail,
                                    units,
                                    settingsState.currencySymbol,
                                    "%.2f".format(holding.averageCost),
                                    "%.2f".format(holding.currentPrice)
                                ) else stringResource(
                                    R.string.finance_holding_detail_short,
                                    units,
                                    if (holding.hasPrice) stringResource(R.string.finance_amount, settingsState.currencySymbol, "%.2f".format(holding.currentPrice))
                                    else stringResource(R.string.finance_no_price)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                        }
                        my.hana.meena.ui.components.MetroIconButton(
                            onClick = { holdingToDelete = holding }
                        ) {
                            Icon(ImageVector.vectorResource(id = my.hana.meena.R.drawable.ic_close), contentDescription = stringResource(R.string.finance_delete_desc), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        } else {
            Text(
                text = stringResource(R.string.finance_holdings_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MeenaTextMuted
            )
        }

        // Add New Holding Form
        Text(
            text = stringResource(R.string.finance_add_title),
            style = MaterialTheme.typography.titleSmall,
            color = MeenaTextWhite
        )

        OutlinedTextField(
            value = newSymbol,
            onValueChange = { newSymbol = it },
            label = { Text(stringResource(R.string.finance_symbol_label), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MeenaSurface,
                unfocusedContainerColor = MeenaSurface,
                focusedTextColor = MeenaTextWhite,
                unfocusedTextColor = MeenaTextWhite
            ),
            shape = RoundedCornerShape(0.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
        ) {
            OutlinedTextField(
                value = newShares,
                onValueChange = { newShares = it },
                label = { Text(stringResource(R.string.finance_units_label), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MeenaSurface,
                    unfocusedContainerColor = MeenaSurface,
                    focusedTextColor = MeenaTextWhite,
                    unfocusedTextColor = MeenaTextWhite
                ),
                shape = RoundedCornerShape(0.dp)
            )

            OutlinedTextField(
                value = newAvgCost,
                onValueChange = { newAvgCost = it },
                label = { Text(stringResource(R.string.finance_cost_label), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MeenaSurface,
                    unfocusedContainerColor = MeenaSurface,
                    focusedTextColor = MeenaTextWhite,
                    unfocusedTextColor = MeenaTextWhite
                ),
                shape = RoundedCornerShape(0.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
        ) {
            OutlinedTextField(
                value = newPrice,
                onValueChange = { newPrice = it },
                label = { Text(stringResource(R.string.finance_price_label), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MeenaSurface,
                    unfocusedContainerColor = MeenaSurface,
                    focusedTextColor = MeenaTextWhite,
                    unfocusedTextColor = MeenaTextWhite
                ),
                shape = RoundedCornerShape(0.dp)
            )

            OutlinedTextField(
                value = newGroup,
                onValueChange = { newGroup = it },
                label = { Text(stringResource(R.string.finance_account_label), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MeenaSurface,
                    unfocusedContainerColor = MeenaSurface,
                    focusedTextColor = MeenaTextWhite,
                    unfocusedTextColor = MeenaTextWhite
                ),
                shape = RoundedCornerShape(0.dp)
            )
        }

        my.hana.meena.ui.components.MetroButton(
            onClick = {
                val shares = newShares.toDoubleOrNull() ?: 0.0
                val cost = newAvgCost.toDoubleOrNull() ?: 0.0
                // No price typed: leave it empty (0) for the sheet to fill, rather than pretending it equals the cost.
                val price = newPrice.toDoubleOrNull() ?: 0.0
                if (newSymbol.isNotBlank() && shares > 0.0) {
                    FinanceRepository.addHolding(
                        context,
                        my.hana.meena.data.finance.FinanceHolding(
                            symbol = newSymbol.trim().uppercase(),
                            name = newSymbol.trim().uppercase(),
                            shares = shares,
                            averageCost = cost,
                            currentPrice = price,
                            currency = settingsState.currencyCode,
                            groupName = newGroup.trim().ifBlank { "portfolio" }
                        )
                    )
                    newSymbol = ""
                    newShares = ""
                    newAvgCost = ""
                    newPrice = ""
                }
            },
            containerColor = my.hana.meena.theme.MeenaAccentFill,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.finance_add_button), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
        }

        Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))

        // 2. Google Sheets, optional: live prices for exchanges Sheets supports (not Bursa).
        Text(
            text = stringResource(R.string.finance_sheet_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.finance_sheet_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )

        OutlinedTextField(
            value = sheetUrlInput,
            onValueChange = { sheetUrlInput = it },
            label = { Text(stringResource(R.string.finance_sheet_link), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MeenaSurface,
                unfocusedContainerColor = MeenaSurface,
                focusedTextColor = MeenaTextWhite,
                unfocusedTextColor = MeenaTextWhite,
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                unfocusedIndicatorColor = MeenaBorder
            ),
            shape = RoundedCornerShape(0.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
        ) {
            my.hana.meena.ui.components.MetroButton(
                onClick = {
                    FinanceRepository.setSheetUrl(context, sheetUrlInput)
                },
                containerColor = my.hana.meena.theme.MeenaAccentFill,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.finance_sheet_save), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
            }

            if (sheetUrlInput.isNotBlank()) {
                my.hana.meena.ui.components.MetroButton(
                    onClick = {
                        sheetUrlInput = ""
                        FinanceRepository.setSheetUrl(context, "")
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(stringResource(R.string.finance_sheet_unlink), style = MaterialTheme.typography.labelSmall, color = MeenaTextWhite)
                }
            }
        }

        Text(
            text = stringResource(R.string.finance_delay_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
        SettingLinkRow(
            title = stringResource(R.string.finance_guide_title),
            status = stringResource(R.string.finance_guide_status),
            onClick = onOpenGuide
        )
    }
}

@Composable
private fun HealthAccountSettings(
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit
) {
    val context = LocalContext.current
    val availability = remember { HealthRepository.getHealthConnectAvailability(context) }
    val installedApps = remember { HealthRepository.getInstalledFitnessApps(context) }

    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
        Text(
            text = stringResource(R.string.health_connect_notice),
            style = MaterialTheme.typography.bodyMedium,
            color = MeenaTextMuted
        )

        val statusText = when (availability) {
            HealthConnectAvailability.AVAILABLE -> stringResource(R.string.health_status_ready)
            HealthConnectAvailability.UPDATE_REQUIRED -> stringResource(R.string.health_status_update)
            HealthConnectAvailability.NOT_INSTALLED -> stringResource(R.string.health_status_missing)
            HealthConnectAvailability.NOT_SUPPORTED -> stringResource(R.string.health_status_unsupported)
        }

        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = if (availability == HealthConnectAvailability.AVAILABLE) MeenaProfitGreen else MeenaSolarAmber
        )

        my.hana.meena.ui.components.MetroButton(
            onClick = {
                if (availability == HealthConnectAvailability.AVAILABLE) {
                    HealthRepository.openHealthConnectSettings(context)
                } else {
                    HealthRepository.openHealthConnectPlayStore(context)
                }
            },
            containerColor = my.hana.meena.theme.MeenaAccentFill,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(if (availability == HealthConnectAvailability.AVAILABLE) R.string.health_manage_permissions else R.string.health_install_app),
                style = MaterialTheme.typography.labelSmall,
                color = my.hana.meena.theme.MeenaOnAccent
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(stringResource(R.string.health_goals_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        SettingSegmentedRow(
            title = stringResource(R.string.health_step_goal_title),
            options = listOf(
                "6000" to "6,000",
                "8000" to "8,000",
                "10000" to "10,000",
                "12000" to "12,000",
                "15000" to "15,000"
            ),
            selectedKey = settingsState.stepGoal.toString(),
            onSelectKey = { key ->
                val goal = key.toIntOrNull() ?: 10000
                onUpdate { it.copy(stepGoal = goal) }
                HealthRepository.refreshTelemetry(context, settingsState.copy(stepGoal = goal))
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(stringResource(R.string.health_companion_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (installedApps.isNotEmpty()) {
            val appOptions = listOf("" to stringResource(R.string.health_companion_auto)) + installedApps.map { it.packageName to it.displayName }
            SettingSegmentedRow(
                title = stringResource(R.string.health_companion_pick),
                options = appOptions,
                selectedKey = settingsState.healthCompanionPackage,
                onSelectKey = { pkg ->
                    val appName = installedApps.find { it.packageName == pkg }?.displayName ?: ""
                    onUpdate { it.copy(healthCompanionPackage = pkg, healthCompanionName = appName) }
                    HealthRepository.refreshTelemetry(context, settingsState.copy(healthCompanionPackage = pkg, healthCompanionName = appName))
                }
            )
        }

        my.hana.meena.ui.components.MetroButton(
            onClick = {
                HealthRepository.openFitnessApp(context, settingsState.healthCompanionPackage)
            },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.health_open_companion), style = MaterialTheme.typography.labelSmall, color = MeenaTextWhite)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(stringResource(R.string.air_quality_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.air_quality_source),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
        my.hana.meena.ui.components.MetroButton(
            onClick = {
                HealthRepository.openAirQualityDetails(context)
            },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.air_quality_open), style = MaterialTheme.typography.labelSmall, color = MeenaTextWhite)
        }
    }
}

@Composable
private fun CalendarAccountSettings(
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit
) {
    val context = LocalContext.current
    val hasPerm = my.hana.meena.data.system.DeviceCalendarRepository.hasCalendarPermission(context)
    val availableCalendars = remember(hasPerm) {
        if (hasPerm) my.hana.meena.data.system.DeviceCalendarRepository.getAvailableCalendars(context)
        else emptyList()
    }

    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
        Text(
            text = stringResource(R.string.calendar_page_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MeenaTextMuted
        )

        if (!hasPerm) {
            Text(
                text = stringResource(R.string.calendar_page_needs_access),
                style = MaterialTheme.typography.bodyMedium,
                color = MeenaTextWhite
            )
            my.hana.meena.ui.components.MetroButton(
                onClick = {
                    try {
                        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = android.net.Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                },
                containerColor = my.hana.meena.theme.MeenaAccentFill,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.calendar_turn_on), style = MaterialTheme.typography.labelSmall, color = my.hana.meena.theme.MeenaOnAccent)
            }
        } else {
            val dayChoices = listOf(1, 3, 7, 14)
            SettingSegmentedRow(
                title = stringResource(R.string.calendar_ahead_title),
                options = dayChoices.map { it.toString() to androidx.compose.ui.res.pluralStringResource(R.plurals.calendar_days_count, it, it) },
                selectedKey = settingsState.calendarDaysAhead.toString(),
                onSelectKey = { key -> key.toIntOrNull()?.let { days -> onUpdate { it.copy(calendarDaysAhead = days) } } }
            )

            SettingToggleRow(
                title = stringResource(R.string.calendar_all_day_title),
                subtitle = stringResource(R.string.calendar_all_day_hint),
                checked = settingsState.calendarShowAllDay,
                onCheckedChange = { checked -> onUpdate { it.copy(calendarShowAllDay = checked) } }
            )

            Column {
                Text(stringResource(R.string.calendar_list_title), style = MaterialTheme.typography.bodyMedium, color = MeenaTextWhite)
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                if (availableCalendars.isEmpty()) {
                    Text(
                        text = stringResource(R.string.calendar_list_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                        availableCalendars.forEach { cal ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
                            ) {
                                val swatchColor = if (cal.color != 0) Color(cal.color) else MaterialTheme.colorScheme.primary
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(swatchColor)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cal.displayName.lowercase(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MeenaTextWhite
                                    )
                                    if (cal.accountName.isNotBlank()) {
                                        Text(
                                            text = cal.accountName.lowercase(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MeenaTextMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            my.hana.meena.ui.components.MetroButton(
                onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW).setData(android.provider.CalendarContract.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        try {
                            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                },
                containerColor = MeenaSurface,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.calendar_open_app), style = MaterialTheme.typography.labelSmall, color = MeenaTextWhite)
            }
        }
    }
}

@Composable
private fun NewsFeedManager(
    currentFeeds: List<String>,
    nsfwFeeds: List<String>,
    onUpdateFeeds: (List<String>) -> Unit,
    onUpdateNsfw: (List<String>) -> Unit
) {
    var newFeedUrl by remember { mutableStateOf("") }
    var addProblem by remember { mutableStateOf<String?>(null) }
    var feedToRemove by remember { mutableStateOf<String?>(null) }
    val statuses by NewsRssRepository.feedStatuses.collectAsState()
    // Settings can open before the news page has ever loaded; make sure the saved feeds are the ones checked.
    LaunchedEffect(Unit) { NewsRssRepository.updateFeeds(currentFeeds) }
    val shownFeeds = NewsRssRepository.effectiveFeeds(currentFeeds)
    val usingDefaults = currentFeeds.isEmpty()
    val presetFeeds = listOf(
        "techcrunch" to "https://techcrunch.com/feed/",
        "hacker news" to "https://news.ycombinator.com/rss",
        "bbc news" to "https://feeds.bbci.co.uk/news/rss.xml",
        "the verge" to "https://www.theverge.com/rss/index.xml",
        "reuters" to "https://www.rss.reuters.com/news/world",
        "al jazeera" to "https://www.aljazeera.com/xml/rss/all.xml",
        "amanz" to NewsRssRepository.AMANZ_FEED_URL,
        "the star" to "https://www.thestar.com.my/rss/news/nation",
        "malaysiakini" to "https://www.malaysiakini.com/rss/en/news.rss"
    )
    val httpsOnly = stringResource(R.string.news_feeds_https_only)
    val alreadyThere = stringResource(R.string.news_feeds_already_added)

    feedToRemove?.let { url ->
        MetroDialog(
            title = stringResource(R.string.news_feeds_remove_title),
            message = stringResource(R.string.news_feeds_remove_question, NewsRssRepository.sourceNameFor(url).lowercase()),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                onUpdateFeeds(shownFeeds - url)
                feedToRemove = null
            },
            onDismiss = { feedToRemove = null }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
    ) {
        Text(
            text = stringResource(if (usingDefaults) R.string.news_feeds_using_defaults else R.string.news_feeds_yours),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        shownFeeds.forEach { url ->
            val status = statuses.firstOrNull { it.url == url }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = NewsRssRepository.sourceNameFor(url).lowercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MeenaTextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            status == null -> stringResource(R.string.news_feeds_not_checked)
                            status.problem != null -> stringResource(R.string.news_feeds_problem, status.problem)
                            else -> androidx.compose.ui.res.pluralStringResource(
                                R.plurals.news_feeds_ok,
                                status.articleCount,
                                status.articleCount,
                                my.hana.meena.ui.widgets.updatedAgoText(status.checkedAt)
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status?.problem != null) MaterialTheme.colorScheme.error else MeenaTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = url.removePrefix("https://").lowercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.news_feeds_remove),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable { feedToRemove = url }
                        .padding(start = my.hana.meena.theme.MeenaSpacing.m, top = my.hana.meena.theme.MeenaSpacing.m, bottom = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
        }
        if (usingDefaults) {
            Text(
                text = stringResource(R.string.news_feeds_defaults_note),
                style = MaterialTheme.typography.bodySmall,
                color = MeenaTextMuted
            )
        }

        Text(
            text = stringResource(R.string.news_nsfw_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.l)
        )
        Text(
            text = stringResource(R.string.news_nsfw_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MeenaTextMuted
        )
        shownFeeds.forEach { url ->
            SettingToggleRow(
                title = NewsRssRepository.sourceNameFor(url).lowercase(),
                subtitle = stringResource(if (url in nsfwFeeds) R.string.news_nsfw_on else R.string.news_nsfw_off),
                checked = url in nsfwFeeds,
                onCheckedChange = { on -> onUpdateNsfw(if (on) (nsfwFeeds + url).distinct() else nsfwFeeds - url) }
            )
        }

        Text(
            text = stringResource(R.string.news_feeds_add_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.l)
        )
        OutlinedTextField(
            value = newFeedUrl,
            onValueChange = {
                newFeedUrl = it
                addProblem = null
            },
            placeholder = { Text(stringResource(R.string.news_feed_url_hint), color = MeenaTextMuted, fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(0.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MeenaBlack,
                unfocusedContainerColor = MeenaBlack,
                focusedTextColor = MeenaTextWhite,
                unfocusedTextColor = MeenaTextWhite,
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                unfocusedIndicatorColor = MeenaBorder
            )
        )
        addProblem?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Text(
            text = stringResource(R.string.news_feeds_add),
            style = MaterialTheme.typography.labelSmall,
            color = if (newFeedUrl.isNotBlank()) MaterialTheme.colorScheme.primary else MeenaTextMuted,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .metroClickable(enabled = newFeedUrl.isNotBlank()) {
                    val trimmed = newFeedUrl.trim()
                    addProblem = when {
                        !trimmed.startsWith("https://", ignoreCase = true) -> httpsOnly
                        trimmed in shownFeeds -> alreadyThere
                        else -> null
                    }
                    if (addProblem == null) {
                        onUpdateFeeds(shownFeeds + trimmed)
                        newFeedUrl = ""
                    }
                }
                .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
        )

        val available = presetFeeds.filter { it.second !in shownFeeds }
        if (available.isNotEmpty()) {
            Text(
                text = stringResource(R.string.news_feeds_suggested),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.l)
            )
            available.forEach { (label, url) ->
                Text(
                    text = stringResource(R.string.news_feeds_add_named, label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextWhite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onUpdateFeeds(shownFeeds + url) }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
        }
    }
}

private fun reorderWidget(settings: MeenaUserSettings, widgetId: String, direction: Int): MeenaUserSettings {
    val configs = settings.widgetConfigs.toMutableMap()
    val todayIds = configs.entries
        .filter { it.value.hubId == "today" && it.value.isEnabled }
        .sortedBy { it.value.position }
        .map { it.key }
        .toMutableList()
    val idx = todayIds.indexOf(widgetId)
    if (idx < 0) return settings
    val newIdx = (idx + direction).coerceIn(0, todayIds.size - 1)
    if (newIdx == idx) return settings
    todayIds.removeAt(idx)
    todayIds.add(newIdx, widgetId)
    todayIds.forEachIndexed { i, id -> configs[id] = configs.getValue(id).copy(position = i) }
    return settings.copy(widgetConfigs = configs)
}

@Composable
fun MetroSubPageHeader(
    parentTitle: String,
    pageTitle: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
    ) {
        // Parent pivot name as a small accent link (Zune HD), no arrow symbol (Meena UI rule 7)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .metroClickable(onClick = onBack)
                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
        ) {
            Text(
                text = parentTitle.lowercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp
            )
        }
        Text(
            text = pageTitle.lowercase(),
            style = MaterialTheme.typography.displayLarge,
            color = MeenaTextWhite,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.continuum(continuumTitleKey(pageTitle))
        )
    }
}

/** A settings row and the page it opens share their title, so the title flies between them. */
private fun continuumTitleKey(title: String) = "settings-title:" + title.lowercase()

@Composable
private fun SolatZonePicker(
    currentZone: String,
    onSelectZone: (String) -> Unit
) {
    val zones = listOf("" to stringResource(R.string.settings_solat_auto)) +
        my.hana.meena.data.system.JakimSolatRepository.AVAILABLE_ZONES.map {
            it.code to stringResource(R.string.settings_status_pair, it.code.lowercase(), it.name.lowercase())
        }

    SettingSegmentedRow(
        title = stringResource(R.string.solat_zone_title),
        options = zones,
        selectedKey = zones.firstOrNull { it.first.equals(currentZone, ignoreCase = true) }?.first ?: currentZone,
        onSelectKey = onSelectZone
    )
}

@Composable
private fun DateTimeSettings(
    settingsState: MeenaUserSettings,
    onUpdate: ((MeenaUserSettings) -> MeenaUserSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
        Text(
            text = stringResource(R.string.datetime_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MeenaTextMuted
        )

        SettingToggleRow(
            title = stringResource(R.string.datetime_24h_title),
            subtitle = stringResource(R.string.datetime_24h_hint),
            checked = settingsState.is24HourFormat,
            onCheckedChange = { onUpdate { it.copy(is24HourFormat = it.is24HourFormat.not()) } }
        )

        SettingToggleRow(
            title = stringResource(R.string.datetime_seconds_title),
            subtitle = stringResource(R.string.datetime_seconds_hint),
            checked = settingsState.showClockSeconds,
            onCheckedChange = { onUpdate { it.copy(showClockSeconds = it.showClockSeconds.not()) } }
        )

        val patterns = listOf(
            MeenaUserSettings.DEFAULT_DATE_PATTERN,
            "EEE, d MMM yyyy",
            "d MMMM yyyy",
            "yyyy-MM-dd",
            "d MMM"
        )
        val today = remember { java.util.Date() }
        SettingSegmentedRow(
            title = stringResource(R.string.datetime_pattern_title),
            subtitle = stringResource(R.string.datetime_pattern_hint),
            options = patterns.map { pattern ->
                pattern to (runCatching {
                    java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(today).lowercase()
                }.getOrNull() ?: pattern)
            },
            selectedKey = settingsState.dateFormatPattern,
            onSelectKey = { pattern -> onUpdate { it.copy(dateFormatPattern = pattern) } }
        )

        SettingToggleRow(
            title = stringResource(R.string.datetime_hijri_title),
            subtitle = stringResource(R.string.datetime_hijri_hint),
            checked = settingsState.showHijriDate,
            onCheckedChange = { onUpdate { it.copy(showHijriDate = it.showHijriDate.not()) } }
        )

        if (settingsState.showHijriDate) {
            SettingSegmentedRow(
                title = stringResource(R.string.datetime_hijri_offset_title),
                subtitle = stringResource(R.string.datetime_hijri_offset_hint),
                options = (-2..2).map { offset ->
                    offset.toString() to when {
                        offset < 0 -> androidx.compose.ui.res.pluralStringResource(R.plurals.datetime_hijri_earlier, -offset, -offset)
                        offset > 0 -> androidx.compose.ui.res.pluralStringResource(R.plurals.datetime_hijri_later, offset, offset)
                        else -> stringResource(R.string.datetime_hijri_offset_none)
                    }
                },
                selectedKey = settingsState.hijriDayOffset.toString(),
                onSelectKey = { key -> key.toIntOrNull()?.let { offset -> onUpdate { it.copy(hijriDayOffset = offset) } } }
            )
        }
    }
}


