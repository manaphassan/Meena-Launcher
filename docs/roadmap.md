# Meena roadmap and milestones

Status on 2 December 2026. Plan of record: [`meena-ui-fix-plan.md`](meena-ui-fix-plan.md) (milestones, phases, decisions) and [`meena-ui-fix-plan-v2.md`](meena-ui-fix-plan-v2.md) (UI score phases). What shipped: [`CHANGELOG.md`](../CHANGELOG.md).

## Where we are

**Version 0.5.1** (2 December 2026). Built and tested on a TECNO KL8 (Android 14).
**Blocked on:** a personal Google Play developer account (owner; on hold for now, 16 Nov 2026).

**New in 0.5.1:**
- **Currency picker:** 28 currencies in settings, connections, money. Changes both the display symbol and the API base currency for all finance features.
- **Currency auto-detect:** on first run, meena picks your currency from your phone's locale. Malaysian users keep MYR; others get their local currency.
- **International spending tracker:** regex matches 30+ currency symbols. Bank allowlist expanded from 14 Malaysian apps to 36 apps (US, UK, AU, SG, international).
- **International default feeds:** TechCrunch and Hacker News out of the box. Suggested feeds include BBC, Reuters, The Verge, Al Jazeera.
- **Casual worldwide copy:** all user-facing strings, Play Store listing, tester guide and privacy policy rewritten.
- **All dependencies bumped:** AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.09.00, OkHttp 5.5.1, Gradle 9.9.3, compileSdk 37.
- **All deprecated API warnings fixed.** Compiler warnings: 0. Lint: 0 errors, 4 warnings (blocked on SDK 37.1).
- 19 unused strings removed, 1 unused font removed, jargon stripped throughout.

| Check | Result (2 Dec 2026, 0.5.1) |
|---|---|
| Unit tests | 321 live, 321 demo, 0 failed |
| Lint | 0 errors, 4 warnings |
| Compiler warnings | 0 |
| Release build | Signed with the upload key |

**New in 0.4.0:**
- **Unified WP8-style tile grid:** large, wide, and normal tiles flow together in one grid with uniform gaps. The old separate large-tile section is gone; `packGrid` places mixed sizes in reading order.
- **Unlimited favourite tiles:** the 12-tile / 3-row cap is removed. Pin as many as you like; the grid scrolls.
- **Midnight theme:** deep navy background (`#0D1B2A`), blue-tinted surfaces. All text passes WCAG 4.5:1.
- **Inbox accent stripe:** 3dp accent left indicator on each notification row; icons bumped to 40dp.
- **Interactive live tiles:** calendar tiles show a big date number + day name. Wide/large tiles cycle through individual notification previews (sender + text). Conversations excluded for privacy.
- **Per-contact shortcut tiles:** a pinned WhatsApp/Telegram conversation shows only that person's unread count and live faces, not the whole app's.
- **Spending tracker:** transactions persist encrypted, auto-categorised (food, transport, shopping, transfer, bills, other), monthly summaries computed, JSON export ready.
- **Wikipedia widget removed** (decision D15).
- **Wide tile fallback:** tiles that can't fit at requested size degrade to 1 by 1 instead of vanishing.

| Check | Result (2 Dec 2026, 0.5.0) |
|---|---|
| Unit tests | 320 live, 320 demo, 0 failed |
| UI tests | 24 on the TECNO KL8, 0 failed |
| Lint | 0 errors, 25 warnings |
| Release build | Signed with the upload key |

## Milestones

| Milestone | Contains | Status |
|---|---|---|
| **M1: closed-test build** | Foundation, widget framework, settings, Meena UI skin, solat, weather, calendar, news, apps, alerts, phone, copy, compliance | **Done in code.** Play closed test not started (no account) |
| **M2: money** | Portfolio, rates, quotes, Sheets bridge | **Done**, and extended: markets chart, ticker search, rates table, kijang emas |
| **M3: health + mail API** | Health Connect, air quality, Gmail API unread count | Health Connect and air quality **done**. Gmail API **dropped** (owner, 15 Nov); email comes from notifications |
| **M4: companion** | Unified tile grid, unlimited tiles, midnight theme, interactive live tiles, per-contact shortcuts, spending tracker, inbox accent stripe | **Done** (0.4.0, 2 Dec 2026) |

## Next (in order)

1. **Play developer account** (owner; on hold for now). Then Play App Signing with the existing upload key (`D:\HaNa_Innovation\keys\meena-upload.jks`).
2. **Internal test**, then **closed test**: 12 testers opted in for 14 continuous days (personal account rule). Tester guide: https://manaphassan.github.io/Meena-Launcher/tester-guide/
3. **Task test** (`task-test-plan.md`) with 5 people, to measure UI area 4. Proposed: AIO Launcher against Meena on the Sony; waiting for the owner's yes.
4. **Play Console forms:** Data safety (answers in `play-store-compliance.md`), financial features declaration (check how the crypto and gold prices are answered), Health Connect declaration, content rating, target audience 13+.
5. **Production**, staged rollout 10 to 20%.

## Open decisions (owner)

| # | Question | Notes |
|---|---|---|
| 1 | Bank Negara API terms | Owner said yes to reading them in a browser (16 Nov); the agent still can't open the portal. Tell the agent if they ask for attribution or set limits, so the widget can follow them |
| 2 | Task test comparison | Proposed: AIO Launcher (A) against Meena (B) on the Sony SO-02J; fallback: the Sony's own home screen. See `task-test-plan.md` |
| 3 | Stock search inside Meena (Google sign-in to write the sheet) | Needs a new library, a Cloud setup and possibly Google review; not planned unless approved |
| 4 | Transparent tiles | P0 on the companion roadmap; no approval needed (settings toggle, default off) |
| 5 | Briefing engine | P1; builds morning/evening story cards from existing data sources |
| 6 | People tile mosaic | Needs `READ_CONTACTS` permission approval |

Dropped: "malaysia top 5" on the money page (owner, 16 Nov 2026).
Done after 0.2.2, released in 0.2.3: light and paper themes fade the wallpaper to white so dark text reads (owner, 20 Nov 2026). Settings buttons have the Meena press (scale and tilt, no ripple). The holdings data-loss risk below is fixed.

## Fixed decisions (D13–D15, 2 Dec 2026)

| # | Decision |
|---|---|
| D13 | Spending is a persistent monthly tracker with auto-categorisation and chart analysis. Unlimited history, exportable as JSON. |
| D14 | WhatsApp/Telegram contact shortcuts show per-contact unread counts and live faces, not the whole app's. Works for all chat apps. |
| D15 | Wikipedia widget removed. |

## Backlog (not scheduled)

- **Fixed in 0.2.3 (20 Nov 2026):** saved holdings were only loaded when the money page opened, so adding a holding or saving a sheet link from settings first could save over the stored portfolio. Now nothing is saved until the saved copy has been read, and money settings reads it itself.
- Compose UI tests: 24 on the TECNO (30 Nov 2026, `connectedDemoDebugAndroidTest`, branch `phase/11-ui-tests`) for the yes/no dialog, toggle rows, list picker, forecast states, and holding and dragging favourite tiles. Still to cover: settings sub-pages and the home pager.
- Lint: 25 warnings left (30 Nov 2026, from 166). 20 are newer library, plugin and target SDK versions, which need the owner's approval; 5 ask for launcher icon artwork with padding.
- The nearby map was said to flash black for about 0.15 s when it opens (since 0.2.0). A frame-by-frame screen recording on the TECNO (dark theme, 20 Nov 2026) found no flash over content: the new page is plain black for about 0.3 s until the map draws. Not changed; check again on the light theme or the Sony if it is still seen.
- Sparklines for stocks. Kept in the backlog (owner, 20 Nov 2026), for exchanges Sheets can fetch such as NASDAQ; Bursa can't be fetched by Sheets. Google's help says `GOOGLEFINANCE` history "cannot be downloaded or accessed via the Sheets API or Apps Script"; whether the CSV export Meena reads carries it is unverified [S].

## Won't do

- Yahoo Finance: no official finance API on developer.yahoo.com, and its terms bar this use; scraping is against the plan.
- Gmail API, paid quote APIs, `QUERY_ALL_PACKAGES`, background location.
- Luno API for coin prices: its terms (section 19) bar passing on its market data without Luno's written consent.
- Free stock APIs (Twelve Data, Finnhub, Massive, Marketstack): their free tiers don't allow one shared key in a public app. Details in `meena-ui-fix-plan.md`, 5.3.
- Google ML Kit for the scanner: it sends usage data to Google ([data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)). ZXing is used instead.
- Wikipedia widget: removed in 0.4.0 (decision D15, 2 Dec 2026). Does not serve the family/work companion focus.
