<!-- filename: expensesnap-Phase-6.md -->

# ExpenseSnap — Phase 6: Email Share Intake

| Field | Value |
|---|---|
| **Phase** | 6 of 12 |
| **Scope** | Register as an Android share target and parse shared email content on-device |
| **Depends On** | Phase 5 |
| **PRD Sections** | 8, 10, 13 |
| **Requirements Covered** | FR-3, FR-4 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 5 = Complete
- All phases prior to Phase 5 also show Complete

If Phase 5 is not Complete, output:
"BLOCKED: Phase 5 is not marked Complete in the MASTER file. Complete Phase 5 before running this phase."
And stop generation.

---

## Objective

This phase adds the second capture entry point — sharing an email receipt directly from a mail app's share sheet — reusing the field-extraction logic from Phase 4 and the review flow from Phase 5.

---

## Prerequisites

- Phase 4's FieldExtractor exists and works on raw text (email body text, not just OCR output)
- Phase 5's ReviewConfirmScreen and error modals exist

---

## What to Build

**Configuration changes**
- AndroidManifest.xml: register an activity with an intent-filter for ACTION_SEND and ACTION_SEND_MULTIPLE, MIME types text/plain and text/html, so ExpenseSnap appears in the native Android share sheet

**Business logic / services**
- ShareIntentHandler: receives the shared Intent, extracts EXTRA_TEXT/EXTRA_HTML_TEXT, strips HTML if present, passes raw text directly to Phase 4's FieldExtractor (skipping the OCR step since text is already machine-readable)
- Reuses ExtractionResult sealed class from Phase 4; if FieldExtractor finds no matchable fields, returns ErrorNoDataFound, routed to Phase 5's error modal rather than saving a partial/garbage record
- On success, routes directly to ReviewConfirmScreen with source = EMAIL_SHARE

**Frontend components / screens**
- ShareReceiveActivity (Compose): minimal transparent activity that receives the share intent, runs extraction, and navigates to review or error state

---

## Acceptance Criteria

- ExpenseSnap appears as a share target when sharing a plain-text or HTML email from a mail app (FR-3)
- Sharing a real receipt email correctly pre-fills the review screen with extracted fields
- Sharing a non-receipt email (no extractable data) shows the "no data found" error modal and does not save any record (FR-4)
- No network call occurs during share-intake parsing

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/share/ShareReceiveActivity.kt | Create | Share-target entry activity |
| app/src/main/java/com/expensesnap/app/share/ShareIntentHandler.kt | Create | Intent parsing and extraction handoff |
| app/src/main/AndroidManifest.xml | Modify | Add ACTION_SEND intent filter |

---

## Phase Completion — Update MASTER File

Change:
| Phase 6 | Email Share Intake | Not Started | — |

To:
| Phase 6 | Email Share Intake | Complete | {today's date} |

If blocked:
| Phase 6 | Email Share Intake | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 7.

---

## Notes & Risks

HTML email bodies vary widely in structure across mail providers; the FieldExtractor heuristics from Phase 4 may need provider-specific tuning discovered during Phase 11 testing.
