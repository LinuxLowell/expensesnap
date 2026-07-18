<!-- filename: expensesnap-Phase-5.md -->

# ExpenseSnap — Phase 5: Review/Confirm & Save Flow

| Field | Value |
|---|---|
| **Phase** | 5 of 12 |
| **Scope** | Editable review screen, save-to-database logic, and post-save image discard |
| **Depends On** | Phase 4 |
| **PRD Sections** | 7, 8, 10 |
| **Requirements Covered** | FR-7, FR-12 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 4 = Complete
- All phases prior to Phase 4 also show Complete

If Phase 4 is not Complete, output:
"BLOCKED: Phase 4 is not marked Complete in the MASTER file. Complete Phase 4 before running this phase."
And stop generation.

---

## Objective

This phase closes the loop on photo capture by letting the user verify or correct extracted fields, persisting the final record, and discarding the transient receipt image, building direct trust in dashboard accuracy.

---

## Prerequisites

- Phase 4's ExtractionResult is available for a captured photo
- Phase 2's ExpenseDao is available for saving

---

## What to Build

**Frontend components / screens**
- ReviewConfirmScreen (Compose): editable text fields pre-filled from ExtractionResult.Success for vendor, date, amount, category (dropdown), payment method
- ErrorModal variants for ErrorNoDataFound, ErrorScanFailed, ErrorBlurry, each with a "Retake" and "Manual Entry" fallback action
- Success toast/snackbar confirming "Expense saved" after save

**Business logic / services**
- ReviewViewModel: holds editable field state, validates non-empty vendor/date/amount before allowing save
- On save: writes ExpenseEntity via ExpenseDao.insert() with source = PHOTO, then deletes the temporary captured image file from app cache storage (no receipt image persistence)

---

## Acceptance Criteria

- Extracted fields appear pre-filled and editable on the review screen (FR-7)
- Editing a field and saving persists the corrected value, not the original extracted value
- After save, the temporary receipt image file no longer exists on device storage (FR-12)
- Each of the four error states from Phase 4 renders its own distinct modal with a working retake/manual-entry action

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ui/ReviewConfirmScreen.kt | Create | Editable review/confirm UI |
| app/src/main/java/com/expensesnap/app/ui/ErrorModals.kt | Create | Four distinct error modal composables |
| app/src/main/java/com/expensesnap/app/viewmodel/ReviewViewModel.kt | Create | Field state, validation, save, image cleanup |

---

## Phase Completion — Update MASTER File

Change:
| Phase 5 | Review/Confirm & Save Flow | Not Started | — |

To:
| Phase 5 | Review/Confirm & Save Flow | Complete | {today's date} |

If blocked:
| Phase 5 | Review/Confirm & Save Flow | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 6.

---

## Notes & Risks

Image deletion must happen only after a successful DB write to avoid a race where a save failure also loses the image; use a try/finally pattern with save-first ordering.
