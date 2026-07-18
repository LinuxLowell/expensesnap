# ExpenseSnap — Release Runbook (v1.0.0)

State as of 2026-07-18: the signed v1.0.0 release is **built, smoke-tested, and
tagged locally**. Publishing to GitHub/F-Droid was deliberately held; the steps
below finish Phase 12 whenever you're ready.

## What already exists locally

| Item | Location |
|---|---|
| Signed release APK (V2, 45.9 MB) | `release/ExpenseSnap-v1.0.0.apk` (also `app/build/outputs/apk/release/app-release.apk`) |
| Signing keystore | `expensesnap-release.jks` (repo root, untracked — **back it up; losing it means users can never receive updates**) |
| Keystore credentials | `keystore.properties` (repo root, untracked) |
| Git state | `main` at the release commit, annotated tag `v1.0.0` |
| Signing cert SHA-256 | `5d0945089fb7ce3356cdfa55481492d279efe2bf0d7591b64e47bc8fa5b72b32` |

Clean-install smoke test performed on a wiped emulator (Android 16, no
GMS/Play Store): install OK, first-launch category seeding OK, capture →
blur-rejection error state OK, manual entry → save → dashboard total OK,
and the APK requests no INTERNET permission (verified with `aapt2 dump
badging`). Still outstanding: the same pass on a **clean physical device**
with a **real receipt** through the OCR path.

## Remaining steps to publish

### 1. GitHub (immediate launch channel)

```sh
gh repo create expensesnap --public \
  --description "Offline-first, privacy-first Android expense tracker — snap a receipt, OCR on-device, nothing ever leaves your phone" \
  --source . --push
git push origin v1.0.0
gh release create v1.0.0 release/ExpenseSnap-v1.0.0.apk \
  --title "ExpenseSnap v1.0.0" \
  --notes "First production release. Signed APK attached — install with: adb install ExpenseSnap-v1.0.0.apk"
```

The repository must be **public** for F-Droid inclusion, and the `LICENSE`
(MIT) file is already at the root as F-Droid requires.

### 2. Physical-device smoke test (Phase 12 §7)

On a device with no prior ExpenseSnap install and no Play account signed in:
download the APK from the GitHub Release, `adb install ExpenseSnap-v1.0.0.apk`,
confirm launch + seeded categories, then capture a real paper receipt and
verify capture → extraction → review → save → dashboard end to end.

### 3. F-Droid submission

F-Droid builds from source, from the public repo, at the `v1.0.0` tag.

1. Fork <https://gitlab.com/fdroid/fdroiddata> (needs a GitLab account).
2. Add `metadata/com.expensesnap.app.yml` with the content below.
3. Open a merge request per the
   [inclusion how-to](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/).
4. Expect days-to-weeks of review; GitHub Releases is the launch channel
   meanwhile. F-Droid signs its own builds, so its APK will not be
   upgrade-compatible with the GitHub-signed one — that is normal.

```yaml
Categories:
  - Money
License: MIT
AuthorName: LinuxLowell
SourceCode: https://github.com/LinuxLowell/expensesnap
IssueTracker: https://github.com/LinuxLowell/expensesnap/issues

AutoName: ExpenseSnap
Summary: Offline receipt scanner and expense tracker — nothing leaves your phone
Description: |-
    ExpenseSnap is an offline-first, privacy-first expense tracker. Snap a
    photo of a receipt and the vendor, date, amount, category, and payment
    method are extracted entirely on-device with Tesseract OCR. Receipt
    images are discarded immediately after extraction, expenses auto-purge
    after 30 days, and the app requests no INTERNET permission — no data
    ever leaves the device.

RepoType: git
Repo: https://github.com/LinuxLowell/expensesnap.git

Builds:
  - versionName: 1.0.0
    versionCode: 1
    commit: v1.0.0
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: 1.0.0
CurrentVersionCode: 1
```

The app-store texts F-Droid displays live in `metadata/en-US/` in this repo
(Fastlane layout, created in Phase 1).

### 4. After publishing

- Enable GitHub Issues as the support channel (on by default).
- Update `docs/expensesnap-MASTER.md`: set Phase 12 to Complete and add the
  "Build Complete" block with the release URL.

## Rollback

If v1.0.0 ships with a critical defect: mark the GitHub Release as
pre-release/draft (or delete it), withdraw or hold the fdroiddata merge
request, note the issue in the README/Issues, then tag a patched `v1.0.1`
(bump `versionCode` to 2) and repeat the steps above.

## Future releases

1. Bump `versionCode`/`versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease` (signs automatically via `keystore.properties`).
3. Commit, tag `vX.Y.Z`, push branch + tag, `gh release create` with the APK.
4. F-Droid picks the new tag up automatically (`AutoUpdateMode: Version`).
