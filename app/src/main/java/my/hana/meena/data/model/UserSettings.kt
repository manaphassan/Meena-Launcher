package my.hana.meena.data.model

import kotlinx.serialization.Serializable

private val accountPin = Regex("account:[a-zA-Z0-9_-]+")

internal fun validMoneyPins(pins: Map<String, String>) = pins.filter { (id, size) ->
    (id == "available" || id == "spending" || id == "budget" || id == "review" || accountPin.matches(id)) &&
        (size == "small" || size == "medium" || size == "wide")
}

@Serializable
data class WidgetConfig(
    val hubId: String,
    val position: Int,
    val isCollapsed: Boolean = false,
    val maxLinesOrItems: Int = 5,
    val refreshMinutes: Int = 15,
    val isEnabled: Boolean = true,
    val customSettings: Map<String, String> = emptyMap()
)

@Serializable
data class MeenaUserSettings(
    val language: String = "en",
    val isStatusBarHidden: Boolean = false,
    val isLeftHanded: Boolean = false,
    val isReducedMotion: Boolean = false,
    val defaultHubIndex: Int = 0,
    val isHapticEnabled: Boolean = true,
    val baseTheme: String = "dark", // "dark", "light"
    val accentHex: String = "#00A4EF", // Meena Cyan default
    
    val fontScalePercent: Int = 100,
    
    val wallpaperUri: String? = null,
    val wallpaperDimPercent: Int = 60,
    
    val isMonochromeFavourites: Boolean = true,
    /** Tile backgrounds use each app's dominant colour instead of the accent. */
    val colorfulTiles: Boolean = false,
    /** Tiles show the wallpaper through them, tinted by the accent or app colour. WP8.1 style. */
    val transparentTiles: Boolean = false,
    /** Smaller favourite tiles: 4 per row instead of 3, icon only. */
    val smallFavouriteTiles: Boolean = false,
    /** Show the digital business card on the today page. */
    val showBusinessCard: Boolean = false,
    /** Business card fields — edited in settings, shown on today, encoded as vCard QR. */
    val cardName: String = "",
    val cardTitle: String = "",
    val cardCompany: String = "",
    val cardEmail: String = "",
    val cardPhone: String = "",
    val cardWebsite: String = "",
    /** Optional custom HTML template for the card design. */
    val cardHtml: String = "",
    /** Quick action button IDs shown at the bottom of today. */
    val quickActionIds: List<String> = listOf("phone", "messages", "email", "camera", "calculator"),
    val iconPack: String = "", // icon pack app id; empty = system icons
    /** Favourite tiles flip to show counts, the next event or alarm. */
    val liveTiles: Boolean = true,
    /** Live tiles may show who a chat is from (never the message itself). */
    val liveTileNames: Boolean = true,
    /** Title at the top of the home pages; empty hides it. See [HomeTitle]. */
    val homeTitle: String = HomeTitle.DEFAULT,
    /** Optional financial tile IDs and sizes. Never persist amounts or account labels here. */
    val moneyTiles: Map<String, String> = emptyMap(),
    val pinnedAppIds: List<String> = emptyList(),
    /** Favourite slots shown two cells wide (single apps and shortcuts only). */
    val wideFavouriteIds: List<String> = emptyList(),
    /** Favourite slots shown as a full-width 2×2 large tile at the top of the widget. */
    val largeFavouriteIds: List<String> = emptyList(),
    /** Android widget IDs Meena hosts on today, in order. See [my.hana.meena.data.system.AppWidgetRepository]. */
    val hostedWidgetIds: List<Int> = emptyList(),
    /** Height in dp the person dragged each hosted widget to, by widget ID. */
    val hostedWidgetHeights: Map<String, Int> = emptyMap(),
    /** How the apps page is laid out: see [AppsSort]. */
    val appsSortMode: String = AppsSort.AZ,
    val solatZone: String = "",
    val newsFeeds: List<String> = emptyList(),
    /** Feeds marked nsfw in news settings; their pictures are blurred. */
    val nsfwFeeds: List<String> = emptyList(),
    val widgetConfigs: Map<String, WidgetConfig> = defaultWidgetMap(),
    // Calendar settings
    val calendarDaysAhead: Int = 7,
    val calendarShowAllDay: Boolean = true,
    // Date & Time settings
    val is24HourFormat: Boolean = true,
    val dateFormatPattern: String = DEFAULT_DATE_PATTERN,
    val showClockSeconds: Boolean = false,
    val showHijriDate: Boolean = true,
    val hijriDayOffset: Int = 0,
    // Finance privacy
    val showFinanceAmounts: Boolean = true,
    // Health Connect & Companion settings
    val stepGoal: Int = 10000,
    val sleepHoursGoal: Float = 8.0f,
    val healthCompanionPackage: String = "",
    val healthCompanionName: String = "",
    // First-run permission onboarding
    val hasCompletedFirstRunSetup: Boolean = false,
    /** True once the person answered "make meena your home app?", so it is asked only once. */
    val homePromptAnswered: Boolean = false,
    /** Widgets show up to 3 lines (or items) when on, up to 5 when off. See [widgetLines]. */
    val shortWidgets: Boolean = true,
    /** Shaking the phone hides chats, email, alerts, notes and money until shaken again. */
    val shakeToHide: Boolean = true,
    /** Double tap an empty spot on a home page to lock the phone. Needs Android's device admin okay. */
    val doubleTapToLock: Boolean = false,
    /** ISO currency code for API calls (USD, EUR, MYR, etc). */
    val currencyCode: String = "MYR",
    /** Display symbol shown next to amounts (rm, $, \u20ac, \u00a3, etc). */
    val currencySymbol: String = "rm",
    /** Metals and coins on the markets widget, as Frankfurter codes (XAU, BTC), in the person's order. */
    val marketTickers: List<String> = my.hana.meena.data.finance.Markets.DEFAULT_TICKERS,
    /** Currencies in the exchange rates table, as ISO codes, in the person's order. */
    val rateCurrencies: List<String> = my.hana.meena.data.finance.Markets.DEFAULT_RATES,
    /** Bumped when a one-time Today layout change is applied, so it never runs twice. */
    val layoutRevision: Int = 0,
    /** Pages shown in the panorama; today and apps are always on and cannot be hidden. */
    val enabledHubs: Set<String> = setOf("today", "inbox", "news", "money", "apps")
) {
    /** Paper is for e-ink screens, where animation smears, so it always moves calmly. */
    val reducedMotion: Boolean get() = isReducedMotion || baseTheme == "paper"

    /** How many lines or items a widget shows before its title is tapped. */
    val widgetLines: Int get() = if (shortWidgets) SHORT_LINES else LONG_LINES

    fun migrate(): MeenaUserSettings {
        val updatedConfigs = widgetConfigs.toMutableMap()
        var changed = false

        // Ensure all default widgets exist
        defaultWidgetMap().forEach { (key, defaultConfig) ->
            if (!updatedConfigs.containsKey(key)) {
                updatedConfigs[key] = defaultConfig
                changed = true
            }
        }

        // Drop widgets that no longer exist
        if (updatedConfigs.keys.retainAll(defaultWidgetMap().keys)) {
            changed = true
        }

        // Migrate legacy hubIds
        updatedConfigs.forEach { (key, config) ->
            val targetHubId = when {
                key == "widget-conversations" || key == "widget-notifications" -> {
                    if (config.hubId == "start" || config.hubId == "today") "inbox" else config.hubId
                }
                config.hubId == "start" || config.hubId == "agenda" || config.hubId == "health" -> "today"
                config.hubId == "finance" -> "money"
                else -> config.hubId
            }
            if (targetHubId != config.hubId) {
                updatedConfigs[key] = config.copy(hubId = targetHubId)
                changed = true
            }
        }

        val clampedDefaultHubIndex = defaultHubIndex.coerceIn(0, 4)
        if (clampedDefaultHubIndex != defaultHubIndex) {
            changed = true
        }

        // Malaysian English: the old default "friday, november 13" becomes "friday, 13 november".
        val datePattern = if (dateFormatPattern == OLD_DEFAULT_DATE_PATTERN) DEFAULT_DATE_PATTERN else dateFormatPattern
        if (datePattern != dateFormatPattern) {
            changed = true
        }

        val feeds = newsFeeds.map { if (it in LEGACY_AMANZ_FEEDS) AMANZ_FEED else it }.distinct()
        val nsfw = nsfwFeeds.map { if (it in LEGACY_AMANZ_FEEDS) AMANZ_FEED else it }.distinct()
        if (feeds != newsFeeds || nsfw != nsfwFeeds) {
            changed = true
        }

        // Revision 1 (Nov 2026): favourites sit right under the clock, so an app is one tap away
        // with no scroll. Moved once; any later order the user picks is kept.
        var revision = layoutRevision
        if (revision < FAVOURITES_FIRST_REVISION) {
            moveFavouritesUnderClock(updatedConfigs)
            revision = FAVOURITES_FIRST_REVISION
            changed = true
        }
        // Revision 2 (Nov 2026): the inbox gets an email section between chats and alerts.
        if (revision < EMAIL_SECTION_REVISION) {
            placeEmailBetweenChatsAndAlerts(updatedConfigs)
            revision = EMAIL_SECTION_REVISION
            changed = true
        }
        // Revision 3 (Nov 2026): the money page opens with the markets chart.
        if (revision < MARKETS_FIRST_REVISION) {
            moveMarketsToTop(updatedConfigs)
            revision = MARKETS_FIRST_REVISION
            changed = true
        }
        // Revision 4 (Nov 2026): kijang emas sits right under markets.
        if (revision < KIJANG_EMAS_REVISION) {
            placeKijangEmasUnderMarkets(updatedConfigs)
            revision = KIJANG_EMAS_REVISION
            changed = true
        }
        // Revision 5 (Dec 2026): page on/off toggle introduced.
        if (revision < PAGES_TOGGLE_REVISION) {
            revision = PAGES_TOGGLE_REVISION
            changed = true
        }
        // Revision 6 (Dec 2026): auto-detect currency from phone locale.
        var detectedCode = currencyCode
        var detectedSymbol = currencySymbol
        if (revision < CURRENCY_AUTO_DETECT_REVISION && currencyCode == "MYR") {
            val detected = LocaleCurrency.detect()
            detectedCode = detected.code
            detectedSymbol = detected.symbol
            revision = CURRENCY_AUTO_DETECT_REVISION
            changed = true
        } else if (revision < CURRENCY_AUTO_DETECT_REVISION) {
            revision = CURRENCY_AUTO_DETECT_REVISION
            changed = true
        }

        // Safety guardrail: locked pages can never be hidden regardless of saved state.
        var fixedHubs = enabledHubs
        if (!LOCKED_HUBS.all { it in fixedHubs }) {
            fixedHubs = fixedHubs + LOCKED_HUBS
            changed = true
        }

        val pins = validMoneyPins(moneyTiles)
        return if (changed || pins != moneyTiles) {
            copy(
                moneyTiles = pins,
                widgetConfigs = updatedConfigs,
                defaultHubIndex = clampedDefaultHubIndex,
                dateFormatPattern = datePattern,
                newsFeeds = feeds,
                nsfwFeeds = nsfw,
                layoutRevision = revision,
                enabledHubs = fixedHubs,
                currencyCode = detectedCode,
                currencySymbol = detectedSymbol
            )
        } else {
            this
        }
    }

    private fun moveFavouritesUnderClock(configs: MutableMap<String, WidgetConfig>) {
        val favourites = configs[FAVOURITES_ID] ?: return
        val clock = configs[CLOCK_ID] ?: return
        if (favourites.hubId != clock.hubId) return
        val order = configs.filterValues { it.hubId == clock.hubId }
            .entries.sortedBy { it.value.position }.map { it.key }
            .filter { it != FAVOURITES_ID }.toMutableList()
        order.add(order.indexOf(CLOCK_ID) + 1, FAVOURITES_ID)
        order.forEachIndexed { index, id -> configs[id] = configs.getValue(id).copy(position = index) }
    }

    private fun placeEmailBetweenChatsAndAlerts(configs: MutableMap<String, WidgetConfig>) {
        val email = configs[EMAIL_ID] ?: return
        val alerts = configs[ALERTS_ID] ?: return
        if (email.hubId != alerts.hubId) return
        val order = configs.filterValues { it.hubId == alerts.hubId }
            .entries.sortedBy { it.value.position }.map { it.key }
            .filter { it != EMAIL_ID }.toMutableList()
        order.add(order.indexOf(ALERTS_ID), EMAIL_ID)
        order.forEachIndexed { index, id -> configs[id] = configs.getValue(id).copy(position = index) }
    }

    private fun moveMarketsToTop(configs: MutableMap<String, WidgetConfig>) {
        val markets = configs[MARKETS_ID] ?: return
        val order = configs.filterValues { it.hubId == markets.hubId }
            .entries.sortedBy { it.value.position }.map { it.key }
            .filter { it != MARKETS_ID }.toMutableList()
        order.add(0, MARKETS_ID)
        order.forEachIndexed { index, id -> configs[id] = configs.getValue(id).copy(position = index) }
    }

    private fun placeKijangEmasUnderMarkets(configs: MutableMap<String, WidgetConfig>) {
        val kijang = configs[KIJANG_EMAS_ID] ?: return
        val markets = configs[MARKETS_ID] ?: return
        if (kijang.hubId != markets.hubId) return
        val order = configs.filterValues { it.hubId == markets.hubId }
            .entries.sortedBy { it.value.position }.map { it.key }
            .filter { it != KIJANG_EMAS_ID }.toMutableList()
        order.add(order.indexOf(MARKETS_ID) + 1, KIJANG_EMAS_ID)
        order.forEachIndexed { index, id -> configs[id] = configs.getValue(id).copy(position = index) }
    }

    /**
     * Puts every widget back in the story order of [defaultWidgetMap], keeping which ones are on,
     * which page each is on and its own settings. Only runs when the user asks for it.
     */
    fun withStoryOrder(): MeenaUserSettings {
        val defaults = defaultWidgetMap()
        return copy(widgetConfigs = widgetConfigs.mapValues { (id, config) ->
            defaults[id]?.let { config.copy(position = it.position) } ?: config
        })
    }

    companion object {
        const val FAVOURITES_FIRST_REVISION = 1
        const val EMAIL_SECTION_REVISION = 2
        const val MARKETS_FIRST_REVISION = 3
        const val KIJANG_EMAS_REVISION = 4
        const val PAGES_TOGGLE_REVISION = 5
        const val CURRENCY_AUTO_DETECT_REVISION = 6
        /** Pages that cannot be turned off. */
        val LOCKED_HUBS = setOf("today", "apps")
        /** Canonical order of all panorama pages. */
        val ALL_HUBS = listOf("today", "inbox", "news", "money", "apps")
        const val SHORT_LINES = 3
        const val LONG_LINES = 5
        private const val FAVOURITES_ID = "widget-favourites"
        private const val CLOCK_ID = "widget-clock-weather"
        private const val EMAIL_ID = "widget-email"
        private const val ALERTS_ID = "widget-notifications"
        private const val MARKETS_ID = "widget-markets"
        private const val KIJANG_EMAS_ID = "widget-kijang-emas"
        /** The US-style date the app used to default to; moved to Malaysian English (day before month). */
        const val OLD_DEFAULT_DATE_PATTERN = "EEEE, MMMM d"
        const val DEFAULT_DATE_PATTERN = "EEEE, d MMMM"
        /** Must match NewsRssRepository.AMANZ_FEED_URL. Amanz's own feed (amanz.my/feed/ redirects here). */
        const val AMANZ_FEED = "https://cms.amanz.my/feed/"
        /** Google News' copy of Amanz, used while the real feed showed a bot check; now only a fallback. */
        const val AMANZ_GOOGLE_NEWS_FEED = "https://news.google.com/rss/search?q=site:amanz.my&hl=ms-MY&gl=MY&ceid=MY:ms"
        /**
         * Saved Amanz addresses that are moved to [AMANZ_FEED]: the home page (not a feed) and the Google
         * News copy. Real feed addresses the user typed, such as amanz.my/feed, are left as they are.
         */
        val LEGACY_AMANZ_FEEDS = setOf(
            "https://amanz.my", "https://amanz.my/", "https://www.amanz.my", "https://www.amanz.my/",
            AMANZ_GOOGLE_NEWS_FEED
        )

        /**
         * Today reads as a story, top to bottom: now (time, weather, what's next), your apps, the
         * sky for the next few days, your week, prayer times, then the optional extras:
         * notes, month, your body, your gadgets, around you, something to read.
         */
        fun defaultWidgetMap(): Map<String, WidgetConfig> = mapOf(
            "widget-clock-weather" to WidgetConfig("today", 0, isEnabled = true),
            "widget-briefing" to WidgetConfig("today", 1, isEnabled = true),
            "widget-favourites" to WidgetConfig("today", 2, maxLinesOrItems = 8, isEnabled = true),
            "widget-weather-forecast" to WidgetConfig("today", 2, isEnabled = true),
            "widget-calendar" to WidgetConfig("today", 3, isEnabled = true),
            "widget-solat" to WidgetConfig("today", 4, isEnabled = true),
            "widget-frequent-apps" to WidgetConfig("today", 5, maxLinesOrItems = 8, isEnabled = false),
            "widget-notes" to WidgetConfig("today", 6, isEnabled = false),
            "widget-health-telemetry" to WidgetConfig("today", 8, isEnabled = false),
            "widget-health-device" to WidgetConfig("today", 9, isEnabled = false),
            "widget-bluetooth-devices" to WidgetConfig("today", 10, isEnabled = false),
            "widget-device-telemetry" to WidgetConfig("today", 11, isEnabled = false),
            "widget-screen-time" to WidgetConfig("today", 12, isEnabled = false),
            "widget-map-radar" to WidgetConfig("today", 13, isEnabled = false),
            "widget-scanner" to WidgetConfig("today", 15, isEnabled = false),
            "widget-app-widgets" to WidgetConfig("today", 16, isEnabled = false),
            "widget-games" to WidgetConfig("today", 17, isEnabled = false),
            "widget-people" to WidgetConfig("today", 18, isEnabled = false),

            // Inbox Hub (chats, email, alerts / notification stream)
            "widget-music-player" to WidgetConfig("inbox", 0, isEnabled = true),
            "widget-conversations" to WidgetConfig("inbox", 1, maxLinesOrItems = 5, isEnabled = true),
            "widget-email" to WidgetConfig("inbox", 2, maxLinesOrItems = 5, isEnabled = true),
            "widget-notifications" to WidgetConfig("inbox", 3, maxLinesOrItems = 5, isEnabled = true),

            // News Hub
            "widget-news-feed" to WidgetConfig("news", 0, isEnabled = true),

            // Money Hub (markets, portfolio & watchlist, exchange rates, spending)
            "widget-markets" to WidgetConfig("money", 0, isEnabled = true),
            "widget-finance-charts" to WidgetConfig("money", 1, isEnabled = true),
            "widget-exchange-rates" to WidgetConfig("money", 2, isEnabled = true),
            "widget-spending-summary" to WidgetConfig("money", 4, isEnabled = false)
        )
    }
}

