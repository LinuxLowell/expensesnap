<!-- filename: expensesnap-Phase-4.md -->

# ExpenseSnap — Phase 4: On-Device OCR Extraction Engine

| Field | Value |
|---|---|
| **Phase** | 4 of 12 |
| **Scope** | Integrate open-source on-device OCR and extract vendor/date/amount/category/payment fields |
| **Depends On** | Phase 3 |
| **PRD Sections** | 8, 11 |
| **Requirements Covered** | FR-6, FR-8, NFR-4 |
| **Priority** | MVP |

---

## Pre-Flight Check

MASTER FILE PRE-FLIGHT
- expensesnap-MASTER.md is attached
- Previous phase status: Phase 3 = Complete
- All phases prior to Phase 3 also show Complete

If Phase 3 is not Complete, output:
"BLOCKED: Phase 3 is not marked Complete in the MASTER file. Complete Phase 3 before running this phase."
And stop generation.

---

## Objective

This is the highest-complexity phase: wiring in a fully offline, royalty-free OCR engine and building the field-extraction logic that turns raw OCR text into structured vendor/date/amount/category/payment data.

---

## Prerequisites

- Phase 3's capture flow produces a validated image file path
- Tesseract4Android dependency added to build.gradle.kts (open-source, on-device, no Play Services)

---

## What to Build

**Business logic / services**
- OcrEngine: wraps Tesseract4Android, loads bundled trained-data language file from app assets, runs OCR on a given image file, returns raw text
- FieldExtractor: regex/heuristic-based parser that scans raw OCR text for:
  - Vendor: first non-numeric line block near the top of the receipt
  - Date: regex matching common date formats
  - Total amount: regex matching currency patterns, prioritizing lines containing "total"
  - Category: keyword-matched against existing CategoryEntity names (e.g., "grocery", "market" -> Groceries)
  - Payment method: keyword match for "visa", "mastercard", "cash", "debit", "credit"
- ExtractionResult sealed class: Success(fields), ErrorNoDataFound, ErrorScanFailed, ErrorBlurry — mapped to the four distinct error states required by FR-8
- ExtractionViewModel: orchestrates OcrEngine -> FieldExtractor -> ExtractionResult, running on a background coroutine dispatcher to keep OCR off the main thread

**Configuration changes**
- Bundle Tesseract trained-data file (eng.traineddata) in app/src/main/assets/tessdata/
- Add extraction timeout guard (e.g., 8 seconds) so a stuck OCR call surfaces ErrorScanFailed instead of hanging

---

## Acceptance Criteria

- A clear, well-lit test receipt photo produces a populated ExtractionResult.Success with vendor, date, amount, category, and payment method fields
- A photo with no readable text produces ErrorNoDataFound
- Extraction completes within a few seconds on typical Android hardware, satisfying NFR-4
- No network call occurs at any point during extraction (verifiable via a local network-monitor test)

---

## Files Created or Modified

| File Path | Action | Description |
|---|---|---|
| app/src/main/java/com/expensesnap/app/ocr/OcrEngine.kt | Create | Tesseract4Android wrapper |
| app/src/main/java/com/expensesnap/app/ocr/FieldExtractor.kt | Create | Field-parsing heuristics |
| app/src/main/java/com/expensesnap/app/ocr/ExtractionResult.kt | Create | Sealed result/error types |
| app/src/main/java/com/expensesnap/app/viewmodel/ExtractionViewModel.kt | Create | Orchestrates OCR + extraction |
| app/src/main/assets/tessdata/eng.traineddata | Create | Bundled OCR language data |
| app/build.gradle.kts | Modify | Add Tesseract4Android dependency |

---

## Phase Completion — Update MASTER File

Change:
| Phase 4 | On-Device OCR Extraction Engine | Not Started | — |

To:
| Phase 4 | On-Device OCR Extraction Engine | Complete | {today's date} |

If blocked:
| Phase 4 | On-Device OCR Extraction Engine | Blocked | {reason for blockage} |

Save the updated MASTER file before proceeding to Phase 5.

---

## Notes & Risks

Regex-based field extraction will not be perfect across all receipt formats — this is expected and is exactly why the review/edit screen in Phase 5 exists as a correctness safety net. Bundling eng.traineddata increases APK size; this is an accepted tradeoff for zero-network operation.
