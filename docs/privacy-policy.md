# Privacy Policy for Meena

**Effective Date:** 14 November 2026  
**Last Updated:** 25 December 2026 (estimated balances and confirmation history)
**Application:** Meena  
**Developer:** HaNa Innovation  
**Contact:** harussani@outlook.my  

---

## 1. how meena works

Meena is a personal Android launcher built around one idea: *your phone is your private space*.

Meena does not run its own servers or collect your data:
- **no tracking of any kind:** no analytics, no crash trackers, no ad identifiers, no tracking pixels.
- **no cloud databases:** no user databases, no login servers, no logging on our end.
- **everything stays on your phone:** notifications, bank alerts, calendar events and health stats are read on your device and never leave it.

### 1.1 services meena talks to
Meena connects directly to these services from your phone — it has no servers of its own. Each one only gets what's listed here (plus your IP address, which is part of any internet connection).

| Service | When | What it receives |
|---|---|---|
| a weather service (weather, rain outlook and air quality) | Weather or air quality widget is on | Coordinates rounded to about 1 km |
| a free map service | Map widget is on | The map area you are looking at, around your location. The map tools are built into the app, so nothing else is fetched to draw it. |
| JAKIM prayer times | Prayer times widget is on | Your prayer zone code |
| an exchange rate service (daily prices for metals and coins, and the list when you search to add something) | Rates or markets widget is on, you open the search, or your holdings include coins | Your base currency (ringgit) and which prices to look up, such as the codes of coins you hold (never how much you hold); nothing about you |
| Bank Negara Malaysia Open API (Kijang Emas prices) | Kijang emas widget is on | A request for this month's prices; nothing about you |
| Google Sheets | You link a sheet | A request for the sheet you linked |
| News feeds you add | News page is on | A request for each feed, and for the pictures in its posts (thumbnails and the article reader) |
| Wikipedia | Wikipedia widget is on | A request for a random article; nothing about you |

Some links open outside meena — in your browser or another app — only when you tap them: a news article, a map link, a scanned code, or the maker's digital card. Meena sends those sites nothing; what they see is just your own visit.

No library inside meena sends usage data, crash reports or identifiers anywhere.

---

## 2. what meena reads and why

Meena only asks for what it needs. here's each one, what it does, and what happens to your data:

### 2.1 location
- **what for:** prayer times, weather, air quality, and the nearby map.
- **how it works:** on Android 12+ you choose precise or approximate when asked. your location is only used while meena is open — no background tracking, no location history. weather and air quality requests send coordinates rounded to about 1 km; precise coordinates stay on your phone.

### 2.2 calendar
- **what for:** showing your upcoming events on today.
- **how it works:** events are read from your phone's calendar. meena has read-only access — it can't change your calendars, and never sends event titles, attendees or notes anywhere.

### 2.3 notifications
- **what for:** alerts and chats on inbox, unread counts on live tiles, and the opt-in spending tracker.
- **how it works:** 
  - Incoming notification text and titles are inspected strictly in memory on-device.
  - Live tiles show only how many notifications an app has and, for chats, who they are from (the sender or group name), never the message itself. A wide tile can show two names, and for an email app the newest sender and the email's subject. Names and subjects can be turned off in settings, and shake to hide covers them. A music app's tile can show the track playing and its cover. All of this stays on the phone.
  - The opt-in spending tracker only reads notifications from an allowlist of banking and e-wallet apps; amounts and merchant names are parsed locally in memory. Notifications from other apps are never parsed for spending. Linking a banking app to an account also enables local recording of recognised incoming credits and reloads in the selected spending currency while Spending is on. The ledger keeps structured amounts, source labels, currency, times, local account references and review choices, not notification bodies or sender messages.
  - No notification text, personal messages, or payment details are ever saved to plain logs or uploaded anywhere.
  - **Pictures:** when a notification carries a picture (a photo in a chat, an image in an alert), the inbox shows a small copy of it. The picture is held in memory while the notification exists and is never saved or sent.
  - **Replies:** when an app's notification has a reply box, you can answer from the inbox. Meena hands your words to that app's own reply button on your phone; the app sends the message as it normally would. Meena does not send, store or log what you type.
  - **What's playing:** the same access lets Meena see the media session of the app that is playing music or video, to show its title and artist and the play, pause and skip buttons. Nothing about it is stored or sent.

### 2.4 health connect
- **what for:** steps, distance, calories, sleep and heart rate on today.
- **how it works:** read-only. data is fetched on your phone and shown in memory. health data is never sent over the internet, never sold, and never shared with anyone.

### 2.5 nearby devices
- **what for:** the connected devices widget shows things like your band, watch or headphones.
- **how it works:** meena only reads the names of devices already connected and their battery level. it doesn't scan for new devices, doesn't connect to anything, and never stores or sends device names.

### 2.6 apps you open
- **what for:** the frequent apps widget shows the apps you open most from meena.
- **how it works:** meena counts its own launches on your phone only. wipe those counts any time with **clear app history**.
- **app review:** if usage access is already enabled, app review checks up to one year of Android usage history to show last-use dates. without access, it uses only launches recorded by meena. the results stay on the phone.
- **screen time:** if you turn this on and allow usage access, meena reads which apps were on screen today, totals it up on your phone, and shows the result. it's read about once a minute while today is showing. never stored, logged or sent.

### 2.7 your apps
- **what for:** showing, launching and pinning apps — the basics of a launcher.
- **how it works:** apps are discovered on your phone using android's built-in tools. your app list is never shared or profiled.
- **Icon packs:** If you choose an icon pack, Meena finds installed icon packs on your phone and reads the pack's own icon list from it. Nothing about your apps or the pack leaves the device.
- **App shortcuts:** When you pin a shortcut (for example a chat with one person), Meena lists the shortcuts that app offers through android's built-in tools, and saves only the app and shortcut ID in its settings to show the tile. An app can also ask to add one (WhatsApp's "add shortcut"); Meena asks you first and adds nothing unless you say yes. Meena keeps those shortcuts pinned with Android while their tiles are on today.
- **Colourful tiles:** the tile colour is worked out from each app's icon on your phone.

### 2.11 camera (scanner)
- **what for:** scanning qr codes and barcodes.
- **how it works:** android asks you the first time you open the scanner. while it's open, camera frames are read on your phone by a code reader built into the app. frames are never saved, uploaded or kept after the scanner closes. scanned text is only stored if you tap **save to history** — up to 50 scans, encrypted. remove one or clear the history any time.

### 2.12 wallpaper
- **what for:** using a photo as your home screen background.
- **how it works:** you pick one image. meena reads it on your phone at screen size. the image isn't copied, uploaded or shared. choosing **remove wallpaper** stops meena using it.

### 2.13 widgets from other apps
- **what for:** putting another app's widget (like a calendar or music player) on the today page.
- **how it works:** android asks before meena can add each new widget. each widget is drawn by its own app, under that app's privacy policy. meena just gives it a place on the screen — it doesn't read, store or send what the widget shows.

### 2.8 shake to hide (motion sensor)
- **what for:** shaking the phone blurs private stuff on your home pages.
- **how it works:** while meena is on screen and shake to hide is on, it reads the accelerometer to notice a shake. readings are used instantly and never stored or sent. this needs no special access from android.

### 2.9 email
- **what for:** showing new mail from your email apps on inbox.
- **how it works:** same notification access as alerts and chats (section 2.3). meena shows the sender and subject from the email notification. it doesn't sign in to your account or read your mailbox.

### 2.10 double tap to lock
- **what for:** turning off the screen and locking your phone with a double tap on an empty spot.
- **how it works:** android asks you first, on its own settings page. meena asks for one ability only: locking the screen. it can't wipe the phone, change your password, see your pin, or do anything else. nothing is read, stored or sent. it's off by default.

---

## 3. how your data is stored

- **encrypted storage:** your portfolio, sheet link, notes and saved scans are encrypted using your phone's built-in security chip. holdings from earlier versions get encrypted automatically the next time you open the money page.
- **private storage:** other settings and cached weather, rates, news and pictures are in meena's private storage, which other apps can't read.
- **no cloud backup:** android backup is off, so nothing syncs to cloud drives. on android 12+, backup rules also block device-to-device transfer.
- **deleting your data:** **reset all settings** resets preferences and favourites, not saved accounts, spending, budgets, holdings or notes. hidden financial amounts stay hidden. to erase meena’s local data, choose **clear storage** in android’s app info. delete exported files separately.
- **financial tiles:** optional Today tiles show financial information on your home screen. tile settings and settings backups contain tile sizes and local identifiers, not account names or amounts. hide amounts or use the privacy veil to conceal them.
- **manual accounts:** nicknames, optional app links, account types, currencies, opening amounts, balance confirmations (including previous amounts and undone corrections), confirmation times and inclusion choices are encrypted on this phone using Android Keystore. Meena does not connect to your bank. Use a nickname, not an account number. You can remove an account in Money. Manual account records are not included in backup files and are lost if you clear app data or uninstall Meena.
- **manual backup:** general backups can contain settings, spending (including incoming movements and local account references), budgets, holdings and the linked sheet address. notes and archived notes have a separate export. both exports are unencrypted JSON files. keep them private. meena writes to the destination you choose, which can include a cloud provider.
- **storage review:** meena requests only names and sizes for files you select. it does not read their contents or delete them.
- **calculator:** expressions are evaluated locally. history lasts until the calculator closes. saved conversions store unit pairs, not amounts. exchange-rate requests use the selected currency codes, not the calculation.
- **phone health:** battery level, charging state and reported temperature are recorded locally for comparisons. meena retains up to 200 samples from the last six hours when recording new readings.

---

## 4. about the money features

Meena is not a bank, lender, or payment processor:
- Meena does not process financial transactions, initiate money transfers, or hold customer balances.
- The optional spending widget acts strictly as an offline digital ledger, parsing transaction amounts from notification texts generated by user-installed banking apps that the user has explicitly authorized.
- The markets widget shows daily reference prices for gold, silver, bitcoin and ether, and the kijang emas widget shows Bank Negara Malaysia's published Kijang Emas coin prices, for information only. They are not live quotes and not advice, and Meena does not let you buy, sell or hold any of them. Prices of crypto assets can rise and fall sharply.

---

## 5. age and children

Meena is for people aged 13 and older (or the minimum age in your country, if higher). it is not aimed at children and does not knowingly collect information from anyone under 13.

---

## 6. updates and questions

This policy may change from time to time as the app or Play Store rules change. When it does, the date at the top updates and the new version goes live at the address below.

Questions? get in touch:
- **Email:** harussani@outlook.my
- **Repository:** https://github.com/manaphassan/Meena-Launcher
- **This policy online:** https://manaphassan.github.io/Meena-Launcher/privacy-policy/
