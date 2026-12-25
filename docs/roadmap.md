# Meena roadmap and milestones

Status on 25 December 2026. Plan of record: [`meena-ui-fix-plan.md`](meena-ui-fix-plan.md) (milestones, phases, decisions) and [`meena-ui-fix-plan-v2.md`](meena-ui-fix-plan-v2.md) (UI score phases). What shipped: [`CHANGELOG.md`](../CHANGELOG.md).

## Where we are

**1.1.2 (17)** targets GitHub distribution. See [release checks](../tasks/todo.md) and [changes and upgrade notes](../CHANGELOG.md). Google Play is a separate rollout.

## Previous builds

**Version 0.6.0** (7 December 2026). Built on Fedora, tested on a TECNO KL8 (Android 14).
**Blocked on:** a personal Google Play developer account (owner; on hold for now, 16 Nov 2026).

**New in 0.6.0:**
- **Multi-period spending:** day, week, month and year views with pivot tabs, prev/next navigation, adaptive metrics and trend charts.
- **Spending budgets:** monthly limit per category with progress bars.
- **Delete and recategorise transactions:** tap for actions, long-press to delete.
- **CSV export:** export spending as csv alongside json.
- **Date headers:** transaction history grouped by date.
- **Recurring detection:** merchants across 2+ months flagged, fixed vs variable spending.
- **Collapsible money sections:** tap markets, holdings or exchange rates to fold. persists.
- **Threaded conversations:** inbox grouped by app.
- "chats" → "conversations". targetSdk 36→37. 10 dead strings removed.
- Full backup to a file, permissions page, health detail page, compass and gyroscope check on nearby.
- Natural briefing copy, weather detail follows a worse daily forecast, full-bleed contact tiles.
- New upload key on Fedora. 356 unit tests, 0 failed. Lint: 4 warnings.

| Check | Result (8 Dec 2026, 0.6.0) |
|---|---|
| Unit tests | 356 live, 0 failed |
| Lint | 0 errors, 4 warnings |
| Compiler warnings | 3 (pre-existing) |
| Release build | Signed with new upload key |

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

1. **Play developer account** (owner; on hold for now). Then Play App Signing with the upload key (`/home/l51/keys/meena-upload.jks`; generated 7 Dec 2026 after the Windows disk was reformatted to Fedora).
2. **Internal test**, then **closed test**: 12 testers opted in for 14 continuous days (personal account rule). Tester guide: https://manaphassan.github.io/Meena-Launcher/tester-guide/
3. **Task test** with 5 people to measure UI area 4. The [comparison plan](task-test-plan.md) awaits owner approval; [no results recorded yet](task-test-results.csv).
4. **Play Console forms:** Data safety (answers in `play-store-compliance.md`), financial features declaration (check how the crypto and gold prices are answered), Health Connect declaration, content rating, target audience 13+.
5. **Production**, staged rollout 10 to 20%.

## Open decisions (owner)

| # | Question | Notes |
|---|---|---|
| 1 | Bank Negara API terms | Owner said yes to reading them in a browser (16 Nov); the agent still can't open the portal. Tell the agent if they ask for attribution or set limits, so the widget can follow them |
| 2 | Task test comparison | Proposed: AIO Launcher (A) against Meena (B) on the Sony SO-02J; fallback: the Sony's own home screen. See `task-test-plan.md` |
| 3 | Stock search inside Meena (Google sign-in to write the sheet) | Needs a new library, a Cloud setup and possibly Google review; not planned unless approved |

## Implemented

- Transparent favourite tiles are optional and off by default.
- Today builds the briefing from available data using `BriefingEngine`.
- The People mosaic shows contact photos on Today when the user grants access. The owner approved `READ_CONTACTS` on 2 Dec 2026.

- In 0.2.3 (20 Nov 2026), light and paper themes gained a white wallpaper fade for readability, settings buttons gained scale and tilt without ripple, and portfolio edits began loading saved holdings first even when settings opens before Money.

## Fixed decisions (D13–D15, 2 Dec 2026)

| # | Decision |
|---|---|
| D13 | Spending is a persistent monthly tracker with auto-categorisation and chart analysis. Unlimited history, exportable as JSON. |
| D14 | WhatsApp/Telegram contact shortcuts show per-contact unread counts and live faces, not the whole app's. Works for all chat apps. |
| D15 | Wikipedia widget removed. |

## Verification (25 Dec 2026)
- Debug builds passed. Unit tests: 459 live and 459 demo, no failures or skips. A 15,000-record spending history split into two JSON parts and restored with all records intact.
- TECNO KL8, isolated demo QA: all 39 Android tests passed in 60.639 seconds after the reader and rollback cleanup. This included navigation and a failed finance write followed by a successful retry through `applyBackup`.
- After cleanup, a separate Android document-picker test saved and read back a 7,930,547-byte CSV and an 8,974,892-byte JSON file. All 8,500 synthetic transactions matched after JSON import and encrypted storage reload. This tested the picker and storage directly, not the launcher’s export buttons.
- The signed 1.1.2 APK updated the public 1.1.1 installation on the TECNO KL8 in place. The original install date and default home were preserved. Home resumed with no Meena crash in the startup log.
- Live debug lint: 0 errors, 7 version notices. The three compass plural warnings are resolved. Gradle, plugin and dependency updates require owner approval.

## Backlog (not scheduled)

- Repeat navigation and backup recovery checks on a second device.
- The nearby map was said to flash black for about 0.15 s when it opens (since 0.2.0). A frame-by-frame screen recording on the TECNO (dark theme, 20 Nov 2026) found no flash over content: the new page is plain black for about 0.3 s until the map draws. Not changed; check again on the light theme or the Sony if it is still seen.
- Sparklines for stocks. Kept in the backlog (owner, 20 Nov 2026), for exchanges Sheets can fetch such as NASDAQ; Bursa can't be fetched by Sheets. Google's help says `GOOGLEFINANCE` history "cannot be downloaded or accessed via the Sheets API or Apps Script"; whether the CSV export Meena reads carries it is unverified [S].

## Won't do

- "malaysia top 5" on the money page (owner, 16 Nov 2026).

- Yahoo Finance: no official finance API on developer.yahoo.com, and its terms bar this use; scraping is against the plan.
- Gmail API, paid quote APIs, `QUERY_ALL_PACKAGES`, background location.
- Luno API for coin prices: its terms (section 19) bar passing on its market data without Luno's written consent.
- Free stock APIs (Twelve Data, Finnhub, Massive, Marketstack): their free tiers don't allow one shared key in a public app. Details in `meena-ui-fix-plan.md`, 5.3.
- Google ML Kit for the scanner: it sends usage data to Google ([data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)). ZXing is used instead.
- Wikipedia widget: removed in 0.4.0 (decision D15, 2 Dec 2026). Does not serve the family/work companion focus.
