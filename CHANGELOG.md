# Changelog

All notable changes to Meena. Dates are when the work landed on `main`.
Versions follow `versionName` in `app/build.gradle.kts`.

## 1.2.0-rc2 (19) — unreleased

- Repeated imports of older spending backups no longer double-count payments when timestamp IDs collide in a different order. Existing duplicates are not removed.
- Hide financial amounts if saved settings cannot be read. The privacy veil now blocks portfolio actions and dismisses pending confirmations.
- Keep account names visible on both tile faces when amounts are shown. Long account labels and balances can wrap, narrow charts have larger touch targets, and spending history identifies the active period without relying on colour.
- Testing only. Performance and manual accessibility checks remain open.

## 1.2.0-rc1 (18) — unreleased

- Review spending, search transactions, set monthly budgets and pin optional financial tiles on Today.
- Record encrypted manual accounts and reconcile estimated balances using confirmed payments and transfers. Account records are not included in manual backups.
- Settings reset keeps hidden financial amounts hidden and does not delete account records.
- Spending CSV adds a final `currency` column. Payments without a recorded currency use `unknown`.
- Testing only: use synthetic records.

## 1.1.2 (25 December 2026)

- Portfolio edits run off the main thread. Failed saves keep the previous holdings and sheet link, and late responses from an old sheet no longer replace the current state.
- If a restore fails during a write, Meena tries to undo earlier changes and warns if recovery is incomplete. Settings closes after a successful restore.
- General backups are limited to 8 MiB. For larger histories, save the backup without transactions, then export spending as numbered JSON files of up to 16 MiB each. Import the main backup and each part separately. CSV is for spreadsheets only. Keep all exports private.
- Compass readings use singular and plural units. No new permissions, dependencies or data migration. Install over 1.1.1 without uninstalling.

## 1.1.1 (24 December 2026)

- Clock seconds refresh only the visible clock. Time-based briefing, forecast, alarm and favourite updates now follow minute boundaries. The briefing refreshes its spending day at midnight.
- The optional sun path keeps its moving position with a steady halo instead of continuously redrawing a pulse.
- Install over 1.1.0. No new permissions or data migration.

## 1.1.0 (24 December 2026) — Meena Core

- Open Apps → Tools for phone health, storage review, app usage filters, calculator, conversions and notes. Search Apps for tools and settings or enter a calculation.
- Review only files you choose, by name and size. Android still handles storage management and app removal.
- Search, pin, archive, restore and undo note edits. Existing encrypted notes are read without rewriting on launch. Editing or importing saves the new format, which 1.0.1 cannot read. Export notes separately from settings and keep plaintext JSON private.
- Fixed stale edits, decimal cancellation and follow-up calculations. No additional app permissions or dependencies.

## 1.0.1 (24 December 2026)

- Nearby on Today keeps the map and distance rings without continuously animating them. Open the detailed map for the radar pulse. Hidden maps stop pulsing, and discarded map views release their resources.
- Phone readings refresh every 30 seconds and briefing screen time every minute while active, off the UI thread, even when the clock shows seconds.
- No new permissions or data migration. Install over 1.0.0 without uninstalling.

## 1.0.0 (23 December 2026)

**Upgrade notice:** the public 0.2.5 APK uses an older signing certificate. It cannot be updated in place with this build. Do not uninstall until you have verified that any data you need can be recovered.

- Preserve legacy zero-value spending records and distinguish purchases that shared an old timestamp ID. Ask before restoring a backup without its invalid sheet link.

- Simplified Metro settings with a direct section picker, responsive quick panel and larger clock.
- Added temporary Focus on Today, group jumps in Apps, a lead story and reading progress in News, and a compact-screen music layout.
- Coordinated tile transitions and bounded list entrances. The home weather icon now settles after one cycle.
- Added a Money privacy action and fixed year-end weeks, historical averages, budget editing and CSV quoting.
- New installs start with spending tracking off. Recognized outgoing notifications are checked against the selected currency. Existing records are not converted.
- Validate backup sections before writing and protect unreadable spending storage. A failed write during restore can still leave earlier sections restored.

## 0.6.0 (7 December 2026)

Spending overhaul, collapsible money sections, threaded conversations. New upload key (fedora reformat). Installs fresh: new signing key, version code 12.

### New
- **multi-period spending:** day, week, month and year views with pivot tabs and prev/next navigation.
- **spending budgets:** set a monthly limit per category. progress bars show remaining or over-budget.
- **delete and recategorise transactions:** tap a transaction for actions, long-press to delete.
- **csv export:** export spending as csv alongside the existing json export.
- **date headers in transaction history:** transactions grouped by date with headers.
- **recurring transaction detection:** merchants that appear across 2+ months flagged as recurring, with fixed vs variable spending breakdown.
- **collapsible money sections:** tap markets, holdings or exchange rates title to fold. state persists.
- **threaded conversations:** inbox conversations grouped by app (whatsapp, telegram, etc.) with app headers.
- **full backup:** "save a backup" writes one file with settings, spending, budgets, holdings and the sheet link. import restores all of it, and old settings-only backups still work.
- **permissions page:** settings, connections, permissions lists everything meena can use, on or off, with one tap to turn each on.
- **health detail page:** tap "more" on health for steps, distance, calories, heart rate, sleep and air quality.
- **compass check:** on nearby, "check compass" shows calibration, magnetic field strength and whether the gyroscope reacts, with a figure 8 guide.
- **recurring spending in the detail page:** fixed vs variable bar and the top recurring merchants.

### Changed
- "chats" renamed to "conversations" throughout the inbox.
- prayer zone auto-detect improved: friendlier message while finding the zone from location.
- metric tile labels (hourly average, forecast this week, etc.) now come from string resources.
- targetSdk bumped from 36 to 37.
- 10 dead strings removed. all spending labels wired to strings.xml.
- delete confirmation shows a toast ("transaction removed").
- categories without a budget show "no budget set" with a tap target to set one.
- briefing reads naturally: today's birthdays only, each once; "good evening" until 11pm; the evening sums the day in one line. the afternoon says where most spending went.
- weather detail: the sky and a "thunderstorm expected today" line follow the day's forecast when it is worse than right now. the day's high and low are shown.
- prayer zone: retries the location when it is allowed but the zone isn't known yet.
- contact shortcut tiles fill the whole tile, with no circle crop or white frame, and are drawn sharper.
- live tiles: the flip has a small scale dip, timing is a bit slower, and unread counts bounce when they change.

### Privacy and build
- new upload keystore generated on fedora (old windows key lost to reformat).
- 356 unit tests, 0 failed.
- lint: 0 errors, 4 warnings (newer dep versions, need approval).

## 0.5.1 (2 December 2026)

Copy and tone refresh + worldwide currency support. Installs over 0.5.0: same signing key, version code 11.

### New
- **currency picker:** 28 currencies in settings, connections, money. changes both the display symbol and the api base currency.
- **currency auto-detect:** on first run, meena picks your currency from your phone's locale.
- **international spending tracker:** regex matches 30+ currency symbols. bank allowlist expanded from 14 malaysian apps to 36 apps covering us, uk, au, sg, and international payment apps.
- **international default feeds:** out-of-box news feeds are techcrunch and hacker news. suggested feeds include bbc, reuters, the verge, al jazeera.

### Changed
- all user-facing strings rewritten in a casual, worldwide-friendly tone. developer jargon replaced with plain words.
- "widget" renamed to "section", "portfolio" to "holdings", "companion app" to "fitness app" throughout.
- play store listing, tester guide and privacy policy refreshed to match.
- 19 unused strings removed. 1 unused font removed.
- maker credit updated to manaphassan.

### Dependencies
- agp 9.0.1 to 9.5.3, kotlin 2.3.20 to 2.4.21, compose bom 2026.03.01 to 2026.09.00
- okhttp 4.12.0 to 5.5.1, lifecycle 2.10.0 to 2.11.1, navigation3 1.0.1 to 1.2.2
- camerax 1.4.1 to 1.7.0, datastore 1.1.2 to 1.3.0, gradle 9.1.0 to 9.9.3
- compilesdk 36 to 37. all deprecated api warnings fixed. compiler warnings: 0.

## 0.5.0 (2 December 2026)

Installs over 0.4.0: same signing key, version code 10.

### New
- **Spending charts:** category donut chart and 6-month trend line chart, drawn with Compose Canvas. No chart library needed.
- **Spending inline chart:** mini 6-month bar trend on the money page between the monthly total and category breakdown.
- **Rain warning:** the briefing says "rain expected today. bring an umbrella" when the forecast has rain, storm or drizzle.
- **Spending toast:** when a bank notification is tracked, shows "rm 25.40 at grab food tracked" so you know it works.
- **Flashlight quick action:** wired to the camera torch. 8 quick action options: phone, messages, email, camera, calculator, scanner, flashlight, settings.
- **Widget reorder on today:** long-press any widget header to show up / down / done buttons. Tap to swap with a neighbour.
- **Charcoal theme:** sophisticated dark grey between pure black and midnight navy.
- **Onboarding wizard:** 3-step first-run: pick theme, pick accent, start.
- **Business card with vCard QR:** fill in your details in settings, meena generates a QR code anyone can scan to save your contact. Custom HTML template support.
- **Quick action customisation:** pick up to 5 buttons from 8 options in settings.
- **About page redesigned:** hero section, feature list, privacy promise, github link, open source details.

### Changed
- Settings group labels upgraded from labelSmall to headlineSmall for proper Metro hierarchy.
- Notification counts use derivedStateOf to reduce unnecessary recompositions.
- Data safety form updated for contacts, spending persistence, business card fields.

### Privacy and build
- No new libraries. Flashlight uses the existing camera2 torch API.
- 320 unit tests, 0 failed.

## 0.4.0 (2 December 2026)

Installs over 0.3.0: same signing key, version code 9.

### New
- **Unified WP8-style tile grid:** large (2 by 2), wide (2 by 1), and normal (1 by 1) tiles flow together in one grid with uniform gaps, exactly like Windows Phone 8. Large tiles sit inline with other tiles instead of in a separate section above them.
- **Unlimited favourite tiles:** the old cap of 12 tiles and 3 rows is removed. Pin as many apps as you like; the grid scrolls with the page.
- **Midnight theme:** a deep navy background with blue-tinted surfaces, like Windows 10 dark mode. Settings, personalize, theme, tap midnight.
- **Inbox accent stripe:** each notification row has a 3dp accent-coloured left indicator, like the Windows Phone Action Center. Notification icons are 40dp (up from 36).
- **Interactive live tiles:** calendar tiles show a big date number and day name ("2 / tuesday, december") that cycles with the next event. Wide and large tiles cycle through individual notification previews (sender plus text). Conversations are excluded for privacy.
- **Per-contact shortcut tiles:** pin a WhatsApp or Telegram conversation as a favourite. The tile shows only that person's unread count and live tile faces, not the whole app's. Works for all chat apps.
- **Spending tracker upgraded:** transactions are now saved to encrypted storage and survive restarts. Each transaction is auto-categorised (food, transport, shopping, transfer, bills, other) by merchant name. Monthly summaries with category breakdown and top merchants are computed automatically. Export all transactions as JSON from the spending widget.
- **Wide tile fallback:** a wide or large tile that cannot fit at its requested size in the grid degrades to 1 by 1 instead of disappearing.

### Removed
- **Wikipedia widget** removed (decision D15). The widget config is cleaned up automatically on the next launch.

### Changed
- Live tile faces for wide and large tiles now include the sender and text of recent non-chat notifications, cycling through up to 2 previews.
- Live tile faces use wide content for large (2 by 2) tiles, not just wide (2 by 1) tiles.
- The spending widget loads saved history on the money page instead of starting empty.

### Privacy and build
- No new permissions or libraries, and nothing new is sent.
- Spending transactions are encrypted with an Android Keystore key, same as notes and holdings.
- Unit tests: 313 live, 313 demo, 0 failed.

### Known gaps
- Monthly spending chart on the money page is not wired to the UI yet (data layer is ready).
- Google Sheets can't fetch Bursa Malaysia (`KLSE`) prices; type the price of Bursa holdings yourself.
- Not on Google Play yet.

## 0.2.5 (30 November 2026)

Installs over 0.2.4: same signing key, version code 7.

### Fixed
- **The calculator quick action now opens the calculator** on phones whose calculator can't be found the standard way, such as TECNO. Meena looks for an installed calculator and opens it directly; if there is none, it says so.

### Changed
- Swiping between pages no longer redraws the page titles from scratch on every frame.
- The page titles follow the real window size, so split screen lines them up correctly.

### Privacy and build
- No new permissions or libraries, and nothing new is sent.
- First UI tests: 24 tests on a TECNO KL8 cover the yes/no dialog, toggle rows, list pickers, the forecast in every widget state, and holding and dragging favourite tiles.
- Lint warnings down from 30 to 25 (the rest are version upgrades waiting for approval and launcher icon artwork).

### Known gaps
- Google Sheets can't fetch Bursa Malaysia (`KLSE`) prices; type the price of Bursa holdings yourself.
- Not on Google Play yet.

## 0.2.4 (20 November 2026)

Installs over 0.2.3: same signing key, version code 6.

### New
- **Move favourite tiles by dragging:** hold a tile and drag it; the tile under your finger dims, and letting go puts it there. Held without moving, the menu opens as before, and screen readers keep a long-press action for it.

### Changed
- **Money settings start with your holdings.** Google Sheets moved below them and is marked optional, for exchanges Sheets supports such as nasdaq. The guide says plainly that Bursa Malaysia prices can't come from Sheets.
- Counts read properly at one: "the next 1 day", "1 feed", "1 minute", "1 degree".

### Fixed
- The digital card link on today sat underneath the favourite tiles and opened when you tapped a gap between them. It now has its own line above the tiles.

### Privacy and build
- No new permissions or libraries, and nothing new is sent.
- Unused text, colours and images removed; lint warnings down from 166 to 30 (the rest are version upgrades waiting for approval, launcher icon artwork and Compose suggestions).
- Six one-off scripts from October removed from the repository.

### Known gaps
- Google Sheets can't fetch Bursa Malaysia (`KLSE`) prices; type the price of Bursa holdings yourself.
- Not on Google Play yet.

## 0.2.3 (20 November 2026)

Installs over 0.2.2: same signing key, version code 5.

### Fixed
- **Your holdings can't be wiped by settings any more.** Saved holdings were only read when the money page opened, so adding a holding or saving a sheet link in settings first (for example straight after a restart) could replace everything you had saved. Now nothing is saved until your saved holdings have been read, and money settings reads them itself.
- **Light and paper themes over a wallpaper:** the photo fades to white instead of black, just enough for dark text to read at 4.5:1.

### Changed
- Settings buttons press like the rest of Meena: they shrink and tilt, with no ripple.

### Privacy and build
- No new permissions or libraries, and nothing new is sent.

### Known gaps
- Google Sheets can't fetch Bursa Malaysia (`KLSE`) prices; type the price of Bursa holdings yourself.
- Not on Google Play yet.

## 0.2.2 (20 November 2026)

Installs over 0.2.1: same signing key, version code 4.

### New
- **Live faces on wide tiles:** two chat names, an email's sender and subject, an event's times and place, or how long until the alarm. One-cell tiles still flip. A music app's tile shows the song playing and its cover.
- **Coin holdings priced for you:** XRP, BTC, BCH and the other coins Frankfurter lists get a daily price in ringgit, with its date shown. Luno's `XBT` counts as bitcoin. If prices can't load, the last ones stay and the page says so; a price is never made up.

### Changed
- **Money page:** bigger section titles, holdings grouped by account with a subtotal for each, one line saying where prices come from, values level with their names, and even spacing. Holdings show as `ffb`, not `klse:ffb`.
- **Wallpaper:** bright photos are darkened on their own until faint text reads at 4.5:1. The dim setting is now the least it darkens. Light and paper themes keep the setting as it is.
- The inbox player shows the cover and a progress line.
- The page shows through the nearby map, and its roads and names stay visible over a wallpaper.
- Titles fly back properly when you leave a page.

### Fixed
- A blank or `#N/A` change in your sheet shows no change, instead of +0.0%.

### Privacy and build
- When you hold coins, Meena asks Frankfurter for their prices: only the coin codes, never how much you hold. The privacy policy covers this (updated 19 November 2026).
- No new permissions or libraries.

### Known gaps
- Google Sheets can't fetch Bursa Malaysia (`KLSE`) prices: `GOOGLEFINANCE` isn't licensed for that exchange. Type the price of Bursa holdings yourself; a tap opens the stock's Google Finance page.
- Not on Google Play yet.

## 0.2.1 (19 November 2026)

Installs over 0.2.0: same signing key, version code 3.

### New
- **Weather page** sits on a live sky drawn from the real readings: rain and snow fall as heavily as the forecast says and lean with the wind, clouds drift, storms flash, and clear skies show a turning sun or stars. Touch it: drops part around your finger, a tap ripples. Adds feels like, rain now, cloud, wind direction and the air quality band. Tap the temperature to switch units.
- **Wide tiles:** any single app or shortcut tile can be two cells wide, from its long-press menu.
- **App widgets:** drag the line under a widget to change its height.

### Changed
- Continuum: tap a settings row and its title flies up into the page's big title, and back on the way out. The music title in the inbox does the same into now playing. Off with less motion.
- Quick action icons are drawn and move while pressed; play and pause fold into each other, skip buttons lean.

### Privacy and build
- Weather now also reads wind direction and cloud cover from Open-Meteo, in the same request as before. Nothing new is sent.
- No new permissions or libraries.
- Debug builds show "debug" in the top right corner, so they can't be mistaken for a release.

## 0.2.0 (18 November 2026)

Installs over 0.1.0: same signing key, version code 2.

### New
- **Scanner** for QR codes and barcodes, read on the phone with ZXing. Tap to focus, pinch to zoom, and a light for dark places. Keeps up to 50 scans you save, encrypted. Off by default (settings, pages); asks for the camera when you first open it.
- **Favourite tiles:** up to 8 (was 6). Small tiles fit four to a row, icon only. Colourful tiles use each app's own icon colour. A tile can be an app shortcut, such as a chat with one person: pick one from the tile menu, or use "add shortcut" inside an app such as WhatsApp and say yes when Meena asks.
- **Screen time** on today: time on screen since midnight as an hour-by-hour bar chart, and the apps you used most, each with a bar for its share. Read from Android's own usage records, counting one app at a time so the total can't run past the clock. Turn on usage access for Meena when the widget asks.
- **App widgets** on today: put widgets from your other apps (a calendar, music, notes) on the today page. Apps that offer "add to home screen" for a widget can add it straight to Meena.
- **Notes:** start a line with `-` for a note, `*` for a task or `x` when it's done. Tap a task in an open note to tick it.
- **Inbox:** what's playing, with play, pause and skip; tap the track for a full now playing page with the album art, a huge title, a line to seek along and big controls. Alerts grouped by app; tap to see them all. Reply from the inbox when the app allows it. Pictures from notifications show as small previews. Each inbox widget shows its own number of items, up to 12.
- **Apps:** an a to z filter that shows one letter at a time.
- **Wallpaper** from your gallery, dimmed 40 to 90% so text stays easy to read.
- **Widget order:** move today's widgets up or down.
- Swipe down from the top of a page to open the quick panel.
- An optional link to the maker's digital card on today, and in about.

### Changed
- Settings has four tabs: personalize (now first, with quick switches), pages (with an on/off switch per widget), connections and about. Shake to hide moved to personalize; double tap to lock moved to about.
- Backups are restored from a file you pick, not from the clipboard.
- Sub-pages now turn like a door around the left edge: the old page turns away as the new one turns in, mirrored when going back. Group tiles tilt when pressed. The money text fields and the widget switches are square.
- Meena is described by its own brand, Meena UI, in the app and the store listing.
- Release builds are for ARM phones only (arm64-v8a and armeabi-v7a); x86 emulators can't install them. APK 3.98 MB, AAB 7.7 MB.

### Fixed
- Favourite tiles no longer disappear after an app is installed or removed.
- A large wallpaper photo no longer stalls the home screen: it is read in the background, at screen size.
- Today and apps do less work on each redraw.
- Shortcut tiles and notification pictures no longer call Android features that older versions don't have (found by lint).

### Privacy and build
- New: camera access, for the scanner only. Camera pictures are read in memory and never saved or sent. The camera is marked optional, so phones without one can still install Meena from Play.
- New: usage access (`PACKAGE_USAGE_STATS`) for screen time, which you turn on yourself in Android's settings, and the widget host permission (`BIND_APPWIDGET`), which Android never grants to Meena outright: it asks you before each new widget. Both approved by the owner on 18 November 2026.
- New libraries: CameraX 1.4.1 and ZXing core 3.5.4 (both Apache 2.0). Neither sends anything. An earlier draft used Google's ML Kit, which sends usage data to Google; it was replaced before release.
- R8 keep rules rewritten for kotlinx.serialization, OkHttp, CameraX and Health Connect.

### Known gaps
- Not yet seen running on the Sony SO-02J (Android 8.0): it installs, but Family Link blocked it during testing.
- On Android 7.0 and 7.1, apps can't add shortcuts or widgets to Meena themselves (that needs Android 8); pick them from Meena instead.
- Bursa stock prices still need your own Google Sheet, Bank Negara's API terms still haven't been read, and Meena is not on Google Play yet.

## 0.1.0 (16 November 2026): first public build

The first build published as a GitHub release, ahead of the Google Play closed test.
It replaces the October prototype tagged `v1.0.0`, which was never released.

### Pages
- **today:** clock, date and hijri date, with place, low and high, wind and next alarm. Weather with an animated icon and a 5-day forecast. Up to six favourite tiles, plus one tile that holds four small apps; live tiles show counts and the next event. Your week from the calendar, with what's next. JAKIM prayer times, with the zone picked from your location. Optional: notes (edit, list, reminder), month grid with week numbers, health from Health Connect, connected Bluetooth devices with battery, phone battery with charge speed and time left, a nearby map with 3 and 5 km rings, compass, qibla line and sun path, frequent apps, Wikipedia.
- **inbox:** chats, email and alerts from your notifications, grouped by app, with 24-hour times.
- **news:** RSS and Atom feeds you choose, with pictures, a reader view and a blur for feeds you mark.
- **money:**
  - markets: a year of gold, silver, bitcoin and ether on one chart, from Frankfurter's free daily prices; search and add other coins and metals.
  - kijang emas: Bank Negara Malaysia's coin prices, what you pay and what you get back.
  - exchange rates as a table with the day's change; add any of 161 currencies.
  - portfolio and watchlist from your own Google Sheet (template in `docs/finance-sheet.csv`); holdings may leave out cost or price.
  - spending picked up from bank alerts, on the phone only.
- **apps:** search, letter index, sort a to z, by category or by last used; icon packs.

### Settings and system
- Four pivots: pages, connections, personalize, system.
- Widget length: 3 or 5 lines per widget.
- Dark, light and paper themes; ten accents; custom home title.
- Shake to hide chats, email, alerts, notes and money.
- Double tap an empty spot to lock the phone (device admin, force-lock only, off by default).
- Asks once to become the home app.

### Privacy and build
- No ads, accounts or analytics. Backup and device transfer are off.
- Notes, holdings and the sheet link are encrypted with an Android Keystore key.
- Weather gets location rounded to about 1 km; map libraries are bundled.
- Release builds use R8 and a baseline profile, and are signed with the upload key.

### Known gaps
- Bursa stock prices need your own Google Sheet; there is no free stock source Meena may use in a public app.
- Bank Negara's API terms have not been read yet.
- Not on Google Play yet: waiting for a developer account.
