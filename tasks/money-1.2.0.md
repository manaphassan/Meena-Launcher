# Money 1.2.0 — implementation checklist

[Plan and boundaries](../docs/meena-1.2.0-money-plan.md). Complete in order; retain the separate release checklist.

- [x] 1. Duplicate decisions: verify one-to-one matching, undo and JSON round trips.
- [x] 2a. Filter English and Malay non-payments; verify genuine debits and merchant names in parser tests.
- [x] 2b. Add historical review, keep, exclude and restore. Verify persistence, failed writes, duplicate interaction and counted totals.
- [x] 2c. Connect all-dates review and excluded-only history. On-device checks below.
- [x] 3a. Build seven-day and six-month series. Verify local calendar boundaries, counts, category totals, exclusions and restores.
- [x] 3b. Wire tappable totals, rotating charts, category shares and budget progress to Money.
- [x] 3c. Both debug builds and demo Android test APK built. 478 unit tests per flavor, no failures or skips. Live debug lint: 0 errors, 7 warnings.
- [x] 3d. TECNO KL8, isolated demo QA: all 49 project tests passed, including 10 Spending tests covering narrow layouts, privacy and navigation. Two temporary checks also passed: chart rotation and pause with the Compose test clock plus budget routing, and restoring the only excluded entry back into the monthly total. No live records used.
- [x] 4a. Encrypted manual accounts: exact minor units, separate totals by currency, credit debt and excluded funds kept out of totals. Nine unit tests cover persistence, validation and failed writes.
- [x] 4b. Money overview and editor: add, edit, hide, remove after confirmation. Three isolated account UI tests passed on TECNO KL8, including a multi-currency overview and real Keystore-backed preferences.
- [x] 4c. Both debug builds and Android test APK passed. 487 unit tests per flavor; 52 device tests; live debug lint 0 errors, 7 warnings. Accounts are not in manual exports.
- [x] 5a. Optional app links, opt-in receipt parsing, explicit payment routes, unique cross-account matches and reversible transfer confirmation. Opening amounts remain manual.
- [x] 5b. Both debug builds, Android test APK, 497 tests per flavor and 55 device tests passed. Live debug lint: 0 errors, 4 warnings. A temporary isolated TECNO test injected synthetic MAE/TNG text through the production parser, confirmed the reload, reloaded encrypted spending and verified undo. Real bank delivery was not tested.
- [x] 6a. Estimate balances per currency from confirmed routes after each account’s latest active confirmation. Verify paired transfers, card debt, mismatches, pending movements and exclusions.
- [x] 6b. Encrypted, dated balance confirmations with a breakdown, correction history and undo. Test stale edits, failed saves and snapshot-only display with tracking off.
- [x] 6c. Both debug flavors and Android test APK built; 506 unit tests per flavor and 57 isolated Android tests passed on TECNO KL8. Live debug lint: 0 errors, 4 warnings. Synthetic data only; no bank connection or live install.
- [x] 7a. Local history search and combined account, bank, date, category, type and status filters. Top merchant links open the selected period’s matching transactions and subtotal.
- [x] 7b. Overall monthly limits by currency, independent category limits, remaining funds, daily allowance including today, forecast and over-budget warnings. Tested month boundaries, exclusions, persistence and clearing.
- [x] 7c. Debug builds, demo Android test APK, 519 unit tests per flavor and 60 isolated TECNO tests passed. An additional synthetic device test checked encrypted budget reload, merchant drill-down and search privacy. Final live debug lint: 0 errors, 4 version warnings.
- [x] 8a. Optional Today tiles for available funds, daily spending, monthly budget, review and accounts. Validate pin IDs and sizes on save and restore. Keep app pins separate, hide private amounts and distinguish saved balances from estimates.
- [x] 8b. Both debug builds and demo Android test APK built. 522 unit tests per flavor, no skips or failures. Live debug lint: 0 errors, 4 version warnings. All 77 project device tests passed in isolated TECNO KL8 QA, including masking after restoration, picker recovery, repeated detail visits and motion controls. One additional synthetic test verified available funds, review, removal of a resolved review tile and account editing. No live or demo launcher update.
- [ ] 9. Multi-device financial integrity, performance and accessibility review — **blocked**. First pass on TECNO KL8 (API 34), isolated debug QA, synthetic data. Both debug builds, 522 unit tests per flavor and 77 project device tests passed. Live lint: 0 errors, 4 version warnings. Six additional temporary probes failed; turn these into regression tests before sign-off:
  - [x] 9A. Use each matched leg’s actual timestamp, reject shared or invalid receipt claims in balance estimates, and wait for incomplete pairs. Recalculate when confirmed future movements become due.
  - [x] 9A. Separate known currencies in totals, comparisons, briefing and duplicate decisions, including restored pairs. Verify the rendered spending glance against the Today tile after changing currencies.
  - [x] 9A. Sum categories with decimal arithmetic. Keep category limits per currency and require explicit confirmation of unscoped limits. Base historical fixed and variable amounts on the selected month’s payments.
  - [x] 9A verification on TECNO KL8 (API 34): both debug builds, 533 unit tests per flavor, 80 project Android tests plus 4 temporary synthetic financial probes passed. Live debug lint: 0 errors, 4 version warnings. No live installation or bank data used.
  - [x] 9B. Move account estimates, totals, pending checks and due scans off the UI thread. On TECNO KL8, two 10,000-payment refreshes completed with 40,000 instrumented list reads, none on main. Raw debug calculation medians were 32.9 / 229.8 ms at 1,000 / 10,000 payments (previously 34.4 / 195.2 ms, 3 warmups and 10 samples). This improves threading, not calculation speed.
  - [ ] 9B. Verify startup and scrolling. Isolated R8 demo benchmark, no Home registration, 24 synthetic accounts plus available funds. `am start -W` median TotalTime over 10 launches each: cold 288 ms, warm 110.5 ms. This measures initial display, not readiness. SDK 36 is now installed and the isolated Macrobenchmark runner builds. Performance verification still requires an isolated physical target, not the stock live target or an emulator. `dumpsys gfxinfo` on 10 alternating 500 ms swipes per run: initial 2.19%, 1.71%, 1.62% jank; final 1.95%, 8.14%, 10.02% (goal below 1%). Pausing only visible tiles, deferring pause reads, removing text layers and retaining flip slots did not yield repeatable gains; reverted. See the follow-up measurements below.
  - [x] 9C. At 252 dp and 200% text, both faces wrap without shrinking captions below 12 sp. Checked complete amounts, minimum 48 dp targets, Tab order and Enter activation. Original 130% spans, privacy and motion tests passed.
  - [x] 9D. TECNO KL8, API 34: 92 project device tests and 7 temporary QA tests passed. Both debug builds, 533 unit tests per flavor and live debug lint (0 errors, 4 version warnings). `MoneyAccessibilityTest` checks the account editor, monthly budget and duplicate review at 100%, 130% and 200% text. A temporary Android accessibility-tree probe checked the account name, amount, status, activation of both faces and removal of private content and actions after masking. This does not check TalkBack speech.
  - [x] 9D. Pixel 5 AVD `Meena_API_36`, Android 16 (API 36), x86_64 Google Play image: 92 project tests and 7 temporary QA checks passed in 13 batches after the single full run timed out at 750 s. Includes the accessibility tree and 100%, 130% and 200% text checks. The isolated `meena performance qa` app retained synthetic accounts across a cold boot. No production ABI or SDK settings changed. Emulator timing is not release evidence.
  - [ ] 9D. Repeat the physical scrolling test on another handset. With TalkBack on each device, check swipe order, spoken name/amount/status and double-tap destinations, including after a flip. Verify no private text is announced after masking. At 100%, 130% and 200% text, inspect both faces, account editor, budget and review screens for overlap or clipping. Use isolated QA only; do not update installed launchers.
- [ ] 10. Separate release approval. No release in this scope.

## 1.2.0-rc1 (18) — testing only

- [x] Preserve saved and quick masking on settings reset. Verified retained encrypted accounts and hidden amounts after closing and reopening the settings store. Reset confirmation and privacy policy distinguish reset from deletion.
- [x] Append `currency` to spending CSV. Mixed MYR/USD, `unknown` for missing currency, and escaped fields covered by regression tests.
- [x] Both debug flavors: 534 unit tests each, live lint 0 errors / 4 version warnings. TECNO KL8: 100 isolated checks passed before the lint-only error message lookup adjustment. API 36: 13 focused checks passed after that adjustment. The optimized `my.hana.meena.demo.rc1` APK passed two cold launches with visible controls on the emulator.
- [x] TECNO KL8 (API 34): the optimized `my.hana.meena.demo.rc1` APK (18) cold-launched twice over USB. Both launches exposed 52 accessibility nodes and 15 enabled click targets. Activity-manager initial display: 703 ms and 354 ms, not Macrobenchmark results. Removed the QA install and verified Live remained the default launcher.
- [ ] Resolve both 600-second Macrobenchmark timeouts. TECNO KL8 checkpoint retest: activity-manager median initial display 322.5 ms cold / 111 ms warm, not Macrobenchmark measurements. Scroll jank 1.19%, 1.43%, 1.43% (43/3,195 combined); still above the <1% target. The 99 isolated device checks passed.
- [ ] Complete the physical handset and spoken TalkBack checks above before requesting release approval.

## 1.2.0-rc2 (19) — Option C stabilization, testing only

- [x] Built and signature-verified the isolated optimized `my.hana.meena.demo.rc2` APK. TECNO KL8: two cold launches reached 15 enabled controls each (1,331 ms and 336 ms initial display). The first exceeded 1.2 s; these two smoke checks are not a startup benchmark. Removed RC2 QA and verified RC1 Live remained the default launcher.

- [x] Prevent double-counting on repeated legacy imports when timestamp IDs collide in a different order. Preserve saved decisions and redirect imported references. Existing duplicates are not deleted.
- [x] Mask retained accounts on unreadable settings, block veiled portfolio actions, dismiss pending confirmations, and keep account tiles identifiable after flipping.
- [x] Check readable long account tiles, 48 dp chart labels at 272 dp, and spending period announcements via semantics. Both debug flavors passed 537 unit tests each; live lint had 0 errors and 4 version warnings. Isolated TECNO KL8: 106 checks passed in the full run (an earlier focused run failed to find the Compose root in budget navigation). Pixel 5 API 36: 49 targeted checks passed. Not a manual TalkBack sign-off.
- [ ] TECNO USB, isolated optimized build: 10 cold / 10 warm `am start -W` medians 311.5 / 114 ms. Three sets of ten swipes: 1.63%, 1.71%, 1.62% jank (52/3,148, 1.65% combined). Keep the <1% gate open. Cold diagnostic sampled AndroidX waiting on shell output at `PerfettoHelper.startCollecting:111`; one trace, no completed result. Warm diagnostic did not progress past setup; no fresh stack captured. Both stopped without benchmark metrics. Recheck trace capture on a second handset. Production installation unchanged.

## 9B follow-up: sustained scrolling on TECNO KL8

Isolated R8 demo QA, 720 × 1600, 24 synthetic accounts plus available funds. Each run used ten alternating vertical swipes at x=350, y=1190 to 460 and back, 500 ms per swipe. Reset `dumpsys gfxinfo` per run; check the foreground QA package and that the first account scrolls out of view. Controls are diagnostic variants, not shipping changes.

| Workload | Run 1 | Run 2 | Run 3 |
| --- | ---: | ---: | ---: |
| Final launcher QA, standard workload | 1.53% | 7.03% | 10.84% |
| Launcher with tile visibility tracking disabled | 1.06% | 5.54% | 8.77% |
| Launcher with plain labels instead of financial tiles | 0.28% | 4.81% | 8.37% |
| Real financial grid outside the launcher shell | 2.58% | 7.65% | 10.77% |
| Individual lazy tile rows outside the shell | 2.19% | 4.69% | 9.12% |
| Minimal Compose text list | 0.10% | 5.71% | 8.68% |
| Native Android ScrollView with text labels | 0.17% | 0.00% | 0.43% |

The last launcher run missed 107 of 987 frames; Android counted 106 slow draw submissions, 51 slow UI frames and 3 ms p95 GPU execution. Counters may overlap. Frame timing showed delays waiting for rendering and issuing draw commands during sustained movement, not just gesture boundaries. Offscreen layer caching and disabling hierarchy dumps also failed to keep jank below 1%. No experimental rendering changes retained. The minimal Compose case reproduces the trend but does not establish a framework defect. The separately paced input probe timed out after 240 s; no result. Compare render-thread scheduling and frame pacing on another device before changing the renderer. Keep SDK and launcher versions unchanged pending approval.
