<!-- filename: expensesnap-Phase-1.md -->

# ExpenseSnap — Phase 1: Project Scaffolding & Environment Setup

| Field | Value |
|---|---|
| **Phase** | 1 of 12 |
| **Scope** | Create the Android/Kotlin/Compose project skeleton with Gradle config and F-Droid metadata stubs |
| **Depends On** | None — first phase |
| **PRD Sections** | 11, 13 |
| **Requirements Covered** | NFR-2, NFR-7, NFR-9, NFR-10 |
| **Priority** | MVP |

---

## Pre-Flight Check

Before starting this phase, attach `expensesnap-MASTER.md` and verify the following:

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Phase Status table located in MASTER file
- This is Phase 1 — no prior phase required. Proceed.

---

## Objective

This phase creates the foundational Android project so every later phase has a working, buildable app to add code to. It establishes Kotlin, Jetpack Compose, Gradle, and open-source-friendly dependency choices up front to avoid rework later.

---

## Prerequisites

- Android Studio (latest stable) installed on the developer machine
- JDK 17 installed
- Android SDK Platform matching a current stable Android API level

---

## What to Build

**Project structure**
- New Android Studio project: "ExpenseSnap", package com.expensesnap.app, single module app
- Kotlin as the sole language; Jetpack Compose enabled for UI
- Minimum SDK: API 26 (Android 8.0); Target/Compile SDK: latest stable

**Configuration changes**
- build.gradle.kts (module): add Compose, Room, CameraX, WorkManager, Kotlin Coroutines dependencies (versions pinned)
- settings.gradle.kts: confirm single-module setup
- AndroidManifest.xml: no internet permission declared (enforces NFR-1's no-network guarantee at the manifest level)
- Add .gitignore for Android/Gradle artifacts

**F-Droid/GitHub distribution prep**
- Add metadata/en-US/full_description.txt and metadata/en-US/short_description.txt stubs for F-Droid packaging
- Add LICENSE file (open-source license, e.g., GPL-3.0 or MIT — confirm with maintainer)
- Add root README.md describing the app and build instructions

**Environment variables**
- None required — app has no backend or third-party API keys

---

## Acceptance Criteria

- Project builds and runs on an emulator/device showing a blank Compose "Hello ExpenseSnap" screen
- AndroidManifest.xml contains no INTERNET permission
- Gradle sync completes with no errors
- LICENSE and README.md exist at project root

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/build.gradle.kts | Create | Module dependencies and SDK config |
| settings.gradle.kts | Create | Project module settings |
| app/src/main/AndroidManifest.xml | Create | App manifest, no INTERNET permission |
| app/src/main/java/com/expensesnap/app/MainActivity.kt | Create | Compose entry point |
| metadata/en-US/full_description.txt | Create | F-Droid long description |
| metadata/en-US/short_description.txt | Create | F-Droid short description |
| LICENSE | Create | Open-source license |
| README.md | Create | Project overview and build steps |

---

## Phase Completion — Update MASTER File

All acceptance criteria above must pass before marking this phase complete.

Locate the Phase Status table in expensesnap-MASTER.md and update the row for Phase 1:

Change:
| Phase 1 | Project Scaffolding & Environment Setup | Not Started | — |

To:
| Phase 1 | Project Scaffolding & Environment Setup | Complete | {today's date} |

If blocked:
| Phase 1 | Project Scaffolding & Environment Setup | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 2.

---

## Notes & Risks

Omitting the INTERNET permission entirely at the manifest level is the strongest guarantee against accidental network calls later, directly supporting NFR-1. Confirm the open-source license choice early since it affects F-Droid submission eligibility.
