<!-- filename: expensesnap-Phase-3.md -->

# ExpenseSnap — Phase 3: Camera Capture & Manual Entry

| Field | Value |
|---|---|
| **Phase** | 3 of 12 |
| **Scope** | Single-tap camera capture with quality validation, plus manual expense entry form |
| **Depends On** | Phase 2 |
| **PRD Sections** | 8, 10 |
| **Requirements Covered** | FR-1, FR-2, FR-5 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 2 = Complete
- All phases prior to Phase 2 also show Complete

If Phase 2 is not Complete, output:
"BLOCKED: Phase 2 is not marked Complete in the MASTER file. Complete Phase 2 before running this phase."
And stop generation.

---

## Objective

This phase builds the two non-extraction entry points into the app: single-tap photo capture (with retake-on-blur validation) and a manual entry form for cash transactions with no receipt.

---

## Prerequisites

- Phase 2 database and entities exist
- CameraX dependency declared in Phase 1's build.gradle.kts

---

## What to Build

**Frontend components / screens**
- HomeScreen (Compose): single large "Capture Receipt" button (one tap opens camera directly, no intermediate menu) and a secondary "Add Manually" button
- CaptureScreen (Compose + CameraX PreviewView): live camera preview, single shutter button
- ManualEntryScreen (Compose): form with vendor (text), date (date picker), amount (numeric), category (dropdown from CategoryDao), payment method (text, optional)

**Business logic / services**
- ImageQualityValidator: post-capture check for blur (Laplacian variance threshold), under/over-exposure (average luminance thresholds), and crop bounds
- On failed validation, show RetakeErrorModal composable with "Retake" and "Cancel" actions
- On successful capture, pass the image file path forward to Phase 4's extraction pipeline (interface stub only in this phase — full extraction wiring happens in Phase 4)
- ManualEntryViewModel: validates required fields (vendor, date, amount) and saves directly via ExpenseDao.insert() with source = MANUAL

**Configuration changes**
- Add CAMERA permission to AndroidManifest.xml with runtime permission request flow

---

## Acceptance Criteria

- Tapping "Capture Receipt" from the home screen opens the camera in one tap, no intermediate menu (FR-1)
- A deliberately blurry or poorly-cropped test photo triggers the retake error modal (FR-2)
- A valid photo proceeds to the (stubbed) extraction handoff
- Manual entry form saves a complete ExpenseEntity with source = MANUAL and it is retrievable from the database (FR-5)

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ui/HomeScreen.kt | Create | Home screen with capture/manual entry buttons |
| app/src/main/java/com/expensesnap/app/ui/CaptureScreen.kt | Create | CameraX live preview and shutter |
| app/src/main/java/com/expensesnap/app/ui/ManualEntryScreen.kt | Create | Manual expense entry form |
| app/src/main/java/com/expensesnap/app/logic/ImageQualityValidator.kt | Create | Blur/exposure/crop validation |
| app/src/main/java/com/expensesnap/app/ui/RetakeErrorModal.kt | Create | Retake prompt modal |
| app/src/main/java/com/expensesnap/app/viewmodel/ManualEntryViewModel.kt | Create | Manual entry save logic |
| app/src/main/AndroidManifest.xml | Modify | Add CAMERA permission |

---

## Phase Completion — Update MASTER File

Change:
| Phase 3 | Camera Capture & Manual Entry | Not Started | — |

To:
| Phase 3 | Camera Capture & Manual Entry | Complete | {today's date} |

If blocked:
| Phase 3 | Camera Capture & Manual Entry | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 4.

---

## Notes & Risks

Blur detection thresholds will need real-device tuning in Phase 11 testing since Laplacian variance thresholds vary by camera sensor. Keep the extraction handoff as a simple interface stub here so Phase 4 can be implemented independently.
