<!-- filename: expensesnap-Phase-12.md -->

# ExpenseSnap — Phase 12: Production Deployment

| Field | Value |
|---|---|
| **Phase** | 12 of 12 — Final |
| **Scope** | Build a signed release APK and publish via GitHub Releases and F-Droid |
| **Depends On** | Phase 11 — Local Deployment & Testing Complete |
| **PRD Sections** | 11, 14 |
| **Hosting Model** | None — no backend; distribution-only release process (GitHub Releases + F-Droid) |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Phase 11 (Local Deployment & Testing) = Complete
- ALL prior phases show Complete

If Phase 11 is not Complete, output:
"BLOCKED: Phase 11 (Local Deployment & Testing) is not marked Complete. All local tests must pass before deploying to production."
And stop generation.

---

## Objective

This final phase produces a signed, reproducible release build of ExpenseSnap and publishes it through GitHub Releases and F-Droid, since the app has no server infrastructure to provision.

---

## Prerequisites

- A GitHub account/organization with a repository for ExpenseSnap
- A generated Android signing keystore (.jks file) stored securely (not committed to git)
- An F-Droid maintainer/submission account (F-Droid builds from source, so metadata correctness is critical)

---

## Step-by-Step Production Deployment

### 1. Provision Infrastructure
No servers to provision — confirm the GitHub repository is public (required for F-Droid inclusion) and contains the LICENSE file from Phase 1.

### 2. Configure the Environment
No production environment variables are required since there is no backend; confirm local.properties/keystore paths are excluded via .gitignore and never committed.

### 3. Deploy the Application
- Generate a release keystore (one-time): run keytool -genkey -v -keystore expensesnap-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias expensesnap
- Configure signingConfigs in app/build.gradle.kts referencing the keystore via local, non-committed properties
- Build the signed release APK: run ./gradlew assembleRelease
- Tag the release in git: run git tag v1.0.0 then git push origin v1.0.0
- Upload the signed APK to GitHub Releases against the v1.0.0 tag

### 4. Initialize the Production Database
No production database exists to initialize — Room's DatabaseSeeder (Phase 2) runs automatically on each end user's device on first launch.

### 5. Configure the Domain and SSL
Not applicable — there is no web domain or server; distribution is purely via GitHub Releases and F-Droid app listings.

### 6. Configure Services and Integrations
No third-party services to activate — confirm the F-Droid metadata/en-US/ files (Phase 1) are complete and submit a merge request to the F-Droid Data repository per F-Droid's inclusion process, referencing the public GitHub repo and its LICENSE.

### 7. Smoke Test Production

- [ ] Download the signed APK from the GitHub Release and install via adb install on a clean physical device (no prior debug installs)
- [ ] Confirm the app launches, default categories are seeded, and Home screen renders
- [ ] Capture a real receipt on the clean install and confirm the full capture -> extraction -> review -> save -> dashboard flow works
- [ ] Confirm the app requests no Google Play Services and installs cleanly on a device without Play Store signed in

### 8. Monitoring and Alerting Setup
No server-side monitoring applies given there is no backend; rely on GitHub Issues for user-reported bugs and F-Droid's build-log system for packaging failures.

---

## Rollback Plan

If the release APK has a critical defect, delete or mark the GitHub Release as pre-release/draft, do not push the corresponding tag to F-Droid Data (or withdraw the pending merge request if already submitted), and instruct existing users via the README/Issues to hold off updating until a patched v1.0.1 tag is released.

---

## Post-Deployment Handoff Checklist

- [ ] All smoke tests passing
- [ ] SSL certificate active and valid — N/A, no web domain
- [ ] All environment variables set in production — N/A, no backend
- [ ] All integrations verified live — N/A, no third-party integrations
- [ ] Monitoring and alerting active — GitHub Issues enabled as the support channel
- [ ] Admin account created and verified — N/A, no admin panel
- [ ] DNS propagation confirmed — N/A, no domain
- [ ] Backups configured — N/A, all data is local to end-user devices, no central data to back up

---

## Phase Completion — Update MASTER File

This is the final phase. All smoke tests and the post-deployment checklist above must pass before marking complete.

Locate the Phase Status table in expensesnap-MASTER.md and update the row for Phase 12:

Change:
| Phase 12 | Production Deployment | Not Started | — |

To:
| Phase 12 | Production Deployment | Complete | {today's date} |

Then add the following block immediately below the Phase Status table in the MASTER file:

## Build Complete

All 12 phases completed successfully. ExpenseSnap is live in production.

| Item | Value |
|---|---|
| Production URL | https://github.com/{org}/expensesnap/releases/tag/v1.0.0 (and pending F-Droid listing) |
| Completed | {today's date} |
| Total Phases | 12 |

---

## Notes & Risks

F-Droid's review and first-build process can take days to weeks after merge-request submission, so GitHub Releases should be treated as the immediate v1.0.0 launch channel with F-Droid following once accepted.
