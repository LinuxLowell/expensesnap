# ExpenseSnap — Release Runbook (v1.1.0)

State as of 2026-07-19: **v1.0.0 is published** — the repo is public at
<https://github.com/LinuxLowell/expensesnap> with the `v1.0.0` tag and a
GitHub Release carrying the signed APK. **v1.1.0 (multi-currency) is built,
signed, and tagged locally**; the steps below publish it.

v1.1.0 adds opt-in multi-currency support (USD/EUR/COP) with online
exchange-rate conversion. Both toggles default OFF. This release is the
first to hold the `INTERNET` permission (exchange-rate lookups only — two
currency codes and a date; expense data is never transmitted), so every
published privacy text changed with it: About screen, README, and
`metadata/en-US/full_description.txt` were updated in the feature commit,
and the fdroiddata `Description` below must match.

## What already exists locally

| Item | Location |
|---|---|
| Signed release APK (v1.1.0, ~45.9 MB) | `release/ExpenseSnap-v1.1.0.apk` (also `app/build/outputs/apk/release/app-release.apk`) |
| Signing keystore | `expensesnap-release.jks` (repo root, untracked — **back it up; losing it means users can never receive updates**) |
| Keystore credentials | `keystore.properties` (repo root, untracked) |
| Git state | `main` at the version-bump commit (`versionCode 2`, `versionName 1.1.0`), annotated tag `v1.1.0` |
| Signing cert SHA-256 | `5d0945089fb7ce3356cdfa55481492d279efe2bf0d7591b64e47bc8fa5b72b32` (unchanged from v1.0.0 — upgrades install cleanly) |

Verification already performed for v1.1.0: 142 JVM unit tests and all 53
instrumented tests pass on the emulator (Android 16, no GMS), and
`apksigner`/`aapt2` confirm the signature and
`versionCode=2 versionName=1.1.0` on the built APK. Still outstanding: a
physical-device pass (see §2), which for this release should include the
multi-currency flow.

## Remaining steps to publish v1.1.0

### 1. GitHub

```sh
git push origin main
git push origin v1.1.0
gh release create v1.1.0 release/ExpenseSnap-v1.1.0.apk \
  --title "ExpenseSnap v1.1.0" \
  --notes "Adds opt-in multi-currency support (USD, EUR, COP) with \
date-accurate exchange-rate conversion. Both settings are OFF by default — \
out of the box the app remains fully offline. When online conversion is \
enabled (after an in-app disclosure), only two currency codes and a date \
are ever sent; receipts, amounts, and vendors never leave the device. \
Signed APK attached — install with: adb install ExpenseSnap-v1.1.0.apk"
```

### 2. Physical-device smoke test

Upgrade path (do NOT uninstall first — this is what real users hit):
install v1.1.0 over an existing v1.0.0 with saved expenses and confirm the
Room v2→v3 migration keeps them. Then verify, on a real device:

- Defaults: no currency UI anywhere, Settings shows both toggles off.
- Enable multi-currency: capture a receipt with a bare `$` total → review
  screen must demand a currency selection before saving.
- Enable online conversion (disclosure appears) → save an EUR/COP expense
  → converted amount appears; dashboard total is in the primary currency.
- Airplane mode → foreign-currency save fails gracefully with the notice,
  and the edit screen's manual-rate entry converts it.

### 3. F-Droid

If the v1.0.0 fdroiddata merge request was **not yet opened**, submit
v1.1.0 directly with the metadata below. If it was opened/merged, update
`metadata/com.expensesnap.app.yml` in fdroiddata: append the new `Builds:`
entry, bump `CurrentVersion`/`CurrentVersionCode`, and replace the
`Description` (the old one claims "no INTERNET permission", which is false
as of 1.1.0). With `AutoUpdateMode: Version` a merged recipe usually picks
new tags up automatically, but the Description fix needs a manual MR
regardless.

```yaml
Categories:
  - Money
License: MIT
AuthorName: LinuxLowell
SourceCode: https://github.com/LinuxLowell/expensesnap
IssueTracker: https://github.com/LinuxLowell/expensesnap/issues

AutoName: ExpenseSnap
Summary: Offline receipt scanner and expense tracker — your data stays on your phone
Description: |-
    ExpenseSnap is an offline-first, privacy-first expense tracker. Snap a
    photo of a receipt and the vendor, date, amount, category, and payment
    method are extracted entirely on-device with Tesseract OCR. Receipt
    images are discarded immediately after extraction, and expenses
    auto-purge after 30 days.

    The app makes no network connections by default. Optional
    multi-currency support (USD, EUR, COP) can look up exchange rates
    online, but only after you enable it behind an explicit in-app
    disclosure — and even then only two currency codes and a date are
    sent. Receipts, amounts, and vendors never leave the device.

RepoType: git
Repo: https://github.com/LinuxLowell/expensesnap.git

Builds:
  - versionName: 1.0.0
    versionCode: 1
    commit: v1.0.0
    subdir: app
    gradle:
      - yes
  - versionName: 1.1.0
    versionCode: 2
    commit: v1.1.0
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: 1.1.0
CurrentVersionCode: 2
```

The app-store texts F-Droid displays live in `metadata/en-US/` in this repo
(Fastlane layout); they were updated for 1.1.0 in the feature commit.

### 4. After publishing

- Update `docs/expensesnap-MASTER.md` if it still shows Phase 12 in
  progress (v1.0.0 shipped 2026-07-19).
- Watch GitHub Issues — this release's INTERNET permission is the kind of
  change privacy-minded users will ask about; the About screen and README
  hold the canonical answer.

## Rollback

If v1.1.0 ships with a critical defect: mark the GitHub Release as
pre-release/draft (or delete it), hold or update the fdroiddata MR, note
the issue in README/Issues, then tag a patched `v1.1.1` (bump
`versionCode` to 3) and repeat the steps above. Room migrations only go
forward — a defective build cannot be "downgraded over"; ship a fixed
higher version instead.

## Future releases

1. Bump `versionCode`/`versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease` (signs automatically via `keystore.properties`).
3. Commit, tag `vX.Y.Z`, push branch + tag, `gh release create` with the APK.
4. F-Droid picks the new tag up automatically (`AutoUpdateMode: Version`),
   but any release that changes the privacy posture also needs a manual
   fdroiddata MR for the `Description`.
