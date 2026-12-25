# Release checks

## 1.1.2 (17) — GitHub

- [x] Update app version, changelog, README, roadmap and distribution notes.
- [x] Build both debug flavors. 459 unit tests passed per flavor. Live debug lint: 0 errors, 7 warnings. Live release lint: 0 errors, 4 warnings.
- [x] Before the version bump: 39 Android tests passed in isolated demo QA on the TECNO KL8. The separate document-picker test restored 8,500 synthetic records.
- [x] Signed live APK and AAB built. APK signer and permissions match public 1.1.1. ZIP and ARM64 ELF alignment verified at 16 KiB. AAB verified with the same JAR warnings as 1.1.1; local only, no Play validation.
- [x] Owner approved option D: commits, tag, push, GitHub APK publication and live upgrade. TECNO KL8 updated from 1.1.1 in place. Install date and default home preserved; startup smoke test passed. No Play upload.

## 1.0.0 (13) — historical checks

- [x] Unit-test recognized outgoing payments, rejection of other currencies and duplicate event IDs. Existing rows lack currency metadata; changing the base currency does not convert them.
- [x] Verify storage, backup validation, CSV, budget and historical metric unit tests.
- [x] Build debug, demo benchmark and live release APK/AAB. 387 unit tests per flavor passed; live debug and release lint: 0 errors, 10 warnings.
- [x] Refresh changelog, roadmap, README and Graphify code index. Graphify reported partial extraction of SettingsScreen.kt; Kotlin compilation passed.
- [x] Verify all four settings headers and section picker on the TECNO KL8 at 320dp and 130% text with Android animator duration set to zero. Display settings restored.
- [x] Smoke-test Focus and return to Today in the optimized demo. Warm navigation: 3.90% and 3.59% jank; first pass 7.09%.
- [x] Run Android tests on the demo: 25 passed including a real encrypted spending and budget restore into isolated preferences. Full cross-store rollback is not provided.
- [x] Preserve old zero-value records and disambiguate legacy timestamp collisions. Legacy amounts are not converted. Bank notification matching remains best-effort.
- [x] Owner approved version 1.0.0 (13), signing, commit, tag and GitHub APK publication. No Play upload or live install.
- [x] Verify APK and AAB certificates, APK 16 KiB ZIP alignment, ARM64 library alignment and release identity. APK matches the tested 0.6.0 signer, not the public 0.2.5 signer.
- [ ] Separate Play rollout: account, declarations, testing requirements and bundle validation in Play Console. Expand device coverage beyond the TECNO KL8.
