<p align="center">
  <img src="store/logo/meena-logo.svg" width="96" height="96" alt="Meena logo: a solid white pixel m on a blue square">
</p>

<h1 align="center">Meena</h1>

<p align="center">your daily companion launcher. inspired by windows phone.</p>

<p align="center">
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4.21-purple.svg?style=flat-square&logo=kotlin" alt="Kotlin 2.4.21"></a>
  <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack_Compose-2026.09-green.svg?style=flat-square&logo=jetpackcompose" alt="Jetpack Compose 2026.09"></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-7.0%20to%2016-blue.svg?style=flat-square&logo=android" alt="Android 7.0 to 16"></a>
  <img src="https://img.shields.io/badge/version-1.1.2-black.svg?style=flat-square" alt="Version 1.1.2">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-black.svg?style=flat-square" alt="Apache 2.0"></a>
</p>

<p align="center">
  <a href="https://github.com/manaphassan/Meena-Launcher/releases/latest"><strong>download the apk</strong></a> · <a href="https://manaphassan.github.io/Meena-Launcher/">website</a> · <a href="https://manaphassan.github.io/Meena-Launcher/privacy-policy/">privacy policy</a>
</p>

---

## what is meena

meena is a free android launcher that turns your phone into a daily companion. no ads, no accounts, no tracking. everything stays on your phone.

**live tiles** show real information: unread counts, the next meeting, what's playing, who messaged you. tiles flip and peek like windows phone, in sizes from small to large.

**a briefing** reads your calendar, weather, steps and spending, then writes you a short story: *"morning. 3 events today. 28 degrees, partly cloudy. standup in 28m."*

**Money → today tiles** lets you pin available funds, spending, monthly budget, review or individual accounts. Select small, medium, wide or off, then save. Wide spending includes a seven-day chart. Review appears only when entries need attention. Account amounts are estimates or last-entered snapshots, never live bank readings. Hide amounts or use the privacy veil to hide financial tiles. Hiding the Money hub also hides its tiles.

**estimated available** in Money starts with each account’s last entered amount. It is not a live bank balance. Use **add account** for a bank, e-wallet, cash, savings, investment cash or credit card. Only confirmed movements recorded after that account’s last confirmation affect the estimate. Included accounts are totalled separately by currency. Card payments increase debt; repayments reduce it. Card debt and credit never count as available funds.

Tap an account → **confirm balance** to see its breakdown, enter the actual balance and review the difference. Saving adds a dated confirmation without creating spending or replacing the original opening record. **Undo last confirmation** recalculates from the previous amount. Unassigned alerts and missing notifications can make estimates incomplete. With Spending off, only saved amounts are shown. Accounts and confirmations are encrypted on this phone, are not in manual backups, and are erased on uninstall.

**money movements** appears in Money when Spending is on. Edit an account and choose **banking app** to suggest it for future alerts. Link only one account per app. Recognised incoming credits and reloads are recorded only for linked apps in the configured spending currency. Tap an entry to check the source and destination. **Confirm transfer** removes the debit from spending without deleting either alert; **undo link** restores it. Matched alerts must have the same amount and currency within 30 minutes. Matching is a suggestion, not proof. For old records, verify the currency yourself. This does not move money or update your opening amounts.

**spending tracker** recognises outgoing payments in supported English and Malay bank alerts. It can miss payments and is not a bank statement. Tap today, this month, a chart point or a category in **money → spending** to see the recorded entries. **Next chart** cycles through seven days, six months, top categories and configured category budgets. Live tiles rotate automatically unless motion is reduced.

**find transactions** in Money → Spending searches the local history by merchant, bank, amount, category or confirmed account. Combine filters for source, type, review status and an inclusive date range. Tap a top merchant in spending details to see its entries for that period.

**spending csv** lists the recorded currency after each amount. `unknown` means no currency was recorded. group rows by currency before adding them up.

**monthly budget** sets a repeating overall limit for the selected currency. Category limits are separate for each currency. Older limits without a currency stay saved but inactive: select the right currency, open the category and save its limit to activate it. The daily allowance divides remaining funds by the days left including today and rounds down. The forecast projects spending at the current pace; it is not a recorded payment. Spending totals and budgets omit known foreign currencies. Older payments without a currency count toward the selected currency.

In **money → spending**, open **review entries** to check suspicious labels and possible duplicates across all dates. **Keep** dismisses an individual warning; **exclude** leaves the entry in the JSON backup but out of totals and CSV. Use **excluded entries → restore entry** to count it again. Check both times and sources against your statement. **Confirm duplicate** excludes the selected entry from totals and CSV, but keeps both records in encrypted storage and JSON backups. **Keep both** dismisses the suggestion without changing totals. Expand a reviewed entry in the full list to **undo review**. Older builds ignore review decisions and can count both entries.

**five themes**: dark (pure black), charcoal (dark grey), midnight (deep navy), light, paper (for e-ink). ten accent colours from the original windows phone palette. transparent tiles that show your wallpaper through.

---

## features

| page | what's on it |
|---|---|
| **today** | clock, weather, briefing, favourite tiles (unlimited, mixed sizes), prayer times, calendar with sub-page, health, notes, games, people mosaic, screen time, quick actions |
| **inbox** | now playing with controls, chats, email, alerts from notifications, swipe to dismiss, inline reply |
| **news** | rss feeds you pick, with pictures and a reader view |
| **money** | markets chart, exchange rates, portfolio from google sheets, spending glance with daily bars, monthly trends and category shares |
| **apps** | search, letter index, sort by name or category, notification badges, icon packs |

### meena core

Open **apps → tools** or type into Apps search. Try `battery`, `storage`, `unused`, `notes`, `theme`, `125 + 48`, `15% off 200`, `120 split 4`, `10 km to miles` or `10 usd to myr`. Currency results depend on the rates selected in Money and show the source date. Only the configured currency list, not the calculation or the search text, is used for rate requests. Calculation history lasts until the calculator closes.

Calculator, available from Today or Apps, keeps full calculation precision for follow-up operations. Displayed and copied results use up to eight decimal places for arithmetic, four for units and the currency’s usual decimal places for money. Tiny nonzero results retain significant digits. Enter an amount then tap **tax**, **discount** or **split** and supply the rate or people count. **Choose units** offers compatible pairs, including ringgit/sen, square feet, square metres, acres, hectares and litres. Save a pair to reuse it without saving the amount.

Phone health compares local battery readings from the last three hours when available. It does not estimate battery wear. **Storage → review large files** compares only the files you select using Android’s picker. Meena reads their names and reported sizes, not their contents. Nothing is deleted. App review separates 30-day and 90-day records from missing history; system apps are excluded from inactivity suggestions. Without usage access, review uses launches recorded by Meena only.

Notes supports search, pinned checklists and archiving. Removing a note on Today now archives it. Restore it from **archived notes** or undo the most recent edit in the current session. Use **notes → export notes** for a separate JSON backup, including the archive. The file is not encrypted. Keep it private. Import merges rather than replacing existing notes. Existing encrypted notes are read without rewriting on load; after an edit the new format is not readable by 1.0.1. Export before switching builds.

### highlights

- **per-contact tiles** — pin your wife's whatsapp chat; see only her messages and photo
- **people mosaic** — contact photos shuffle every 5 seconds like the windows phone people tile
- **business card** — fill in your details, meena generates a vcard qr code anyone can scan
- **custom html card** — paste your own html to design the card your way
- **widget reorder** — long-press any widget header on today to move it up or down
- **quick actions** — pick 5 from 8 options (phone, messages, email, camera, calculator, scanner, flashlight, settings)
- **briefing engine** — birthday detection, rain warning, focus time, evening summary
- **onboarding wizard** — theme + accent picker on first launch

---

## privacy

- no ads, no accounts, no analytics
- notes, spending and holdings encrypted with android keystore
- weather uses approximate location (~1 km), never precise
- notification text, health data and balances stay on the phone
- backup is a json file you control. if the full backup exceeds 8 MiB, save the backup without transactions, then open **money → spending → export as json**. save every numbered file (up to 16 MiB each). restore the main backup and each spending file through **settings → system → backup and restore → import a backup**. transactions merge by id. spending json includes incoming alerts and movement links, but not account names or opening amounts. older versions can count transfers and credits as spending. csv is for spreadsheets, not restore. keep these unencrypted files private.

full details: [privacy policy](docs/privacy-policy.md)

---

## design language: meena ui

- **type and space, not boxes.** hierarchy from size and spacing. no cards, borders or shadows.
- **square corners.** no rounded shapes.
- **real or nothing.** every widget shows real data, or says it needs setup.
- **lowercase, short, plain.** all text in plain words.
- **press feedback** is scale and tilt, not a ripple.

authentic windows phone motion: turnstile page transitions, panoramic parallax headers, continuum shared-element animations, live tile flip and peek.

---

## install

download the latest published `Meena-*.apk` from [releases](https://github.com/manaphassan/Meena-Launcher/releases/latest) and open it on your phone (android 7.0+, arm). pick meena as your home app when asked.

**Upgrading from the public 0.2.5 release?** The signing certificate changed after that release. Android will not install current releases over it. Uninstalling clears local data. Keep the old app installed until you have verified a backup of anything you need. Older backups may not include all data. Keep exported JSON private; it is not encrypted.

not on google play yet — coming january 2027.

---

## build from source

android studio, jdk 17, android sdk 37.

```bash
./gradlew assembleLiveDebug          # debug build
./gradlew testDebugUnitTest :app:testDemoDebugUnitTest  # live and demo unit tests
./gradlew assembleLiveRelease        # release apk (needs keystore.properties)
```

| flavour | what it is |
|---|---|
| `live` | the real app |
| `demo` | installs alongside as `my.hana.meena.demo` |

---

## tech

- **kotlin 2.4.21** with jetpack compose (bom 2026.09.00)
- single activity, stateflow, coroutines
- datastore + keystore encryption for secrets
- okhttp + streaming xml for feeds
- health connect for steps, sleep, heart rate
- camerax + zxing for the qr scanner
- canvas charts (donut, line) with no chart library
- min sdk 24, target sdk 37, arm only

---

## documents

| document | what |
|---|---|
| [changelog](CHANGELOG.md) | what each version added |
| [roadmap](docs/roadmap.md) | where meena is, what's next |
| [play store listing](docs/play-store-listing.md) | store description and screenshot captions |
| [data safety](docs/play-store-compliance.md) | play console answers |
| [privacy policy](docs/privacy-policy.md) | every service and what it receives |

---

## support

questions and bugs: harussani@outlook.my, or [open an issue](https://github.com/manaphassan/Meena-Launcher/issues).

if meena is useful to you: [paypal.me/manaphassan](https://paypal.me/manaphassan)

---

## licence

apache licence 2.0. see [LICENSE](LICENSE).
