# Meena 1.2.0 — Money, made clear

Current scope: spending accuracy, the Spending glance, manual opening balances, confirmed movements, estimated balances, transaction search, monthly budgets and optional Today financial tiles. Track implementation in [money-1.2.0](../tasks/money-1.2.0.md). The release and Play checklists remain separate.

## 1. Existing foundation

Use the opt-in encrypted ledger, duplicate review and undo. A notification is evidence, not a bank statement. Never infer a current balance or funding account from a merchant, wallet or amount.

## 2. Accuracy and correction

Require one outgoing payment in the configured currency from a supported app. Test English and Malay payments, promotions, limits, incoming money, failed transactions, and merchant names that resemble marketing. Do not retain notification bodies. Flag suspect stored labels as review suggestions, never proof. Keep, exclude and restore individual entries without erasing the original. Excluded items remain accessible even if all items are excluded. Use counted rows for charts, totals, budgets, CSV and the briefing. JSON preserves review decisions and older records remain readable.

## 3. Spending glance

Use two tappable totals (today and month), one fixed-height chart and a review shortcut before recent entries. Seven days and six months run oldest to newest; zero means no bar. Category shares use the full month total. Only show category budgets that exist. Tap into the matching period or category. Reuse Metro peek motion at 15-second intervals; pause on touch, scroll, overlays and lifecycle changes. Hide the entire financial surface when veiled; respect hidden amounts and reduced motion. Refresh at local date boundaries without polling banks. Verify at narrow width and large type. No new hub, permission, dependency, network service or release action.

## 4. Accounts and opening balances

Money shows user-entered opening amounts, not live balances. Add or edit a nickname, account type, currency and opening amount. The initial confirmation time comes from the clock. Changing the amount updates it; renaming does not. Keep distinct totals per currency, using exact minor units. Excluded accounts and credit card debt never raise the total. Remove only after confirmation. Mask account names and amounts with the existing privacy controls.

Store accounts locally in a separate Keystore-encrypted file. Do not add financial records to plaintext settings or automatically include them in exports. No bank access, transaction matching, balance estimates or modifications to historical spending in this phase.

## 5. Confirmed money movements

With Spending enabled, a supported banking app may be linked to one non-cash account. The linked account is a suggestion, not proof of funding. Only explicit successful incoming credits or reloads from linked apps in the configured currency enter the movement list; they never count as spending. No sender text or notification body is retained. Outgoing payments remain spending unless the user confirms a transfer.

Suggest a pair only for a unique incoming and outgoing amount of the same currency, different linked accounts and no other candidates within 30 minutes. Users can choose a different source, manually label a transfer between two same-currency accounts, or leave an entry unassigned. Confirming a matched pair shows one movement and retains both underlying records. Undo restores the original classification. Legacy rows have no currency: require explicit account selection. Spending JSON includes movement metadata and opaque account references, not the accounts themselves; older builds cannot apply those classifications. CSV stays spending-only. No balance changes or bank actions.

## 6. Estimated balances and reconciliation

Calculate from the latest active confirmation, otherwise the opening amount. Only explicitly routed movements recorded after that account’s cutoff count. Apply each transfer leg separately; a later confirmation on one side must not reset the other. Do not apply missing or conflicting links, future movements, duplicates or excluded entries. Show when linked movements need attention. Use exact minor units and separate totals by currency. Card purchases increase debt and repayments reduce it; credit and excluded accounts never contribute to available funds.

Confirming a balance stores the dated amount and previous displayed amount in the encrypted account record. No spending row is created. Undo marks the latest active confirmation undone and replays later movements from the previous cutoff. Account names and values stay hidden when masked. When tracking is disabled or unreadable, show saved snapshots instead of estimates. Manual backups still omit accounts and their history.

## 7. Transaction search and budgets

Search the encrypted ledger locally by merchant, bank, amount, category, or confirmed account. Combine bank, account, category, movement type, review state and inclusive local date filters. Read-only results include excluded entries without counting them. Confirmed transfer receipts appear once. Tapping a merchant in a period drills into that merchant’s entries and subtotal. Masking closes search and budget views.

Store an overall monthly limit per currency in the existing encrypted budget map, backed up with category limits but never counted as a category. The limit repeats monthly. Calculate remaining funds and projected month-end spending from counted payments only. Include today in remaining days, round the daily allowance down to currency precision, and never show a negative allowance. Explain legacy currencies and omitted currencies. Preserve existing category limits independently. No new permissions, dependencies, data migration or release.

## 8. Optional Today financial tiles

From Money → today tiles choose small, medium, wide or off for available, spending, monthly budget, review and individual accounts. The separate grid never displaces app pins. Store opaque IDs and sizes only. Respect hidden Money, focus mode, amount masking, privacy veil, lock state, reduced motion, background and scrolling. Reuse the live flip and wide peek with 15-second holds. Route taps to Money, account editing, daily spending, budget or review. Omit missing accounts and empty review tiles. Never add currencies or treat stored opening amounts as current bank readings.

## Later milestones, not included in this build
9. Check financial integrity, performance and accessibility on multiple devices. 10. Obtain release approval separately.

## Verification

Run `./gradlew --offline assembleDebug testDebugUnitTest :app:testDemoDebugUnitTest :app:assembleDemoDebugAndroidTest :app:lintLiveDebug`. Use a temporary, separate QA package and synthetic fixtures for device checks. Do not change an installed launcher or personal data.
