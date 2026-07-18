<!-- filename: expensesnap-Phase-11.md -->

# ExpenseSnap — Phase 11: Local Deployment & Testing

| Field | Value |
|---|---|
| **Phase** | 11 of 12 |
| **Scope** | Stand up the full app locally and verify all features end-to-end |
| **Depends On** | All prior phases complete |
| **PRD Sections** | 9, 11, 14 |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Phase Status table located in MASTER file
- ALL phases Phase 1 through Phase 10 show Complete

If any prior phase is not Complete, output:
"BLOCKED: One or more prior phases are not marked Complete in the MASTER file. Resolve all incomplete phases before running local deployment. Incomplete phases: [list them]"
And stop generation.

---

## Objective

This phase runs the fully assembled app on real local Android hardware/emulator, verifies every MVP requirement end-to-end, and confirms readiness for production release.

---

## Prerequisites

- Android Studio (latest stable) with an Android emulator (API 26+) or a physical Android device with USB debugging enabled
- JDK 17
- A physical or emulated device with a working camera (physical device strongly recommended for OCR accuracy testing)
- A test email account with sample receipt emails, accessible from an Android mail app for share-sheet testing

---

## Step-by-Step Local Setup

1. Clone the repository: git clone https://github.com/{org}/expensesnap.git and cd expensesnap
2. Open the project in Android Studio and let Gradle sync complete
3. No environment variables required — the app has no backend, API keys, or .env file
4. Initialize the local database: no manual seed step needed — DatabaseSeeder (Phase 2) runs automatically on first app launch inside the emulator/device
5. Build and install: run ./gradlew installDebug (or run directly from Android Studio via the Run button targeting the connected device/emulator)
6. Verify the app launches: open ExpenseSnap on the device, confirm the Home screen appears with "Capture Receipt" and "Add Manually" buttons and the dashboard's empty state

---

## Functional Test Checklist

- [ ] Tap "Capture Receipt" -> camera opens in one tap (FR-1)
- [ ] Capture a deliberately blurry photo -> retake modal appears (FR-2)
- [ ] Capture a clear real receipt photo -> extraction runs -> review screen shows populated vendor/date/amount/category/payment fields (FR-6, FR-7)
- [ ] Edit a field on the review screen, save -> corrected value persists, not original extracted value (FR-7)
- [ ] Share a real receipt email via Android share sheet -> ExpenseSnap appears as a target -> review screen populates correctly (FR-3)
- [ ] Share a non-receipt email -> "no data found" error modal appears, no record saved (FR-4)
- [ ] Add a manual cash expense -> saves and appears in dashboard totals (FR-5)
- [ ] Add/rename/delete a category, delete-with-reassignment works correctly (FR-9, FR-10)
- [ ] Open dashboard -> defaults to current week total + pie chart (FR-13)
- [ ] Toggle dashboard to Month, then Year -> totals and chart recalculate correctly (FR-14)
- [ ] Open Reports screen -> category and vendor breakdowns display correctly for a selected month (FR-16, EXT)

---

## Non-Functional Test Checklist

- [ ] Authentication: confirm app opens directly with no login screen anywhere (NFR-2)
- [ ] Authorization/role enforcement: N/A — confirm no role-based UI branches exist (NFR-7)
- [ ] Performance: capture-to-review-screen completes within a few seconds on the test device (NFR-4)
- [ ] Security: enable StrictMode network detection (Phase 10) and confirm zero flagged network calls across all flows (NFR-1)
- [ ] Error handling: trigger all four extraction error states (blurry, scan failed, no data, capture failed) and confirm each shows its own distinct modal (FR-8)
- [ ] Responsive behavior: rotate device during capture and review screens, confirm no crash or state loss
- [ ] Offline: enable airplane mode on the device, repeat the full functional checklist above, confirm identical behavior (NFR-6)

---

## Known Local-Only Behaviors

Since ExpenseSnap has no backend or hosted component, local and production behavior are identical apart from the installation source — locally installed via adb/Android Studio versus production installed via a signed release APK from GitHub Releases or F-Droid.

---

## Phase Completion — Update MASTER File

All functional and non-functional test checklists above must pass before marking complete.

Locate the Phase Status table in expensesnap-MASTER.md and update the row for Phase 11:

Change:
| Phase 11 | Local Deployment & Testing | Not Started | — |

To:
| Phase 11 | Local Deployment & Testing | Complete | {today's date} |

If blocked:
| Phase 11 | Local Deployment & Testing | Blocked | {list failing tests} |

Do not proceed to Phase 12 until this phase shows Complete.

---

## Notes & Risks

OCR accuracy varies significantly across camera hardware and lighting — test on at least one physical device, not only an emulator, since emulator camera feeds are unreliable for genuine OCR validation.
